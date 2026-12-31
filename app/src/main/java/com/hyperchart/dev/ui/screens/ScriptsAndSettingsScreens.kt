package com.hyperchart.dev.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyperchart.dev.data.local.CustomScriptEntity
import com.hyperchart.dev.data.local.GridMode
import com.hyperchart.dev.data.local.UserSettings
import com.hyperchart.dev.domain.model.ChartType
import com.hyperchart.dev.domain.model.DisplayCurrency
import com.hyperchart.dev.domain.model.PriceScaleMode
import com.hyperchart.dev.domain.model.Timeframe
import com.hyperchart.dev.ui.components.SymbolBadge
import com.hyperchart.dev.ui.components.TabFilterPill
import com.hyperchart.dev.ui.components.TabPillBarRow
import com.hyperchart.dev.ui.components.TabScrollingHeader
import com.hyperchart.dev.ui.theme.CandlePalette
import com.hyperchart.dev.ui.theme.LocalHyperChartColors
import com.hyperchart.dev.ui.theme.ThemeMode
import com.hyperchart.dev.ui.theme.tabular
import kotlin.math.roundToInt

private val DEFAULT_TEMPLATE_SCRIPT = """
//@version=5
indicator("My Custom EMA Cross", overlay=true)
fast = ta.ema(close, 9)
slow = ta.ema(close, 21)
plot(fast, title="EMA 9", color=color.aqua, linewidth=2)
plot(slow, title="EMA 21", color=color.orange, linewidth=2)
plotshape(ta.crossover(fast, slow), style=shape.triangleup, location=location.belowbar, color=color.green, text="BUY")
plotshape(ta.crossunder(fast, slow), style=shape.triangledown, location=location.abovebar, color=color.red, text="SELL")
""".trimIndent()

private enum class ScriptFilter(val label: String) {
    ALL("All"),
    ACTIVE("Active"),
    BUILT_IN("Built-in"),
    CUSTOM("My Scripts")
}

private enum class SettingsSection(val label: String) {
    ALL("Overview"),
    APPEARANCE("Appearance"),
    CHART("Chart"),
    DRAWINGS("Drawings"),
    DATA("Data & Storage")
}

private class PineSyntaxTransformation(isDark: Boolean) : VisualTransformation {
    private val commentColor = Color(0xFF6A737D)
    private val keywordColor = if (isDark) Color(0xFF64B5F6) else Color(0xFF1565C0)
    private val fnColor = if (isDark) Color(0xFFCE93D8) else Color(0xFF7B1FA2)
    private val stringColor = if (isDark) Color(0xFFFFCC80) else Color(0xFFE65100)
    private val numberColor = if (isDark) Color(0xFF80CBC4) else Color(0xFF00796B)

    private val keywordRegex = Regex("\\b(indicator|strategy|plot|hline|plotshape|bgcolor|and|or|not|true|false|na)\\b")
    private val fnRegex = Regex("\\b(ta\\.[a-zA-Z_]+|math\\.[a-zA-Z_]+|input\\.[a-zA-Z_]+|color\\.[a-zA-Z_]+|shape\\.[a-zA-Z_]+|location\\.[a-zA-Z_]+)\\b")
    private val stringRegex = Regex("\"[^\"]*\"")
    private val numberRegex = Regex("\\b\\d+(\\.\\d+)?\\b")
    private val commentRegex = Regex("//.*$", RegexOption.MULTILINE)

    private var lastRaw: String? = null
    private var lastTransformed: TransformedText? = null

    override fun filter(text: AnnotatedString): TransformedText {
        val raw = text.text
        if (raw == lastRaw && lastTransformed != null) return lastTransformed!!
        val highlighted = buildAnnotatedString {
            append(raw)
            numberRegex.findAll(raw).forEach { addStyle(SpanStyle(color = numberColor), it.range.first, it.range.last + 1) }
            keywordRegex.findAll(raw).forEach { addStyle(SpanStyle(color = keywordColor, fontWeight = FontWeight.SemiBold), it.range.first, it.range.last + 1) }
            fnRegex.findAll(raw).forEach { addStyle(SpanStyle(color = fnColor), it.range.first, it.range.last + 1) }
            stringRegex.findAll(raw).forEach { addStyle(SpanStyle(color = stringColor), it.range.first, it.range.last + 1) }
            commentRegex.findAll(raw).forEach { addStyle(SpanStyle(color = commentColor), it.range.first, it.range.last + 1) }
        }
        return TransformedText(highlighted, OffsetMapping.Identity).also {
            lastRaw = raw
            lastTransformed = it
        }
    }
}

/**
 * Scripts tab using a single unified LazyColumn so the header and filter pills
 * scroll naturally with the cards (never clipping or hiding content behind a fixed bar).
 */
@Composable
fun ScriptsScreen(
    scripts: List<CustomScriptEntity>,
    activeScriptIds: Set<Long>,
    onToggleApply: (Long) -> Unit,
    onSaveScript: (Long, String, String, String) -> String?,
    onDeleteScript: (Long) -> Unit
) {
    val colors = LocalHyperChartColors.current
    var filter by remember { mutableStateOf(ScriptFilter.ALL) }
    var editorOpen by remember { mutableStateOf(false) }
    var editingId by remember { mutableLongStateOf(0L) }
    var scriptName by remember { mutableStateOf("") }
    var scriptDesc by remember { mutableStateOf("") }
    var scriptCode by remember { mutableStateOf(DEFAULT_TEMPLATE_SCRIPT) }
    var compileError by remember { mutableStateOf<String?>(null) }

    val filteredScripts = remember(scripts, activeScriptIds, filter) {
        when (filter) {
            ScriptFilter.ALL -> scripts
            ScriptFilter.ACTIVE -> scripts.filter { it.id in activeScriptIds }
            ScriptFilter.BUILT_IN -> scripts.filter { it.isBuiltIn }
            ScriptFilter.CUSTOM -> scripts.filter { !it.isBuiltIn }
        }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 112.dp)
    ) {
        // Unified scrolling header (matches Explore & Watchlist spacing & scroll behavior)
        item(key = "top_header") {
            TabScrollingHeader(
                title = if (editorOpen) "PineLite Editor" else "Scripts",
                trailing = {
                    if (editorOpen) {
                        IconButton(onClick = { editorOpen = false }, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Outlined.Close, contentDescription = "Close editor", tint = colors.textPrimary)
                        }
                    } else {
                        Surface(
                            onClick = {
                                editingId = 0L
                                scriptName = "My Custom Script"
                                scriptDesc = "Custom PineLite technical indicator"
                                scriptCode = DEFAULT_TEMPLATE_SCRIPT
                                compileError = null
                                editorOpen = true
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = colors.surfaceCard,
                            modifier = Modifier.height(34.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, tint = colors.textSecondary, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("New script", color = colors.textSecondary, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            )
        }

        if (editorOpen) {
            item(key = "editor_body") {
                Spacer(Modifier.height(8.dp))
                PineLiteEditorBody(
                    name = scriptName,
                    description = scriptDesc,
                    code = scriptCode,
                    compileError = compileError,
                    onNameChange = { scriptName = it },
                    onDescriptionChange = { scriptDesc = it },
                    onCodeChange = { scriptCode = it; compileError = null },
                    onCancel = { editorOpen = false },
                    onSaveAndRun = {
                        val err = onSaveScript(editingId, scriptName, scriptDesc, scriptCode)
                        if (err == null) editorOpen = false else compileError = err
                    }
                )
            }
        } else {
            // Unified scrolling pill bar (locked 36.dp height matching Settings, Watchlist & Explore)
            item(key = "top_pills", contentType = "top_pills") {
                TabPillBarRow {
                    ScriptFilter.entries.forEach { f ->
                        TabFilterPill(
                            label = f.label,
                            selected = f == filter,
                            onClick = { filter = f }
                        )
                    }
                }
            }

            if (filteredScripts.isEmpty()) {
                item(key = "empty_scripts") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 64.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("No scripts in this category", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                    }
                }
            } else {
                itemsIndexed(
                    items = filteredScripts,
                    key = { idx, sc -> if (sc.id != 0L) "script_${sc.id}" else "builtin_${idx}_${sc.name}" },
                    contentType = { _, _ -> "script_card" }
                ) { _, sc ->
                    val isActive = sc.id in activeScriptIds
                    val badgeInfo = scriptBadgeFor(sc.name)
                    val previewSnippet = remember(sc.code) {
                        sc.code.lines().filter { it.isNotBlank() && !it.trim().startsWith("//") }.take(2).joinToString("\n")
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.surface,
                        border = BorderStroke(1.dp, if (isActive) colors.accent else colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 10.dp)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                SymbolBadge(badgeInfo.first, badgeInfo.second, size = 36.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        text = sc.name,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (sc.isOverlay) "Overlay" else "Sub-pane",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.accent
                                        )
                                        Text("·", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                        Text(
                                            text = if (sc.isBuiltIn) "Built-in" else "Custom",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.textMuted
                                        )
                                    }
                                }

                                Surface(
                                    onClick = { onToggleApply(sc.id) },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isActive) colors.accent else colors.surfaceCard,
                                    border = BorderStroke(1.dp, if (isActive) colors.accent else colors.border)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = if (isActive) Icons.Outlined.Check else Icons.Outlined.PlayArrow,
                                            contentDescription = null,
                                            tint = if (isActive) Color.White else colors.textPrimary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text(
                                            text = if (isActive) "Active" else "Apply",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = if (isActive) Color.White else colors.textPrimary,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }

                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = sc.description,
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.textSecondary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )

                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.background, RoundedCornerShape(10.dp))
                                    .clickable {
                                        editingId = if (sc.isBuiltIn) 0L else sc.id
                                        scriptName = if (sc.isBuiltIn) "${sc.name} (Copy)" else sc.name
                                        scriptDesc = sc.description
                                        scriptCode = sc.code
                                        compileError = null
                                        editorOpen = true
                                    }
                                    .padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = previewSnippet,
                                    style = TextStyle(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        lineHeight = 15.sp,
                                        color = colors.textMuted
                                    ),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(Icons.Outlined.Edit, contentDescription = "Edit script", tint = colors.textMuted, modifier = Modifier.size(16.dp))
                                if (!sc.isBuiltIn) {
                                    Spacer(Modifier.width(8.dp))
                                    Icon(
                                        Icons.Outlined.DeleteOutline,
                                        contentDescription = "Delete script",
                                        tint = colors.bearish,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clickable { onDeleteScript(sc.id) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PineLiteEditorBody(
    name: String,
    description: String,
    code: String,
    compileError: String?,
    onNameChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onCodeChange: (String) -> Unit,
    onCancel: () -> Unit,
    onSaveAndRun: () -> Unit
) {
    val colors = LocalHyperChartColors.current
    val syntaxVisual = remember(colors.isDark) { PineSyntaxTransformation(colors.isDark) }
    val lineCount = remember(code) { code.lines().size.coerceAtLeast(1) }
    val snippets = listOf(
        "ta.ema(close, 20)",
        "ta.rsi(close, 14)",
        "ta.crossover(a, b)",
        "plot(val, color=color.blue)",
        "plotshape(sig, location=location.belowbar, color=color.green, text=\"BUY\")"
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BasicTextField(
                    value = name,
                    onValueChange = onNameChange,
                    textStyle = MaterialTheme.typography.titleMedium.copy(color = colors.textPrimary, fontWeight = FontWeight.SemiBold),
                    cursorBrush = SolidColor(colors.accent),
                    singleLine = true,
                    decorationBox = { inner ->
                        if (name.isEmpty()) Text("Script title", style = MaterialTheme.typography.titleMedium, color = colors.textMuted)
                        inner()
                    }
                )
                HorizontalDivider(color = colors.border.copy(alpha = 0.5f))
                BasicTextField(
                    value = description,
                    onValueChange = onDescriptionChange,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textSecondary),
                    cursorBrush = SolidColor(colors.accent),
                    singleLine = true,
                    decorationBox = { inner ->
                        if (description.isEmpty()) Text("Short description", style = MaterialTheme.typography.bodyMedium, color = colors.textMuted)
                        inner()
                    }
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            snippets.forEach { snip ->
                Surface(
                    onClick = { onCodeChange(if (code.endsWith("\n")) "$code$snip" else "$code\n$snip") },
                    shape = RoundedCornerShape(8.dp),
                    color = colors.surfaceCard,
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    Text(
                        text = "+ ${snip.substringBefore("(")}",
                        style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = colors.accent),
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                    )
                }
            }
        }

        Surface(
            shape = RoundedCornerShape(14.dp),
            color = if (colors.isDark) Color(0xFF0A0B0E) else Color(0xFFF4F6FA),
            border = BorderStroke(1.dp, if (compileError != null) colors.bearish else colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(modifier = Modifier.padding(12.dp)) {
                Column(modifier = Modifier.padding(end = 10.dp), horizontalAlignment = Alignment.End) {
                    for (i in 1..lineCount) {
                        Text(
                            text = i.toString(),
                            style = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 19.sp, color = colors.textMuted.copy(alpha = 0.6f))
                        )
                    }
                }
                BasicTextField(
                    value = code,
                    onValueChange = onCodeChange,
                    textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, lineHeight = 19.sp, color = colors.textPrimary),
                    cursorBrush = SolidColor(colors.accent),
                    visualTransformation = syntaxVisual,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (compileError != null) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = colors.bearishSubtle,
                border = BorderStroke(1.dp, colors.bearish.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(compileError, color = colors.bearish, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(10.dp))
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Surface(
                onClick = onCancel,
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceCard,
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.weight(1f).height(46.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("Cancel", color = colors.textPrimary, fontWeight = FontWeight.Medium)
                }
            }
            Surface(
                onClick = onSaveAndRun,
                shape = RoundedCornerShape(12.dp),
                color = colors.accent,
                modifier = Modifier.weight(1f).height(46.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                    Icon(Icons.Outlined.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Save & Run", color = Color.White, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

private fun scriptBadgeFor(name: String): Pair<String, Long> {
    val n = name.uppercase()
    return when {
        "GOLDEN" in n || "CROSS" in n -> "GX" to 0xFF089981L
        "RIBBON" in n || "EMA" in n -> "MA" to 0xFF2962FFL
        "BOLLINGER" in n || "BB" in n -> "BB" to 0xFF00ACC1L
        "RSI" in n -> "RS" to 0xFFAB47BCL
        "VWAP" in n -> "VW" to 0xFF00897BL
        "MACD" in n -> "MC" to 0xFFFF9800L
        else -> "<>" to 0xFF2962FFL
    }
}

/**
 * Extensive Settings screen using the same unified scrolling LazyColumn header & category pills
 * as Explore, Watchlist, and Scripts.
 */
@Composable
fun SettingsScreen(
    settings: UserSettings,
    onThemeChange: (ThemeMode) -> Unit,
    onPaletteChange: (CandlePalette) -> Unit,
    onCurrencyChange: (DisplayCurrency) -> Unit,
    onCompactWatchlistChange: (Boolean) -> Unit,
    onHapticsChange: (Boolean) -> Unit,
    onDefaultTimeframeChange: (Timeframe) -> Unit,
    onDefaultChartTypeChange: (ChartType) -> Unit,
    onDefaultScaleModeChange: (PriceScaleMode) -> Unit,
    onAutoScaleChange: (Boolean) -> Unit,
    onGridModeChange: (GridMode) -> Unit,
    onShowVolumeChange: (Boolean) -> Unit,
    onShowLivePriceLineChange: (Boolean) -> Unit,
    onShowCountdownChange: (Boolean) -> Unit,
    onShowHighLowChange: (Boolean) -> Unit,
    onShowIndicatorLegendChange: (Boolean) -> Unit,
    onCrosshairMagnetChange: (Boolean) -> Unit,
    onRightMarginChange: (Int) -> Unit,
    onKeepDrawingActiveChange: (Boolean) -> Unit,
    onDefaultDrawingWidthChange: (Float) -> Unit,
    onLiveStreamingChange: (Boolean) -> Unit,
    onAutoRefreshChange: (Int) -> Unit,
    onExportBackup: () -> Unit,
    onResetDefaults: () -> Unit,
    onClearCache: () -> Unit
) {
    val colors = LocalHyperChartColors.current
    var section by remember { mutableStateOf(SettingsSection.ALL) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .statusBarsPadding(),
        contentPadding = PaddingValues(bottom = 112.dp)
    ) {
        // Unified scrolling header
        item(key = "top_header") {
            TabScrollingHeader(title = "Settings")
        }

        // Unified scrolling category pill bar (locked 36.dp height matching Watchlist, Explore & Scripts)
        item(key = "top_pills", contentType = "top_pills") {
            TabPillBarRow {
                SettingsSection.entries.forEach { sec ->
                    TabFilterPill(
                        label = sec.label,
                        selected = sec == section,
                        onClick = { section = sec }
                    )
                }
            }
        }

        // 1. APPEARANCE & INTERFACE
        if (section == SettingsSection.ALL || section == SettingsSection.APPEARANCE) {
            item(key = "sec_appearance") {
                SettingsSectionCard("Appearance & Interface") {
                    Text("Color theme", style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ThemeMode.entries.forEach { mode ->
                            val sel = settings.themeMode == mode
                            Surface(
                                onClick = { onThemeChange(mode) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (sel) colors.accent else colors.surfaceCard,
                                modifier = Modifier.weight(1f).height(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(mode.label, color = if (sel) Color.White else colors.textPrimary, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(16.dp))
                    Text("Candle color palette", style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    CandlePalette.entries.forEach { pal ->
                        val sel = settings.candlePalette == pal
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPaletteChange(pal) }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = pal.label,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (sel) colors.accent else colors.textSecondary,
                                fontWeight = if (sel) FontWeight.SemiBold else FontWeight.Normal
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Surface(color = pal.bullColor, shape = RoundedCornerShape(4.dp), modifier = Modifier.size(16.dp)) {}
                                Surface(color = pal.bearColor, shape = RoundedCornerShape(4.dp), modifier = Modifier.size(16.dp)) {}
                            }
                        }
                    }

                    HorizontalDivider(color = colors.border.copy(alpha = 0.4f), modifier = Modifier.padding(vertical = 6.dp))
                    Text("Display currency", style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Convert stocks, ETFs, crypto & funds into your preferred currency",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        DisplayCurrency.entries.forEach { cur ->
                            val lbl = if (cur == DisplayCurrency.NATIVE) "Auto (Native)" else "${cur.code} ${cur.symbol.trim()}"
                            SmallOptionPill(lbl.trim(), settings.displayCurrency == cur) { onCurrencyChange(cur) }
                        }
                    }

                    HorizontalDivider(color = colors.border.copy(alpha = 0.4f), modifier = Modifier.padding(vertical = 6.dp))
                    SettingsSwitchRow("Compact watchlist rows", "Denser single-line rows in Watchlist", settings.compactWatchlist, onCompactWatchlistChange)
                    HorizontalDivider(color = colors.border.copy(alpha = 0.4f))
                    SettingsSwitchRow("Tactile haptic feedback", "Vibrate lightly on crosshair & drawing snaps", settings.hapticsEnabled, onHapticsChange)
                }
            }
        }

        // 2. CHART CANVAS, SCALES & AXES
        if (section == SettingsSection.ALL || section == SettingsSection.CHART) {
            item(key = "sec_chart") {
                SettingsSectionCard("Chart Canvas & Scales") {
                    Text("Default timeframe", style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Timeframe.entries.forEach { tf ->
                            val sel = settings.defaultTimeframe == tf
                            SmallOptionPill(tf.label, sel) { onDefaultTimeframeChange(tf) }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text("Default chart type", style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ChartType.entries.forEach { ct ->
                            SmallOptionPill(ct.label, settings.defaultChartType == ct) { onDefaultChartTypeChange(ct) }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text("Default price scale", style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PriceScaleMode.entries.forEach { sm ->
                            val sel = settings.defaultScaleMode == sm
                            Surface(
                                onClick = { onDefaultScaleModeChange(sm) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (sel) colors.accent else colors.surfaceCard,
                                modifier = Modifier.weight(1f).height(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(sm.label, color = if (sel) Color.White else colors.textPrimary, style = MaterialTheme.typography.labelMedium)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text("Grid lines", style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GridMode.entries.forEach { gm ->
                            val sel = settings.gridMode == gm
                            Surface(
                                onClick = { onGridModeChange(gm) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (sel) colors.accent else colors.surfaceCard,
                                modifier = Modifier.weight(1f).height(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(gm.label, color = if (sel) Color.White else colors.textPrimary, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Right margin whitespace", style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                        Text("${settings.rightMarginBars} bars", style = MaterialTheme.typography.bodyMedium.tabular(), color = colors.accent, fontWeight = FontWeight.SemiBold)
                    }
                    Slider(
                        value = settings.rightMarginBars.toFloat(),
                        onValueChange = { onRightMarginChange(it.roundToInt()) },
                        valueRange = 0f..20f,
                        steps = 19,
                        colors = SliderDefaults.colors(thumbColor = colors.accent, activeTrackColor = colors.accent)
                    )

                    HorizontalDivider(color = colors.border.copy(alpha = 0.4f))
                    SettingsSwitchRow("Auto zoom / resize", "Automatically fit Y-axis price range to visible candles", settings.autoScale, onAutoScaleChange)
                    HorizontalDivider(color = colors.border.copy(alpha = 0.4f))
                    SettingsSwitchRow("Show volume histogram", "Overlay volume bars at bottom of main chart", settings.showVolume, onShowVolumeChange)
                    HorizontalDivider(color = colors.border.copy(alpha = 0.4f))
                    SettingsSwitchRow("Live dotted price line", "Horizontal current price line & axis badge", settings.showLivePriceLine, onShowLivePriceLineChange)
                    HorizontalDivider(color = colors.border.copy(alpha = 0.4f))
                    SettingsSwitchRow("Bar close countdown", "Remaining time until current candle closes", settings.showCountdown, onShowCountdownChange)
                    HorizontalDivider(color = colors.border.copy(alpha = 0.4f))
                    SettingsSwitchRow("Visible High / Low labels", "Mark highest & lowest visible candle prices", settings.showHighLowLabels, onShowHighLowChange)
                    HorizontalDivider(color = colors.border.copy(alpha = 0.4f))
                    SettingsSwitchRow("Indicator legend values", "Show active indicator chips above chart", settings.showIndicatorLegend, onShowIndicatorLegendChange)
                    HorizontalDivider(color = colors.border.copy(alpha = 0.4f))
                    SettingsSwitchRow("Crosshair OHLC magnet", "Snap crosshair directly to candle close price", settings.crosshairMagnet, onCrosshairMagnetChange)
                }
            }
        }

        // 3. DRAWINGS & TOOLS
        if (section == SettingsSection.ALL || section == SettingsSection.DRAWINGS) {
            item(key = "sec_drawings") {
                SettingsSectionCard("Drawings & Annotations") {
                    Text("Default stroke thickness", style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(1f to "Thin (1px)", 2f to "Normal (2px)", 3.5f to "Bold (3.5px)", 5f to "Heavy (5px)").forEach { (w, lbl) ->
                            val sel = kotlin.math.abs(settings.defaultDrawingWidthDp - w) < 0.25f
                            Surface(
                                onClick = { onDefaultDrawingWidthChange(w) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (sel) colors.accent else colors.surfaceCard,
                                modifier = Modifier.weight(1f).height(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(lbl.substringBefore(" "), color = if (sel) Color.White else colors.textPrimary, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(10.dp))
                    HorizontalDivider(color = colors.border.copy(alpha = 0.4f))
                    SettingsSwitchRow(
                        "Keep drawing tool active",
                        "Stay in drawing mode to place multiple lines in a row",
                        settings.keepDrawingToolActive,
                        onKeepDrawingActiveChange
                    )
                }
            }
        }

        // 4. REAL-TIME DATA, BACKUP & LOCAL STORAGE
        if (section == SettingsSection.ALL || section == SettingsSection.DATA) {
            item(key = "sec_data") {
                SettingsSectionCard("Live Data, Backup & Local Storage") {
                    SettingsSwitchRow(
                        "Real-time WebSocket streaming",
                        "Live ticks via Yahoo Finance & Binance Vision streams",
                        settings.liveStreamingEnabled,
                        onLiveStreamingChange
                    )
                    HorizontalDivider(color = colors.border.copy(alpha = 0.4f), modifier = Modifier.padding(vertical = 6.dp))

                    Text("Fallback quote refresh interval", style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(10 to "10s", 30 to "30s", 60 to "60s", 0 to "Manual").forEach { (sec, lbl) ->
                            val sel = settings.autoRefreshSeconds == sec
                            Surface(
                                onClick = { onAutoRefreshChange(sec) },
                                shape = RoundedCornerShape(10.dp),
                                color = if (sel) colors.accent else colors.surfaceCard,
                                modifier = Modifier.weight(1f).height(36.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(lbl, color = if (sel) Color.White else colors.textPrimary, style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "100% Private Local App: HyperChart uses zero accounts, zero cloud trackers, and zero paid API keys. Watchlists, layouts, drawings, notes, and PineLite scripts stay on your device.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.textMuted
                    )
                    Spacer(Modifier.height(12.dp))

                    OutlinedButton(onClick = onExportBackup, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Outlined.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Export Local Backup (JSON)")
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = onClearCache, modifier = Modifier.fillMaxWidth()) {
                        Text("Clear Cached Market Quotes & Candles")
                    }
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(onClick = onResetDefaults, modifier = Modifier.fillMaxWidth()) {
                        Text("Reset Preferences to Defaults", color = colors.bearish)
                    }
                }
            }
        }
    }
}

@Composable
private fun SmallOptionPill(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = LocalHyperChartColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        color = if (selected) colors.accent else colors.surfaceCard
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) Color.White else colors.textPrimary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp)
        )
    }
}

@Composable
private fun SettingsSectionCard(title: String, content: @Composable () -> Unit) {
    val colors = LocalHyperChartColors.current
    Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = colors.textMuted,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = colors.surface,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    label: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val colors = LocalHyperChartColors.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = colors.textPrimary)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
