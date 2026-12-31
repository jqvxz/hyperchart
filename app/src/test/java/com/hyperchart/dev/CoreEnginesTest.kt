package com.hyperchart.dev

import androidx.compose.ui.geometry.Offset
import com.hyperchart.dev.data.remote.DefaultInstrumentCatalog
import com.hyperchart.dev.data.remote.YahooPricingProtoDecoder
import com.hyperchart.dev.domain.model.AssetClass
import com.hyperchart.dev.domain.model.Candle
import com.hyperchart.dev.domain.model.ChartDrawing
import com.hyperchart.dev.domain.model.DrawingPoint
import com.hyperchart.dev.domain.model.DrawingType
import com.hyperchart.dev.domain.model.PriceScaleMode
import com.hyperchart.dev.domain.model.SearchSortBy
import com.hyperchart.dev.ui.chart.ChartMath
import com.hyperchart.dev.ui.chart.ChartViewportState
import com.hyperchart.dev.ui.chart.DrawingGrabTarget
import com.hyperchart.dev.ui.chart.DrawingRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class CoreEnginesTest {

    @Test
    fun yahooProtobufDecoderParsesPricingDataWireBytes() {
        val baos = ByteArrayOutputStream()
        // Field 1 (string id = "AAPL"): tag (1 << 3) | 2 = 0x0A
        baos.write(0x0A)
        baos.write(4)
        baos.write("AAPL".toByteArray(Charsets.UTF_8))
        // Field 2 (float price = 243.5f): tag (2 << 3) | 5 = 0x15
        baos.write(0x15)
        baos.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(243.5f).array())
        // Field 8 (float change_percent = 1.25f): tag (8 << 3) | 5 = 0x45
        baos.write(0x45)
        baos.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(1.25f).array())
        // Field 12 (float change = 3.0f): tag (12 << 3) | 5 = 0x65
        baos.write(0x65)
        baos.write(ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(3.0f).array())

        val tick = YahooPricingProtoDecoder.decode(baos.toByteArray())
        assertNotNull(tick)
        assertEquals("AAPL", tick!!.symbol)
        assertEquals(243.5, tick.price, 1e-4)
        assertEquals(1.25, tick.changePercent, 1e-4)
        assertEquals(3.0, tick.change, 1e-4)
    }

    @Test
    fun chartMathRoundTripsPriceAndTimeAcrossScaleModes() {
        val candles = List(50) { i ->
            Candle(1_700_000_000_000L + i * 60_000L, 100.0 + i, 102.0 + i, 99.0 + i, 101.0 + i, 1000.0)
        }
        val targetPrice = 123.45
        for (mode in PriceScaleMode.entries) {
            val y = ChartMath.priceToY(targetPrice, 90.0, 160.0, 0f, 500f, mode, 100.0)
            val back = ChartMath.yToPrice(y, 90.0, 160.0, 0f, 500f, mode, 100.0)
            assertEquals("Round-trip failed for $mode", targetPrice, back, 1e-3)
        }

        val midTime = candles[25].timeMs
        val idx = ChartMath.timeToIndex(midTime, candles)
        assertEquals(25f, idx, 1e-3f)
        assertEquals(midTime, ChartMath.indexToTime(idx, candles))
    }

    @Test
    fun catalogResolvesIsinCusipAndSortsByMarketCap() {
        val byIsin = DefaultInstrumentCatalog.searchLocal("US0378331005")
        assertTrue(byIsin.any { it.symbol == "AAPL" })

        val byCusip = DefaultInstrumentCatalog.searchLocal("67066G104")
        assertTrue(byCusip.any { it.symbol == "NVDA" })

        val sortedStocks = DefaultInstrumentCatalog.filterAndSort(
            DefaultInstrumentCatalog.all(),
            AssetClass.STOCKS,
            SearchSortBy.MARKET_CAP_DESC
        )
        assertTrue(sortedStocks.isNotEmpty())
        assertTrue(sortedStocks.first().marketCap >= sortedStocks.last().marketCap)
    }

    @Test
    fun drawingGrabTargetsAnchorHandleAndBodyAccurately() {
        val candles = List(30) { i ->
            Candle(1_700_000_000_000L + i * 60_000L, 100.0, 110.0, 90.0, 105.0, 1000.0)
        }
        val d = ChartDrawing(
            id = "tl_1",
            symbol = "AAPL",
            type = DrawingType.TREND_LINE,
            points = listOf(
                DrawingPoint(candles[10].timeMs, 100.0),
                DrawingPoint(candles[20].timeMs, 110.0)
            )
        )
        val chartW = 600f
        val chartH = 400f
        val spacing = 16f
        val rightOff = 0f
        val x0 = ChartMath.indexToX(10f, candles.size, chartW, spacing, rightOff)
        val y0 = ChartMath.priceToY(100.0, 80.0, 120.0, 0f, chartH, PriceScaleMode.LINEAR, 100.0)
        val xMid = ChartMath.indexToX(15f, candles.size, chartW, spacing, rightOff)
        val yMid = ChartMath.priceToY(105.0, 80.0, 120.0, 0f, chartH, PriceScaleMode.LINEAR, 100.0)

        val handleHit = DrawingRenderer.findGrabTarget(
            tap = Offset(x0 + 6f, y0 - 5f),
            selectedDrawing = d,
            candles = candles,
            chartWidth = chartW,
            chartTop = 0f,
            chartHeight = chartH,
            barSpacing = spacing,
            rightOffset = rightOff,
            minPrice = 80.0,
            maxPrice = 120.0,
            scaleMode = PriceScaleMode.LINEAR,
            basePrice = 100.0
        )
        assertTrue(handleHit is DrawingGrabTarget.AnchorHandle && handleHit.pointIndex == 0)

        val bodyHit = DrawingRenderer.findGrabTarget(
            tap = Offset(xMid, yMid + 4f),
            selectedDrawing = d,
            candles = candles,
            chartWidth = chartW,
            chartTop = 0f,
            chartHeight = chartH,
            barSpacing = spacing,
            rightOffset = rightOff,
            minPrice = 80.0,
            maxPrice = 120.0,
            scaleMode = PriceScaleMode.LINEAR,
            basePrice = 100.0
        )
        assertTrue(bodyHit is DrawingGrabTarget.WholeDrawing)
    }

    @Test
    fun disablingAutoScaleLocksPriceBoundsAcrossPanning() {
        val candles = List(40) { i ->
            val p = if (i < 20) 100.0 else 500.0
            Candle(1_700_000_000_000L + i * 60_000L, p, p + 5.0, p - 5.0, p, 1000.0)
        }
        val vp = ChartViewportState()
        val initialBounds = vp.resolvePriceBounds(candles, 0..19)
        vp.setAutoScaleEnabled(false)
        // Panning to candles around 500.0 must NOT auto-resize the locked Y-axis bounds
        val lockedBounds = vp.resolvePriceBounds(candles, 20..39)
        assertEquals(initialBounds.first, lockedBounds.first, 1e-6)
        assertEquals(initialBounds.second, lockedBounds.second, 1e-6)
        // Re-enabling auto scale immediately fits the 500.0 candles
        vp.setAutoScaleEnabled(true)
        val autoBounds = vp.resolvePriceBounds(candles, 20..39)
        assertTrue(autoBounds.first > 400.0)
    }
}
