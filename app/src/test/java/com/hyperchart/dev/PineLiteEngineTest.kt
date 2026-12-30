package com.hyperchart.dev

import com.hyperchart.dev.domain.model.Candle
import com.hyperchart.dev.domain.script.BuiltInScripts
import com.hyperchart.dev.domain.script.PineLiteEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.sin

class PineLiteEngineTest {

    private fun oscillatingCandles(n: Int = 160): List<Candle> = List(n) { i ->
        val base = 100.0 + sin(i * 0.14) * 18.0 + i * 0.08
        Candle(
            timeMs = 1_700_000_000_000L + i * 3_600_000L,
            open = base - 0.5,
            high = base + 2.0,
            low = base - 2.0,
            close = base + 0.5,
            volume = 500_000.0
        )
    }

    @Test
    fun allBuiltInScriptsExecuteWithoutError() {
        val candles = oscillatingCandles()
        BuiltInScripts.all.forEach { script ->
            val res = PineLiteEngine.evaluate("test_${script.name}", script.code, candles)
            assertNull("Script '${script.name}' failed: ${res.error}", res.error)
            assertNotNull(res.computed)
            assertTrue("Script '${script.name}' produced no plots", res.computed!!.series.isNotEmpty())
        }
    }

    @Test
    fun supportsLookbackTernaryAndCrossoverSignals() {
        val candles = oscillatingCandles(120)
        val code = """
            //@version=5
            indicator("Custom Test", overlay=true)
            prevClose = close[1]
            diff = close - prevClose
            fast = ta.ema(close, 5)
            slow = ta.ema(close, 15)
            plot(fast, title="Fast", color=color.blue, linewidth=2)
            plot(diff > 0 ? high : low, title="Adaptive", color=color.green)
            plotshape(ta.crossover(fast, slow), style=shape.triangleup, location=location.belowbar, color=color.green, text="BUY")
        """.trimIndent()
        val res = PineLiteEngine.evaluate("custom", code, candles)
        assertNull(res.error)
        val computed = res.computed!!
        assertEquals("Custom Test", computed.title)
        assertEquals(2, computed.series.size)
        assertTrue("Expected crossover BUY markers on oscillating data", computed.markers.isNotEmpty())
    }

    @Test
    fun reportsLineNumberedErrorOnInvalidSyntax() {
        val candles = oscillatingCandles(20)
        val badCode = """
            indicator("Bad", overlay=true)
            x = unknown_func(close, 10)
        """.trimIndent()
        val res = PineLiteEngine.evaluate("bad", badCode, candles)
        assertNotNull(res.error)
        assertTrue(res.error!!.contains("Line 2"))
    }
}
