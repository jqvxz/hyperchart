package com.hyperchart.dev.domain.indicators

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable

@Serializable
enum class IndicatorType(
    val displayName: String,
    val shortName: String,
    val isOverlay: Boolean,
    val defaultPeriod: Int,
    val defaultSecondary: Int = 0,
    val defaultSignal: Int = 0,
    val defaultMultiplier: Double = 2.0,
    val defaultColorHex: Long = 0xFF2962FF
) {
    SMA("Simple Moving Average", "SMA", true, 20, defaultColorHex = 0xFF2962FF),
    EMA("Exponential Moving Average", "EMA", true, 21, defaultColorHex = 0xFFFF9800),
    WMA("Weighted Moving Average", "WMA", true, 20, defaultColorHex = 0xFFAB47BC),
    VWAP("Volume Weighted Avg Price", "VWAP", true, 1, defaultColorHex = 0xFF00BCD4),
    BOLLINGER("Bollinger Bands", "BB", true, 20, defaultMultiplier = 2.0, defaultColorHex = 0xFF2962FF),
    SUPERTREND("Supertrend", "ST", true, 10, defaultMultiplier = 3.0, defaultColorHex = 0xFF089981),
    PARABOLIC_SAR("Parabolic SAR", "SAR", true, 2, defaultMultiplier = 0.02, defaultColorHex = 0xFFE91E63),
    ICHIMOKU("Ichimoku Cloud", "ICHI", true, 9, defaultSecondary = 26, defaultSignal = 52, defaultColorHex = 0xFF089981),
    RSI("Relative Strength Index", "RSI", false, 14, defaultColorHex = 0xFF7E57C2),
    MACD("MACD", "MACD", false, 12, defaultSecondary = 26, defaultSignal = 9, defaultColorHex = 0xFF2962FF),
    STOCHASTIC("Stochastic Oscillator", "STOCH", false, 14, defaultSecondary = 3, defaultSignal = 3, defaultColorHex = 0xFF2962FF),
    ATR("Average True Range", "ATR", false, 14, defaultColorHex = 0xFFFF7043),
    CCI("Commodity Channel Index", "CCI", false, 20, defaultColorHex = 0xFF26C6DA),
    OBV("On-Balance Volume", "OBV", false, 1, defaultColorHex = 0xFF66BB6A)
}

@Immutable
@Serializable
data class IndicatorConfig(
    val id: String,
    val type: IndicatorType,
    val period: Int = type.defaultPeriod,
    val secondaryPeriod: Int = type.defaultSecondary,
    val signalPeriod: Int = type.defaultSignal,
    val multiplier: Double = type.defaultMultiplier,
    val colorHex: Long = type.defaultColorHex,
    val secondaryColorHex: Long = 0xFFFF9800,
    val isVisible: Boolean = true
) {
    fun displayLabel(): String = when (type) {
        IndicatorType.VWAP, IndicatorType.OBV -> type.shortName
        IndicatorType.BOLLINGER -> "BB ($period, ${"%.1f".format(multiplier)})"
        IndicatorType.MACD -> "MACD ($period, $secondaryPeriod, $signalPeriod)"
        IndicatorType.STOCHASTIC -> "STOCH ($period, $secondaryPeriod)"
        IndicatorType.SUPERTREND -> "Supertrend ($period, ${"%.1f".format(multiplier)})"
        IndicatorType.ICHIMOKU -> "Ichimoku ($period, $secondaryPeriod, $signalPeriod)"
        else -> "${type.shortName} ($period)"
    }
}

@Immutable
data class PlotSeries(
    val name: String,
    val values: DoubleArray,
    val colorHex: Long,
    val strokeWidthDp: Float = 1.6f,
    val isHistogram: Boolean = false,
    val isDots: Boolean = false,
    val isDashed: Boolean = false
)

@Immutable
data class PlotBand(
    val upper: DoubleArray,
    val lower: DoubleArray,
    val colorHex: Long,
    val alpha: Float = 0.12f
)

@Immutable
data class PlotHLine(
    val value: Double,
    val label: String,
    val colorHex: Long = 0xFF787B86
)

@Immutable
data class PlotSignalMarker(
    val barIndex: Int,
    val text: String,
    val isAboveBar: Boolean,
    val colorHex: Long,
    val isUpArrow: Boolean
)

@Immutable
data class ComputedIndicator(
    val id: String,
    val title: String,
    val isOverlay: Boolean,
    val series: List<PlotSeries> = emptyList(),
    val bands: List<PlotBand> = emptyList(),
    val hLines: List<PlotHLine> = emptyList(),
    val markers: List<PlotSignalMarker> = emptyList(),
    val bgTints: Map<Int, Long> = emptyMap(),
    val fixedMin: Double? = null,
    val fixedMax: Double? = null
)
