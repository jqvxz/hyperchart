package com.hyperchart.dev.ui.chart

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.hyperchart.dev.domain.model.Candle
import com.hyperchart.dev.domain.model.PriceScaleMode
import java.text.DecimalFormat
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min

@Stable
class ChartViewportState {
    var barSpacingPx by mutableFloatStateOf(16f)
    /** Offset in bars from the right edge. Negative = right margin whitespace; positive = scrolled back in history. */
    var rightOffsetBars by mutableFloatStateOf(-6f)
    var manualPriceScaleFactor by mutableFloatStateOf(1f)
    var manualPricePanRatio by mutableFloatStateOf(0f)
    var isAutoScale by mutableStateOf(true)
    var scaleMode by mutableStateOf(PriceScaleMode.LINEAR)

    fun resetView() {
        barSpacingPx = 16f
        rightOffsetBars = -6f
        resetPriceScale()
    }

    fun resetPriceScale() {
        manualPriceScaleFactor = 1f
        manualPricePanRatio = 0f
        isAutoScale = true
    }

    fun panByPixels(dxPx: Float, totalBars: Int) {
        val deltaBars = dxPx / barSpacingPx
        val maxOffset = (totalBars - 5).coerceAtLeast(0).toFloat()
        rightOffsetBars = (rightOffsetBars + deltaBars).coerceIn(-25f, maxOffset)
    }

    fun zoomAt(zoomFactor: Float, focalX: Float, chartWidthPx: Float, totalBars: Int) {
        if (zoomFactor <= 0f || chartWidthPx <= 0f) return
        val oldSpacing = barSpacingPx
        val newSpacing = (oldSpacing * zoomFactor).coerceIn(3f, 64f)
        if (abs(newSpacing - oldSpacing) < 0.001f) return
        // Keep focal bar fixed under fingers
        val barsFromRight = (chartWidthPx - focalX) / oldSpacing
        val focalBarFromEnd = rightOffsetBars + barsFromRight
        val newBarsFromRight = (chartWidthPx - focalX) / newSpacing
        barSpacingPx = newSpacing
        val maxOffset = (totalBars - 5).coerceAtLeast(0).toFloat()
        rightOffsetBars = (focalBarFromEnd - newBarsFromRight).coerceIn(-25f, maxOffset)
    }

    fun scalePriceAxis(dyPx: Float) {
        isAutoScale = false
        val factor = (1f + dyPx / 240f).coerceIn(0.85f, 1.15f)
        manualPriceScaleFactor = (manualPriceScaleFactor * factor).coerceIn(0.25f, 4.0f)
    }
}

object ChartMath {
    private val fmt2 = DecimalFormat("#,##0.00")
    private val fmt4 = DecimalFormat("0.0000")
    private val fmt5 = DecimalFormat("0.00000")
    private val fmt0 = DecimalFormat("#,##0")

    fun visibleRange(
        totalBars: Int,
        chartWidthPx: Float,
        barSpacingPx: Float,
        rightOffsetBars: Float
    ): IntRange {
        if (totalBars <= 0 || chartWidthPx <= 0f || barSpacingPx <= 0f) return IntRange.EMPTY
        val rightFloatIndex = (totalBars - 1) - rightOffsetBars
        val barsOnScreen = chartWidthPx / barSpacingPx
        val leftFloatIndex = rightFloatIndex - barsOnScreen
        val start = floor(leftFloatIndex).toInt().coerceIn(0, totalBars - 1)
        val end = ceil(rightFloatIndex).toInt().coerceIn(0, totalBars - 1)
        return if (start <= end) start..end else IntRange.EMPTY
    }

    fun indexToX(
        index: Float,
        totalBars: Int,
        chartWidthPx: Float,
        barSpacingPx: Float,
        rightOffsetBars: Float
    ): Float {
        val rightIndex = (totalBars - 1) - rightOffsetBars
        return chartWidthPx - (rightIndex - index) * barSpacingPx
    }

    fun xToIndex(
        x: Float,
        totalBars: Int,
        chartWidthPx: Float,
        barSpacingPx: Float,
        rightOffsetBars: Float
    ): Float {
        val rightIndex = (totalBars - 1) - rightOffsetBars
        return rightIndex - (chartWidthPx - x) / barSpacingPx
    }

    fun timeToIndex(timeMs: Long, candles: List<Candle>): Float {
        if (candles.isEmpty()) return 0f
        if (candles.size == 1) return 0f
        if (timeMs <= candles.first().timeMs) {
            val dt = (candles[1].timeMs - candles[0].timeMs).coerceAtLeast(1L)
            return ((timeMs - candles.first().timeMs).toDouble() / dt).toFloat()
        }
        if (timeMs >= candles.last().timeMs) {
            val dt = (candles.last().timeMs - candles[candles.lastIndex - 1].timeMs).coerceAtLeast(1L)
            return (candles.lastIndex + (timeMs - candles.last().timeMs).toDouble() / dt).toFloat()
        }
        // Binary search
        var lo = 0
        var hi = candles.lastIndex
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val mt = candles[mid].timeMs
            when {
                mt < timeMs -> lo = mid + 1
                mt > timeMs -> hi = mid - 1
                else -> return mid.toFloat()
            }
        }
        val prev = (lo - 1).coerceIn(0, candles.lastIndex - 1)
        val next = (prev + 1).coerceIn(0, candles.lastIndex)
        val span = (candles[next].timeMs - candles[prev].timeMs).coerceAtLeast(1L)
        return prev + ((timeMs - candles[prev].timeMs).toDouble() / span).toFloat()
    }

    fun indexToTime(index: Float, candles: List<Candle>): Long {
        if (candles.isEmpty()) return System.currentTimeMillis()
        if (candles.size == 1) return candles[0].timeMs
        val i = floor(index).toInt()
        if (i < 0) {
            val dt = (candles[1].timeMs - candles[0].timeMs).coerceAtLeast(60_000L)
            return candles[0].timeMs + (index * dt).toLong()
        }
        if (i >= candles.lastIndex) {
            val dt = (candles.last().timeMs - candles[candles.lastIndex - 1].timeMs).coerceAtLeast(60_000L)
            return candles.last().timeMs + ((index - candles.lastIndex) * dt).toLong()
        }
        val frac = index - i
        return candles[i].timeMs + ((candles[i + 1].timeMs - candles[i].timeMs) * frac).toLong()
    }

    fun priceToY(
        price: Double,
        minPrice: Double,
        maxPrice: Double,
        topPx: Float,
        heightPx: Float,
        mode: PriceScaleMode,
        basePrice: Double
    ): Float {
        if (heightPx <= 0f) return topPx
        val norm = when (mode) {
            PriceScaleMode.LINEAR -> {
                val range = (maxPrice - minPrice).coerceAtLeast(1e-9)
                (price - minPrice) / range
            }
            PriceScaleMode.LOG -> {
                val lMin = ln(minPrice.coerceAtLeast(1e-6))
                val lMax = ln(maxPrice.coerceAtLeast(1e-6))
                val lVal = ln(price.coerceAtLeast(1e-6))
                (lVal - lMin) / (lMax - lMin).coerceAtLeast(1e-9)
            }
            PriceScaleMode.PERCENT -> {
                val b = basePrice.coerceAtLeast(1e-6)
                val pMin = ((minPrice - b) / b) * 100.0
                val pMax = ((maxPrice - b) / b) * 100.0
                val pVal = ((price - b) / b) * 100.0
                (pVal - pMin) / (pMax - pMin).coerceAtLeast(1e-9)
            }
        }
        return (topPx + heightPx * (1.0 - norm)).toFloat()
    }

    fun yToPrice(
        y: Float,
        minPrice: Double,
        maxPrice: Double,
        topPx: Float,
        heightPx: Float,
        mode: PriceScaleMode,
        basePrice: Double
    ): Double {
        if (heightPx <= 0f) return minPrice
        val norm = (1.0 - (y - topPx) / heightPx).coerceIn(-2.0, 3.0)
        return when (mode) {
            PriceScaleMode.LINEAR -> minPrice + norm * (maxPrice - minPrice)
            PriceScaleMode.LOG -> {
                val lMin = ln(minPrice.coerceAtLeast(1e-6))
                val lMax = ln(maxPrice.coerceAtLeast(1e-6))
                exp(lMin + norm * (lMax - lMin))
            }
            PriceScaleMode.PERCENT -> {
                val b = basePrice.coerceAtLeast(1e-6)
                val pMin = ((minPrice - b) / b) * 100.0
                val pMax = ((maxPrice - b) / b) * 100.0
                val pVal = pMin + norm * (pMax - pMin)
                b * (1.0 + pVal / 100.0)
            }
        }
    }

    fun formatPrice(price: Double): String {
        val a = abs(price)
        return when {
            a == 0.0 -> "0.00"
            a < 0.01 -> fmt5.format(price)
            a < 5.0 -> fmt4.format(price)
            a >= 100_000.0 -> fmt0.format(price)
            else -> fmt2.format(price)
        }
    }

    fun formatCompactVolume(vol: Double): String = when {
        vol >= 1_000_000_000.0 -> "%.2fB".format(vol / 1_000_000_000.0)
        vol >= 1_000_000.0 -> "%.2fM".format(vol / 1_000_000.0)
        vol >= 1_000.0 -> "%.1fK".format(vol / 1_000.0)
        else -> "%.0f".format(vol)
    }

    fun niceStep(range: Double, targetTicks: Int = 6): Double {
        if (range <= 0.0 || range.isNaN() || range.isInfinite()) return 1.0
        val rough = range / targetTicks.coerceAtLeast(2)
        val pow10 = Math.pow(10.0, floor(kotlin.math.log10(rough)))
        val norm = rough / pow10
        val nice = when {
            norm < 1.5 -> 1.0
            norm < 3.0 -> 2.0
            norm < 7.0 -> 5.0
            else -> 10.0
        }
        return nice * pow10
    }

    fun computeVisiblePriceBounds(
        candles: List<Candle>,
        visible: IntRange,
        manualScaleFactor: Float,
        manualPanRatio: Float,
        isAutoScale: Boolean
    ): Pair<Double, Double> {
        if (visible.isEmpty() || candles.isEmpty()) return 0.0 to 100.0
        var lo = Double.POSITIVE_INFINITY
        var hi = Double.NEGATIVE_INFINITY
        for (i in visible) {
            val c = candles[i]
            lo = min(lo, c.low)
            hi = max(hi, c.high)
        }
        if (lo == Double.POSITIVE_INFINITY || hi == Double.NEGATIVE_INFINITY) return 0.0 to 100.0
        val rawRange = (hi - lo).coerceAtLeast(hi * 0.002).coerceAtLeast(1e-5)
        val pad = rawRange * 0.12
        var minP = lo - pad
        var maxP = hi + pad
        if (!isAutoScale) {
            val mid = (minP + maxP) / 2.0 + rawRange * manualPanRatio
            val half = ((maxP - minP) / 2.0) * manualScaleFactor
            minP = mid - half
            maxP = mid + half
        }
        return minP to maxP
    }
}
