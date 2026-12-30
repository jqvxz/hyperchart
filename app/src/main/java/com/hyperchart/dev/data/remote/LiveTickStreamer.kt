package com.hyperchart.dev.data.remote

import com.hyperchart.dev.domain.model.Candle
import com.hyperchart.dev.domain.model.LiveTick
import com.hyperchart.dev.domain.model.Timeframe
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.concurrent.TimeUnit

class LiveTickStreamer(
    private val client: OkHttpClient,
    private val scope: CoroutineScope
) {
    private val json = Json { ignoreUnknownKeys = true }

    private val _ticks = MutableSharedFlow<LiveTick>(extraBufferCapacity = 128)
    val ticks: SharedFlow<LiveTick> = _ticks.asSharedFlow()

    private val _cryptoCandles = MutableSharedFlow<Pair<String, Candle>>(extraBufferCapacity = 64)
    val cryptoCandles: SharedFlow<Pair<String, Candle>> = _cryptoCandles.asSharedFlow()

    private var yahooWs: WebSocket? = null
    private var binanceWs: WebSocket? = null
    private var subscribedSymbols: Set<String> = emptySet()
    private var activeCryptoSymbol: String? = null
    private var activeCryptoTimeframe: Timeframe = Timeframe.D1
    private var yahooReconnectJob: Job? = null
    private var binanceReconnectJob: Job? = null
    private var isEnabled: Boolean = true

    fun setEnabled(enabled: Boolean) {
        isEnabled = enabled
        if (!enabled) {
            stopAll()
        } else {
            if (subscribedSymbols.isNotEmpty()) connectYahoo(subscribedSymbols)
            activeCryptoSymbol?.let { connectBinanceKline(it, activeCryptoTimeframe) }
        }
    }

    fun subscribeSymbols(symbols: Collection<String>) {
        val cleaned = symbols.filter { it.isNotBlank() }.toSet()
        if (cleaned == subscribedSymbols && yahooWs != null) return
        subscribedSymbols = cleaned
        if (!isEnabled || cleaned.isEmpty()) return
        connectYahoo(cleaned)
    }

    fun subscribeCryptoChart(symbol: String, timeframe: Timeframe) {
        val pair = toBinancePair(symbol)
        if (pair == null) {
            closeBinance()
            activeCryptoSymbol = null
            return
        }
        if (activeCryptoSymbol == symbol && activeCryptoTimeframe == timeframe && binanceWs != null) return
        activeCryptoSymbol = symbol
        activeCryptoTimeframe = timeframe
        if (!isEnabled) return
        connectBinanceKline(symbol, timeframe)
    }

    private fun connectYahoo(symbols: Set<String>) {
        yahooReconnectJob?.cancel()
        yahooWs?.close(1000, "Resubscribe")
        val request = Request.Builder()
            .url("wss://streamer.finance.yahoo.com/?version=2")
            .header("User-Agent", USER_AGENT)
            .build()

        val wsClient = client.newBuilder()
            .pingInterval(20, TimeUnit.SECONDS)
            .build()

        yahooWs = wsClient.newWebSocket(request, object : WebSocketListener() {
            override fun onOpen(webSocket: WebSocket, response: Response) {
                val list = symbols.joinToString(",") { "\"$it\"" }
                webSocket.send("{\"subscribe\":[$list]}")
            }

            override fun onMessage(webSocket: WebSocket, text: String) {
                YahooPricingProtoDecoder.decodeBase64(text)?.let { tick ->
                    _ticks.tryEmit(tick)
                }
            }

            override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                YahooPricingProtoDecoder.decode(bytes.toByteArray())?.let { tick ->
                    _ticks.tryEmit(tick)
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                scheduleYahooReconnect()
            }

            override fun onClosed(webSocket: WebSocket, code: Int, reason: String) {
                if (code != 1000) scheduleYahooReconnect()
            }
        })
    }

    private fun scheduleYahooReconnect() {
        if (!isEnabled || subscribedSymbols.isEmpty()) return
        yahooReconnectJob?.cancel()
        yahooReconnectJob = scope.launch(Dispatchers.IO) {
            delay(5_000L)
            if (isEnabled && subscribedSymbols.isNotEmpty()) {
                connectYahoo(subscribedSymbols)
            }
        }
    }

    private fun connectBinanceKline(symbol: String, timeframe: Timeframe) {
        val pair = toBinancePair(symbol) ?: return
        binanceReconnectJob?.cancel()
        binanceWs?.close(1000, "Switch stream")
        val stream = "${pair.lowercase()}@kline_${timeframe.binanceInterval}"
        val request = Request.Builder()
            .url("wss://data-stream.binance.vision/ws/$stream")
            .build()

        binanceWs = client.newWebSocket(request, object : WebSocketListener() {
            override fun onMessage(webSocket: WebSocket, text: String) {
                runCatching {
                    val root = json.parseToJsonElement(text).jsonObject
                    val k = root["k"]?.jsonObject ?: return
                    val openTime = k["t"]?.jsonPrimitive?.longOrNull ?: return
                    val open = k["o"]?.jsonPrimitive?.doubleOrNull ?: return
                    val high = k["h"]?.jsonPrimitive?.doubleOrNull ?: return
                    val low = k["l"]?.jsonPrimitive?.doubleOrNull ?: return
                    val close = k["c"]?.jsonPrimitive?.doubleOrNull ?: return
                    val volume = k["v"]?.jsonPrimitive?.doubleOrNull ?: 0.0
                    val candle = Candle(openTime, open, high, low, close, volume)
                    _cryptoCandles.tryEmit(symbol to candle)
                    _ticks.tryEmit(
                        LiveTick(
                            symbol = symbol,
                            price = close,
                            change = close - open,
                            changePercent = if (open != 0.0) ((close - open) / open) * 100.0 else 0.0,
                            volume = volume.toLong(),
                            timeMs = System.currentTimeMillis()
                        )
                    )
                }
            }

            override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                if (!isEnabled) return
                binanceReconnectJob?.cancel()
                binanceReconnectJob = scope.launch(Dispatchers.IO) {
                    delay(5_000L)
                    activeCryptoSymbol?.let { connectBinanceKline(it, activeCryptoTimeframe) }
                }
            }
        })
    }

    private fun closeBinance() {
        binanceReconnectJob?.cancel()
        binanceWs?.close(1000, "Done")
        binanceWs = null
    }

    fun stopAll() {
        yahooReconnectJob?.cancel()
        yahooWs?.close(1000, "Stop")
        yahooWs = null
        closeBinance()
    }

    companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"

        fun toBinancePair(yahooSymbol: String): String? {
            val upper = yahooSymbol.uppercase()
            if (!upper.endsWith("-USD") && !upper.endsWith("-USDT")) return null
            val base = upper.substringBefore("-")
            val supported = setOf("BTC", "ETH", "SOL", "BNB", "XRP", "ADA", "DOGE", "AVAX", "LINK", "DOT", "MATIC", "LTC", "UNI", "ATOM", "NEAR", "SUI", "ARB", "OP")
            return if (base in supported) "${base}USDT" else null
        }
    }
}
