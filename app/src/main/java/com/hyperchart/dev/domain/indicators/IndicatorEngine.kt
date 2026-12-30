package com.hyperchart.dev.domain.indicators

import com.hyperchart.dev.domain.model.Candle
import com.hyperchart.dev.domain.model.IndicatorSignalRow
import com.hyperchart.dev.domain.model.PivotLevels
import com.hyperchart.dev.domain.model.SignalAction
import com.hyperchart.dev.domain.model.TechnicalRating
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

object IndicatorEngine {

    fun compute(candles: List<Candle>, config: IndicatorConfig): ComputedIndicator {
        if (candles.isEmpty()) {
            return ComputedIndicator(config.id, config.displayLabel(), config.type.isOverlay)
        }
        val closes = DoubleArray(candles.size) { candles[it].close }
        val highs = DoubleArray(candles.size) { candles[it].high }
        val lows = DoubleArray(candles.size) { candles[it].low }
        val volumes = DoubleArray(candles.size) { candles[it].volume }

        return when (config.type) {
            IndicatorType.SMA -> ComputedIndicator(
                id = config.id,
                title = config.displayLabel(),
                isOverlay = true,
                series = listOf(PlotSeries("SMA", sma(closes, config.period), config.colorHex))
            )
            IndicatorType.EMA -> ComputedIndicator(
                id = config.id,
                title = config.displayLabel(),
                isOverlay = true,
                series = listOf(PlotSeries("EMA", ema(closes, config.period), config.colorHex))
            )
            IndicatorType.WMA -> ComputedIndicator(
                id = config.id,
                title = config.displayLabel(),
                isOverlay = true,
                series = listOf(PlotSeries("WMA", wma(closes, config.period), config.colorHex))
            )
            IndicatorType.VWAP -> ComputedIndicator(
                id = config.id,
                title = "VWAP",
                isOverlay = true,
                series = listOf(PlotSeries("VWAP", vwap(highs, lows, closes, volumes), config.colorHex))
            )
            IndicatorType.BOLLINGER -> {
                val (mid, upper, lower) = bollingerBands(closes, config.period, config.multiplier)
                ComputedIndicator(
                    id = config.id,
                    title = config.displayLabel(),
                    isOverlay = true,
                    series = listOf(
                        PlotSeries("Upper", upper, config.colorHex, 1.3f),
                        PlotSeries("Basis", mid, config.secondaryColorHex, 1.2f, isDashed = true),
                        PlotSeries("Lower", lower, config.colorHex, 1.3f)
                    ),
                    bands = listOf(PlotBand(upper, lower, config.colorHex, 0.10f))
                )
            }
            IndicatorType.SUPERTREND -> {
                val (line, isUp) = supertrend(highs, lows, closes, config.period, config.multiplier)
                val upSeries = DoubleArray(candles.size) { if (isUp[it]) line[it] else Double.NaN }
                val dnSeries = DoubleArray(candles.size) { if (!isUp[it]) line[it] else Double.NaN }
                ComputedIndicator(
                    id = config.id,
                    title = config.displayLabel(),
                    isOverlay = true,
                    series = listOf(
                        PlotSeries("Up", upSeries, 0xFF089981, 2.0f),
                        PlotSeries("Down", dnSeries, 0xFFF23645, 2.0f)
                    )
                )
            }
            IndicatorType.PARABOLIC_SAR -> ComputedIndicator(
                id = config.id,
                title = config.displayLabel(),
                isOverlay = true,
                series = listOf(PlotSeries("SAR", parabolicSar(highs, lows), config.colorHex, isDots = true))
            )
            IndicatorType.ICHIMOKU -> {
                val tenkan = midpoint(highs, lows, config.period.coerceAtLeast(2))
                val kijun = midpoint(highs, lows, config.secondaryPeriod.coerceAtLeast(5))
                val spanA = DoubleArray(candles.size) { i ->
                    if (tenkan[i].isNaN() || kijun[i].isNaN()) Double.NaN else (tenkan[i] + kijun[i]) / 2.0
                }
                val spanB = midpoint(highs, lows, config.signalPeriod.coerceAtLeast(10))
                ComputedIndicator(
                    id = config.id,
                    title = config.displayLabel(),
                    isOverlay = true,
                    series = listOf(
                        PlotSeries("Tenkan", tenkan, 0xFF2962FF, 1.2f),
                        PlotSeries("Kijun", kijun, 0xFFF23645, 1.2f),
                        PlotSeries("Span A", spanA, 0xFF089981, 1.0f),
                        PlotSeries("Span B", spanB, 0xFFF23645, 1.0f)
                    ),
                    bands = listOf(PlotBand(spanA, spanB, 0xFF089981, 0.12f))
                )
            }
            IndicatorType.RSI -> ComputedIndicator(
                id = config.id,
                title = config.displayLabel(),
                isOverlay = false,
                series = listOf(PlotSeries("RSI", rsi(closes, config.period), config.colorHex, 1.7f)),
                hLines = listOf(
                    PlotHLine(70.0, "70", 0xFFF23645),
                    PlotHLine(50.0, "50", 0xFF5D606B),
                    PlotHLine(30.0, "30", 0xFF089981)
                ),
                fixedMin = 0.0,
                fixedMax = 100.0
            )
            IndicatorType.MACD -> {
                val (macdLine, signalLine, hist) = macd(
                    closes,
                    config.period.coerceAtLeast(2),
                    config.secondaryPeriod.coerceAtLeast(5),
                    config.signalPeriod.coerceAtLeast(2)
                )
                ComputedIndicator(
                    id = config.id,
                    title = config.displayLabel(),
                    isOverlay = false,
                    series = listOf(
                        PlotSeries("Hist", hist, 0xFF089981, isHistogram = true),
                        PlotSeries("MACD", macdLine, config.colorHex, 1.6f),
                        PlotSeries("Signal", signalLine, config.secondaryColorHex, 1.4f)
                    ),
                    hLines = listOf(PlotHLine(0.0, "0", 0xFF5D606B))
                )
            }
            IndicatorType.STOCHASTIC -> {
                val (k, d) = stochastic(
                    highs,
                    lows,
                    closes,
                    config.period.coerceAtLeast(2),
                    config.secondaryPeriod.coerceAtLeast(1)
                )
                ComputedIndicator(
                    id = config.id,
                    title = config.displayLabel(),
                    isOverlay = false,
                    series = listOf(
                        PlotSeries("%K", k, config.colorHex, 1.5f),
                        PlotSeries("%D", d, config.secondaryColorHex, 1.4f)
                    ),
                    hLines = listOf(
                        PlotHLine(80.0, "80", 0xFFF23645),
                        PlotHLine(20.0, "20", 0xFF089981)
                    ),
                    fixedMin = 0.0,
                    fixedMax = 100.0
                )
            }
            IndicatorType.ATR -> ComputedIndicator(
                id = config.id,
                title = config.displayLabel(),
                isOverlay = false,
                series = listOf(PlotSeries("ATR", atr(highs, lows, closes, config.period), config.colorHex, 1.6f))
            )
            IndicatorType.CCI -> ComputedIndicator(
                id = config.id,
                title = config.displayLabel(),
                isOverlay = false,
                series = listOf(PlotSeries("CCI", cci(highs, lows, closes, config.period), config.colorHex, 1.6f)),
                hLines = listOf(
                    PlotHLine(100.0, "+100", 0xFFF23645),
                    PlotHLine(0.0, "0", 0xFF5D606B),
                    PlotHLine(-100.0, "-100", 0xFF089981)
                )
            )
            IndicatorType.OBV -> ComputedIndicator(
                id = config.id,
                title = "OBV",
                isOverlay = false,
                series = listOf(PlotSeries("OBV", obv(closes, volumes), config.colorHex, 1.6f))
            )
        }
    }

    fun sma(src: DoubleArray, period: Int): DoubleArray {
        val n = src.size
        val out = DoubleArray(n) { Double.NaN }
        if (period <= 0 || n == 0) return out
        var sum = 0.0
        var validCount = 0
        for (i in 0 until n) {
            val v = src[i]
            if (!v.isNaN()) {
                sum += v
                validCount++
            }
            if (i >= period) {
                val old = src[i - period]
                if (!old.isNaN()) {
                    sum -= old
                    validCount--
                }
            }
            if (i >= period - 1 && validCount == period) {
                out[i] = sum / period
            }
        }
        return out
    }

    fun ema(src: DoubleArray, period: Int): DoubleArray {
        val n = src.size
        val out = DoubleArray(n) { Double.NaN }
        if (period <= 0 || n == 0) return out
        val k = 2.0 / (period + 1.0)
        var prev = Double.NaN
        var seedSum = 0.0
        var seedCount = 0
        for (i in 0 until n) {
            val v = src[i]
            if (v.isNaN()) continue
            if (prev.isNaN()) {
                seedSum += v
                seedCount++
                if (seedCount == period) {
                    prev = seedSum / period
                    out[i] = prev
                }
            } else {
                prev = v * k + prev * (1.0 - k)
                out[i] = prev
            }
        }
        return out
    }

    fun wma(src: DoubleArray, period: Int): DoubleArray {
        val n = src.size
        val out = DoubleArray(n) { Double.NaN }
        if (period <= 0 || n < period) return out
        val denom = period * (period + 1) / 2.0
        for (i in period - 1 until n) {
            var num = 0.0
            var valid = true
            for (j in 0 until period) {
                val v = src[i - j]
                if (v.isNaN()) { valid = false; break }
                num += v * (period - j)
            }
            if (valid) out[i] = num / denom
        }
        return out
    }

    fun stdev(src: DoubleArray, period: Int): DoubleArray {
        val mean = sma(src, period)
        val n = src.size
        val out = DoubleArray(n) { Double.NaN }
        if (period <= 0 || n < period) return out
        for (i in period - 1 until n) {
            val m = mean[i]
            if (m.isNaN()) continue
            var acc = 0.0
            for (j in 0 until period) {
                val diff = src[i - j] - m
                acc += diff * diff
            }
            out[i] = sqrt(acc / period)
        }
        return out
    }

    fun bollingerBands(src: DoubleArray, period: Int, mult: Double): Triple<DoubleArray, DoubleArray, DoubleArray> {
        val mid = sma(src, period)
        val sd = stdev(src, period)
        val upper = DoubleArray(src.size) { i ->
            if (mid[i].isNaN() || sd[i].isNaN()) Double.NaN else mid[i] + mult * sd[i]
        }
        val lower = DoubleArray(src.size) { i ->
            if (mid[i].isNaN() || sd[i].isNaN()) Double.NaN else mid[i] - mult * sd[i]
        }
        return Triple(mid, upper, lower)
    }

    fun rsi(src: DoubleArray, period: Int): DoubleArray {
        val n = src.size
        val out = DoubleArray(n) { Double.NaN }
        if (period <= 0 || n <= period) return out
        var avgGain = 0.0
        var avgLoss = 0.0
        for (i in 1..period) {
            val diff = src[i] - src[i - 1]
            if (diff > 0) avgGain += diff else avgLoss -= diff
        }
        avgGain /= period
        avgLoss /= period
        out[period] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
        for (i in period + 1 until n) {
            val diff = src[i] - src[i - 1]
            val gain = if (diff > 0) diff else 0.0
            val loss = if (diff < 0) -diff else 0.0
            avgGain = (avgGain * (period - 1) + gain) / period
            avgLoss = (avgLoss * (period - 1) + loss) / period
            out[i] = if (avgLoss == 0.0) 100.0 else 100.0 - (100.0 / (1.0 + avgGain / avgLoss))
        }
        return out
    }

    fun macd(
        src: DoubleArray,
        fast: Int,
        slow: Int,
        signal: Int
    ): Triple<DoubleArray, DoubleArray, DoubleArray> {
        val fastEma = ema(src, fast)
        val slowEma = ema(src, slow)
        val macdLine = DoubleArray(src.size) { i ->
            if (fastEma[i].isNaN() || slowEma[i].isNaN()) Double.NaN else fastEma[i] - slowEma[i]
        }
        val signalLine = ema(macdLine, signal)
        val hist = DoubleArray(src.size) { i ->
            if (macdLine[i].isNaN() || signalLine[i].isNaN()) Double.NaN else macdLine[i] - signalLine[i]
        }
        return Triple(macdLine, signalLine, hist)
    }

    fun stochastic(
        highs: DoubleArray,
        lows: DoubleArray,
        closes: DoubleArray,
        kPeriod: Int,
        dPeriod: Int
    ): Pair<DoubleArray, DoubleArray> {
        val n = closes.size
        val k = DoubleArray(n) { Double.NaN }
        for (i in kPeriod - 1 until n) {
            var hh = Double.NEGATIVE_INFINITY
            var ll = Double.POSITIVE_INFINITY
            for (j in i - kPeriod + 1..i) {
                hh = max(hh, highs[j])
                ll = min(ll, lows[j])
            }
            val range = hh - ll
            k[i] = if (range > 0.0) ((closes[i] - ll) / range) * 100.0 else 50.0
        }
        val d = sma(k, dPeriod)
        return k to d
    }

    fun atr(highs: DoubleArray, lows: DoubleArray, closes: DoubleArray, period: Int): DoubleArray {
        val n = closes.size
        val tr = DoubleArray(n) { Double.NaN }
        if (n == 0) return tr
        tr[0] = highs[0] - lows[0]
        for (i in 1 until n) {
            val hl = highs[i] - lows[i]
            val hc = abs(highs[i] - closes[i - 1])
            val lc = abs(lows[i] - closes[i - 1])
            tr[i] = max(hl, max(hc, lc))
        }
        return ema(tr, period)
    }

    fun vwap(highs: DoubleArray, lows: DoubleArray, closes: DoubleArray, volumes: DoubleArray): DoubleArray {
        val n = closes.size
        val out = DoubleArray(n) { Double.NaN }
        var cumPV = 0.0
        var cumV = 0.0
        for (i in 0 until n) {
            val typical = (highs[i] + lows[i] + closes[i]) / 3.0
            val vol = volumes[i].coerceAtLeast(1.0)
            cumPV += typical * vol
            cumV += vol
            out[i] = cumPV / cumV
        }
        return out
    }

    fun cci(highs: DoubleArray, lows: DoubleArray, closes: DoubleArray, period: Int): DoubleArray {
        val n = closes.size
        val tp = DoubleArray(n) { (highs[it] + lows[it] + closes[it]) / 3.0 }
        val ma = sma(tp, period)
        val out = DoubleArray(n) { Double.NaN }
        for (i in period - 1 until n) {
            val m = ma[i]
            if (m.isNaN()) continue
            var md = 0.0
            for (j in i - period + 1..i) md += abs(tp[j] - m)
            md /= period
            out[i] = if (md > 0.0) (tp[i] - m) / (0.015 * md) else 0.0
        }
        return out
    }

    fun obv(closes: DoubleArray, volumes: DoubleArray): DoubleArray {
        val n = closes.size
        val out = DoubleArray(n)
        if (n == 0) return out
        out[0] = volumes[0]
        for (i in 1 until n) {
            out[i] = when {
                closes[i] > closes[i - 1] -> out[i - 1] + volumes[i]
                closes[i] < closes[i - 1] -> out[i - 1] - volumes[i]
                else -> out[i - 1]
            }
        }
        return out
    }

    fun supertrend(
        highs: DoubleArray,
        lows: DoubleArray,
        closes: DoubleArray,
        period: Int,
        mult: Double
    ): Pair<DoubleArray, BooleanArray> {
        val n = closes.size
        val atrArr = atr(highs, lows, closes, period)
        val line = DoubleArray(n) { Double.NaN }
        val isUp = BooleanArray(n) { true }
        var upperBand = Double.NaN
        var lowerBand = Double.NaN

        for (i in 0 until n) {
            val a = atrArr[i]
            if (a.isNaN()) continue
            val hl2 = (highs[i] + lows[i]) / 2.0
            val basicUpper = hl2 + mult * a
            val basicLower = hl2 - mult * a

            if (upperBand.isNaN()) {
                upperBand = basicUpper
                lowerBand = basicLower
                isUp[i] = true
                line[i] = lowerBand
                continue
            }

            upperBand = if (basicUpper < upperBand || closes[i - 1] > upperBand) basicUpper else upperBand
            lowerBand = if (basicLower > lowerBand || closes[i - 1] < lowerBand) basicLower else lowerBand

            val prevUp = isUp[i - 1]
            val curUp = when {
                prevUp && closes[i] < lowerBand -> false
                !prevUp && closes[i] > upperBand -> true
                else -> prevUp
            }
            isUp[i] = curUp
            line[i] = if (curUp) lowerBand else upperBand
        }
        return line to isUp
    }

    fun parabolicSar(highs: DoubleArray, lows: DoubleArray, step: Double = 0.02, maxStep: Double = 0.2): DoubleArray {
        val n = highs.size
        val sar = DoubleArray(n) { Double.NaN }
        if (n < 2) return sar
        var isLong = true
        var af = step
        var ep = highs[0]
        var curSar = lows[0]
        sar[0] = curSar
        for (i in 1 until n) {
            curSar += af * (ep - curSar)
            if (isLong) {
                curSar = min(curSar, lows[i - 1])
                if (lows[i] < curSar) {
                    isLong = false
                    curSar = ep
                    ep = lows[i]
                    af = step
                } else if (highs[i] > ep) {
                    ep = highs[i]
                    af = min(af + step, maxStep)
                }
            } else {
                curSar = max(curSar, highs[i - 1])
                if (highs[i] > curSar) {
                    isLong = true
                    curSar = ep
                    ep = highs[i]
                    af = step
                } else if (lows[i] < ep) {
                    ep = lows[i]
                    af = min(af + step, maxStep)
                }
            }
            sar[i] = curSar
        }
        return sar
    }

    fun highest(src: DoubleArray, period: Int): DoubleArray {
        val n = src.size
        val out = DoubleArray(n) { Double.NaN }
        for (i in period - 1 until n) {
            var hh = Double.NEGATIVE_INFINITY
            for (j in i - period + 1..i) if (!src[j].isNaN()) hh = max(hh, src[j])
            if (hh != Double.NEGATIVE_INFINITY) out[i] = hh
        }
        return out
    }

    fun lowest(src: DoubleArray, period: Int): DoubleArray {
        val n = src.size
        val out = DoubleArray(n) { Double.NaN }
        for (i in period - 1 until n) {
            var ll = Double.POSITIVE_INFINITY
            for (j in i - period + 1..i) if (!src[j].isNaN()) ll = min(ll, src[j])
            if (ll != Double.POSITIVE_INFINITY) out[i] = ll
        }
        return out
    }

    private fun midpoint(highs: DoubleArray, lows: DoubleArray, period: Int): DoubleArray {
        val hh = highest(highs, period)
        val ll = lowest(lows, period)
        return DoubleArray(highs.size) { i ->
            if (hh[i].isNaN() || ll[i].isNaN()) Double.NaN else (hh[i] + ll[i]) / 2.0
        }
    }

    fun toHeikinAshi(candles: List<Candle>): List<Candle> {
        if (candles.isEmpty()) return emptyList()
        val out = ArrayList<Candle>(candles.size)
        var prevOpen = (candles[0].open + candles[0].close) / 2.0
        var prevClose = (candles[0].open + candles[0].high + candles[0].low + candles[0].close) / 4.0
        out += Candle(candles[0].timeMs, prevOpen, candles[0].high, candles[0].low, prevClose, candles[0].volume)
        for (i in 1 until candles.size) {
            val c = candles[i]
            val haClose = (c.open + c.high + c.low + c.close) / 4.0
            val haOpen = (prevOpen + prevClose) / 2.0
            val haHigh = max(c.high, max(haOpen, haClose))
            val haLow = min(c.low, min(haOpen, haClose))
            out += Candle(c.timeMs, haOpen, haHigh, haLow, haClose, c.volume)
            prevOpen = haOpen
            prevClose = haClose
        }
        return out
    }

    /**
     * Computes TradingView-style multi-indicator consensus, individual oscillator & MA rows,
     * Classic Pivot Points, ATR volatility, and range position for the Technicals Dashboard.
     */
    fun computeTechnicalRating(candles: List<Candle>): TechnicalRating {
        if (candles.size < 25) {
            return TechnicalRating(0f, "Neutral", 0, 1, 0, "Neutral", "Neutral")
        }
        val closes = DoubleArray(candles.size) { candles[it].close }
        val highs = DoubleArray(candles.size) { candles[it].high }
        val lows = DoubleArray(candles.size) { candles[it].low }
        val volumes = DoubleArray(candles.size) { candles[it].volume }
        val last = closes.last()
        val lastIdx = closes.lastIndex

        fun fmtVal(v: Double): String = if (abs(v) < 5.0) "%.4f".format(v) else "%.2f".format(v)

        val maRows = mutableListOf<IndicatorSignalRow>()
        var maBuy = 0
        var maSell = 0
        var maNeutral = 0

        for (p in listOf(10, 20, 50, 100, 200)) {
            if (candles.size > p) {
                val e = ema(closes, p)[lastIdx]
                if (!e.isNaN()) {
                    val act = when {
                        last > e * 1.001 -> { maBuy++; SignalAction.BUY }
                        last < e * 0.999 -> { maSell++; SignalAction.SELL }
                        else -> { maNeutral++; SignalAction.NEUTRAL }
                    }
                    maRows += IndicatorSignalRow("EMA ($p)", fmtVal(e), act, isOscillator = false)
                }
                val s = sma(closes, p)[lastIdx]
                if (!s.isNaN()) {
                    val act = when {
                        last > s * 1.001 -> { maBuy++; SignalAction.BUY }
                        last < s * 0.999 -> { maSell++; SignalAction.SELL }
                        else -> { maNeutral++; SignalAction.NEUTRAL }
                    }
                    maRows += IndicatorSignalRow("SMA ($p)", fmtVal(s), act, isOscillator = false)
                }
            }
        }

        val vwapVal = vwap(highs, lows, closes, volumes)[lastIdx]
        if (!vwapVal.isNaN()) {
            val act = when {
                last > vwapVal * 1.001 -> { maBuy++; SignalAction.BUY }
                last < vwapVal * 0.999 -> { maSell++; SignalAction.SELL }
                else -> { maNeutral++; SignalAction.NEUTRAL }
            }
            maRows += IndicatorSignalRow("VWAP", fmtVal(vwapVal), act, isOscillator = false)
        }

        val oscRows = mutableListOf<IndicatorSignalRow>()
        var oscBuy = 0
        var oscSell = 0
        var oscNeutral = 0

        val rsiVal = rsi(closes, 14)[lastIdx]
        if (!rsiVal.isNaN()) {
            val act = when {
                rsiVal < 35.0 -> { oscBuy++; SignalAction.BUY }
                rsiVal > 65.0 -> { oscSell++; SignalAction.SELL }
                else -> { oscNeutral++; SignalAction.NEUTRAL }
            }
            oscRows += IndicatorSignalRow("RSI (14)", "%.2f".format(rsiVal), act, isOscillator = true)
        }

        val (stochK, _) = stochastic(highs, lows, closes, 14, 3)
        if (!stochK[lastIdx].isNaN()) {
            val k = stochK[lastIdx]
            val act = when {
                k < 25.0 -> { oscBuy++; SignalAction.BUY }
                k > 75.0 -> { oscSell++; SignalAction.SELL }
                else -> { oscNeutral++; SignalAction.NEUTRAL }
            }
            oscRows += IndicatorSignalRow("Stochastic %K (14, 3)", "%.2f".format(k), act, isOscillator = true)
        }

        val cciVal = cci(highs, lows, closes, 20)[lastIdx]
        if (!cciVal.isNaN()) {
            val act = when {
                cciVal < -100.0 -> { oscBuy++; SignalAction.BUY }
                cciVal > 100.0 -> { oscSell++; SignalAction.SELL }
                else -> { oscNeutral++; SignalAction.NEUTRAL }
            }
            oscRows += IndicatorSignalRow("CCI (20)", "%.1f".format(cciVal), act, isOscillator = true)
        }

        val (macdLine, sigLine, _) = macd(closes, 12, 26, 9)
        if (!macdLine[lastIdx].isNaN() && !sigLine[lastIdx].isNaN()) {
            val m = macdLine[lastIdx]
            val act = when {
                m > sigLine[lastIdx] -> { oscBuy++; SignalAction.BUY }
                m < sigLine[lastIdx] -> { oscSell++; SignalAction.SELL }
                else -> { oscNeutral++; SignalAction.NEUTRAL }
            }
            oscRows += IndicatorSignalRow("MACD (12, 26)", fmtVal(m), act, isOscillator = true)
        }

        // Momentum (10)
        if (candles.size > 11) {
            val mom = last - closes[lastIdx - 10]
            val act = when {
                mom > 0.0 -> { oscBuy++; SignalAction.BUY }
                mom < 0.0 -> { oscSell++; SignalAction.SELL }
                else -> { oscNeutral++; SignalAction.NEUTRAL }
            }
            oscRows += IndicatorSignalRow("Momentum (10)", fmtVal(mom), act, isOscillator = true)
        }

        // Williams %R (14)
        val hh14 = highest(highs, 14)[lastIdx]
        val ll14 = lowest(lows, 14)[lastIdx]
        if (!hh14.isNaN() && !ll14.isNaN() && hh14 > ll14) {
            val wr = ((hh14 - last) / (hh14 - ll14)) * -100.0
            val act = when {
                wr < -80.0 -> { oscBuy++; SignalAction.BUY }
                wr > -20.0 -> { oscSell++; SignalAction.SELL }
                else -> { oscNeutral++; SignalAction.NEUTRAL }
            }
            oscRows += IndicatorSignalRow("Williams %R (14)", "%.2f".format(wr), act, isOscillator = true)
        }

        // Bollinger %B (20, 2)
        val (_, bbUpper, bbLower) = bollingerBands(closes, 20, 2.0)
        if (!bbUpper[lastIdx].isNaN() && !bbLower[lastIdx].isNaN() && bbUpper[lastIdx] > bbLower[lastIdx]) {
            val pctB = (last - bbLower[lastIdx]) / (bbUpper[lastIdx] - bbLower[lastIdx])
            val act = when {
                pctB < 0.2 -> { oscBuy++; SignalAction.BUY }
                pctB > 0.8 -> { oscSell++; SignalAction.SELL }
                else -> { oscNeutral++; SignalAction.NEUTRAL }
            }
            oscRows += IndicatorSignalRow("Bollinger %B (20)", "%.2f".format(pctB), act, isOscillator = true)
        }

        // Classic Pivot Points from previous bar
        val prev = candles[(lastIdx - 1).coerceAtLeast(0)]
        val p = (prev.high + prev.low + prev.close) / 3.0
        val r1 = 2.0 * p - prev.low
        val s1 = 2.0 * p - prev.high
        val r2 = p + (prev.high - prev.low)
        val s2 = p - (prev.high - prev.low)
        val r3 = prev.high + 2.0 * (p - prev.low)
        val s3 = prev.low - 2.0 * (prev.high - p)
        val pivots = PivotLevels(r3, r2, r1, p, s1, s2, s3)

        val atrVal = atr(highs, lows, closes, 14)[lastIdx].takeIf { !it.isNaN() }
        val volPct = atrVal?.let { if (last > 0.0) (it / last) * 100.0 else null }

        val periodHigh = highs.max()
        val periodLow = lows.min()
        val rangePos = if (periodHigh > periodLow) ((last - periodLow) / (periodHigh - periodLow)).toFloat().coerceIn(0f, 1f) else 0.5f

        val totalBuy = maBuy + oscBuy
        val totalSell = maSell + oscSell
        val totalNeutral = maNeutral + oscNeutral
        val total = (totalBuy + totalSell + totalNeutral).coerceAtLeast(1)
        val score = ((totalBuy - totalSell).toFloat() / total.toFloat()).coerceIn(-1f, 1f)

        fun labelFor(s: Float): String = when {
            s >= 0.45f -> "Strong Buy"
            s >= 0.12f -> "Buy"
            s <= -0.45f -> "Strong Sell"
            s <= -0.12f -> "Sell"
            else -> "Neutral"
        }

        val maScore = ((maBuy - maSell).toFloat() / (maBuy + maSell + maNeutral).coerceAtLeast(1))
        val oscScore = ((oscBuy - oscSell).toFloat() / (oscBuy + oscSell + oscNeutral).coerceAtLeast(1))

        return TechnicalRating(
            score = score,
            label = labelFor(score),
            buyCount = totalBuy,
            neutralCount = totalNeutral,
            sellCount = totalSell,
            maSummary = labelFor(maScore),
            oscSummary = labelFor(oscScore),
            maScore = maScore,
            oscScore = oscScore,
            maBuy = maBuy,
            maNeutral = maNeutral,
            maSell = maSell,
            oscBuy = oscBuy,
            oscNeutral = oscNeutral,
            oscSell = oscSell,
            oscillatorRows = oscRows,
            movingAverageRows = maRows,
            pivots = pivots,
            atrValue = atrVal,
            volatilityPct = volPct,
            rangePositionPct = rangePos
        )
    }
}
