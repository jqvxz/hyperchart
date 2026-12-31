package com.hyperchart.dev.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hyperchart.dev.data.local.ChartLayoutEntity
import com.hyperchart.dev.data.local.CustomScriptEntity
import com.hyperchart.dev.data.local.GridMode
import com.hyperchart.dev.data.local.PreferencesStore
import com.hyperchart.dev.data.local.UserSettings
import com.hyperchart.dev.data.local.WatchlistEntity
import com.hyperchart.dev.data.local.WatchlistItemEntity
import com.hyperchart.dev.data.remote.DefaultInstrumentCatalog
import com.hyperchart.dev.data.repository.MarketRepository
import com.hyperchart.dev.domain.indicators.ComputedIndicator
import com.hyperchart.dev.domain.indicators.IndicatorConfig
import com.hyperchart.dev.domain.indicators.IndicatorEngine
import com.hyperchart.dev.domain.indicators.IndicatorType
import com.hyperchart.dev.domain.model.AssetClass
import com.hyperchart.dev.domain.model.Candle
import com.hyperchart.dev.domain.model.ChartDrawing
import com.hyperchart.dev.domain.model.ChartType
import com.hyperchart.dev.domain.model.CurrencyConverter
import com.hyperchart.dev.domain.model.DisplayCurrency
import com.hyperchart.dev.domain.model.DrawingPoint
import com.hyperchart.dev.domain.model.DrawingType
import com.hyperchart.dev.domain.model.InstrumentQuote
import com.hyperchart.dev.domain.model.NewsArticle
import com.hyperchart.dev.domain.model.PerformanceStats
import com.hyperchart.dev.domain.model.PriceScaleMode
import com.hyperchart.dev.domain.model.SearchSortBy
import com.hyperchart.dev.domain.model.SeasonalYearSeries
import com.hyperchart.dev.domain.model.TechnicalRating
import com.hyperchart.dev.domain.model.Timeframe
import com.hyperchart.dev.domain.script.BuiltInScripts
import com.hyperchart.dev.domain.script.PineLiteEngine
import com.hyperchart.dev.ui.theme.CandlePalette
import com.hyperchart.dev.ui.theme.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

enum class AppTab { WATCHLIST, EXPLORE, SCRIPTS, SETTINGS }

data class ChartUiState(
    val symbol: String = "^DJI",
    val quote: InstrumentQuote = DefaultInstrumentCatalog.findBySymbol("^DJI") ?: DefaultInstrumentCatalog.all().first(),
    val timeframe: Timeframe = Timeframe.D1,
    val chartType: ChartType = ChartType.CANDLESTICK,
    val scaleMode: PriceScaleMode = PriceScaleMode.LINEAR,
    val isAutoScale: Boolean = true,
    val candles: List<Candle> = emptyList(),
    val isLoading: Boolean = true,
    val compareSymbol: String? = null,
    val compareCandles: List<Candle> = emptyList(),
    val indicators: List<IndicatorConfig> = listOf(
        IndicatorConfig("ema_20", IndicatorType.EMA, period = 20, colorHex = 0xFF2962FF),
        IndicatorConfig("ema_50", IndicatorType.EMA, period = 50, colorHex = 0xFFFF9800)
    ),
    val activeScriptIds: Set<Long> = emptySet(),
    val computedIndicators: List<ComputedIndicator> = emptyList(),
    val activeDrawingTool: DrawingType? = null,
    val pendingDrawingPoints: List<DrawingPoint> = emptyList(),
    val selectedDrawingId: String? = null,
    val drawingColorHex: Long = 0xFF2962FF,
    val drawingStrokeWidthDp: Float = 2f,
    val drawingIsDashed: Boolean = false,
    val canUndoDrawing: Boolean = false,
    val canRedoDrawing: Boolean = false,
    val crosshairIndex: Int? = null,
    val isReplayMode: Boolean = false,
    val replayBarCount: Int = 0,
    val isReplayPlaying: Boolean = false,
    val technicalRating: TechnicalRating = TechnicalRating(0f, "Neutral", 0, 1, 0, "Neutral", "Neutral"),
    val performanceStats: PerformanceStats = PerformanceStats(),
    val seasonals: List<SeasonalYearSeries> = emptyList(),
    val statusBanner: String? = null
)

data class SearchUiState(
    val query: String = "",
    val selectedAssetClass: AssetClass? = null,
    val sortBy: SearchSortBy = SearchSortBy.RELEVANCE,
    val results: List<InstrumentQuote> = DefaultInstrumentCatalog.all(),
    val isSearching: Boolean = false
)

class MainViewModel(
    private val repo: MarketRepository,
    private val prefs: PreferencesStore
) : ViewModel() {
    private val json = Json { ignoreUnknownKeys = true; prettyPrint = true }

    val settings: StateFlow<UserSettings> = prefs.settings.stateIn(
        viewModelScope, SharingStarted.Eagerly, UserSettings()
    )

    val watchlists: StateFlow<List<WatchlistEntity>> = repo.watchlists.stateIn(
        viewModelScope, SharingStarted.Eagerly, emptyList()
    )

    val favoriteSymbols: StateFlow<Set<String>> = repo.allFavoriteSymbols.stateIn(
        viewModelScope, SharingStarted.Eagerly, emptySet()
    )

    val layouts: StateFlow<List<ChartLayoutEntity>> = repo.layouts.stateIn(
        viewModelScope, SharingStarted.Eagerly, emptyList()
    )

    val scripts: StateFlow<List<CustomScriptEntity>> = repo.scripts.stateIn(
        viewModelScope, SharingStarted.Eagerly, emptyList()
    )

    private val _activeTab = MutableStateFlow(AppTab.WATCHLIST)
    val activeTab: StateFlow<AppTab> = _activeTab.asStateFlow()

    private val _isChartFullScreen = MutableStateFlow(false)
    val isChartFullScreen: StateFlow<Boolean> = _isChartFullScreen.asStateFlow()

    private val _activeWatchlistId = MutableStateFlow(1L)
    val activeWatchlistId: StateFlow<Long> = _activeWatchlistId.asStateFlow()

    private val _flaggedOnly = MutableStateFlow(false)
    val flaggedOnly: StateFlow<Boolean> = _flaggedOnly.asStateFlow()

    private val _watchlistItems = MutableStateFlow<List<WatchlistItemEntity>>(emptyList())
    val watchlistItems: StateFlow<List<WatchlistItemEntity>> = _watchlistItems.asStateFlow()

    private val _quotesMap = MutableStateFlow<Map<String, InstrumentQuote>>(
        DefaultInstrumentCatalog.all().associateBy { it.symbol }
    )
    val quotesMap: StateFlow<Map<String, InstrumentQuote>> = _quotesMap.asStateFlow()

    private val _news = MutableStateFlow<List<NewsArticle>>(emptyList())
    val news: StateFlow<List<NewsArticle>> = _news.asStateFlow()

    private val _chartState = MutableStateFlow(ChartUiState())
    val chartState: StateFlow<ChartUiState> = _chartState.asStateFlow()

    private val _drawings = MutableStateFlow<List<ChartDrawing>>(emptyList())
    val drawings: StateFlow<List<ChartDrawing>> = _drawings.asStateFlow()

    private val _symbolNote = MutableStateFlow("")
    val symbolNote: StateFlow<String> = _symbolNote.asStateFlow()

    private val _searchState = MutableStateFlow(SearchUiState())
    val searchState: StateFlow<SearchUiState> = _searchState.asStateFlow()

    private val _fxRates = MutableStateFlow<Map<String, Double>>(CurrencyConverter.defaultUsdRates)
    val fxRates: StateFlow<Map<String, Double>> = _fxRates.asStateFlow()

    private val undoDrawingStack = ArrayDeque<ChartDrawing>()
    private val redoDrawingStack = ArrayDeque<ChartDrawing>()
    private var chartLoadJob: Job? = null
    private var indicatorJob: Job? = null
    private var drawingObserveJob: Job? = null
    private var noteObserveJob: Job? = null
    private var searchJob: Job? = null
    private var replayJob: Job? = null
    private var rawSearchResults: List<InstrumentQuote> = DefaultInstrumentCatalog.all()
    private var lastIndicatorComputeMs: Long = 0L
    private val pendingLiveTicks = ConcurrentHashMap<String, com.hyperchart.dev.domain.model.LiveTick>()
    private var chartDirtyWhileHidden = false

    init {
        viewModelScope.launch(Dispatchers.IO) {
            repo.ensureSeedData(BuiltInScripts.all)
            val initial = prefs.settings.first()
            _activeWatchlistId.value = initial.activeWatchlistId
            _chartState.update {
                it.copy(
                    timeframe = initial.defaultTimeframe,
                    chartType = initial.defaultChartType,
                    scaleMode = initial.defaultScaleMode,
                    isAutoScale = initial.autoScale,
                    drawingStrokeWidthDp = initial.defaultDrawingWidthDp
                )
            }
            repo.liveStreamer.setEnabled(initial.liveStreamingEnabled)
            openSymbol(initial.lastActiveSymbol, openFullScreen = false)
            refreshNews()
            launch { _fxRates.value = repo.fetchUsdFxRates() }
        }

        // Observe watchlist items whenever activeWatchlistId changes
        viewModelScope.launch(Dispatchers.IO) {
            combine(_activeWatchlistId, watchlists) { id, lists ->
                lists.firstOrNull { it.id == id }?.id ?: lists.firstOrNull()?.id ?: 1L
            }.collectLatest { resolvedId ->
                repo.observeWatchlistItems(resolvedId).collectLatest { items ->
                    _watchlistItems.value = items
                    val syms = items.map { it.symbol }
                    if (syms.isNotEmpty()) {
                        repo.liveStreamer.subscribeSymbols(syms + _chartState.value.symbol)
                        val cached = repo.loadCachedQuotes(syms)
                        if (cached.isNotEmpty()) _quotesMap.update { it + cached }
                        repo.refreshQuotesProgressive(syms) { batch ->
                            _quotesMap.update { it + batch }
                        }
                    }
                }
            }
        }

        // Buffer incoming WebSocket ticks lock-free so high-frequency streams never flood Compose snapshots
        viewModelScope.launch(Dispatchers.Default) {
            repo.liveStreamer.ticks.collect { tick ->
                pendingLiveTicks[tick.symbol] = tick
            }
        }

        // Flush coalesced live ticks smoothly every 280ms off the main thread
        viewModelScope.launch(Dispatchers.Default) {
            while (true) {
                delay(280L)
                if (pendingLiveTicks.isEmpty()) continue
                val drained = HashMap<String, com.hyperchart.dev.domain.model.LiveTick>(pendingLiveTicks.size)
                val keys = pendingLiveTicks.keys.toList()
                for (k in keys) {
                    pendingLiveTicks.remove(k)?.let { drained[k] = it }
                }
                if (drained.isEmpty()) continue

                _quotesMap.update { curMap ->
                    val next = HashMap(curMap)
                    var changed = false
                    for ((sym, tick) in drained) {
                        val cur = next[sym] ?: DefaultInstrumentCatalog.findBySymbol(sym) ?: continue
                        if (cur.price != tick.price) {
                            next[sym] = cur.copy(
                                price = tick.price,
                                change = if (tick.change != 0.0) tick.change else cur.change,
                                changePercent = if (tick.changePercent != 0.0) tick.changePercent else cur.changePercent,
                                volume = if (tick.volume > 0L) tick.volume else cur.volume
                            )
                            changed = true
                        }
                    }
                    if (changed) next else curMap
                }

                // Only spend CPU updating candles & indicators when the chart screen is actually visible
                val cs = _chartState.value
                val chartTick = drained[cs.symbol] ?: drained.entries.firstOrNull { it.key.equals(cs.symbol, true) }?.value
                if (chartTick != null && cs.candles.isNotEmpty() && !cs.isReplayMode) {
                    val last = cs.candles.last()
                    val updatedLast = last.copy(
                        close = chartTick.price,
                        high = maxOf(last.high, chartTick.price),
                        low = minOf(last.low, chartTick.price)
                    )
                    val mut = ArrayList<Candle>(cs.candles.size)
                    for (i in 0 until cs.candles.lastIndex) mut.add(cs.candles[i])
                    mut.add(updatedLast)
                    _chartState.update {
                        it.copy(
                            candles = mut,
                            quote = it.quote.copy(
                                price = chartTick.price,
                                change = if (chartTick.change != 0.0) chartTick.change else it.quote.change,
                                changePercent = if (chartTick.changePercent != 0.0) chartTick.changePercent else it.quote.changePercent
                            )
                        )
                    }
                    if (_isChartFullScreen.value) {
                        recomputeIndicatorsAsync(mut)
                    } else {
                        chartDirtyWhileHidden = true
                    }
                }
            }
        }

        // Binance 24/7 live crypto kline candles (conflated when hidden)
        viewModelScope.launch(Dispatchers.Default) {
            repo.liveStreamer.cryptoCandles.collect { (sym, candle) ->
                val cs = _chartState.value
                if (sym.equals(cs.symbol, ignoreCase = true) && cs.candles.isNotEmpty() && !cs.isReplayMode) {
                    val last = cs.candles.last()
                    val next = if (candle.timeMs == last.timeMs) {
                        val mut = ArrayList<Candle>(cs.candles.size)
                        for (i in 0 until cs.candles.lastIndex) mut.add(cs.candles[i])
                        mut.add(candle)
                        mut
                    } else if (candle.timeMs > last.timeMs) {
                        (cs.candles + candle).takeLast(500)
                    } else cs.candles
                    _chartState.update {
                        it.copy(candles = next, quote = it.quote.copy(price = candle.close))
                    }
                    if (_isChartFullScreen.value) {
                        recomputeIndicatorsAsync(next)
                    } else {
                        chartDirtyWhileHidden = true
                    }
                }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _activeTab.value = tab
        _isChartFullScreen.value = false
    }

    fun setChartFullScreen(fullScreen: Boolean) {
        _isChartFullScreen.value = fullScreen
        if (fullScreen && chartDirtyWhileHidden) {
            chartDirtyWhileHidden = false
            recomputeIndicatorsAsync(activeCandles(), immediate = true)
        }
    }

    fun openSymbol(symbol: String, openFullScreen: Boolean = true) {
        if (openFullScreen) _isChartFullScreen.value = true
        val fallbackQuote = _quotesMap.value[symbol]
            ?: DefaultInstrumentCatalog.findBySymbol(symbol)
            ?: InstrumentQuote(symbol, symbol.removePrefix("^"), symbol, AssetClass.STOCKS)

        _chartState.update {
            it.copy(
                symbol = symbol,
                quote = fallbackQuote,
                isLoading = true,
                crosshairIndex = null,
                isReplayMode = false,
                isReplayPlaying = false,
                pendingDrawingPoints = emptyList()
            )
        }
        viewModelScope.launch { prefs.setLastActiveSymbol(symbol) }

        // Observe drawings & local note for this symbol
        drawingObserveJob?.cancel()
        drawingObserveJob = viewModelScope.launch {
            repo.observeDrawings(symbol).collectLatest { _drawings.value = it }
        }
        noteObserveJob?.cancel()
        noteObserveJob = viewModelScope.launch {
            repo.observeNote(symbol).collectLatest { _symbolNote.value = it }
        }

        loadChartSeries(symbol, _chartState.value.timeframe)
        loadSymbolAnalytics(symbol)
    }

    fun setTimeframe(tf: Timeframe) {
        if (_chartState.value.timeframe == tf) return
        _chartState.update { it.copy(timeframe = tf, isLoading = true, crosshairIndex = null) }
        loadChartSeries(_chartState.value.symbol, tf)
    }

    fun setChartType(type: ChartType) {
        _chartState.update { it.copy(chartType = type) }
    }

    fun setScaleMode(mode: PriceScaleMode) {
        _chartState.update { it.copy(scaleMode = mode) }
    }

    fun setAutoScale(enabled: Boolean) {
        _chartState.update { it.copy(isAutoScale = enabled) }
        viewModelScope.launch { prefs.setAutoScale(enabled) }
    }

    fun toggleAutoScale() {
        val next = !_chartState.value.isAutoScale
        setAutoScale(next)
        flashBanner(if (next) "Auto resize enabled" else "Auto resize disabled (free pan)")
    }

    private fun loadChartSeries(symbol: String, timeframe: Timeframe) {
        chartLoadJob?.cancel()
        chartLoadJob = viewModelScope.launch {
            // Instant 0ms local cache render before network completes
            repo.loadCachedChartOnly(symbol, timeframe)?.let { cached ->
                val rating = IndicatorEngine.computeTechnicalRating(cached.candles)
                _chartState.update {
                    it.copy(
                        candles = cached.candles,
                        quote = cached.quote ?: it.quote,
                        isLoading = false,
                        technicalRating = rating,
                        replayBarCount = cached.candles.size
                    )
                }
                recomputeIndicatorsAsync(cached.candles, immediate = true)
            }

            val result = repo.loadChartData(symbol, timeframe)
            val quote = result.quote ?: _chartState.value.quote
            _quotesMap.update { it + (symbol to quote) }
            val rating = IndicatorEngine.computeTechnicalRating(result.candles)
            _chartState.update {
                it.copy(
                    candles = result.candles,
                    quote = quote,
                    isLoading = false,
                    technicalRating = rating,
                    replayBarCount = result.candles.size
                )
            }
            recomputeIndicatorsAsync(result.candles, immediate = true)
            repo.liveStreamer.subscribeCryptoChart(symbol, timeframe)
            repo.liveStreamer.subscribeSymbols(_watchlistItems.value.map { it.symbol } + symbol)
        }
    }

    private fun loadSymbolAnalytics(symbol: String) {
        viewModelScope.launch {
            val (perf, seasonals) = repo.fetchPerformanceAndSeasonals(symbol)
            _chartState.update { it.copy(performanceStats = perf, seasonals = seasonals) }
        }
    }

    private fun recomputeIndicatorsAsync(candles: List<Candle>, immediate: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!immediate && now - lastIndicatorComputeMs < 140L) return
        lastIndicatorComputeMs = now
        val state = _chartState.value
        val activeConfigs = state.indicators.filter { it.isVisible }
        val activeScripts = scripts.value.filter { it.id in state.activeScriptIds }
        indicatorJob?.cancel()
        indicatorJob = viewModelScope.launch(Dispatchers.Default) {
            val out = ArrayList<ComputedIndicator>(activeConfigs.size + activeScripts.size)
            activeConfigs.forEach { cfg -> out += IndicatorEngine.compute(candles, cfg) }
            activeScripts.forEach { sc ->
                PineLiteEngine.evaluate("script_${sc.id}", sc.code, candles).computed?.let { out += it }
            }
            _chartState.update { it.copy(computedIndicators = out) }
        }
    }

    // --- Indicators & Scripts ---
    fun addIndicator(type: IndicatorType, period: Int = type.defaultPeriod, colorHex: Long = type.defaultColorHex) {
        val cfg = IndicatorConfig(
            id = "${type.name.lowercase()}_${UUID.randomUUID().toString().take(6)}",
            type = type,
            period = period,
            colorHex = colorHex
        )
        _chartState.update { it.copy(indicators = it.indicators + cfg) }
        recomputeIndicatorsAsync(activeCandles())
    }

    fun updateIndicator(updated: IndicatorConfig) {
        _chartState.update { st ->
            st.copy(indicators = st.indicators.map { if (it.id == updated.id) updated else it })
        }
        recomputeIndicatorsAsync(activeCandles())
    }

    fun removeIndicator(id: String) {
        _chartState.update { st -> st.copy(indicators = st.indicators.filterNot { it.id == id }) }
        recomputeIndicatorsAsync(activeCandles())
    }

    fun toggleScriptOnChart(scriptId: Long) {
        _chartState.update { st ->
            val next = if (scriptId in st.activeScriptIds) st.activeScriptIds - scriptId else st.activeScriptIds + scriptId
            st.copy(activeScriptIds = next)
        }
        recomputeIndicatorsAsync(activeCandles())
    }

    fun saveCustomScript(id: Long = 0, name: String, description: String, code: String): String? {
        val test = PineLiteEngine.evaluate("validate", code, _chartState.value.candles.ifEmpty {
            listOf(Candle(1L, 100.0, 102.0, 99.0, 101.0, 1000.0), Candle(2L, 101.0, 103.0, 100.0, 102.0, 1200.0))
        })
        if (test.error != null) return test.error
        viewModelScope.launch {
            val savedId = repo.saveScript(
                CustomScriptEntity(
                    id = id,
                    name = name.trim().ifEmpty { "My Script" },
                    description = description.trim().ifEmpty { "Custom PineLite script" },
                    code = code,
                    isOverlay = test.computed?.isOverlay ?: true,
                    isBuiltIn = false
                )
            )
            _chartState.update { it.copy(activeScriptIds = it.activeScriptIds + savedId) }
            recomputeIndicatorsAsync(activeCandles())
        }
        return null
    }

    fun deleteCustomScript(id: Long) {
        viewModelScope.launch {
            repo.deleteScript(id)
            _chartState.update { it.copy(activeScriptIds = it.activeScriptIds - id) }
            recomputeIndicatorsAsync(activeCandles())
        }
    }

    // --- Compare Symbol ---
    fun setCompareSymbol(symbol: String?) {
        if (symbol == null) {
            _chartState.update { it.copy(compareSymbol = null, compareCandles = emptyList()) }
            return
        }
        viewModelScope.launch {
            val res = repo.loadChartData(symbol, _chartState.value.timeframe)
            _chartState.update { it.copy(compareSymbol = symbol, compareCandles = res.candles) }
        }
    }

    // --- Bar Replay ---
    fun toggleBarReplay() {
        val st = _chartState.value
        if (st.isReplayMode) {
            replayJob?.cancel()
            _chartState.update { it.copy(isReplayMode = false, isReplayPlaying = false, replayBarCount = it.candles.size) }
            recomputeIndicatorsAsync(st.candles)
        } else if (st.candles.size > 30) {
            val startBars = (st.candles.size * 0.65).toInt().coerceAtLeast(20)
            _chartState.update { it.copy(isReplayMode = true, isReplayPlaying = false, replayBarCount = startBars) }
            recomputeIndicatorsAsync(st.candles.take(startBars))
        }
    }

    fun stepReplayForward() {
        val st = _chartState.value
        if (!st.isReplayMode) return
        val next = (st.replayBarCount + 1).coerceAtMost(st.candles.size)
        _chartState.update { it.copy(replayBarCount = next, isReplayPlaying = if (next >= st.candles.size) false else it.isReplayPlaying) }
        recomputeIndicatorsAsync(st.candles.take(next))
    }

    fun toggleReplayPlayPause() {
        val st = _chartState.value
        if (!st.isReplayMode) return
        val nextPlay = !st.isReplayPlaying
        _chartState.update { it.copy(isReplayPlaying = nextPlay) }
        replayJob?.cancel()
        if (nextPlay) {
            replayJob = viewModelScope.launch {
                while (_chartState.value.isReplayMode && _chartState.value.isReplayPlaying) {
                    delay(450L)
                    stepReplayForward()
                    if (_chartState.value.replayBarCount >= _chartState.value.candles.size) break
                }
            }
        }
    }

    fun activeCandles(): List<Candle> {
        val st = _chartState.value
        return if (st.isReplayMode) st.candles.take(st.replayBarCount.coerceIn(1, st.candles.size)) else st.candles
    }

    // --- Drawing Tools & Interactive Toolbar ---
    fun armDrawingTool(tool: DrawingType?) {
        _chartState.update { it.copy(activeDrawingTool = tool, pendingDrawingPoints = emptyList()) }
    }

    fun onChartDrawingTap(point: DrawingPoint, textLabel: String = "Note") {
        val st = _chartState.value
        val tool = st.activeDrawingTool ?: return
        val nextPts = st.pendingDrawingPoints + point
        if (nextPts.size >= tool.requiredPoints) {
            val defaultColor = when (tool) {
                DrawingType.ARROW_UP, DrawingType.LONG_POSITION -> 0xFF089981
                DrawingType.ARROW_DOWN, DrawingType.SHORT_POSITION -> 0xFFF23645
                else -> st.drawingColorHex
            }
            val drawing = ChartDrawing(
                id = UUID.randomUUID().toString(),
                symbol = st.symbol,
                type = tool,
                points = nextPts,
                colorHex = defaultColor,
                strokeWidthDp = st.drawingStrokeWidthDp,
                isDashed = st.drawingIsDashed,
                label = if (tool == DrawingType.TEXT_LABEL) textLabel else ""
            )
            viewModelScope.launch { repo.saveDrawing(drawing) }
            undoDrawingStack.addLast(drawing)
            redoDrawingStack.clear()
            val keepTool = settings.value.keepDrawingToolActive
            _chartState.update {
                it.copy(
                    activeDrawingTool = if (keepTool) tool else null,
                    pendingDrawingPoints = emptyList(),
                    selectedDrawingId = drawing.id,
                    canUndoDrawing = true,
                    canRedoDrawing = false
                )
            }
        } else {
            _chartState.update { it.copy(pendingDrawingPoints = nextPts) }
        }
    }

    fun undoLastDrawing() {
        val last = undoDrawingStack.removeLastOrNull() ?: _drawings.value.lastOrNull() ?: return
        redoDrawingStack.addLast(last)
        viewModelScope.launch { repo.deleteDrawing(last.id) }
        _chartState.update {
            it.copy(
                selectedDrawingId = if (it.selectedDrawingId == last.id) null else it.selectedDrawingId,
                canUndoDrawing = undoDrawingStack.isNotEmpty() || _drawings.value.size > 1,
                canRedoDrawing = redoDrawingStack.isNotEmpty()
            )
        }
    }

    fun redoLastDrawing() {
        val restored = redoDrawingStack.removeLastOrNull() ?: return
        undoDrawingStack.addLast(restored)
        viewModelScope.launch { repo.saveDrawing(restored) }
        _chartState.update {
            it.copy(
                selectedDrawingId = restored.id,
                canUndoDrawing = true,
                canRedoDrawing = redoDrawingStack.isNotEmpty()
            )
        }
    }

    fun updateDrawingColor(colorHex: Long) {
        _chartState.update { it.copy(drawingColorHex = colorHex) }
        val selId = _chartState.value.selectedDrawingId ?: return
        val existing = _drawings.value.firstOrNull { it.id == selId } ?: return
        if (!existing.isLocked) {
            viewModelScope.launch { repo.saveDrawing(existing.copy(colorHex = colorHex)) }
        }
    }

    fun updateDrawingThickness(strokeWidthDp: Float) {
        _chartState.update { it.copy(drawingStrokeWidthDp = strokeWidthDp) }
        val selId = _chartState.value.selectedDrawingId ?: return
        val existing = _drawings.value.firstOrNull { it.id == selId } ?: return
        if (!existing.isLocked) {
            viewModelScope.launch { repo.saveDrawing(existing.copy(strokeWidthDp = strokeWidthDp)) }
        }
    }

    fun toggleDrawingDashed() {
        val next = !_chartState.value.drawingIsDashed
        _chartState.update { it.copy(drawingIsDashed = next) }
        val selId = _chartState.value.selectedDrawingId ?: return
        val existing = _drawings.value.firstOrNull { it.id == selId } ?: return
        if (!existing.isLocked) {
            viewModelScope.launch { repo.saveDrawing(existing.copy(isDashed = next)) }
        }
    }

    fun toggleSelectedDrawingLocked() {
        val selId = _chartState.value.selectedDrawingId ?: return
        val existing = _drawings.value.firstOrNull { it.id == selId } ?: return
        viewModelScope.launch { repo.saveDrawing(existing.copy(isLocked = !existing.isLocked)) }
    }

    fun deleteSelectedDrawing() {
        val selId = _chartState.value.selectedDrawingId ?: return
        val existing = _drawings.value.firstOrNull { it.id == selId }
        if (existing != null) redoDrawingStack.addLast(existing)
        viewModelScope.launch { repo.deleteDrawing(selId) }
        _chartState.update {
            it.copy(
                selectedDrawingId = null,
                canRedoDrawing = redoDrawingStack.isNotEmpty()
            )
        }
    }

    fun deleteDrawing(id: String) {
        viewModelScope.launch { repo.deleteDrawing(id) }
    }

    fun toggleDrawingVisibility(drawing: ChartDrawing) {
        viewModelScope.launch { repo.saveDrawing(drawing.copy(isVisible = !drawing.isVisible)) }
    }

    fun clearAllDrawings() {
        undoDrawingStack.clear()
        redoDrawingStack.clear()
        viewModelScope.launch { repo.clearDrawings(_chartState.value.symbol) }
        _chartState.update { it.copy(selectedDrawingId = null, canUndoDrawing = false, canRedoDrawing = false) }
    }

    /**
     * Commits a direct drag-to-draw or handle/body drag edit on an existing drawing.
     */
    fun commitDirectDrawing(points: List<DrawingPoint>, textLabel: String = "Note") {
        val st = _chartState.value
        val tool = st.activeDrawingTool ?: return
        val defaultColor = when (tool) {
            DrawingType.ARROW_UP, DrawingType.LONG_POSITION -> 0xFF089981
            DrawingType.ARROW_DOWN, DrawingType.SHORT_POSITION -> 0xFFF23645
            else -> st.drawingColorHex
        }
        val drawing = ChartDrawing(
            id = UUID.randomUUID().toString(),
            symbol = st.symbol,
            type = tool,
            points = points,
            colorHex = defaultColor,
            strokeWidthDp = st.drawingStrokeWidthDp,
            isDashed = st.drawingIsDashed,
            label = if (tool == DrawingType.TEXT_LABEL) textLabel else ""
        )
        viewModelScope.launch { repo.saveDrawing(drawing) }
        undoDrawingStack.addLast(drawing)
        redoDrawingStack.clear()
        val keepTool = settings.value.keepDrawingToolActive
        _chartState.update {
            it.copy(
                activeDrawingTool = if (keepTool) tool else null,
                pendingDrawingPoints = emptyList(),
                selectedDrawingId = drawing.id,
                canUndoDrawing = true,
                canRedoDrawing = false
            )
        }
    }

    fun updateDrawingPoints(drawingId: String, newPoints: List<DrawingPoint>) {
        val existing = _drawings.value.firstOrNull { it.id == drawingId } ?: return
        if (existing.isLocked) return
        val updated = existing.copy(points = newPoints)
        _drawings.update { list -> list.map { if (it.id == drawingId) updated else it } }
        viewModelScope.launch { repo.saveDrawing(updated) }
    }

    fun selectDrawing(id: String?) {
        val existing = id?.let { target -> _drawings.value.firstOrNull { it.id == target } }
        _chartState.update {
            it.copy(
                selectedDrawingId = id,
                drawingColorHex = existing?.colorHex ?: it.drawingColorHex,
                drawingStrokeWidthDp = existing?.strokeWidthDp ?: it.drawingStrokeWidthDp,
                drawingIsDashed = existing?.isDashed ?: it.drawingIsDashed
            )
        }
    }

    fun setCrosshairIndex(idx: Int?) {
        _chartState.update { it.copy(crosshairIndex = idx) }
    }

    // --- Watchlist & Search ---
    fun selectWatchlist(id: Long) {
        _activeWatchlistId.value = id
        viewModelScope.launch { prefs.setActiveWatchlistId(id) }
    }

    fun createWatchlist(name: String) {
        viewModelScope.launch {
            val id = repo.createWatchlist(name)
            selectWatchlist(id)
        }
    }

    fun toggleFlaggedOnly() {
        _flaggedOnly.value = !_flaggedOnly.value
    }

    fun toggleWatchlistItemFlag(itemId: Long) {
        viewModelScope.launch { repo.toggleFlag(itemId) }
    }

    fun toggleFavorite(quote: InstrumentQuote) {
        val listId = _activeWatchlistId.value
        val exists = quote.symbol in favoriteSymbols.value
        viewModelScope.launch {
            if (exists) repo.removeFromWatchlist(listId, quote.symbol)
            else repo.addToWatchlist(listId, quote)
        }
    }

    fun removeFromActiveWatchlist(symbol: String) {
        viewModelScope.launch { repo.removeFromWatchlist(_activeWatchlistId.value, symbol) }
    }

    fun updateSearchQuery(query: String) {
        _searchState.update { it.copy(query = query, isSearching = query.isNotBlank()) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            if (query.isNotBlank()) delay(260L)
            rawSearchResults = repo.search(query)
            applySearchFilters()
            _searchState.update { it.copy(isSearching = false) }
        }
    }

    fun setSearchAssetClass(assetClass: AssetClass?) {
        _searchState.update { it.copy(selectedAssetClass = assetClass) }
        applySearchFilters()
    }

    fun setSearchSort(sortBy: SearchSortBy) {
        _searchState.update { it.copy(sortBy = sortBy) }
        applySearchFilters()
    }

    private fun applySearchFilters() {
        val st = _searchState.value
        val enriched = rawSearchResults.map { item -> _quotesMap.value[item.symbol] ?: item }
        val filtered = DefaultInstrumentCatalog.filterAndSort(enriched, st.selectedAssetClass, st.sortBy)
        _searchState.update { it.copy(results = filtered) }
    }

    // --- Layouts & Notes ---
    fun saveCurrentLayout(name: String) {
        val st = _chartState.value
        viewModelScope.launch {
            repo.saveLayout(
                ChartLayoutEntity(
                    name = name.trim().ifEmpty { "${st.quote.displaySymbol} ${st.timeframe.label}" },
                    symbol = st.symbol,
                    timeframe = st.timeframe.name,
                    chartType = st.chartType.name,
                    scaleMode = st.scaleMode.name,
                    indicatorsJson = json.encodeToString(st.indicators),
                    scriptIdsJson = json.encodeToString(st.activeScriptIds.toList()),
                    compareSymbol = st.compareSymbol
                )
            )
            flashBanner("Layout saved locally")
        }
    }

    fun loadLayout(layout: ChartLayoutEntity) {
        val tf = runCatching { Timeframe.valueOf(layout.timeframe) }.getOrDefault(Timeframe.D1)
        val ct = runCatching { ChartType.valueOf(layout.chartType) }.getOrDefault(ChartType.CANDLESTICK)
        val sm = runCatching { PriceScaleMode.valueOf(layout.scaleMode) }.getOrDefault(PriceScaleMode.LINEAR)
        val inds = runCatching { json.decodeFromString<List<IndicatorConfig>>(layout.indicatorsJson) }.getOrDefault(emptyList())
        val sIds = runCatching { json.decodeFromString<List<Long>>(layout.scriptIdsJson).toSet() }.getOrDefault(emptySet())
        _chartState.update {
            it.copy(
                timeframe = tf,
                chartType = ct,
                scaleMode = sm,
                indicators = inds,
                activeScriptIds = sIds
            )
        }
        openSymbol(layout.symbol, openFullScreen = true)
        setCompareSymbol(layout.compareSymbol)
        flashBanner("Loaded layout: ${layout.name}")
    }

    fun deleteLayout(id: Long) {
        viewModelScope.launch { repo.deleteLayout(id) }
    }

    fun exportCurrentLayoutJson(): String {
        val st = _chartState.value
        return json.encodeToString(
            mapOf(
                "app" to "HyperChart",
                "symbol" to st.symbol,
                "timeframe" to st.timeframe.name,
                "chartType" to st.chartType.name,
                "scaleMode" to st.scaleMode.name,
                "indicators" to json.encodeToString(st.indicators)
            )
        )
    }

    fun saveSymbolNote(note: String) {
        viewModelScope.launch { repo.saveNote(_chartState.value.symbol, note) }
    }

    fun refreshNews(query: String = "stock market finance") {
        viewModelScope.launch {
            val fetched = repo.fetchNews(query)
            if (fetched.isNotEmpty()) _news.value = fetched
        }
    }

    // --- Settings ---
    fun setThemeMode(mode: ThemeMode) = viewModelScope.launch { prefs.setThemeMode(mode) }
    fun setCandlePalette(palette: CandlePalette) = viewModelScope.launch { prefs.setCandlePalette(palette) }
    fun setDisplayCurrency(currency: DisplayCurrency) = viewModelScope.launch {
        prefs.setDisplayCurrency(currency)
        flashBanner("Currency: ${if (currency == DisplayCurrency.NATIVE) "Native" else "${currency.code} (${currency.symbol.trim()})"}")
    }
    fun setCompactWatchlist(compact: Boolean) = viewModelScope.launch { prefs.setCompactWatchlist(compact) }
    fun setHapticsEnabled(enabled: Boolean) = viewModelScope.launch { prefs.setHapticsEnabled(enabled) }
    fun setDefaultTimeframe(tf: Timeframe) = viewModelScope.launch {
        prefs.setDefaultTimeframe(tf)
        setTimeframe(tf)
    }
    fun setDefaultChartType(ct: ChartType) = viewModelScope.launch {
        prefs.setDefaultChartType(ct)
        setChartType(ct)
    }
    fun setDefaultScaleMode(sm: PriceScaleMode) = viewModelScope.launch {
        prefs.setDefaultScaleMode(sm)
        setScaleMode(sm)
    }
    fun setGridMode(mode: GridMode) = viewModelScope.launch { prefs.setGridMode(mode) }
    fun setShowGrid(show: Boolean) = viewModelScope.launch { prefs.setShowGrid(show) }
    fun setShowVolume(show: Boolean) = viewModelScope.launch { prefs.setShowVolume(show) }
    fun setShowLivePriceLine(show: Boolean) = viewModelScope.launch { prefs.setShowLivePriceLine(show) }
    fun setShowCountdown(show: Boolean) = viewModelScope.launch { prefs.setShowCountdown(show) }
    fun setShowHighLowLabels(show: Boolean) = viewModelScope.launch { prefs.setShowHighLowLabels(show) }
    fun setShowIndicatorLegend(show: Boolean) = viewModelScope.launch { prefs.setShowIndicatorLegend(show) }
    fun setCrosshairMagnet(magnet: Boolean) = viewModelScope.launch { prefs.setCrosshairMagnet(magnet) }
    fun setRightMarginBars(bars: Int) = viewModelScope.launch { prefs.setRightMarginBars(bars) }
    fun setKeepDrawingToolActive(keep: Boolean) = viewModelScope.launch { prefs.setKeepDrawingToolActive(keep) }
    fun setDefaultDrawingWidthDp(width: Float) = viewModelScope.launch {
        prefs.setDefaultDrawingWidthDp(width)
        _chartState.update { it.copy(drawingStrokeWidthDp = width) }
    }
    fun setLiveStreaming(enabled: Boolean) = viewModelScope.launch {
        prefs.setLiveStreaming(enabled)
        repo.liveStreamer.setEnabled(enabled)
    }
    fun setAutoRefreshSeconds(sec: Int) = viewModelScope.launch { prefs.setAutoRefreshSeconds(sec) }
    fun exportFullBackupJson(): String = json.encodeToString(
        mapOf(
            "app" to "HyperChart Local Backup",
            "activeSymbol" to _chartState.value.symbol,
            "watchlists" to watchlists.value.map { it.name }.joinToString(","),
            "watchlistSymbols" to _watchlistItems.value.map { it.symbol }.joinToString(","),
            "savedLayoutsCount" to layouts.value.size.toString(),
            "customScriptsCount" to scripts.value.count { !it.isBuiltIn }.toString()
        )
    )
    fun resetDefaults() = viewModelScope.launch {
        prefs.setThemeMode(ThemeMode.DARK)
        prefs.setCandlePalette(CandlePalette.TRADINGVIEW)
        prefs.setDisplayCurrency(DisplayCurrency.NATIVE)
        prefs.setAutoScale(true)
        _chartState.update { it.copy(isAutoScale = true) }
        prefs.setGridMode(GridMode.BOTH)
        prefs.setShowVolume(true)
        prefs.setShowLivePriceLine(true)
        prefs.setShowCountdown(true)
        prefs.setShowHighLowLabels(true)
        prefs.setShowIndicatorLegend(true)
        prefs.setCrosshairMagnet(true)
        prefs.setRightMarginBars(6)
        prefs.setKeepDrawingToolActive(false)
        prefs.setDefaultDrawingWidthDp(2f)
        flashBanner("Preferences reset to defaults")
    }
    fun clearCache() = viewModelScope.launch {
        repo.clearCaches()
        flashBanner("Local market cache cleared")
    }

    private fun flashBanner(msg: String) {
        _chartState.update { it.copy(statusBanner = msg) }
        viewModelScope.launch {
            delay(2_200L)
            _chartState.update { if (it.statusBanner == msg) it.copy(statusBanner = null) else it }
        }
    }

    override fun onCleared() {
        repo.liveStreamer.stopAll()
        super.onCleared()
    }
}
