package com.hyperchart.dev.domain.model

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Serializable
enum class AssetClass(val displayName: String) {
    INDICES("Indices"),
    STOCKS("Stocks"),
    ETFS("ETFs"),
    FUNDS("Funds"),
    CRYPTO("Crypto"),
    FOREX("Forex"),
    FUTURES("Futures")
}

@Serializable
enum class Timeframe(
    val label: String,
    val yahooInterval: String,
    val yahooRange: String,
    val binanceInterval: String,
    val durationMs: Long
) {
    M1("1m", "1m", "5d", "1m", 60_000L),
    M5("5m", "5m", "1mo", "5m", 300_000L),
    M15("15m", "15m", "1mo", "15m", 900_000L),
    M30("30m", "30m", "1mo", "30m", 1_800_000L),
    H1("1H", "60m", "6mo", "1h", 3_600_000L),
    H4("4H", "60m", "1y", "4h", 14_400_000L),
    D1("1D", "1d", "2y", "1d", 86_400_000L),
    W1("1W", "1wk", "5y", "1w", 604_800_000L),
    MO1("1M", "1mo", "10y", "1M", 2_592_000_000L)
}

@Serializable
enum class ChartType(val label: String) {
    CANDLESTICK("Candles"),
    HOLLOW_CANDLES("Hollow candles"),
    HEIKIN_ASHI("Heikin Ashi"),
    BAR("Bars (OHLC)"),
    LINE("Line"),
    AREA("Area")
}

@Serializable
enum class PriceScaleMode(val label: String) {
    LINEAR("Auto"),
    LOG("Log"),
    PERCENT("%")
}

@Serializable
enum class DisplayCurrency(
    val code: String,
    val symbol: String,
    val displayName: String
) {
    NATIVE("AUTO", "", "Native"),
    USD("USD", "$", "US Dollar"),
    EUR("EUR", "€", "Euro"),
    GBP("GBP", "£", "British Pound"),
    CHF("CHF", "CHF ", "Swiss Franc"),
    JPY("JPY", "¥", "Japanese Yen"),
    CAD("CAD", "C$", "Canadian Dollar"),
    AUD("AUD", "A$", "Australian Dollar")
}

object CurrencyConverter {
    /** Units of currency per 1 USD (fallback rates updated live on startup). */
    val defaultUsdRates: Map<String, Double> = mapOf(
        "USD" to 1.0,
        "EUR" to 0.92,
        "GBP" to 0.79,
        "CHF" to 0.88,
        "JPY" to 154.0,
        "CAD" to 1.39,
        "AUD" to 1.53
    )

    fun multiplier(
        fromCurrency: String,
        assetClass: AssetClass,
        target: DisplayCurrency,
        usdRates: Map<String, Double>
    ): Double {
        if (target == DisplayCurrency.NATIVE) return 1.0
        if (assetClass == AssetClass.INDICES || assetClass == AssetClass.FOREX) return 1.0
        val src = fromCurrency.uppercase().ifBlank { "USD" }
        if (src == target.code) return 1.0
        val srcPerUsd = usdRates[src] ?: defaultUsdRates[src] ?: 1.0
        val dstPerUsd = usdRates[target.code] ?: defaultUsdRates[target.code] ?: 1.0
        return dstPerUsd / srcPerUsd.coerceAtLeast(1e-6)
    }

    fun prefixFor(target: DisplayCurrency, assetClass: AssetClass): String {
        if (target == DisplayCurrency.NATIVE) return ""
        if (assetClass == AssetClass.INDICES || assetClass == AssetClass.FOREX) return ""
        return target.symbol
    }
}

@Immutable
@Serializable
data class Candle(
    val timeMs: Long,
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val volume: Double = 0.0
)

@Immutable
@Serializable
data class InstrumentQuote(
    val symbol: String,
    val displaySymbol: String,
    val name: String,
    val assetClass: AssetClass,
    val exchange: String = "",
    val currency: String = "USD",
    val price: Double = 0.0,
    val change: Double = 0.0,
    val changePercent: Double = 0.0,
    val prePostPrice: Double? = null,
    val prePostChange: Double? = null,
    val prePostChangePercent: Double? = null,
    val volume: Long = 0L,
    val marketCap: Long = 0L,
    val high52w: Double? = null,
    val low52w: Double? = null,
    val isin: String? = null,
    val cusip: String? = null,
    val badgeText: String = "",
    val badgeColorHex: Long = 0xFF2962FF,
    val sparkline: List<Double> = emptyList(),
    val isDelayed: Boolean = false
)

@Immutable
data class LiveTick(
    val symbol: String,
    val price: Double,
    val change: Double,
    val changePercent: Double,
    val volume: Long,
    val timeMs: Long
)

@Immutable
data class NewsArticle(
    val id: String,
    val title: String,
    val publisher: String,
    val link: String,
    val publishedAtMs: Long,
    val relatedSymbols: List<String> = emptyList(),
    val badgeText: String = "N",
    val badgeColorHex: Long = 0xFF2962FF
)

@Immutable
data class PerformanceStats(
    val w1: Double? = null,
    val m1: Double? = null,
    val m3: Double? = null,
    val m6: Double? = null,
    val ytd: Double? = null,
    val y1: Double? = null
)

@Immutable
data class SeasonalYearSeries(
    val year: Int,
    val colorHex: Long,
    val points: List<Pair<Int, Double>> // dayOfYear (1..366) -> cumulative % return
)

enum class SignalAction(val label: String) {
    BUY("Buy"),
    NEUTRAL("Neutral"),
    SELL("Sell")
}

@Immutable
data class IndicatorSignalRow(
    val name: String,
    val valueText: String,
    val action: SignalAction,
    val isOscillator: Boolean
)

@Immutable
data class PivotLevels(
    val r3: Double,
    val r2: Double,
    val r1: Double,
    val pivot: Double,
    val s1: Double,
    val s2: Double,
    val s3: Double
)

@Immutable
data class TechnicalRating(
    val score: Float, // -1f (Strong Sell) to +1f (Strong Buy)
    val label: String,
    val buyCount: Int,
    val neutralCount: Int,
    val sellCount: Int,
    val maSummary: String,
    val oscSummary: String,
    val maScore: Float = 0f,
    val oscScore: Float = 0f,
    val maBuy: Int = 0,
    val maNeutral: Int = 0,
    val maSell: Int = 0,
    val oscBuy: Int = 0,
    val oscNeutral: Int = 0,
    val oscSell: Int = 0,
    val oscillatorRows: List<IndicatorSignalRow> = emptyList(),
    val movingAverageRows: List<IndicatorSignalRow> = emptyList(),
    val pivots: PivotLevels? = null,
    val atrValue: Double? = null,
    val volatilityPct: Double? = null,
    val rangePositionPct: Float? = null
)

enum class SearchSortBy(val label: String) {
    RELEVANCE("Relevance"),
    PRICE_DESC("Price: High"),
    PRICE_ASC("Price: Low"),
    VOLUME_DESC("Volume"),
    MARKET_CAP_DESC("Market Cap"),
    CHANGE_DESC("% Change")
}

@Serializable
enum class DrawingType(val label: String, val requiredPoints: Int) {
    TREND_LINE("Trend line", 2),
    RAY("Ray", 2),
    HORIZONTAL_LINE("Horizontal line", 1),
    VERTICAL_LINE("Vertical line", 1),
    FIB_RETRACEMENT("Fib retracement", 2),
    RECTANGLE("Rectangle", 2),
    MEASURE_RANGE("Price range", 2),
    LONG_POSITION("Long position", 2),
    SHORT_POSITION("Short position", 2),
    TEXT_LABEL("Text note", 1),
    ARROW_UP("Buy marker", 1),
    ARROW_DOWN("Sell marker", 1)
}

@Immutable
@Serializable
data class DrawingPoint(
    val timeMs: Long,
    val price: Double
)

@Immutable
@Serializable
data class ChartDrawing(
    val id: String,
    val symbol: String,
    val type: DrawingType,
    val points: List<DrawingPoint>,
    val colorHex: Long = 0xFF2962FF,
    val strokeWidthDp: Float = 2f,
    val isDashed: Boolean = false,
    val label: String = "",
    val isLocked: Boolean = false,
    val isVisible: Boolean = true
)
