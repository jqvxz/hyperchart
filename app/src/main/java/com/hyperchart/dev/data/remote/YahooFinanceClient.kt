package com.hyperchart.dev.data.remote

import com.hyperchart.dev.domain.model.AssetClass
import com.hyperchart.dev.domain.model.Candle
import com.hyperchart.dev.domain.model.InstrumentQuote
import com.hyperchart.dev.domain.model.NewsArticle
import com.hyperchart.dev.domain.model.Timeframe
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class ChartFetchResult(
    val candles: List<Candle>,
    val quote: InstrumentQuote?
)

class YahooFinanceClient(private val client: OkHttpClient) {
    private val json = Json { ignoreUnknownKeys = true }
    private val hosts = listOf("query1.finance.yahoo.com", "query2.finance.yahoo.com")

    private data class CacheEntry<T>(val value: T, val expiresAtMs: Long)
    private val chartCache = ConcurrentHashMap<String, CacheEntry<ChartFetchResult>>()
    private val quoteCache = ConcurrentHashMap<String, CacheEntry<InstrumentQuote>>()
    private val dailyCache = ConcurrentHashMap<String, CacheEntry<List<Candle>>>()
    private val newsCache = ConcurrentHashMap<String, CacheEntry<List<NewsArticle>>>()

    fun clearMemoryCaches() {
        chartCache.clear()
        quoteCache.clear()
        dailyCache.clear()
        newsCache.clear()
    }

    suspend fun fetchChart(symbol: String, timeframe: Timeframe): ChartFetchResult = withContext(Dispatchers.IO) {
        val cacheKey = "${symbol}_${timeframe.name}"
        val now = System.currentTimeMillis()
        chartCache[cacheKey]?.takeIf { it.expiresAtMs > now }?.let { return@withContext it.value }
        // For supported crypto pairs, try Binance Vision first for ultra-clean 24/7 candles
        LiveTickStreamer.toBinancePair(symbol)?.let { pair ->
            val binanceCandles = fetchBinanceKlines(pair, timeframe)
            if (binanceCandles.isNotEmpty()) {
                val last = binanceCandles.last()
                val first = binanceCandles.first()
                val prevClose = if (binanceCandles.size >= 2) binanceCandles[binanceCandles.size - 2].close else first.open
                val change = last.close - prevClose
                val pct = if (prevClose != 0.0) (change / prevClose) * 100.0 else 0.0
                val quote = InstrumentQuote(
                    symbol = symbol,
                    displaySymbol = symbol.substringBefore("-"),
                    name = DefaultInstrumentCatalog.findBySymbol(symbol)?.name ?: "$symbol Crypto",
                    assetClass = AssetClass.CRYPTO,
                    exchange = "BINANCE",
                    currency = "USD",
                    price = last.close,
                    change = change,
                    changePercent = pct,
                    volume = last.volume.toLong(),
                    badgeText = symbol.substringBefore("-").take(3),
                    badgeColorHex = DefaultInstrumentCatalog.badgeColorFor(symbol, AssetClass.CRYPTO),
                    sparkline = binanceCandles.takeLast(32).map { it.close }
                )
                val res = ChartFetchResult(binanceCandles, quote)
                chartCache[cacheKey] = CacheEntry(res, now + 15_000L)
                return@withContext res
            }
        }

        val encoded = URLEncoder.encode(symbol, "UTF-8")
        for (host in hosts) {
            val url = "https://$host/v8/finance/chart/$encoded" +
                "?interval=${timeframe.yahooInterval}&range=${timeframe.yahooRange}&includePrePost=true&events=div%7Csplit"
            val body = executeGet(url) ?: continue
            val parsed = parseYahooChartResponse(symbol, timeframe, body)
            if (parsed.candles.isNotEmpty() || parsed.quote != null) {
                chartCache[cacheKey] = CacheEntry(parsed, now + 20_000L)
                return@withContext parsed
            }
        }
        ChartFetchResult(emptyList(), null)
    }

    suspend fun fetchDailyHistory(symbol: String, range: String = "3y"): List<Candle> = withContext(Dispatchers.IO) {
        val key = "${symbol}_$range"
        val now = System.currentTimeMillis()
        dailyCache[key]?.takeIf { it.expiresAtMs > now }?.let { return@withContext it.value }
        val encoded = URLEncoder.encode(symbol, "UTF-8")
        for (host in hosts) {
            val url = "https://$host/v8/finance/chart/$encoded?interval=1d&range=$range"
            val body = executeGet(url) ?: continue
            val parsed = parseYahooChartResponse(symbol, Timeframe.D1, body)
            if (parsed.candles.isNotEmpty()) {
                dailyCache[key] = CacheEntry(parsed.candles, now + 180_000L)
                return@withContext parsed.candles
            }
        }
        emptyList()
    }

    suspend fun fetchQuoteSummary(symbol: String): InstrumentQuote? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        quoteCache[symbol]?.takeIf { it.expiresAtMs > now }?.let { return@withContext it.value }
        val encoded = URLEncoder.encode(symbol, "UTF-8")
        for (host in hosts) {
            val url = "https://$host/v8/finance/chart/$encoded?interval=15m&range=1d&includePrePost=true"
            val body = executeGet(url) ?: continue
            val parsed = parseYahooChartResponse(symbol, Timeframe.M15, body)
            if (parsed.quote != null) {
                quoteCache[symbol] = CacheEntry(parsed.quote, now + 15_000L)
                return@withContext parsed.quote
            }
        }
        null
    }

    /**
     * Fetches live USD-based FX conversion rates (units of currency per 1 USD).
     */
    suspend fun fetchUsdFxRates(): Map<String, Double> = withContext(Dispatchers.IO) {
        val rates = com.hyperchart.dev.domain.model.CurrencyConverter.defaultUsdRates.toMutableMap()
        val pairs = listOf(
            "EURUSD=X" to ("EUR" to true),
            "GBPUSD=X" to ("GBP" to true),
            "AUDUSD=X" to ("AUD" to true),
            "USDCHF=X" to ("CHF" to false),
            "USDJPY=X" to ("JPY" to false),
            "USDCAD=X" to ("CAD" to false)
        )
        for ((sym, meta) in pairs) {
            val (code, invert) = meta
            val q = fetchQuoteSummary(sym)
            val p = q?.price ?: continue
            if (p > 0.0) {
                rates[code] = if (invert) 1.0 / p else p
            }
        }
        rates
    }

    /**
     * Searches by Symbol, Company Name, ISIN, or CUSIP using Yahoo Finance v1 search.
     */
    suspend fun searchInstruments(query: String): List<InstrumentQuote> = withContext(Dispatchers.IO) {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@withContext DefaultInstrumentCatalog.all()

        val encoded = URLEncoder.encode(trimmed, "UTF-8")
        val remoteResults = mutableListOf<InstrumentQuote>()
        for (host in hosts) {
            val url = "https://$host/v1/finance/search?q=$encoded&quotesCount=25&newsCount=0&enableFuzzyQuery=true"
            val body = executeGet(url) ?: continue
            runCatching {
                val root = json.parseToJsonElement(body).jsonObject
                val quotes = root["quotes"]?.jsonArray ?: JsonArray(emptyList())
                for (el in quotes) {
                    val obj = el.jsonObject
                    val sym = obj["symbol"]?.jsonPrimitive?.contentOrNull ?: continue
                    val shortName = obj["shortname"]?.jsonPrimitive?.contentOrNull
                        ?: obj["longname"]?.jsonPrimitive?.contentOrNull ?: sym
                    val quoteType = obj["quoteType"]?.jsonPrimitive?.contentOrNull ?: "EQUITY"
                    val exch = obj["exchDisp"]?.jsonPrimitive?.contentOrNull
                        ?: obj["exchange"]?.jsonPrimitive?.contentOrNull ?: ""
                    val assetClass = mapQuoteType(quoteType, sym)
                    val catalogHit = DefaultInstrumentCatalog.findBySymbol(sym)
                    remoteResults += InstrumentQuote(
                        symbol = sym,
                        displaySymbol = catalogHit?.displaySymbol ?: cleanDisplaySymbol(sym),
                        name = shortName,
                        assetClass = assetClass,
                        exchange = exch,
                        isin = catalogHit?.isin,
                        cusip = catalogHit?.cusip,
                        price = catalogHit?.price ?: 0.0,
                        change = catalogHit?.change ?: 0.0,
                        changePercent = catalogHit?.changePercent ?: 0.0,
                        volume = catalogHit?.volume ?: 0L,
                        marketCap = catalogHit?.marketCap ?: 0L,
                        badgeText = catalogHit?.badgeText ?: makeBadgeText(sym),
                        badgeColorHex = DefaultInstrumentCatalog.badgeColorFor(sym, assetClass)
                    )
                }
            }
            if (remoteResults.isNotEmpty()) break
        }

        // Merge with local ISIN/CUSIP/symbol catalog matches so ISIN/CUSIP queries always resolve
        val localMatches = DefaultInstrumentCatalog.searchLocal(trimmed)
        val merged = LinkedHashMap<String, InstrumentQuote>()
        for (item in localMatches) merged[item.symbol] = item
        for (item in remoteResults) {
            if (!merged.containsKey(item.symbol)) merged[item.symbol] = item
        }
        merged.values.toList()
    }

    suspend fun fetchNews(query: String = "stock market finance"): List<NewsArticle> = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        newsCache[query]?.takeIf { it.expiresAtMs > now }?.let { return@withContext it.value }
        val articles = mutableListOf<NewsArticle>()
        val encoded = URLEncoder.encode(query, "UTF-8")
        for (host in hosts) {
            val url = "https://$host/v1/finance/search?q=$encoded&quotesCount=0&newsCount=20"
            val body = executeGet(url) ?: continue
            runCatching {
                val root = json.parseToJsonElement(body).jsonObject
                val news = root["news"]?.jsonArray ?: JsonArray(emptyList())
                for (el in news) {
                    val obj = el.jsonObject
                    val title = obj["title"]?.jsonPrimitive?.contentOrNull ?: continue
                    val publisher = obj["publisher"]?.jsonPrimitive?.contentOrNull ?: "Market News"
                    val link = obj["link"]?.jsonPrimitive?.contentOrNull ?: ""
                    val uuid = obj["uuid"]?.jsonPrimitive?.contentOrNull ?: title.hashCode().toString()
                    val pubTimeSec = obj["providerPublishTime"]?.jsonPrimitive?.longOrNull
                        ?: (System.currentTimeMillis() / 1000L)
                    val tickers = obj["relatedTickers"]?.jsonArray
                        ?.mapNotNull { it.jsonPrimitive.contentOrNull }
                        ?: emptyList()
                    val primaryTicker = tickers.firstOrNull() ?: publisher
                    articles += NewsArticle(
                        id = uuid,
                        title = title,
                        publisher = publisher,
                        link = link,
                        publishedAtMs = pubTimeSec * 1000L,
                        relatedSymbols = tickers,
                        badgeText = primaryTicker.replace("^", "").take(2).uppercase(Locale.US),
                        badgeColorHex = DefaultInstrumentCatalog.badgeColorFor(primaryTicker, AssetClass.STOCKS)
                    )
                }
            }
            if (articles.isNotEmpty()) break
        }
        if (articles.isEmpty()) {
            articles += fetchRssFallbackNews()
        }
        if (articles.isNotEmpty()) {
            newsCache[query] = CacheEntry(articles, now + 180_000L)
        }
        articles
    }

    private fun fetchBinanceKlines(pair: String, timeframe: Timeframe): List<Candle> {
        val url = "https://data-api.binance.vision/api/v3/klines?symbol=$pair&interval=${timeframe.binanceInterval}&limit=300"
        val body = executeGet(url) ?: return emptyList()
        return runCatching {
            val arr = json.parseToJsonElement(body).jsonArray
            arr.mapNotNull { row ->
                val items = row.jsonArray
                if (items.size < 6) return@mapNotNull null
                val t = items[0].jsonPrimitive.longOrNull ?: return@mapNotNull null
                val o = items[1].jsonPrimitive.doubleOrNull ?: return@mapNotNull null
                val h = items[2].jsonPrimitive.doubleOrNull ?: return@mapNotNull null
                val l = items[3].jsonPrimitive.doubleOrNull ?: return@mapNotNull null
                val c = items[4].jsonPrimitive.doubleOrNull ?: return@mapNotNull null
                val v = items[5].jsonPrimitive.doubleOrNull ?: 0.0
                Candle(t, o, h, l, c, v)
            }
        }.getOrDefault(emptyList())
    }

    private fun parseYahooChartResponse(symbol: String, timeframe: Timeframe, body: String): ChartFetchResult {
        return runCatching {
            val root = json.parseToJsonElement(body).jsonObject
            val result = root["chart"]?.jsonObject
                ?.get("result")?.jsonArray
                ?.firstOrNull()?.jsonObject ?: return ChartFetchResult(emptyList(), null)

            val meta = result["meta"]?.jsonObject ?: JsonObject(emptyMap())
            val timestamps = result["timestamp"]?.jsonArray ?: JsonArray(emptyList())
            val quoteObj = result["indicators"]?.jsonObject
                ?.get("quote")?.jsonArray
                ?.firstOrNull()?.jsonObject

            val opens = quoteObj?.get("open")?.jsonArray
            val highs = quoteObj?.get("high")?.jsonArray
            val lows = quoteObj?.get("low")?.jsonArray
            val closes = quoteObj?.get("close")?.jsonArray
            val volumes = quoteObj?.get("volume")?.jsonArray

            val rawCandles = ArrayList<Candle>(timestamps.size)
            for (i in 0 until timestamps.size) {
                val tsSec = timestamps[i].jsonPrimitive.longOrNull ?: continue
                val o = opens?.getOrNull(i)?.jsonPrimitive?.doubleOrNull ?: continue
                val h = highs?.getOrNull(i)?.jsonPrimitive?.doubleOrNull ?: continue
                val l = lows?.getOrNull(i)?.jsonPrimitive?.doubleOrNull ?: continue
                val c = closes?.getOrNull(i)?.jsonPrimitive?.doubleOrNull ?: continue
                val v = volumes?.getOrNull(i)?.jsonPrimitive?.doubleOrNull ?: 0.0
                if (o > 0 && h > 0 && l > 0 && c > 0) {
                    rawCandles += Candle(tsSec * 1000L, o, h, l, c, v)
                }
            }

            val candles = if (timeframe == Timeframe.H4) resampleTo4H(rawCandles) else rawCandles

            val regularPrice = meta["regularMarketPrice"]?.jsonPrimitive?.doubleOrNull
                ?: candles.lastOrNull()?.close ?: 0.0
            val prevClose = meta["chartPreviousClose"]?.jsonPrimitive?.doubleOrNull
                ?: meta["previousClose"]?.jsonPrimitive?.doubleOrNull
                ?: candles.firstOrNull()?.open ?: regularPrice
            val change = regularPrice - prevClose
            val changePct = if (prevClose != 0.0) (change / prevClose) * 100.0 else 0.0
            val volume = meta["regularMarketVolume"]?.jsonPrimitive?.longOrNull
                ?: candles.lastOrNull()?.volume?.toLong() ?: 0L
            val currency = meta["currency"]?.jsonPrimitive?.contentOrNull ?: "USD"
            val exchange = meta["exchangeName"]?.jsonPrimitive?.contentOrNull ?: ""
            val longName = meta["longName"]?.jsonPrimitive?.contentOrNull
                ?: meta["shortName"]?.jsonPrimitive?.contentOrNull
                ?: DefaultInstrumentCatalog.findBySymbol(symbol)?.name ?: symbol
            val instrumentType = meta["instrumentType"]?.jsonPrimitive?.contentOrNull ?: "EQUITY"
            val assetClass = mapQuoteType(instrumentType, symbol)
            val catalogHit = DefaultInstrumentCatalog.findBySymbol(symbol)

            val quote = InstrumentQuote(
                symbol = symbol,
                displaySymbol = catalogHit?.displaySymbol ?: cleanDisplaySymbol(symbol),
                name = longName,
                assetClass = assetClass,
                exchange = exchange,
                currency = currency,
                price = regularPrice,
                change = change,
                changePercent = changePct,
                volume = volume,
                marketCap = catalogHit?.marketCap ?: 0L,
                high52w = meta["fiftyTwoWeekHigh"]?.jsonPrimitive?.doubleOrNull,
                low52w = meta["fiftyTwoWeekLow"]?.jsonPrimitive?.doubleOrNull,
                isin = catalogHit?.isin,
                cusip = catalogHit?.cusip,
                badgeText = catalogHit?.badgeText ?: makeBadgeText(symbol),
                badgeColorHex = DefaultInstrumentCatalog.badgeColorFor(symbol, assetClass),
                sparkline = candles.takeLast(30).map { it.close },
                isDelayed = assetClass == AssetClass.INDICES || assetClass == AssetClass.FUTURES
            )
            ChartFetchResult(candles, quote)
        }.getOrElse { ChartFetchResult(emptyList(), null) }
    }

    private fun resampleTo4H(hourly: List<Candle>): List<Candle> {
        if (hourly.isEmpty()) return emptyList()
        val bucketMs = 4 * 3_600_000L
        return hourly.groupBy { it.timeMs / bucketMs }
            .toSortedMap()
            .values
            .map { group ->
                Candle(
                    timeMs = group.first().timeMs,
                    open = group.first().open,
                    high = group.maxOf { it.high },
                    low = group.minOf { it.low },
                    close = group.last().close,
                    volume = group.sumOf { it.volume }
                )
            }
    }

    private fun fetchRssFallbackNews(): List<NewsArticle> {
        val rssUrls = listOf(
            "https://search.cnbc.com/rs/search/combinedcms/view.xml?partnerId=wrss01&id=10000664" to "CNBC",
            "https://feeds.marketwatch.com/marketwatch/topstories/" to "MarketWatch"
        )
        val out = mutableListOf<NewsArticle>()
        val itemRegex = Regex("<item>(.*?)</item>", RegexOption.DOT_MATCHES_ALL)
        val titleRegex = Regex("<title><!\\[CDATA\\[(.*?)\\]\\]></title>|<title>(.*?)</title>", RegexOption.DOT_MATCHES_ALL)
        val linkRegex = Regex("<link>(.*?)</link>")

        for ((url, publisher) in rssUrls) {
            val xml = executeGet(url) ?: continue
            itemRegex.findAll(xml).take(8).forEachIndexed { idx, match ->
                val block = match.groupValues[1]
                val titleMatch = titleRegex.find(block)
                val title = (titleMatch?.groupValues?.get(1)?.ifBlank { titleMatch.groupValues[2] } ?: "").trim()
                val link = linkRegex.find(block)?.groupValues?.get(1)?.trim() ?: ""
                if (title.isNotBlank()) {
                    out += NewsArticle(
                        id = "${publisher}_$idx",
                        title = title,
                        publisher = publisher,
                        link = link,
                        publishedAtMs = System.currentTimeMillis() - idx * 900_000L,
                        badgeText = publisher.take(2).uppercase(Locale.US),
                        badgeColorHex = 0xFF2962FF
                    )
                }
            }
            if (out.size >= 10) break
        }
        return out
    }

    private fun executeGet(url: String): String? = runCatching {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", LiveTickStreamer.USER_AGENT)
            .header("Accept", "application/json,text/xml,*/*")
            .build()
        client.newCall(request).execute().use { resp ->
            if (resp.isSuccessful) resp.body?.string() else null
        }
    }.getOrNull()

    companion object {
        fun mapQuoteType(quoteType: String, symbol: String): AssetClass = when (quoteType.uppercase(Locale.US)) {
            "INDEX" -> AssetClass.INDICES
            "ETF" -> AssetClass.ETFS
            "MUTUALFUND" -> AssetClass.FUNDS
            "CRYPTOCURRENCY" -> AssetClass.CRYPTO
            "CURRENCY" -> AssetClass.FOREX
            "FUTURE" -> AssetClass.FUTURES
            else -> when {
                symbol.startsWith("^") -> AssetClass.INDICES
                symbol.endsWith("=X") -> AssetClass.FOREX
                symbol.endsWith("=F") -> AssetClass.FUTURES
                symbol.endsWith("-USD") || symbol.endsWith("-USDT") -> AssetClass.CRYPTO
                else -> AssetClass.STOCKS
            }
        }

        fun cleanDisplaySymbol(symbol: String): String = when (symbol) {
            "^DJI" -> "DJI"
            "^GSPC" -> "SPX"
            "^NDX" -> "NDQ"
            "^IXIC" -> "IXIC"
            "^VIX" -> "VIX"
            "^RUT" -> "RUT"
            "DX-Y.NYB" -> "DXY"
            else -> symbol.removePrefix("^").removeSuffix("=X")
        }

        fun makeBadgeText(symbol: String): String = when (symbol) {
            "^DJI" -> "30"
            "^GSPC" -> "500"
            "^NDX" -> "100"
            "^RUT" -> "2000"
            "DX-Y.NYB" -> "$"
            else -> cleanDisplaySymbol(symbol).take(3).uppercase(Locale.US)
        }
    }
}
