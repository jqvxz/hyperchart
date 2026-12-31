package com.hyperchart.dev.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.hyperchart.dev.ui.AppTab
import com.hyperchart.dev.ui.MainViewModel
import com.hyperchart.dev.ui.chart.ChartShareHelper
import com.hyperchart.dev.ui.components.FloatingSplitBottomBar
import com.hyperchart.dev.ui.screens.AnalysisHubSheet
import com.hyperchart.dev.ui.screens.ChartScreen
import com.hyperchart.dev.ui.screens.ChartTypeSheet
import com.hyperchart.dev.ui.screens.DrawingToolsSheet
import com.hyperchart.dev.ui.screens.ExploreNewsScreen
import com.hyperchart.dev.ui.screens.IndicatorsPickerSheet
import com.hyperchart.dev.ui.screens.LayoutsSheet
import com.hyperchart.dev.ui.screens.ObjectTreeSheet
import com.hyperchart.dev.ui.screens.ScriptsScreen
import com.hyperchart.dev.ui.screens.SearchSheet
import com.hyperchart.dev.ui.screens.SettingsScreen
import com.hyperchart.dev.ui.screens.SymbolDetailsSheet
import com.hyperchart.dev.ui.screens.TimeframeSheet
import com.hyperchart.dev.ui.screens.WatchlistScreen
import com.hyperchart.dev.ui.theme.LocalHyperChartColors

private enum class ActiveSheet {
    NONE, SEARCH, COMPARE_SEARCH, TIMEFRAMES, DRAWINGS, INDICATORS, ANALYSIS_HUB,
    CHART_TYPE, OBJECT_TREE, LAYOUTS, SYMBOL_DETAILS
}

/**
 * Root shell with strictly isolated state scopes so live market ticks NEVER recompose
 * the root container, bottom navigation pill, or inactive screens.
 */
@Composable
fun HyperChartRoot(vm: MainViewModel) {
    val activeTab by vm.activeTab.collectAsState()
    val isChartFullScreen by vm.isChartFullScreen.collectAsState()
    var activeSheet by remember { mutableStateOf(ActiveSheet.NONE) }

    Box(modifier = Modifier.fillMaxSize()) {
        if (isChartFullScreen) {
            FullScreenChartScope(
                vm = vm,
                onOpenSheet = { activeSheet = it }
            )
        } else {
            // Instant 0ms direct tab switch without mounting dual LazyColumns simultaneously
            when (activeTab) {
                AppTab.WATCHLIST -> WatchlistTabScope(vm = vm, onOpenSearch = { activeSheet = ActiveSheet.SEARCH })
                AppTab.EXPLORE -> ExploreTabScope(vm = vm, onOpenSearch = { activeSheet = ActiveSheet.SEARCH })
                AppTab.SCRIPTS -> ScriptsTabScope(vm = vm)
                AppTab.SETTINGS -> SettingsTabScope(vm = vm)
            }

            FloatingSplitBottomBar(
                activeTab = activeTab,
                onSelectTab = vm::selectTab,
                onOpenChart = { vm.setChartFullScreen(true) },
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }

    if (activeSheet != ActiveSheet.NONE) {
        ActiveModalSheetHost(
            vm = vm,
            activeSheet = activeSheet,
            onNavigateSheet = { activeSheet = it },
            onDismiss = { activeSheet = ActiveSheet.NONE }
        )
    }
}

@Composable
private fun FullScreenChartScope(
    vm: MainViewModel,
    onOpenSheet: (ActiveSheet) -> Unit
) {
    val chartState by vm.chartState.collectAsState()
    val drawings by vm.drawings.collectAsState()
    val settings by vm.settings.collectAsState()
    val fxRates by vm.fxRates.collectAsState()

    ChartScreen(
        state = chartState,
        drawings = drawings,
        settings = settings,
        fxRates = fxRates,
        onClose = { vm.setChartFullScreen(false) },
        onOpenSearch = { onOpenSheet(ActiveSheet.SEARCH) },
        onOpenTimeframes = { onOpenSheet(ActiveSheet.TIMEFRAMES) },
        onOpenDrawings = { onOpenSheet(ActiveSheet.DRAWINGS) },
        onOpenIndicators = { onOpenSheet(ActiveSheet.INDICATORS) },
        onOpenAnalysisHub = { onOpenSheet(ActiveSheet.ANALYSIS_HUB) },
        onOpenSymbolDetails = { onOpenSheet(ActiveSheet.SYMBOL_DETAILS) },
        onCrosshairChanged = vm::setCrosshairIndex,
        onDrawingTap = { pt, label -> vm.onChartDrawingTap(pt, label) },
        onCommitDirectDrawing = { pts -> vm.commitDirectDrawing(pts) },
        onUpdateDrawingPoints = vm::updateDrawingPoints,
        onCancelDrawing = { vm.armDrawingTool(null) },
        onUndoDrawing = vm::undoLastDrawing,
        onRedoDrawing = vm::redoLastDrawing,
        onDrawingColorChange = vm::updateDrawingColor,
        onDrawingThicknessChange = vm::updateDrawingThickness,
        onToggleDrawingDashed = vm::toggleDrawingDashed,
        onToggleDrawingLocked = vm::toggleSelectedDrawingLocked,
        onDeleteSelectedDrawing = vm::deleteSelectedDrawing,
        onSelectDrawing = vm::selectDrawing,
        onAutoScaleChanged = vm::setAutoScale,
        onStepReplay = vm::stepReplayForward,
        onToggleReplayPlay = vm::toggleReplayPlayPause,
        onExitReplay = vm::toggleBarReplay
    )
}

@Composable
private fun WatchlistTabScope(vm: MainViewModel, onOpenSearch: () -> Unit) {
    val watchlists by vm.watchlists.collectAsState()
    val activeWatchlistId by vm.activeWatchlistId.collectAsState()
    val watchlistItems by vm.watchlistItems.collectAsState()
    val flaggedOnly by vm.flaggedOnly.collectAsState()
    val quotesMap by vm.quotesMap.collectAsState()
    val settings by vm.settings.collectAsState()
    val fxRates by vm.fxRates.collectAsState()

    WatchlistScreen(
        watchlists = watchlists,
        activeWatchlistId = activeWatchlistId,
        items = watchlistItems,
        quotesMap = quotesMap,
        flaggedOnly = flaggedOnly,
        compactRows = settings.compactWatchlist,
        displayCurrency = settings.displayCurrency,
        fxRates = fxRates,
        onSelectWatchlist = vm::selectWatchlist,
        onCreateWatchlist = vm::createWatchlist,
        onToggleFlaggedOnly = vm::toggleFlaggedOnly,
        onToggleItemFlag = vm::toggleWatchlistItemFlag,
        onRemoveItem = vm::removeFromActiveWatchlist,
        onOpenSearch = onOpenSearch,
        onOpenSymbol = { vm.openSymbol(it, openFullScreen = true) }
    )
}

@Composable
private fun ExploreTabScope(vm: MainViewModel, onOpenSearch: () -> Unit) {
    val quotesMap by vm.quotesMap.collectAsState()
    val news by vm.news.collectAsState()
    val settings by vm.settings.collectAsState()
    val fxRates by vm.fxRates.collectAsState()

    ExploreNewsScreen(
        quotesMap = quotesMap,
        news = news,
        displayCurrency = settings.displayCurrency,
        fxRates = fxRates,
        onOpenSearch = onOpenSearch,
        onOpenSymbol = { vm.openSymbol(it, openFullScreen = true) },
        onRefreshNews = vm::refreshNews
    )
}

@Composable
private fun ScriptsTabScope(vm: MainViewModel) {
    val scripts by vm.scripts.collectAsState()
    val chartState by vm.chartState.collectAsState()

    ScriptsScreen(
        scripts = scripts,
        activeScriptIds = chartState.activeScriptIds,
        onToggleApply = { id ->
            vm.toggleScriptOnChart(id)
            vm.setChartFullScreen(true)
        },
        onSaveScript = vm::saveCustomScript,
        onDeleteScript = vm::deleteCustomScript
    )
}

@Composable
private fun SettingsTabScope(vm: MainViewModel) {
    val settings by vm.settings.collectAsState()
    val context = LocalContext.current

    SettingsScreen(
        settings = settings,
        onThemeChange = vm::setThemeMode,
        onPaletteChange = vm::setCandlePalette,
        onCurrencyChange = vm::setDisplayCurrency,
        onCompactWatchlistChange = vm::setCompactWatchlist,
        onHapticsChange = vm::setHapticsEnabled,
        onDefaultTimeframeChange = vm::setDefaultTimeframe,
        onDefaultChartTypeChange = vm::setDefaultChartType,
        onDefaultScaleModeChange = vm::setDefaultScaleMode,
        onAutoScaleChange = vm::setAutoScale,
        onGridModeChange = vm::setGridMode,
        onShowVolumeChange = vm::setShowVolume,
        onShowLivePriceLineChange = vm::setShowLivePriceLine,
        onShowCountdownChange = vm::setShowCountdown,
        onShowHighLowChange = vm::setShowHighLowLabels,
        onShowIndicatorLegendChange = vm::setShowIndicatorLegend,
        onCrosshairMagnetChange = vm::setCrosshairMagnet,
        onRightMarginChange = vm::setRightMarginBars,
        onKeepDrawingActiveChange = vm::setKeepDrawingToolActive,
        onDefaultDrawingWidthChange = vm::setDefaultDrawingWidthDp,
        onLiveStreamingChange = vm::setLiveStreaming,
        onAutoRefreshChange = vm::setAutoRefreshSeconds,
        onExportBackup = {
            ChartShareHelper.shareLayoutJson(context, "HyperChart Local Backup", vm.exportFullBackupJson())
        },
        onResetDefaults = vm::resetDefaults,
        onClearCache = vm::clearCache
    )
}

@Composable
private fun ActiveModalSheetHost(
    vm: MainViewModel,
    activeSheet: ActiveSheet,
    onNavigateSheet: (ActiveSheet) -> Unit,
    onDismiss: () -> Unit
) {
    val chartState by vm.chartState.collectAsState()
    val drawings by vm.drawings.collectAsState()
    val layouts by vm.layouts.collectAsState()
    val scripts by vm.scripts.collectAsState()
    val symbolNote by vm.symbolNote.collectAsState()
    val searchState by vm.searchState.collectAsState()
    val favoriteSymbols by vm.favoriteSymbols.collectAsState()
    val settings by vm.settings.collectAsState()
    val colors = LocalHyperChartColors.current
    val context = LocalContext.current

    when (activeSheet) {
        ActiveSheet.NONE -> Unit
        ActiveSheet.SEARCH -> SearchSheet(
            state = searchState,
            favoriteSymbols = favoriteSymbols,
            title = "Search Symbols, ISIN or CUSIP",
            onQueryChange = vm::updateSearchQuery,
            onAssetClassChange = vm::setSearchAssetClass,
            onSortChange = vm::setSearchSort,
            onToggleFavorite = vm::toggleFavorite,
            onSelectSymbol = { quote ->
                onDismiss()
                vm.openSymbol(quote.symbol, openFullScreen = true)
            },
            onDismiss = onDismiss
        )
        ActiveSheet.COMPARE_SEARCH -> SearchSheet(
            state = searchState,
            favoriteSymbols = favoriteSymbols,
            title = "Compare Symbol Overlay",
            onQueryChange = vm::updateSearchQuery,
            onAssetClassChange = vm::setSearchAssetClass,
            onSortChange = vm::setSearchSort,
            onToggleFavorite = vm::toggleFavorite,
            onSelectSymbol = { quote ->
                onDismiss()
                vm.setCompareSymbol(quote.symbol)
            },
            onDismiss = onDismiss
        )
        ActiveSheet.TIMEFRAMES -> TimeframeSheet(
            current = chartState.timeframe,
            onSelect = { tf ->
                vm.setTimeframe(tf)
                onDismiss()
            },
            onDismiss = onDismiss
        )
        ActiveSheet.DRAWINGS -> DrawingToolsSheet(
            activeTool = chartState.activeDrawingTool,
            onSelectTool = { tool ->
                vm.armDrawingTool(tool)
                onDismiss()
            },
            onClearAll = {
                vm.clearAllDrawings()
                onDismiss()
            },
            onDismiss = onDismiss
        )
        ActiveSheet.INDICATORS -> IndicatorsPickerSheet(
            activeIndicators = chartState.indicators,
            scripts = scripts,
            activeScriptIds = chartState.activeScriptIds,
            onAddIndicator = { type -> vm.addIndicator(type) },
            onRemoveIndicator = vm::removeIndicator,
            onToggleScript = vm::toggleScriptOnChart,
            onOpenScriptEditor = {
                onDismiss()
                vm.selectTab(AppTab.SCRIPTS)
            },
            onDismiss = onDismiss
        )
        ActiveSheet.ANALYSIS_HUB -> AnalysisHubSheet(
            chartState = chartState,
            displayCurrency = settings.displayCurrency,
            onSaveLayout = { name -> vm.saveCurrentLayout(name) },
            onOpenLayouts = { onNavigateSheet(ActiveSheet.LAYOUTS) },
            onShareLayout = {
                ChartShareHelper.shareLayoutJson(context, chartState.quote.displaySymbol, vm.exportCurrentLayoutJson())
            },
            onShareSnapshot = {
                ChartShareHelper.shareChartSnapshot(
                    context, chartState.quote.displaySymbol, chartState.quote.name,
                    chartState.timeframe, vm.activeCandles(), colors.isDark
                )
            },
            onOpenSettings = {
                onDismiss()
                vm.selectTab(AppTab.SETTINGS)
            },
            onOpenIndicators = { onNavigateSheet(ActiveSheet.INDICATORS) },
            onCompare = {
                if (chartState.compareSymbol != null) {
                    vm.setCompareSymbol(null)
                    onDismiss()
                } else {
                    onNavigateSheet(ActiveSheet.COMPARE_SEARCH)
                }
            },
            onToggleReplay = {
                vm.toggleBarReplay()
                onDismiss()
            },
            onOpenChartType = { onNavigateSheet(ActiveSheet.CHART_TYPE) },
            onOpenObjectTree = { onNavigateSheet(ActiveSheet.OBJECT_TREE) },
            onOpenSymbolDetails = { onNavigateSheet(ActiveSheet.SYMBOL_DETAILS) },
            onScaleModeChange = vm::setScaleMode,
            onToggleAutoScale = vm::toggleAutoScale,
            onCurrencyChange = vm::setDisplayCurrency,
            onDismiss = onDismiss
        )
        ActiveSheet.CHART_TYPE -> ChartTypeSheet(
            current = chartState.chartType,
            onSelect = { ct ->
                vm.setChartType(ct)
                onDismiss()
            },
            onDismiss = onDismiss
        )
        ActiveSheet.OBJECT_TREE -> ObjectTreeSheet(
            indicators = chartState.indicators,
            drawings = drawings,
            onToggleIndicator = { cfg -> vm.updateIndicator(cfg.copy(isVisible = !cfg.isVisible)) },
            onRemoveIndicator = vm::removeIndicator,
            onToggleDrawing = vm::toggleDrawingVisibility,
            onDeleteDrawing = vm::deleteDrawing,
            onDismiss = onDismiss
        )
        ActiveSheet.LAYOUTS -> LayoutsSheet(
            layouts = layouts,
            onLoad = { layout ->
                vm.loadLayout(layout)
                onDismiss()
            },
            onDelete = vm::deleteLayout,
            onSaveNew = { name -> vm.saveCurrentLayout(name) },
            onDismiss = onDismiss
        )
        ActiveSheet.SYMBOL_DETAILS -> SymbolDetailsSheet(
            quote = chartState.quote,
            note = symbolNote,
            performance = chartState.performanceStats,
            seasonals = chartState.seasonals,
            technicalRating = chartState.technicalRating,
            onSaveNote = vm::saveSymbolNote,
            onDismiss = onDismiss
        )
    }
}
