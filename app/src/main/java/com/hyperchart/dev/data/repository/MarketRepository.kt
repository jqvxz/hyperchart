package com.hyperchart.dev.data.repository

import com.hyperchart.dev.data.local.AppDatabase
import com.hyperchart.dev.data.local.CachedCandleEntity
import com.hyperchart.dev.data.local.CachedQuoteEntity
import com.hyperchart.dev.data.local.ChartLayoutEntity
import com.hyperchart.dev.data.local.CustomScriptEntity
import com.hyperchart.dev.data.local.DrawingEntity
import com.hyperchart.dev.data.local.SymbolNoteEntity
import com.hyperchart.dev.data.local.WatchlistEntity
import com.hyperchart.dev.data.local.WatchlistItemEntity
import com.hyperchart.dev.data.remote.ChartFetchResult
import com.hyperchart.dev.data.remote.DefaultInstrumentCatalog
import com.hyperchart.dev.data.remote.LiveTickStreamer
import com.hyperchart.dev.data.remote.YahooFinanceClient
import com.hyperchart.dev.domain.model.AssetClass
import com.hyperchart.dev.domain.model.Candle
import com.hyperchart.dev.domain.model.ChartDrawing
import com.hyperchart.dev.domain.model.DrawingPoint
import com.hyperchart.dev.domain.model.DrawingType
import com.hyperchart.dev.domain.model.InstrumentQuote
import com.hyperchart.dev.domain.model.NewsArticle
import com.hyperchart.dev.domain.model.PerformanceStats
import com.hyperchart.dev.domain.model.SeasonalYearSeries
import com.hyperchart.dev.domain.model.Timeframe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.ZoneId
import kotlin.math.cos
import kotlin.math.sin

class MarketRepository(
    private val db: AppDatabase,
    private val yahooClient: YahooFinanceClient,
    val liveStreamer: LiveTickStreamer
) {
    private val json = Json { ignoreUnknownKeys = true }

    val watchlists: Flow<List<WatchlistEntity>> = db.watchlistDao().observeWatchlists()
    val allFavoriteSymbols: Flow<Set<String>> = db.watchlistDao().observeAllFavoriteSymbols().map { it.toSet() }
    val layouts: Flow<List<ChartLayoutEntity>> = db.layoutDao().observeLayouts()
    val scripts: Flow<List<CustomScriptEntity>> = db.scriptDao().observeScripts()

    fun observeWatchlistItems(watchlistId: Long): Flow<List<WatchlistItemEntity>> =
        db.watchlistDao().observeItems(watchlistId)

    fun observeDrawings(symbol: String): Flow<List<ChartDrawing>> =
        db.drawingDao().observeDrawings(symbol).map { list ->
            list.mapNotNull { entity ->
                runCatching {
                    ChartDrawing(
                        id = entity.id,
                        symbol = entity.symbol,
                        type = DrawingType.valueOf(entity.type),
                        points = json.decodeFromString<List<DrawingPoint>>(entity.pointsJson),
                        colorHex = entity.colorHex,
                        strokeWidthDp = entity.strokeWidthDp,
                        isDashed = entity.isDashed,
                        label = entity.label,
                        isLocked = entity.isLocked,
                        isVisible = entity.isVisible
                    )
                }.getOrNull()
            }
        }

    fun observeNote(symbol: String): Flow<String> =
        db.noteDao().observeNote(symbol).map { it?.note ?: "" }

    suspend fun saveNote(symbol: String, note: String) {
        db.noteDao().upsertNote(SymbolNoteEntity(symbol, note))
    }

    suspend fun ensureSeedData(builtInScripts: List<CustomScriptEntity>) = withContext(Dispatchers.IO) {
        if (db.watchlistDao().getWatchlistsOnce().isEmpty()) {
            val mainId = db.watchlistDao().insertWatchlist(WatchlistEntity(name = "Watchlist"))
            val defaults = listOf(
                "^DJI", "DX-Y.NYB", "^NDX", "^GSPC", "^VIX",
                "AAPL", "NFLX", "TSLA", "NVDA", "SPY", "QQQ", "VFIAX",
                "BTC-USD", "ETH-USD", "EURUSD=X", "GBPUSD=X", "ES=F", "GC=F"
            )
            defaults.forEachIndexed { idx, sym ->
                val item = DefaultInstrumentCatalog.findBySymbol(sym) ?: return@forEachIndexed
                db.watchlistDao().upsertItem(
                    WatchlistItemEntity(
                        watchlistId = mainId,
                        symbol = item.symbol,
                        displaySymbol = item.displaySymbol,
                        name = item.name,
                        assetClass = item.assetClass.name,
                        exchange = item.exchange,
                        badgeText = item.badgeText,
                        badgeColorHex = item.badgeColorHex,
                        sortOrder = idx
                    )
                )
            }
        }
        if (db.scriptDao().countScripts() == 0) {
            builtInScripts.forEach { db.scriptDao().upsertScript(it) }
        }
    }

    suspend fun createWatchlist(name: String): Long =
        db.watchlistDao().insertWatchlist(WatchlistEntity(name = name.trim().ifEmpty { "My List" }))

    suspend fun deleteWatchlist(id: Long) = db.watchlistDao().deleteWatchlist(id)

    suspend fun addToWatchlist(watchlistId: Long, quote: InstrumentQuote) {
        db.watchlistDao().upsertItem(
            WatchlistItemEntity(
                watchlistId = watchlistId,
                symbol = quote.symbol,
                displaySymbol = quote.displaySymbol,
                name = quote.name,
                assetClass = quote.assetClass.name,
                exchange = quote.exchange,
                badgeText = quote.badgeText,
                badgeColorHex = quote.badgeColorHex
            )
        )
    }

    suspend fun removeFromWatchlist(watchlistId: Long, symbol: String) {
        db.watchlistDao().removeItem(watchlistId, symbol)
    }

    suspend fun toggleFlag(itemId: Long) {
        db.watchlistDao().toggleFlag(itemId)
    }

    suspend fun saveDrawing(drawing: ChartDrawing) {
        db.drawingDao().upsertDrawing(
            DrawingEntity(
                id = drawing.id,
                symbol = drawing.symbol,
                type = drawing.type.name,
                pointsJson = json.encodeToString(drawing.points),
                colorHex = drawing.colorHex,
                strokeWidthDp = drawing.strokeWidthDp,
                isDashed = drawing.isDashed,
                label = drawing.label,
                isLocked = drawing.isLocked,
                isVisible = drawing.isVisible
            )
        )
    }

    suspend fun deleteDrawing(id: String) = db.drawingDao().deleteDrawing(id)

    suspend fun clearDrawings(symbol: String) = db.drawingDao().clearDrawingsForSymbol(symbol)

    suspend fun saveLayout(layout: ChartLayoutEntity): Long = db.layoutDao().upsertLayout(layout)

    suspend fun deleteLayout(id: Long) = db.layoutDao().deleteLayout(id)

    suspend fun saveScript(script: CustomScriptEntity): Long = db.scriptDao().upsertScript(script)

    suspend fun deleteScript(id: Long) = db.scriptDao().deleteCustomScript(id)

    suspend fun loadChartData(symbol: String, timeframe: Timeframe): ChartFetchResult = withContext(Dispatchers.IO) {
        val remote = yahooClient.fetchChart(symbol, timeframe)
        if (remote.candles.isNotEmpty()) {
            runCatching {
                db.cacheDao().putCandles(
                    CachedCandleEntity(
                        symbol = symbol,
                        timeframe = timeframe.name,
                        candlesJson = json.encodeToString(remote.candles.takeLast(500))
                    )
                )
                remote.quote?.let { q ->
                    db.cacheDao().putQuotes(listOf(CachedQuoteEntity(q.symbol, json.encodeToString(q))))
                }
            }
            return@withContext remote
        }

        // Offline / rate-limit fallback: cached candles first, then deterministic local series
        val cached = db.cacheDao().getCandles(symbol, timeframe.name)
        val cachedCandles = cached?.let {
            runCatching { json.decodeFromString<List<Candle>>(it.candlesJson) }.getOrNull()
        }
        val quote = DefaultInstrumentCatalog.findBySymbol(symbol)
            ?: InstrumentQuote(symbol, YahooFinanceClient.cleanDisplaySymbol(symbol), symbol, AssetClass.STOCKS, price = 100.0)

        if (!cachedCandles.isNullOrEmpty()) {
            ChartFetchResult(cachedCandles, quote)
        } else {
            ChartFetchResult(generateFallbackCandles(symbol, timeframe, quote.price.takeIf { it > 0 } ?: 100.0), quote)
        }
    }

    suspend fun refreshQuotes(symbols: List<String>): Map<String, InstrumentQuote> = withContext(Dispatchers.IO) {
        val result = mutableMapOf<String, InstrumentQuote>()
        // Load cached quotes immediately
        db.cacheDao().getQuotes(symbols).forEach { entity ->
            runCatching { json.decodeFromString<InstrumentQuote>(entity.json) }.getOrNull()?.let {
                result[it.symbol] = it
            }
        }
        // Fetch live quotes concurrently (bounded batches)
        val liveQuotes = coroutineScope {
            symbols.distinct().take(24).map { sym ->
                async { yahooClient.fetchQuoteSummary(sym) }
            }.awaitAll().filterNotNull()
        }
        if (liveQuotes.isNotEmpty()) {
            liveQuotes.forEach { result[it.symbol] = it }
            runCatching {
                db.cacheDao().putQuotes(liveQuotes.map { CachedQuoteEntity(it.symbol, json.encodeToString(it)) })
            }
        }
        result
    }

    suspend fun search(query: String): List<InstrumentQuote> = yahooClient.searchInstruments(query)

    suspend fun fetchNews(query: String = "stock market finance"): List<NewsArticle> = yahooClient.fetchNews(query)

    suspend fun fetchUsdFxRates(): Map<String, Double> = yahooClient.fetchUsdFxRates()

    suspend fun fetchPerformanceAndSeasonals(symbol: String): Pair<PerformanceStats, List<SeasonalYearSeries>> =
        withContext(Dispatchers.IO) {
            val daily = yahooClient.fetchDailyHistory(symbol, "3y").ifEmpty {
                generateFallbackCandles(symbol, Timeframe.D1, DefaultInstrumentCatalog.findBySymbol(symbol)?.price ?: 150.0, count = 750)
            }
            if (daily.size < 10) return@withContext PerformanceStats() to emptyList()
            val latest = daily.last().close
            fun pctAgo(barsAgo: Int): Double? {
                val idx = (daily.size - 1 - barsAgo).coerceAtLeast(0)
                val base = daily[idx].close
                return if (base > 0.0) ((latest - base) / base) * 100.0 else null
            }

            val zone = ZoneId.systemDefault()
            val currentYear = Instant.ofEpochMilli(daily.last().timeMs).atZone(zone).year
            val firstOfYear = daily.firstOrNull { Instant.ofEpochMilli(it.timeMs).atZone(zone).year == currentYear }
            val ytd = firstOfYear?.let { if (it.open > 0) ((latest - it.open) / it.open) * 100.0 else null }

            val perf = PerformanceStats(
                w1 = pctAgo(5),
                m1 = pctAgo(21),
                m3 = pctAgo(63),
                m6 = pctAgo(126),
                ytd = ytd,
                y1 = pctAgo(252)
            )

            val yearColors = listOf(0xFF2962FF, 0xFF089981, 0xFFFF9800)
            val byYear = daily.groupBy { Instant.ofEpochMilli(it.timeMs).atZone(zone).year }
            val years = byYear.keys.sortedDescending().take(3)
            val seasonals = years.mapIndexed { idx, year ->
                val list = byYear[year].orEmpty()
                val base = list.firstOrNull()?.open?.takeIf { it > 0 } ?: 1.0
                val pts = list.map { c ->
                    val doy = Instant.ofEpochMilli(c.timeMs).atZone(zone).dayOfYear
                    doy to ((c.close - base) / base) * 100.0
                }
                SeasonalYearSeries(year, yearColors[idx % yearColors.size], pts)
            }
            perf to seasonals
        }

    suspend fun loadCachedChartOnly(symbol: String, timeframe: Timeframe): ChartFetchResult? = withContext(Dispatchers.IO) {
        val cached = db.cacheDao().getCandles(symbol, timeframe.name) ?: return@withContext null
        val candles = runCatching { json.decodeFromString<List<Candle>>(cached.candlesJson) }.getOrNull()
            ?.takeIf { it.isNotEmpty() } ?: return@withContext null
        val quote = db.cacheDao().getQuotes(listOf(symbol)).firstOrNull()?.let {
            runCatching { json.decodeFromString<InstrumentQuote>(it.json) }.getOrNull()
        } ?: DefaultInstrumentCatalog.findBySymbol(symbol)
        ChartFetchResult(candles, quote)
    }

    suspend fun loadCachedQuotes(symbols: List<String>): Map<String, InstrumentQuote> = withContext(Dispatchers.IO) {
        val result = mutableMapOf<String, InstrumentQuote>()
        db.cacheDao().getQuotes(symbols).forEach { entity ->
            runCatching { json.decodeFromString<InstrumentQuote>(entity.json) }.getOrNull()?.let {
                result[it.symbol] = it
            }
        }
        result
    }

    suspend fun refreshQuotesProgressive(
        symbols: List<String>,
        onBatchReady: (Map<String, InstrumentQuote>) -> Unit
    ) = withContext(Dispatchers.IO) {
        val distinct = symbols.distinct().take(24)
        // Fetch in fast parallel chunks of 6 so UI updates immediately instead of waiting for all 24
        distinct.chunked(6).forEach { chunk ->
            val liveQuotes = coroutineScope {
                chunk.map { sym -> async { yahooClient.fetchQuoteSummary(sym) } }.awaitAll().filterNotNull()
            }
            if (liveQuotes.isNotEmpty()) {
                onBatchReady(liveQuotes.associateBy { it.symbol })
                runCatching {
                    db.cacheDao().putQuotes(liveQuotes.map { CachedQuoteEntity(it.symbol, json.encodeToString(it)) })
                }
            }
        }
    }

    suspend fun clearCaches() = withContext(Dispatchers.IO) {
        yahooClient.clearMemoryCaches()
        db.cacheDao().clearCandleCache()
        db.cacheDao().clearQuoteCache()
    }

    /**
     * Generates deterministic offline candles anchored around the instrument's reference price
     * when the device has no network connection.
     */
    private fun generateFallbackCandles(
        symbol: String,
        timeframe: Timeframe,
        anchorPrice: Double,
        count: Int = 220
    ): List<Candle> {
        val now = System.currentTimeMillis()
        val seed = symbol.hashCode().toDouble()
        val out = ArrayList<Candle>(count)
        var price = anchorPrice * 0.88
        for (i in 0 until count) {
            val t = now - (count - 1 - i) * timeframe.durationMs
            val wave = sin((i + seed) * 0.11) * 0.009 + cos((i * 0.27) + seed) * 0.006
            val drift = 0.00055
            val open = price
            val close = (open * (1.0 + wave + drift)).coerceAtLeast(0.01)
            val spread = kotlin.math.abs(close - open) + open * 0.004
            val high = maxOf(open, close) + spread * 0.55
            val low = (minOf(open, close) - spread * 0.55).coerceAtLeast(0.01)
            val vol = (1_000_000.0 * (1.0 + kotlin.math.abs(sin(i * 0.4 + seed)) * 2.5))
            out += Candle(t, open, high, low, close, vol)
            price = close
        }
        return out
    }
}
