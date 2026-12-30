package com.hyperchart.dev

import com.hyperchart.dev.domain.indicators.IndicatorEngine
import com.hyperchart.dev.domain.model.Candle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IndicatorEngineTest {

    private fun risingCandles(n: Int = 80): List<Candle> = List(n) { i ->
        val open = 100.0 + i * 1.5
        val close = open + 1.2
        Candle(
            timeMs = 1_700_000_000_000L + i * 86_400_000L,
            open = open,
            high = close + 0.8,
            low = open - 0.6,
            close = close,
            volume = 1_000_000.0 + i * 10_000.0
        )
    }

    @Test
    fun smaComputesExactRollingMean() {
        val data = doubleArrayOf(10.0, 20.0, 30.0, 40.0, 50.0)
        val res = IndicatorEngine.sma(data, 3)
        assertTrue(res[0].isNaN())
        assertTrue(res[1].isNaN())
        assertEquals(20.0, res[2], 1e-6)
        assertEquals(30.0, res[3], 1e-6)
        assertEquals(40.0, res[4], 1e-6)
    }

    @Test
    fun emaAndBollingerProduceValidSeries() {
        val closes = DoubleArray(50) { 100.0 + it * 0.5 }
        val ema10 = IndicatorEngine.ema(closes, 10)
        assertFalse(ema10.last().isNaN())
        assertTrue(ema10.last() > ema10[10])

        val (mid, upper, lower) = IndicatorEngine.bollingerBands(closes, 20, 2.0)
        assertTrue(upper.last() > mid.last())
        assertTrue(mid.last() > lower.last())
    }

    @Test
    fun rsiStaysBoundedAndHighInStrongUptrend() {
        val closes = DoubleArray(40) { 50.0 + it * 2.0 }
        val rsi = IndicatorEngine.rsi(closes, 14)
        assertFalse(rsi.last().isNaN())
        assertTrue(rsi.last() in 80.0..100.0)
    }

    @Test
    fun macdAndTechnicalRatingReflectUptrend() {
        val candles = risingCandles(120)
        val closes = DoubleArray(candles.size) { candles[it].close }
        val (macdLine, sigLine, hist) = IndicatorEngine.macd(closes, 12, 26, 9)
        assertFalse(macdLine.last().isNaN())
        assertFalse(sigLine.last().isNaN())
        assertFalse(hist.last().isNaN())

        val rating = IndicatorEngine.computeTechnicalRating(candles)
        assertTrue("Expected positive rating score in uptrend, got ${rating.score}", rating.score > 0f)
        assertTrue(rating.buyCount > rating.sellCount)
        assertTrue(rating.oscillatorRows.size >= 5)
        assertTrue(rating.movingAverageRows.size >= 6)
        val piv = rating.pivots!!
        assertTrue(piv.r3 > piv.r2 && piv.r2 > piv.r1 && piv.r1 > piv.pivot && piv.pivot > piv.s1 && piv.s1 > piv.s2 && piv.s2 > piv.s3)
        assertTrue((rating.atrValue ?: 0.0) > 0.0)
    }

    @Test
    fun heikinAshiPreservesLengthAndSmooths() {
        val candles = risingCandles(30)
        val ha = IndicatorEngine.toHeikinAshi(candles)
        assertEquals(candles.size, ha.size)
        assertTrue(ha.last().high >= ha.last().close)
        assertTrue(ha.last().low <= ha.last().open)
    }
}
