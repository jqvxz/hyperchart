package com.hyperchart.dev.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Redo
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.automirrored.outlined.Undo
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Create
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyperchart.dev.data.local.UserSettings
import com.hyperchart.dev.domain.model.ChartDrawing
import com.hyperchart.dev.domain.model.CurrencyConverter
import com.hyperchart.dev.domain.model.DrawingPoint
import com.hyperchart.dev.domain.model.DrawingType
import com.hyperchart.dev.ui.ChartUiState
import com.hyperchart.dev.ui.chart.ChartMath
import com.hyperchart.dev.ui.chart.ChartShareHelper
import com.hyperchart.dev.ui.chart.ChartViewportState
import com.hyperchart.dev.ui.chart.MultiPaneChartCanvas
import com.hyperchart.dev.ui.components.SymbolBadge
import com.hyperchart.dev.ui.theme.LocalHyperChartColors
import com.hyperchart.dev.ui.theme.tabular

/**
 * Full-screen TradingView-style mobile Chart screen (Reference Screenshot 1).
 */
@Composable
fun ChartScreen(
    state: ChartUiState,
    drawings: List<ChartDrawing>,
    settings: UserSettings,
    fxRates: Map<String, Double> = CurrencyConverter.defaultUsdRates,
    onClose: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenTimeframes: () -> Unit,
    onOpenDrawings: () -> Unit,
    onOpenIndicators: () -> Unit,
    onOpenAnalysisHub: () -> Unit,
    onOpenSymbolDetails: () -> Unit,
    onCrosshairChanged: (Int?) -> Unit,
    onDrawingTap: (DrawingPoint, String) -> Unit,
    onCommitDirectDrawing: (List<DrawingPoint>) -> Unit,
    onUpdateDrawingPoints: (String, List<DrawingPoint>) -> Unit,
    onCancelDrawing: () -> Unit,
    onUndoDrawing: () -> Unit,
    onRedoDrawing: () -> Unit,
    onDrawingColorChange: (Long) -> Unit,
    onDrawingThicknessChange: (Float) -> Unit,
    onToggleDrawingDashed: () -> Unit,
    onToggleDrawingLocked: () -> Unit,
    onDeleteSelectedDrawing: () -> Unit,
    onSelectDrawing: (String?) -> Unit,
    onAutoScaleChanged: (Boolean) -> Unit,
    onStepReplay: () -> Unit,
    onToggleReplayPlay: () -> Unit,
    onExitReplay: () -> Unit
) {
    val colors = LocalHyperChartColors.current
    val context = LocalContext.current
    val viewport = remember { ChartViewportState() }
    LaunchedEffect(state.scaleMode) { viewport.scaleMode = state.scaleMode }
    LaunchedEffect(state.isAutoScale) { viewport.setAutoScaleEnabled(state.isAutoScale) }
    LaunchedEffect(state.symbol, state.timeframe) {
        viewport.resetView()
        viewport.rightOffsetBars = -settings.rightMarginBars.toFloat()
        if (!state.isAutoScale) onAutoScaleChanged(true)
    }
    LaunchedEffect(settings.rightMarginBars) {
        viewport.rightOffsetBars = -settings.rightMarginBars.toFloat()
    }

    var pendingTextPoint by remember { mutableStateOf<DrawingPoint?>(null) }
    var noteInput by remember { mutableStateOf("") }

    val fxMult = remember(state.quote.currency, state.quote.assetClass, settings.displayCurrency, fxRates) {
        CurrencyConverter.multiplier(state.quote.currency, state.quote.assetClass, settings.displayCurrency, fxRates)
    }
    val curPrefix = remember(state.quote.assetClass, settings.displayCurrency) {
        CurrencyConverter.prefixFor(settings.displayCurrency, state.quote.assetClass)
    }

    val activeCandles = remember(state.candles, state.isReplayMode, state.replayBarCount, fxMult) {
        val base = if (state.isReplayMode) state.candles.take(state.replayBarCount.coerceIn(1, state.candles.size.coerceAtLeast(1)))
        else state.candles
        if (kotlin.math.abs(fxMult - 1.0) < 1e-6) base
        else base.map { c -> c.copy(open = c.open * fxMult, high = c.high * fxMult, low = c.low * fxMult, close = c.close * fxMult) }
    }

    val isPositive = state.quote.change >= 0.0
    val deltaColor = if (isPositive) colors.bullish else colors.bearish
    val sign = if (isPositive) "+" else ""

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.chartCanvas)
            .statusBarsPadding()
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Top Header (matches Screenshot 1: badge, instrument title, live price/change, share & close)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onOpenSymbolDetails),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SymbolBadge(
                        text = state.quote.badgeText.ifBlank { state.quote.displaySymbol },
                        colorHex = state.quote.badgeColorHex,
                        size = 28.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = state.quote.name,
                            style = MaterialTheme.typography.titleMedium,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val inspected = state.crosshairIndex?.let { activeCandles.getOrNull(it) }
                        if (inspected != null) {
                            Text(
                                text = "O $curPrefix${ChartMath.formatPrice(inspected.open)}  H $curPrefix${ChartMath.formatPrice(inspected.high)}  L $curPrefix${ChartMath.formatPrice(inspected.low)}  C $curPrefix${ChartMath.formatPrice(inspected.close)}",
                                style = MaterialTheme.typography.labelMedium.tabular(),
                                color = colors.textSecondary,
                                maxLines = 1
                            )
                        } else {
                            Text(
                                text = "$curPrefix${ChartMath.formatPrice(state.quote.price * fxMult)}  $sign$curPrefix${ChartMath.formatPrice(state.quote.change * fxMult)} ($sign${"%.2f".format(state.quote.changePercent)}%)",
                                style = MaterialTheme.typography.bodyMedium.tabular(),
                                color = deltaColor,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                IconButton(
                    onClick = {
                        ChartShareHelper.shareChartSnapshot(
                            context = context,
                            symbol = state.quote.displaySymbol,
                            name = state.quote.name,
                            timeframe = state.timeframe,
                            candles = activeCandles,
                            isDark = colors.isDark
                        )
                    },
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = "Share Chart", tint = colors.textSecondary, modifier = Modifier.size(20.dp))
                }

                IconButton(onClick = onClose, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close Chart", tint = colors.textPrimary, modifier = Modifier.size(22.dp))
                }
            }

            // Active Indicator & Compare legend chips
            if (settings.showIndicatorLegend && (state.computedIndicators.isNotEmpty() || state.compareSymbol != null)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 12.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.compareSymbol?.let { cmp ->
                        LegendChip(label = "vs $cmp", color = Color(0xFFFF9800))
                    }
                    state.computedIndicators.forEach { ind ->
                        val lastVal = ind.series.firstOrNull()?.values?.lastOrNull { !it.isNaN() }
                        val valText = lastVal?.let { " ${ChartMath.formatPrice(it)}" } ?: ""
                        val cHex = ind.series.firstOrNull()?.colorHex ?: 0xFF2962FF
                        LegendChip(label = "${ind.title}$valText", color = Color(cHex))
                    }
                }
            }

            // Active Drawing Prompt Banner
            if (state.activeDrawingTool != null) {
                Surface(
                    color = colors.accentSubtle,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        val step = state.pendingDrawingPoints.size + 1
                        val total = state.activeDrawingTool.requiredPoints
                        val hint = if (total >= 2) "drag on chart or tap ($step/$total)" else "tap chart to place"
                        Text(
                            text = "${state.activeDrawingTool.label}: $hint",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "Cancel",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.accent,
                            modifier = Modifier.clickable(onClick = onCancelDrawing)
                        )
                    }
                }
            }

            // Main Multi-Pane Hardware-Accelerated Chart Area
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                MultiPaneChartCanvas(
                    symbol = state.quote.displaySymbol,
                    candles = activeCandles,
                    compareCandles = state.compareCandles,
                    compareSymbol = state.compareSymbol,
                    timeframe = state.timeframe,
                    chartType = state.chartType,
                    viewport = viewport,
                    indicators = state.computedIndicators,
                    drawings = drawings,
                    activeDrawingTool = state.activeDrawingTool,
                    pendingDrawingPoints = state.pendingDrawingPoints,
                    selectedDrawingId = state.selectedDrawingId,
                    drawingColorHex = state.drawingColorHex,
                    drawingStrokeWidthDp = state.drawingStrokeWidthDp,
                    drawingIsDashed = state.drawingIsDashed,
                    gridMode = settings.gridMode,
                    showVolume = settings.showVolume,
                    showLivePriceLine = settings.showLivePriceLine,
                    showCountdown = settings.showCountdown,
                    showHighLowLabels = settings.showHighLowLabels,
                    hapticsEnabled = settings.hapticsEnabled,
                    crosshairIndex = state.crosshairIndex,
                    onCrosshairChanged = onCrosshairChanged,
                    onDrawingTap = { pt ->
                        if (state.activeDrawingTool == DrawingType.TEXT_LABEL) {
                            pendingTextPoint = pt
                            noteInput = ""
                        } else {
                            onDrawingTap(pt, "")
                        }
                    },
                    onCommitDirectDrawing = onCommitDirectDrawing,
                    onUpdateDrawingPoints = onUpdateDrawingPoints,
                    onSelectDrawing = onSelectDrawing,
                    onAutoScaleChanged = onAutoScaleChanged
                )

                if (state.isLoading && activeCandles.isEmpty()) {
                    CircularProgressIndicator(
                        color = colors.accent,
                        modifier = Modifier.align(Alignment.Center).size(32.dp)
                    )
                }

                // Collapsible Top-Docked Floating Drawing Toolbar (never blocks bottom candles/axis, zero awkward scroll)
                val selectedDrawing = drawings.firstOrNull { it.id == state.selectedDrawingId }
                val showDrawingToolbar = selectedDrawing != null || state.activeDrawingTool != null || state.canRedoDrawing
                androidx.compose.animation.AnimatedVisibility(
                    visible = showDrawingToolbar,
                    enter = fadeIn() + slideInVertically { -it / 2 },
                    exit = fadeOut() + slideOutVertically { -it / 2 },
                    modifier = Modifier
                        .align(Alignment.TopStart)
                        .padding(start = 10.dp, end = 78.dp, top = 8.dp)
                ) {
                    FloatingDrawingToolbar(
                        toolTitle = selectedDrawing?.type?.label ?: state.activeDrawingTool?.label ?: "Drawing",
                        activeColorHex = state.drawingColorHex,
                        activeThicknessDp = state.drawingStrokeWidthDp,
                        isDashed = state.drawingIsDashed,
                        isLocked = selectedDrawing?.isLocked == true,
                        hasSelection = selectedDrawing != null,
                        canUndo = drawings.isNotEmpty() || state.canUndoDrawing,
                        canRedo = state.canRedoDrawing,
                        onSwitchTool = onOpenDrawings,
                        onUndo = onUndoDrawing,
                        onRedo = onRedoDrawing,
                        onColorSelected = onDrawingColorChange,
                        onThicknessSelected = onDrawingThicknessChange,
                        onToggleDashed = onToggleDrawingDashed,
                        onToggleLocked = onToggleDrawingLocked,
                        onDelete = onDeleteSelectedDrawing,
                        onDismiss = {
                            onSelectDrawing(null)
                            onCancelDrawing()
                        }
                    )
                }

                // Quick Undo button when drawings exist and full toolbar is collapsed
                if (drawings.isNotEmpty() && !showDrawingToolbar) {
                    Surface(
                        onClick = onUndoDrawing,
                        shape = CircleShape,
                        color = colors.floatingPillBg,
                        border = BorderStroke(1.dp, colors.floatingPillBorder),
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(start = 12.dp, bottom = 36.dp)
                            .size(38.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                Icons.AutoMirrored.Outlined.Undo,
                                contentDescription = "Undo drawing",
                                tint = colors.textSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                // Bar Replay Transport Controls
                if (state.isReplayMode) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = colors.floatingPillBg,
                        border = BorderStroke(1.dp, colors.accent),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 8.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Replay ${state.replayBarCount}/${state.candles.size}", style = MaterialTheme.typography.labelMedium.tabular(), color = colors.textPrimary)
                            IconButton(onClick = onToggleReplayPlay, modifier = Modifier.size(30.dp)) {
                                Icon(
                                    if (state.isReplayPlaying) Icons.Outlined.Pause else Icons.Outlined.PlayArrow,
                                    contentDescription = "Play/Pause Replay",
                                    tint = colors.accent
                                )
                            }
                            IconButton(onClick = onStepReplay, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Outlined.SkipNext, contentDescription = "Step Forward", tint = colors.textPrimary)
                            }
                            IconButton(onClick = onExitReplay, modifier = Modifier.size(30.dp)) {
                                Icon(Icons.Outlined.Close, contentDescription = "Exit Replay", tint = colors.bearish, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                // Status toast pill (e.g. Layout saved)
                state.statusBanner?.let { msg ->
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = colors.surfaceElevated,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 12.dp)
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textPrimary,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
                        )
                    }
                }
            }

            // Bottom Floating Dual Pill Toolbar (Exact match to Screenshot 1)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left Pill: [Badge | TICKER | TIMEFRAME]
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = colors.floatingPillBg,
                    border = BorderStroke(1.dp, colors.floatingPillBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(20.dp))
                                .clickable(onClick = onOpenSearch)
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SymbolBadge(
                                text = state.quote.badgeText.ifBlank { state.quote.displaySymbol },
                                colorHex = state.quote.badgeColorHex,
                                size = 30.dp
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = state.quote.displaySymbol,
                                style = MaterialTheme.typography.titleMedium,
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(16.dp))
                                .background(colors.surfaceCard)
                                .clickable(onClick = onOpenTimeframes)
                                .padding(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = state.timeframe.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.textPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }

                // Right Pill: [Pencil (Drawings) | Wave (Indicators) | ••• (Analysis Hub)]
                Surface(
                    shape = RoundedCornerShape(26.dp),
                    color = colors.floatingPillBg,
                    border = BorderStroke(1.dp, colors.floatingPillBorder)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        IconButton(onClick = onOpenDrawings, modifier = Modifier.size(40.dp)) {
                            Icon(
                                Icons.Outlined.Create,
                                contentDescription = "Drawing Tools",
                                tint = if (state.activeDrawingTool != null) colors.accent else colors.textPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        IconButton(onClick = onOpenIndicators, modifier = Modifier.size(40.dp)) {
                            Icon(
                                Icons.AutoMirrored.Outlined.ShowChart,
                                contentDescription = "Indicators & Scripts",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        IconButton(onClick = onOpenAnalysisHub, modifier = Modifier.size(40.dp)) {
                            Icon(
                                Icons.Outlined.MoreHoriz,
                                contentDescription = "Analysis Hub",
                                tint = colors.textPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    if (pendingTextPoint != null) {
        AlertDialog(
            onDismissRequest = { pendingTextPoint = null },
            title = { Text("Chart Text Annotation") },
            text = {
                OutlinedTextField(
                    value = noteInput,
                    onValueChange = { noteInput = it },
                    placeholder = { Text("e.g. Breakout level") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    pendingTextPoint?.let { onDrawingTap(it, noteInput.ifBlank { "Note" }) }
                    pendingTextPoint = null
                }) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { pendingTextPoint = null }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun FloatingDrawingToolbar(
    toolTitle: String,
    activeColorHex: Long,
    activeThicknessDp: Float,
    isDashed: Boolean,
    isLocked: Boolean,
    hasSelection: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    onSwitchTool: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onColorSelected: (Long) -> Unit,
    onThicknessSelected: (Float) -> Unit,
    onToggleDashed: () -> Unit,
    onToggleLocked: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalHyperChartColors.current
    var isCollapsed by remember { mutableStateOf(false) }
    val palette = listOf(
        0xFF2962FFL,
        0xFF089981L,
        0xFFF23645L,
        0xFFFF9800L,
        0xFFAB47BCL,
        0xFFF0F3FAL
    )
    val thicknesses = listOf(1f, 2f, 3.5f, 5f)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.floatingPillBg,
        border = BorderStroke(1.dp, colors.floatingPillBorder),
        shadowElevation = 8.dp
    ) {
        if (isCollapsed) {
            // Compact non-intrusive collapsed pill
            Row(
                modifier = Modifier
                    .clickable { isCollapsed = false }
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(Color(activeColorHex))
                )
                Text(
                    text = toolTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textPrimary,
                    fontWeight = FontWeight.Medium
                )
                Icon(
                    Icons.Outlined.KeyboardArrowDown,
                    contentDescription = "Expand toolbar",
                    tint = colors.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        } else {
            // Clean 2-row fixed-position card (zero awkward horizontal scrolling)
            Column(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Row 1: Collapse | Tool name | Undo | Redo | Style | Lock | Delete | Close
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    IconButton(onClick = { isCollapsed = true }, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Outlined.KeyboardArrowUp, contentDescription = "Collapse toolbar", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                    }
                    Surface(
                        onClick = onSwitchTool,
                        shape = RoundedCornerShape(8.dp),
                        color = colors.surfaceCard
                    ) {
                        Text(
                            text = toolTitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textPrimary,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                    IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.AutoMirrored.Outlined.Undo,
                            contentDescription = "Undo",
                            tint = if (canUndo) colors.textPrimary else colors.textMuted.copy(alpha = 0.35f),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.size(32.dp)) {
                        Icon(
                            Icons.AutoMirrored.Outlined.Redo,
                            contentDescription = "Redo",
                            tint = if (canRedo) colors.textPrimary else colors.textMuted.copy(alpha = 0.35f),
                            modifier = Modifier.size(17.dp)
                        )
                    }
                    Surface(
                        onClick = onToggleDashed,
                        shape = RoundedCornerShape(8.dp),
                        color = if (isDashed) colors.accentSubtle else colors.surfaceCard
                    ) {
                        Text(
                            text = if (isDashed) "Dash" else "Solid",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isDashed) colors.accent else colors.textSecondary,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                        )
                    }
                    if (hasSelection) {
                        IconButton(onClick = onToggleLocked, modifier = Modifier.size(32.dp)) {
                            Icon(
                                if (isLocked) Icons.Outlined.Lock else Icons.Outlined.LockOpen,
                                contentDescription = if (isLocked) "Unlock" else "Lock",
                                tint = if (isLocked) colors.warning else colors.textSecondary,
                                modifier = Modifier.size(17.dp)
                            )
                        }
                        IconButton(onClick = onDelete, modifier = Modifier.size(32.dp)) {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = "Delete drawing",
                                tint = colors.bearish,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(30.dp)) {
                        Icon(Icons.Outlined.Close, contentDescription = "Done", tint = colors.textMuted, modifier = Modifier.size(16.dp))
                    }
                }

                // Row 2: 6 Color Swatches + 4 Stroke Width Pills
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    palette.forEach { hex ->
                        val selected = activeColorHex == hex
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (selected) 2.dp else 1.dp,
                                    color = if (selected) colors.textPrimary else colors.border,
                                    shape = CircleShape
                                )
                                .clickable { onColorSelected(hex) }
                        )
                    }

                    Spacer(Modifier.width(2.dp))
                    Box(Modifier.width(1.dp).height(16.dp).background(colors.border))
                    Spacer(Modifier.width(2.dp))

                    thicknesses.forEach { t ->
                        val selected = kotlin.math.abs(activeThicknessDp - t) < 0.3f
                        Box(
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(if (selected) colors.accentSubtle else colors.surfaceCard)
                                .clickable { onThicknessSelected(t) },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size((3.5f + t * 2f).dp)
                                    .clip(CircleShape)
                                    .background(if (selected) colors.accent else colors.textPrimary)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendChip(label: String, color: Color) {
    val colors = LocalHyperChartColors.current
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = colors.surfaceElevated.copy(alpha = 0.85f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.size(6.dp).clip(CircleShape).background(color))
            Spacer(Modifier.width(5.dp))
            Text(label, style = MaterialTheme.typography.labelSmall.tabular(), color = colors.textSecondary, fontSize = 10.sp)
        }
    }
}
