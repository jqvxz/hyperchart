package com.hyperchart.dev.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.FastRewind
import androidx.compose.material.icons.outlined.FitScreen
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyperchart.dev.data.local.ChartLayoutEntity
import com.hyperchart.dev.data.local.CustomScriptEntity
import com.hyperchart.dev.domain.indicators.IndicatorConfig
import com.hyperchart.dev.domain.indicators.IndicatorType
import com.hyperchart.dev.domain.model.AssetClass
import com.hyperchart.dev.domain.model.ChartDrawing
import com.hyperchart.dev.domain.model.ChartType
import com.hyperchart.dev.domain.model.DisplayCurrency
import com.hyperchart.dev.domain.model.DrawingType
import com.hyperchart.dev.domain.model.InstrumentQuote
import com.hyperchart.dev.domain.model.PerformanceStats
import com.hyperchart.dev.domain.model.PivotLevels
import com.hyperchart.dev.domain.model.PriceScaleMode
import com.hyperchart.dev.domain.model.SearchSortBy
import com.hyperchart.dev.domain.model.SeasonalYearSeries
import com.hyperchart.dev.domain.model.SignalAction
import com.hyperchart.dev.domain.model.TechnicalRating
import com.hyperchart.dev.domain.model.Timeframe
import com.hyperchart.dev.ui.ChartUiState
import com.hyperchart.dev.ui.SearchUiState
import com.hyperchart.dev.ui.chart.ChartMath
import com.hyperchart.dev.ui.components.SymbolBadge
import com.hyperchart.dev.ui.theme.LocalHyperChartColors
import com.hyperchart.dev.ui.theme.tabular
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Analysis Hub modal bottom sheet replicating Reference Screenshot 2.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalysisHubSheet(
    chartState: ChartUiState,
    displayCurrency: DisplayCurrency = DisplayCurrency.NATIVE,
    onSaveLayout: (String) -> Unit,
    onOpenLayouts: () -> Unit,
    onShareLayout: () -> Unit,
    onShareSnapshot: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenIndicators: () -> Unit,
    onCompare: () -> Unit,
    onToggleReplay: () -> Unit,
    onOpenChartType: () -> Unit,
    onOpenObjectTree: () -> Unit,
    onOpenSymbolDetails: () -> Unit,
    onScaleModeChange: (PriceScaleMode) -> Unit,
    onToggleAutoScale: () -> Unit,
    onCurrencyChange: (DisplayCurrency) -> Unit = {},
    onDismiss: () -> Unit
) {
    val colors = LocalHyperChartColors.current
    var showSaveDialog by remember { mutableStateOf(false) }
    var layoutName by remember { mutableStateOf("${chartState.quote.displaySymbol} ${chartState.timeframe.label}") }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            Text(
                text = "Analysis hub",
                style = MaterialTheme.typography.headlineMedium,
                color = colors.textPrimary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(bottom = 14.dp)
            )

            // Top 2x3 Outlined Action Grid (Screenshot 2)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val nextScale = PriceScaleMode.entries[(chartState.scaleMode.ordinal + 1) % PriceScaleMode.entries.size]
                HubOutlinedTile(
                    icon = Icons.AutoMirrored.Outlined.ShowChart,
                    label = "Scale: ${chartState.scaleMode.label}",
                    modifier = Modifier.weight(1f)
                ) { onScaleModeChange(nextScale) }
                HubOutlinedTile(
                    icon = Icons.Outlined.Share,
                    label = "Share PNG",
                    modifier = Modifier.weight(1f),
                    onClick = onShareSnapshot
                )
                HubOutlinedTile(
                    icon = Icons.Outlined.Settings,
                    label = "Chart settings",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenSettings
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HubOutlinedTile(
                    icon = Icons.Outlined.Code,
                    label = "Share JSON",
                    modifier = Modifier.weight(1f),
                    onClick = onShareLayout
                )
                HubOutlinedTile(
                    icon = Icons.Outlined.CloudUpload,
                    label = "Save",
                    modifier = Modifier.weight(1f)
                ) { showSaveDialog = true }
                HubOutlinedTile(
                    icon = Icons.Outlined.FolderOpen,
                    label = "Open",
                    modifier = Modifier.weight(1f),
                    onClick = onOpenLayouts
                )
            }

            Spacer(Modifier.height(20.dp))
            Text("Tools", style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
            Spacer(Modifier.height(8.dp))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HubFilledTile(Icons.AutoMirrored.Outlined.ShowChart, "Indicators", Modifier.weight(1f), onOpenIndicators)
                HubFilledTile(
                    Icons.Outlined.Add,
                    if (chartState.compareSymbol != null) "Clear ${chartState.compareSymbol}" else "Compare",
                    Modifier.weight(1f),
                    onCompare
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HubFilledTile(
                    Icons.Outlined.FastRewind,
                    if (chartState.isReplayMode) "Exit Replay" else "Bar Replay",
                    Modifier.weight(1f),
                    onToggleReplay
                )
                HubFilledTile(Icons.Outlined.CandlestickChart, "Chart type", Modifier.weight(1f), onOpenChartType)
                HubFilledTile(Icons.Outlined.Layers, "Object Tree", Modifier.weight(1f), onOpenObjectTree)
            }
            Spacer(Modifier.height(8.dp))
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.surfaceCard,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("Currency", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                        Text(
                            text = if (displayCurrency == DisplayCurrency.NATIVE) "Native (${chartState.quote.currency})" else "${displayCurrency.code} (${displayCurrency.displayName})",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.accent,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DisplayCurrency.entries.forEach { cur ->
                            val sel = cur == displayCurrency
                            val lbl = if (cur == DisplayCurrency.NATIVE) "Auto" else "${cur.code} ${cur.symbol.trim()}"
                            Surface(
                                onClick = { onCurrencyChange(cur) },
                                shape = RoundedCornerShape(8.dp),
                                color = if (sel) colors.accent else colors.surfaceElevated
                            ) {
                                Text(
                                    text = lbl.trim(),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (sel) Color.White else colors.textPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(20.dp))
            Text("Info", style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
            Spacer(Modifier.height(8.dp))

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                HubFilledTile(Icons.Outlined.Info, "Symbol details", Modifier.weight(1f), onOpenSymbolDetails)
                HubFilledTile(Icons.Outlined.Speed, "Technicals (${chartState.technicalRating.label})", Modifier.weight(1f), onOpenSymbolDetails)
            }

            Spacer(Modifier.height(28.dp))
        }
    }

    if (showSaveDialog) {
        AlertDialog(
            onDismissRequest = { showSaveDialog = false },
            title = { Text("Save Chart Layout") },
            text = {
                OutlinedTextField(
                    value = layoutName,
                    onValueChange = { layoutName = it },
                    label = { Text("Layout name") },
                    singleLine = true
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onSaveLayout(layoutName)
                    showSaveDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showSaveDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun HubOutlinedTile(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = LocalHyperChartColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier.height(72.dp)
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun HubFilledTile(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = LocalHyperChartColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceCard,
        modifier = modifier.height(74.dp)
    ) {
        Column(
            modifier = Modifier.padding(8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = colors.textPrimary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = colors.textPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * Symbol Details Modal Sheet replicating Reference Screenshot 5:
 * Local Notes, Performance 6-tile grid, Seasonals multi-year chart, and Technicals Speedometer Gauge.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SymbolDetailsSheet(
    quote: InstrumentQuote,
    note: String,
    performance: PerformanceStats,
    seasonals: List<SeasonalYearSeries>,
    technicalRating: TechnicalRating,
    onSaveNote: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalHyperChartColors.current
    var editingNote by remember { mutableStateOf(false) }
    var draftNote by remember(note) { mutableStateOf(note) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.background,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            // Header
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SymbolBadge(quote.badgeText.ifBlank { quote.displaySymbol }, quote.badgeColorHex, size = 40.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(quote.displaySymbol, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary, fontWeight = FontWeight.Bold)
                    Text(quote.name, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Close", tint = colors.textPrimary)
                }
            }

            if (quote.isin != null || quote.cusip != null) {
                Spacer(Modifier.height(6.dp))
                Text(
                    text = listOfNotNull(
                        quote.exchange.takeIf { it.isNotBlank() },
                        quote.isin?.let { "ISIN: $it" },
                        quote.cusip?.let { "CUSIP: $it" }
                    ).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textMuted
                )
            }

            Spacer(Modifier.height(14.dp))

            // "+ Add note" bar (Screenshot 5)
            Surface(
                onClick = { editingNote = true },
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceCard,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.EditNote, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = note.ifBlank { "Add note" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (note.isBlank()) colors.textMuted else colors.textPrimary,
                        modifier = Modifier.weight(1f),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Icon(Icons.Outlined.Add, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(18.dp))
                }
            }

            // Performance 3x2 Grid (Screenshot 5)
            Spacer(Modifier.height(20.dp))
            Text("Performance", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PerfTile("1W", performance.w1, Modifier.weight(1f))
                PerfTile("1M", performance.m1, Modifier.weight(1f))
                PerfTile("3M", performance.m3, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PerfTile("6M", performance.m6, Modifier.weight(1f))
                PerfTile("YTD", performance.ytd, Modifier.weight(1f))
                PerfTile("1Y", performance.y1, Modifier.weight(1f))
            }

            // Seasonals Multi-Year Line Chart (Screenshot 5)
            Spacer(Modifier.height(22.dp))
            Text("Seasonals", style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    SeasonalsChart(seasonals, Modifier.fillMaxWidth().height(150.dp))
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        listOf("Jan", "May", "Aug", "Nov").forEach { m ->
                            Text(m, style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        seasonals.forEach { s ->
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(Modifier.size(8.dp).clip(CircleShape).background(Color(s.colorHex)))
                                Spacer(Modifier.width(5.dp))
                                Text(s.year.toString(), style = MaterialTheme.typography.labelMedium, color = colors.textSecondary)
                            }
                        }
                    }
                }
            }

            // Rich Technicals Dashboard (Bold Buy/Sell Signal + Sub-Gauges + Oscillators/MAs/Pivots)
            Spacer(Modifier.height(24.dp))
            Text(
                text = "Technicals",
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
                fontWeight = FontWeight.Bold
            )
            Spacer(Modifier.height(10.dp))

            val signalColor = when {
                technicalRating.score >= 0.45f -> Color(0xFF00C853)
                technicalRating.score >= 0.12f -> colors.bullish
                technicalRating.score <= -0.45f -> Color(0xFFFF1744)
                technicalRating.score <= -0.12f -> colors.bearish
                else -> colors.textSecondary
            }
            val signalBg = signalColor.copy(alpha = 0.16f)

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, signalColor.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    TechnicalsSpeedometerGauge(
                        score = technicalRating.score,
                        modifier = Modifier.size(width = 240.dp, height = 132.dp)
                    )
                    Spacer(Modifier.height(4.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = signalBg,
                        border = BorderStroke(1.dp, signalColor.copy(alpha = 0.55f))
                    ) {
                        Text(
                            text = technicalRating.label.uppercase(),
                            fontSize = 24.sp,
                            lineHeight = 28.sp,
                            color = signalColor,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp,
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp)
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    // Stacked Proportional Consensus Bar
                    val totalSignals = (technicalRating.sellCount + technicalRating.neutralCount + technicalRating.buyCount).coerceAtLeast(1)
                    val sellWeight = (technicalRating.sellCount.toFloat() / totalSignals).coerceAtLeast(0.02f)
                    val neutralWeight = (technicalRating.neutralCount.toFloat() / totalSignals).coerceAtLeast(0.02f)
                    val buyWeight = (technicalRating.buyCount.toFloat() / totalSignals).coerceAtLeast(0.02f)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(6.dp)),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Box(Modifier.weight(sellWeight).fillMaxHeight().background(colors.bearish))
                        Box(Modifier.weight(neutralWeight).fillMaxHeight().background(colors.textMuted.copy(alpha = 0.55f)))
                        Box(Modifier.weight(buyWeight).fillMaxHeight().background(colors.bullish))
                    }

                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        GaugeCount("SELL", technicalRating.sellCount, colors.bearish)
                        GaugeCount("NEUTRAL", technicalRating.neutralCount, colors.textMuted)
                        GaugeCount("BUY", technicalRating.buyCount, colors.bullish)
                    }
                }
            }

            // Oscillators & Moving Averages Dual Summary Cards
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SubConsensusCard(
                    title = "Oscillators",
                    summary = technicalRating.oscSummary,
                    score = technicalRating.oscScore,
                    sell = technicalRating.oscSell,
                    neutral = technicalRating.oscNeutral,
                    buy = technicalRating.oscBuy,
                    modifier = Modifier.weight(1f)
                )
                SubConsensusCard(
                    title = "Moving Averages",
                    summary = technicalRating.maSummary,
                    score = technicalRating.maScore,
                    sell = technicalRating.maSell,
                    neutral = technicalRating.maNeutral,
                    buy = technicalRating.maBuy,
                    modifier = Modifier.weight(1f)
                )
            }

            // Volatility & Range Position Card
            if (technicalRating.atrValue != null || technicalRating.rangePositionPct != null) {
                Spacer(Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Column {
                                Text("ATR (14) Volatility", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                Text(
                                    text = technicalRating.atrValue?.let {
                                        "${ChartMath.formatPrice(it)} (${"%.2f".format(technicalRating.volatilityPct ?: 0.0)}%)"
                                    } ?: "—",
                                    style = MaterialTheme.typography.titleMedium.tabular(),
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("Period Range Position", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                Text(
                                    text = "${((technicalRating.rangePositionPct ?: 0.5f) * 100f).toInt()}%",
                                    style = MaterialTheme.typography.titleMedium.tabular(),
                                    color = colors.accent,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        val pos = (technicalRating.rangePositionPct ?: 0.5f).coerceIn(0.04f, 0.96f)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(colors.surfaceCard)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth(pos)
                                    .fillMaxHeight()
                                    .background(colors.accent)
                            )
                        }
                    }
                }
            }

            // Detailed Analytics Tabs: Oscillators / Moving Averages / Classic Pivots
            var techTab by remember { mutableStateOf(0) }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChipPill("Oscillators", techTab == 0) { techTab = 0 }
                FilterChipPill("Moving Averages", techTab == 1) { techTab = 1 }
                FilterChipPill("Pivot Points", techTab == 2) { techTab = 2 }
            }
            Spacer(Modifier.height(10.dp))

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = colors.surface,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    when (techTab) {
                        0 -> {
                            technicalRating.oscillatorRows.forEachIndexed { idx, row ->
                                SignalTableRow(row.name, row.valueText, row.action)
                                if (idx < technicalRating.oscillatorRows.lastIndex) {
                                    HorizontalDivider(color = colors.border.copy(alpha = 0.35f))
                                }
                            }
                        }
                        1 -> {
                            technicalRating.movingAverageRows.forEachIndexed { idx, row ->
                                SignalTableRow(row.name, row.valueText, row.action)
                                if (idx < technicalRating.movingAverageRows.lastIndex) {
                                    HorizontalDivider(color = colors.border.copy(alpha = 0.35f))
                                }
                            }
                        }
                        else -> {
                            technicalRating.pivots?.let { piv ->
                                PivotTable(piv, quote.price)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }

    if (editingNote) {
        AlertDialog(
            onDismissRequest = { editingNote = false },
            title = { Text("${quote.displaySymbol} Note") },
            text = {
                OutlinedTextField(
                    value = draftNote,
                    onValueChange = { draftNote = it },
                    placeholder = { Text("Thesis, key support/resistance levels...") },
                    minLines = 3
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onSaveNote(draftNote)
                    editingNote = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { editingNote = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PerfTile(period: String, pct: Double?, modifier: Modifier = Modifier) {
    val colors = LocalHyperChartColors.current
    val isUp = (pct ?: 0.0) >= 0.0
    val bg = if (pct == null) colors.surfaceCard else if (isUp) colors.bullishSubtle else colors.bearishSubtle
    val fg = if (pct == null) colors.textMuted else if (isUp) colors.bullish else colors.bearish
    Surface(shape = RoundedCornerShape(12.dp), color = bg, modifier = modifier.height(62.dp)) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(
                text = pct?.let { "${if (it >= 0) "+" else ""}${"%.2f".format(it)}%" } ?: "—",
                style = MaterialTheme.typography.titleMedium.tabular(),
                color = fg,
                fontWeight = FontWeight.SemiBold
            )
            Text(period, style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
        }
    }
}

@Composable
private fun SeasonalsChart(series: List<SeasonalYearSeries>, modifier: Modifier = Modifier) {
    val colors = LocalHyperChartColors.current
    Canvas(modifier = modifier) {
        if (series.isEmpty()) return@Canvas
        val allY = series.flatMap { it.points.map { p -> p.second } }
        val minY = (allY.minOrNull() ?: -10.0).coerceAtMost(-2.0)
        val maxY = (allY.maxOrNull() ?: 10.0).coerceAtLeast(2.0)
        val range = (maxY - minY).coerceAtLeast(1.0)

        fun toY(v: Double) = (size.height * (1.0 - (v - minY) / range)).toFloat()
        val zeroY = toY(0.0)
        drawLine(colors.border, Offset(0f, zeroY), Offset(size.width, zeroY), strokeWidth = 1.2f)

        series.forEach { s ->
            val path = Path()
            s.points.forEachIndexed { i, (doy, pct) ->
                val x = ((doy - 1) / 365f) * size.width
                val y = toY(pct)
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            drawPath(path, Color(s.colorHex), style = Stroke(width = 2.dp.toPx()))
        }
    }
}

@Composable
private fun TechnicalsSpeedometerGauge(score: Float, modifier: Modifier = Modifier) {
    val colors = LocalHyperChartColors.current
    Canvas(modifier = modifier) {
        val strokeW = 14.dp.toPx()
        val arcSize = Size(size.width - strokeW * 2, (size.width - strokeW * 2))
        val topLeft = Offset(strokeW, strokeW)
        // Contiguous flat-edged (StrokeCap.Butt) color bands with zero rounded corners and zero gaps
        val segments = listOf(
            Color(0xFFFF1744) to 180f,
            Color(0xFFF23645) to 216f,
            Color(0xFF787B86) to 252f,
            Color(0xFF2962FF) to 288f,
            Color(0xFF089981) to 324f
        )
        segments.forEach { (col, startAngle) ->
            drawArc(
                color = col,
                startAngle = startAngle,
                sweepAngle = 36f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeW, cap = StrokeCap.Butt)
            )
        }
        // Needle pointing from -1 (180 deg) to +1 (360 deg)
        val angleRad = Math.toRadians(270.0 + score.coerceIn(-1f, 1f) * 82.0)
        val cx = size.width / 2f
        val cy = size.width / 2f
        val len = size.width * 0.34f
        val tip = Offset(cx + (cos(angleRad) * len).toFloat(), cy + (sin(angleRad) * len).toFloat())
        drawLine(colors.textPrimary, Offset(cx, cy), tip, strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(colors.textPrimary, radius = 6.dp.toPx(), center = Offset(cx, cy))
    }
}

@Composable
private fun GaugeCount(label: String, count: Int, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = count.toString(),
            fontSize = 22.sp,
            style = MaterialTheme.typography.titleLarge.tabular(),
            color = color,
            fontWeight = FontWeight.ExtraBold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color.copy(alpha = 0.85f),
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SubConsensusCard(
    title: String,
    summary: String,
    score: Float,
    sell: Int,
    neutral: Int,
    buy: Int,
    modifier: Modifier = Modifier
) {
    val colors = LocalHyperChartColors.current
    val tone = when {
        score >= 0.12f -> colors.bullish
        score <= -0.12f -> colors.bearish
        else -> colors.textSecondary
    }
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = colors.textMuted)
            Spacer(Modifier.height(4.dp))
            Text(
                text = summary.uppercase(),
                fontSize = 15.sp,
                color = tone,
                fontWeight = FontWeight.ExtraBold
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("S $sell", style = MaterialTheme.typography.labelSmall.tabular(), color = colors.bearish, fontWeight = FontWeight.Bold)
                Text("N $neutral", style = MaterialTheme.typography.labelSmall.tabular(), color = colors.textMuted)
                Text("B $buy", style = MaterialTheme.typography.labelSmall.tabular(), color = colors.bullish, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun SignalTableRow(name: String, valueText: String, action: SignalAction) {
    val colors = LocalHyperChartColors.current
    val (fg, bg) = when (action) {
        SignalAction.BUY -> colors.bullish to colors.bullishSubtle
        SignalAction.SELL -> colors.bearish to colors.bearishSubtle
        SignalAction.NEUTRAL -> colors.textMuted to colors.surfaceCard
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(name, style = MaterialTheme.typography.bodyMedium, color = colors.textPrimary, modifier = Modifier.weight(1f))
        Text(
            text = valueText,
            style = MaterialTheme.typography.bodyMedium.tabular(),
            color = colors.textSecondary,
            modifier = Modifier.padding(end = 12.dp)
        )
        Surface(shape = RoundedCornerShape(8.dp), color = bg) {
            Text(
                text = action.label.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = fg,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
            )
        }
    }
}

@Composable
private fun PivotTable(piv: PivotLevels, currentPrice: Double) {
    val colors = LocalHyperChartColors.current
    val rows = listOf(
        Triple("R3 (Resistance 3)", piv.r3, colors.bearish),
        Triple("R2 (Resistance 2)", piv.r2, colors.bearish),
        Triple("R1 (Resistance 1)", piv.r1, colors.bearish),
        Triple("P (Classic Pivot)", piv.pivot, colors.accent),
        Triple("S1 (Support 1)", piv.s1, colors.bullish),
        Triple("S2 (Support 2)", piv.s2, colors.bullish),
        Triple("S3 (Support 3)", piv.s3, colors.bullish)
    )
    rows.forEachIndexed { idx, (label, price, col) ->
        val distPct = if (currentPrice > 0.0) ((price - currentPrice) / currentPrice) * 100.0 else 0.0
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = col, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Text(ChartMath.formatPrice(price), style = MaterialTheme.typography.bodyMedium.tabular(), color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.width(10.dp))
            Text(
                text = "${if (distPct >= 0) "+" else ""}${"%.1f".format(distPct)}%",
                style = MaterialTheme.typography.labelSmall.tabular(),
                color = colors.textMuted
            )
        }
        if (idx < rows.lastIndex) HorizontalDivider(color = colors.border.copy(alpha = 0.35f))
    }
}

/**
 * Universal Search Sheet: Symbol, Company Name, ISIN, CUSIP + Asset Filters + Sort by Price/Volume/Market Cap + Favorite Star.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchSheet(
    state: SearchUiState,
    favoriteSymbols: Set<String>,
    title: String,
    onQueryChange: (String) -> Unit,
    onAssetClassChange: (AssetClass?) -> Unit,
    onSortChange: (SearchSortBy) -> Unit,
    onToggleFavorite: (InstrumentQuote) -> Unit,
    onSelectSymbol: (InstrumentQuote) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalHyperChartColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.background,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.88f).padding(horizontal = 16.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))

            OutlinedTextField(
                value = state.query,
                onValueChange = onQueryChange,
                placeholder = { Text("AAPL, Tesla, US0378331005, BTC-USD, EURUSD...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Outlined.Close, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(Modifier.height(10.dp))

            // Asset-class filter row
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChipPill("All", state.selectedAssetClass == null) { onAssetClassChange(null) }
                AssetClass.entries.forEach { ac ->
                    FilterChipPill(ac.displayName, state.selectedAssetClass == ac) { onAssetClassChange(ac) }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Sort row (Price, Volume, Market Cap, % Change)
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Sort:", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                SearchSortBy.entries.forEach { sort ->
                    FilterChipPill(sort.label, state.sortBy == sort) { onSortChange(sort) }
                }
            }

            Spacer(Modifier.height(10.dp))

            LazyColumn(modifier = Modifier.weight(1f)) {
                items(state.results, key = { it.symbol }) { item ->
                    val isFav = item.symbol in favoriteSymbols
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectSymbol(item) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        SymbolBadge(item.badgeText.ifBlank { item.displaySymbol }, item.badgeColorHex, size = 34.dp)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(item.displaySymbol, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.width(6.dp))
                                Text(item.assetClass.displayName, style = MaterialTheme.typography.labelSmall, color = colors.accent)
                            }
                            Text(item.name, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (item.marketCap > 0 || item.volume > 0) {
                                Text(
                                    text = buildString {
                                        if (item.volume > 0) append("Vol ${ChartMath.formatCompactVolume(item.volume.toDouble())}")
                                        if (item.marketCap > 0) {
                                            if (isNotEmpty()) append(" · ")
                                            append("MCap ${ChartMath.formatCompactVolume(item.marketCap.toDouble())}")
                                        }
                                    },
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    color = colors.textMuted
                                )
                            }
                        }
                        if (item.price > 0) {
                            Column(horizontalAlignment = Alignment.End, modifier = Modifier.padding(end = 6.dp)) {
                                Text(ChartMath.formatPrice(item.price), style = MaterialTheme.typography.bodyMedium.tabular(), color = colors.textPrimary)
                                val up = item.changePercent >= 0
                                Text(
                                    "${if (up) "+" else ""}${"%.2f".format(item.changePercent)}%",
                                    style = MaterialTheme.typography.labelSmall.tabular(),
                                    color = if (up) colors.bullish else colors.bearish
                                )
                            }
                        }
                        IconButton(onClick = { onToggleFavorite(item) }) {
                            Icon(
                                imageVector = if (isFav) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                contentDescription = "Toggle Watchlist",
                                tint = if (isFav) colors.warning else colors.textMuted
                            )
                        }
                    }
                    HorizontalDivider(color = colors.border.copy(alpha = 0.35f))
                }
            }
        }
    }
}

@Composable
private fun FilterChipPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalHyperChartColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) colors.accentSubtle else colors.surfaceCard,
        border = BorderStroke(1.dp, if (selected) colors.accent else Color.Transparent)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) colors.accent else colors.textSecondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeframeSheet(current: Timeframe, onSelect: (Timeframe) -> Unit, onDismiss: () -> Unit) {
    val colors = LocalHyperChartColors.current
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.surface) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text("Timeframe", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(14.dp))
            Timeframe.entries.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { tf ->
                        val sel = tf == current
                        Surface(
                            onClick = { onSelect(tf) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (sel) colors.accent else colors.surfaceCard,
                            modifier = Modifier.weight(1f).height(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(tf.label, color = if (sel) Color.White else colors.textPrimary, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChartTypeSheet(current: ChartType, onSelect: (ChartType) -> Unit, onDismiss: () -> Unit) {
    val colors = LocalHyperChartColors.current
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.surface) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text("Chart type", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(12.dp))
            ChartType.entries.forEach { ct ->
                val sel = ct == current
                Surface(
                    onClick = { onSelect(ct) },
                    shape = RoundedCornerShape(12.dp),
                    color = if (sel) colors.accentSubtle else Color.Transparent,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = ct.label,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (sel) colors.accent else colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp)
                    )
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DrawingToolsSheet(
    activeTool: DrawingType?,
    onSelectTool: (DrawingType) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalHyperChartColors.current
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.surface) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Drawing tools", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = onClearAll) { Text("Clear all", color = colors.bearish) }
            }
            Spacer(Modifier.height(10.dp))
            DrawingType.entries.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { tool ->
                        val sel = tool == activeTool
                        Surface(
                            onClick = { onSelectTool(tool) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (sel) colors.accentSubtle else colors.surfaceCard,
                            border = BorderStroke(1.dp, if (sel) colors.accent else Color.Transparent),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 8.dp)) {
                                Text(tool.label, style = MaterialTheme.typography.bodyMedium, color = if (sel) colors.accent else colors.textPrimary, maxLines = 1)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IndicatorsPickerSheet(
    activeIndicators: List<IndicatorConfig>,
    scripts: List<CustomScriptEntity>,
    activeScriptIds: Set<Long>,
    onAddIndicator: (IndicatorType) -> Unit,
    onRemoveIndicator: (String) -> Unit,
    onToggleScript: (Long) -> Unit,
    onOpenScriptEditor: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalHyperChartColors.current
    var showScriptsTab by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = colors.surface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(modifier = Modifier.fillMaxWidth().fillMaxHeight(0.82f).padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Indicators & Scripts", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = onOpenScriptEditor) { Text("+ PineLite Editor", color = colors.accent) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChipPill("Technicals", !showScriptsTab) { showScriptsTab = false }
                FilterChipPill("PineLite Scripts (${scripts.size})", showScriptsTab) { showScriptsTab = true }
            }
            Spacer(Modifier.height(10.dp))

            if (!showScriptsTab) {
                LazyColumn(modifier = Modifier.weight(1f)) {
                    if (activeIndicators.isNotEmpty()) {
                        item {
                            Text("Active on chart", style = MaterialTheme.typography.labelMedium, color = colors.textMuted, modifier = Modifier.padding(vertical = 6.dp))
                        }
                        items(activeIndicators, key = { it.id }) { cfg ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(cfg.displayLabel(), style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                                IconButton(onClick = { onRemoveIndicator(cfg.id) }) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = "Remove", tint = colors.bearish)
                                }
                            }
                        }
                        item { HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 8.dp)) }
                    }
                    item {
                        Text("Add indicator", style = MaterialTheme.typography.labelMedium, color = colors.textMuted, modifier = Modifier.padding(vertical = 6.dp))
                    }
                    items(IndicatorType.entries) { type ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onAddIndicator(type) }
                                .padding(vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(type.displayName, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                                Text(if (type.isOverlay) "Overlay" else "Lower pane", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                            }
                            Icon(Icons.Outlined.Add, contentDescription = "Add", tint = colors.accent)
                        }
                        HorizontalDivider(color = colors.border.copy(alpha = 0.35f))
                    }
                }
            } else {
                LazyColumn(modifier = Modifier.weight(1f)) {
                    itemsIndexed(
                        items = scripts,
                        key = { idx, sc -> if (sc.id != 0L) "sheet_sc_${sc.id}" else "sheet_b_${idx}_${sc.name}" }
                    ) { _, sc ->
                        val active = sc.id in activeScriptIds
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onToggleScript(sc.id) }
                                .padding(vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(sc.name, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary, fontWeight = FontWeight.Medium)
                                Text(sc.description, style = MaterialTheme.typography.bodyMedium, color = colors.textMuted, maxLines = 2)
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (active) colors.accent else colors.surfaceCard
                            ) {
                                Text(
                                    text = if (active) "Active" else "Apply",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (active) Color.White else colors.textPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                        HorizontalDivider(color = colors.border.copy(alpha = 0.35f))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ObjectTreeSheet(
    indicators: List<IndicatorConfig>,
    drawings: List<ChartDrawing>,
    onToggleIndicator: (IndicatorConfig) -> Unit,
    onRemoveIndicator: (String) -> Unit,
    onToggleDrawing: (ChartDrawing) -> Unit,
    onDeleteDrawing: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalHyperChartColors.current
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.surface) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text("Object Tree", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            if (indicators.isEmpty() && drawings.isEmpty()) {
                Text("No active indicators or drawings on this chart.", color = colors.textMuted, modifier = Modifier.padding(vertical = 18.dp))
            } else {
                indicators.forEach { cfg ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(cfg.displayLabel(), color = colors.textPrimary, modifier = Modifier.weight(1f))
                        IconButton(onClick = { onToggleIndicator(cfg) }) {
                            Icon(if (cfg.isVisible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff, contentDescription = "Toggle", tint = colors.textSecondary)
                        }
                        IconButton(onClick = { onRemoveIndicator(cfg.id) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", tint = colors.bearish)
                        }
                    }
                }
                drawings.forEach { d ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${d.type.label} ${d.label}", color = colors.textPrimary, modifier = Modifier.weight(1f))
                        IconButton(onClick = { onToggleDrawing(d) }) {
                            Icon(if (d.isVisible) Icons.Outlined.Visibility else Icons.Outlined.VisibilityOff, contentDescription = "Toggle", tint = colors.textSecondary)
                        }
                        IconButton(onClick = { onDeleteDrawing(d.id) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete", tint = colors.bearish)
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayoutsSheet(
    layouts: List<ChartLayoutEntity>,
    onLoad: (ChartLayoutEntity) -> Unit,
    onDelete: (Long) -> Unit,
    onSaveNew: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = LocalHyperChartColors.current
    var newName by remember { mutableStateOf("") }
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = colors.surface) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Text("Saved Chart Layouts", style = MaterialTheme.typography.titleLarge, color = colors.textPrimary, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    placeholder = { Text("Save current layout as...") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                TextButton(onClick = {
                    onSaveNew(newName)
                    newName = ""
                }) { Text("Save") }
            }
            Spacer(Modifier.height(12.dp))
            if (layouts.isEmpty()) {
                Text("No saved layouts yet. Save your active chart setup above.", color = colors.textMuted, modifier = Modifier.padding(vertical = 16.dp))
            } else {
                layouts.forEach { layout ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onLoad(layout) }
                            .padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(layout.name, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                            Text("${layout.symbol} · ${layout.timeframe} · ${layout.chartType}", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                        }
                        IconButton(onClick = { onDelete(layout.id) }) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = "Delete layout", tint = colors.bearish)
                        }
                    }
                    HorizontalDivider(color = colors.border.copy(alpha = 0.35f))
                }
            }
            Spacer(Modifier.height(20.dp))
        }
    }
}
