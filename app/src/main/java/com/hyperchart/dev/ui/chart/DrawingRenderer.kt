package com.hyperchart.dev.ui.chart

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyperchart.dev.domain.model.Candle
import com.hyperchart.dev.domain.model.ChartDrawing
import com.hyperchart.dev.domain.model.DrawingPoint
import com.hyperchart.dev.domain.model.DrawingType
import com.hyperchart.dev.domain.model.PriceScaleMode
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

sealed class DrawingGrabTarget {
    data class AnchorHandle(val drawing: ChartDrawing, val pointIndex: Int) : DrawingGrabTarget()
    data class WholeDrawing(val drawing: ChartDrawing) : DrawingGrabTarget()
}

object DrawingRenderer {
    private val fibLevels = listOf(0.0, 0.236, 0.382, 0.5, 0.618, 0.786, 1.0)
    private val fibColors = listOf(
        Color(0xFF787B86),
        Color(0xFFF23645),
        Color(0xFFFF9800),
        Color(0xFF089981),
        Color(0xFF2962FF),
        Color(0xFF00BCD4),
        Color(0xFF787B86)
    )

    fun drawAll(
        scope: DrawScope,
        drawings: List<ChartDrawing>,
        pendingTool: DrawingType?,
        pendingPoints: List<DrawingPoint>,
        livePreviewPoint: DrawingPoint?,
        previewColorHex: Long,
        previewStrokeWidthDp: Float,
        previewIsDashed: Boolean,
        selectedDrawingId: String?,
        candles: List<Candle>,
        chartWidth: Float,
        chartTop: Float,
        chartHeight: Float,
        barSpacing: Float,
        rightOffset: Float,
        minPrice: Double,
        maxPrice: Double,
        scaleMode: PriceScaleMode,
        basePrice: Double,
        textMeasurer: TextMeasurer
    ) {
        fun ptToOffset(pt: DrawingPoint): Offset {
            val idx = ChartMath.timeToIndex(pt.timeMs, candles)
            val x = ChartMath.indexToX(idx, candles.size, chartWidth, barSpacing, rightOffset)
            val y = ChartMath.priceToY(pt.price, minPrice, maxPrice, chartTop, chartHeight, scaleMode, basePrice)
            return Offset(x, y)
        }

        fun renderSingle(drawing: ChartDrawing, isSelected: Boolean) {
            val offsets = drawing.points.map(::ptToOffset)
            if (offsets.isEmpty()) return
            val color = Color(drawing.colorHex)
            val strokePx = drawing.strokeWidthDp.dp.toPx(scope)
            val pathEffect = if (drawing.isDashed) PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) else null

            when (drawing.type) {
                DrawingType.TREND_LINE -> if (offsets.size >= 2) {
                    scope.drawLine(color, offsets[0], offsets[1], strokeWidth = strokePx, pathEffect = pathEffect)
                }
                DrawingType.RAY -> if (offsets.size >= 2) {
                    val p0 = offsets[0]
                    val p1 = offsets[1]
                    val dx = p1.x - p0.x
                    val dy = p1.y - p0.y
                    val end = if (abs(dx) > 0.1f) {
                        val targetX = if (dx > 0) chartWidth else 0f
                        val t = (targetX - p0.x) / dx
                        Offset(targetX, p0.y + dy * t)
                    } else p1
                    scope.drawLine(color, p0, end, strokeWidth = strokePx, pathEffect = pathEffect)
                }
                DrawingType.HORIZONTAL_LINE -> {
                    val y = offsets[0].y
                    scope.drawLine(color, Offset(0f, y), Offset(chartWidth, y), strokeWidth = strokePx, pathEffect = pathEffect)
                    val label = ChartMath.formatPrice(drawing.points[0].price)
                    val m = textMeasurer.measure(label, TextStyle(color = Color.White, fontSize = 10.sp))
                    scope.drawRoundRect(
                        color = color,
                        topLeft = Offset(chartWidth + 2f, y - m.size.height / 2f - 2f),
                        size = Size(m.size.width + 10f, m.size.height + 4f),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                    scope.drawText(m, topLeft = Offset(chartWidth + 7f, y - m.size.height / 2f))
                }
                DrawingType.VERTICAL_LINE -> {
                    val x = offsets[0].x
                    scope.drawLine(color, Offset(x, chartTop), Offset(x, chartTop + chartHeight), strokeWidth = strokePx, pathEffect = pathEffect)
                }
                DrawingType.FIB_RETRACEMENT -> if (offsets.size >= 2) {
                    val p0 = offsets[0]
                    val p1 = offsets[1]
                    val leftX = min(p0.x, p1.x)
                    val rightX = max(p0.x, p1.x).coerceAtLeast(leftX + 80f)
                    val price0 = drawing.points[0].price
                    val price1 = drawing.points[1].price
                    val diff = price1 - price0
                    var prevY: Float? = null
                    fibLevels.forEachIndexed { idx, lvl ->
                        val lvlPrice = price1 - diff * lvl
                        val y = ChartMath.priceToY(lvlPrice, minPrice, maxPrice, chartTop, chartHeight, scaleMode, basePrice)
                        val lc = fibColors[idx % fibColors.size]
                        prevY?.let { py ->
                            scope.drawRect(
                                color = lc.copy(alpha = 0.08f),
                                topLeft = Offset(leftX, min(py, y)),
                                size = Size(rightX - leftX, abs(y - py))
                            )
                        }
                        scope.drawLine(lc, Offset(leftX, y), Offset(rightX, y), strokeWidth = 1.4f)
                        val txt = "${"%.3f".format(lvl)} (${ChartMath.formatPrice(lvlPrice)})"
                        val measured = textMeasurer.measure(txt, TextStyle(color = lc, fontSize = 10.sp))
                        scope.drawText(measured, topLeft = Offset(leftX + 4f, y - measured.size.height - 1f))
                        prevY = y
                    }
                }
                DrawingType.RECTANGLE -> if (offsets.size >= 2) {
                    val l = min(offsets[0].x, offsets[1].x)
                    val t = min(offsets[0].y, offsets[1].y)
                    val w = abs(offsets[1].x - offsets[0].x)
                    val h = abs(offsets[1].y - offsets[0].y)
                    scope.drawRect(color.copy(alpha = 0.16f), Offset(l, t), Size(w, h))
                    scope.drawRect(color, Offset(l, t), Size(w, h), style = Stroke(width = strokePx))
                }
                DrawingType.MEASURE_RANGE -> if (offsets.size >= 2) {
                    val l = min(offsets[0].x, offsets[1].x)
                    val t = min(offsets[0].y, offsets[1].y)
                    val w = abs(offsets[1].x - offsets[0].x)
                    val h = abs(offsets[1].y - offsets[0].y)
                    val delta = drawing.points[1].price - drawing.points[0].price
                    val pct = if (drawing.points[0].price != 0.0) (delta / drawing.points[0].price) * 100.0 else 0.0
                    val boxColor = if (delta >= 0) Color(0xFF089981) else Color(0xFFF23645)
                    scope.drawRect(boxColor.copy(alpha = 0.18f), Offset(l, t), Size(w, h))
                    scope.drawRect(boxColor, Offset(l, t), Size(w, h), style = Stroke(width = 1.5f))
                    val sign = if (delta >= 0) "+" else ""
                    val label = "$sign${ChartMath.formatPrice(delta)} ($sign${"%.2f".format(pct)}%)"
                    val m = textMeasurer.measure(label, TextStyle(color = Color.White, fontSize = 11.sp))
                    val bx = (l + w / 2f - m.size.width / 2f).coerceIn(4f, (chartWidth - m.size.width - 12f).coerceAtLeast(4f))
                    val by = (t - m.size.height - 10f).coerceAtLeast(chartTop + 4f)
                    scope.drawRoundRect(boxColor, Offset(bx - 6f, by - 3f), Size(m.size.width + 12f, m.size.height + 6f), CornerRadius(6f, 6f))
                    scope.drawText(m, topLeft = Offset(bx, by))
                }
                DrawingType.LONG_POSITION, DrawingType.SHORT_POSITION -> if (offsets.size >= 2) {
                    val entry = offsets[0]
                    val target = offsets[1]
                    val isLong = drawing.type == DrawingType.LONG_POSITION
                    val leftX = min(entry.x, target.x)
                    val width = abs(target.x - entry.x).coerceAtLeast(70f)
                    val profitH = abs(target.y - entry.y).coerceAtLeast(24f)
                    val stopH = profitH * 0.5f
                    val profitTop = if (isLong) entry.y - profitH else entry.y
                    val stopTop = if (isLong) entry.y else entry.y - stopH
                    scope.drawRect(Color(0xFF089981).copy(alpha = 0.22f), Offset(leftX, profitTop), Size(width, profitH))
                    scope.drawRect(Color(0xFFF23645).copy(alpha = 0.22f), Offset(leftX, stopTop), Size(width, stopH))
                    scope.drawLine(Color.White.copy(alpha = 0.8f), Offset(leftX, entry.y), Offset(leftX + width, entry.y), strokeWidth = 1.5f)
                    val rr = textMeasurer.measure("R:R 2.0", TextStyle(color = Color.White, fontSize = 10.sp))
                    scope.drawText(rr, topLeft = Offset(leftX + 6f, entry.y - rr.size.height - 2f))
                }
                DrawingType.TEXT_LABEL -> {
                    val txt = drawing.label.ifBlank { "Note" }
                    val m = textMeasurer.measure(txt, TextStyle(color = Color.White, fontSize = 12.sp))
                    scope.drawRoundRect(
                        color = color.copy(alpha = 0.88f),
                        topLeft = Offset(offsets[0].x - 6f, offsets[0].y - m.size.height / 2f - 4f),
                        size = Size(m.size.width + 12f, m.size.height + 8f),
                        cornerRadius = CornerRadius(6f, 6f)
                    )
                    scope.drawText(m, topLeft = Offset(offsets[0].x, offsets[0].y - m.size.height / 2f))
                }
                DrawingType.ARROW_UP -> {
                    val p = offsets[0]
                    val path = Path().apply {
                        moveTo(p.x, p.y - 11f)
                        lineTo(p.x - 10f, p.y + 9f)
                        lineTo(p.x + 10f, p.y + 9f)
                        close()
                    }
                    scope.drawPath(path, Color(0xFF089981))
                }
                DrawingType.ARROW_DOWN -> {
                    val p = offsets[0]
                    val path = Path().apply {
                        moveTo(p.x, p.y + 11f)
                        lineTo(p.x - 10f, p.y - 9f)
                        lineTo(p.x + 10f, p.y - 9f)
                        close()
                    }
                    scope.drawPath(path, Color(0xFFF23645))
                }
            }

            if (isSelected) {
                val outerR = 9.dp.toPx(scope)
                val innerR = 5.dp.toPx(scope)
                offsets.forEach { anchor ->
                    scope.drawCircle(color.copy(alpha = 0.28f), radius = outerR * 1.45f, center = anchor)
                    scope.drawCircle(Color.White, radius = outerR, center = anchor)
                    scope.drawCircle(color, radius = innerR, center = anchor)
                }
            }
        }

        drawings.filter { it.isVisible }.forEach { drawing ->
            renderSingle(drawing, isSelected = drawing.id == selectedDrawingId)
        }

        // Live rubber-band preview while dragging or placing a 1-point or 2-point drawing
        if (pendingTool != null) {
            if (pendingTool.requiredPoints == 1 && livePreviewPoint != null) {
                val preview = ChartDrawing(
                    id = "__preview_1pt__",
                    symbol = "",
                    type = pendingTool,
                    points = listOf(livePreviewPoint),
                    colorHex = previewColorHex,
                    strokeWidthDp = previewStrokeWidthDp,
                    isDashed = previewIsDashed
                )
                renderSingle(preview, isSelected = true)
            } else if (pendingPoints.isNotEmpty()) {
                if (livePreviewPoint != null && pendingTool.requiredPoints >= 2) {
                    val preview = ChartDrawing(
                        id = "__preview__",
                        symbol = "",
                        type = pendingTool,
                        points = listOf(pendingPoints.first(), livePreviewPoint),
                        colorHex = previewColorHex,
                        strokeWidthDp = previewStrokeWidthDp,
                        isDashed = previewIsDashed
                    )
                    renderSingle(preview, isSelected = true)
                } else {
                    val anchor = ptToOffset(pendingPoints.first())
                    scope.drawCircle(Color(previewColorHex).copy(alpha = 0.3f), radius = 14f, center = anchor)
                    scope.drawCircle(Color.White, radius = 8f, center = anchor)
                    scope.drawCircle(Color(previewColorHex), radius = 5f, center = anchor)
                }
            }
        }
    }

    /**
     * Checks if [tap] hits an anchor handle of the currently selected drawing first,
     * or hits the body of the selected drawing so it can be dragged effortlessly.
     */
    fun findGrabTarget(
        tap: Offset,
        selectedDrawing: ChartDrawing?,
        candles: List<Candle>,
        chartWidth: Float,
        chartTop: Float,
        chartHeight: Float,
        barSpacing: Float,
        rightOffset: Float,
        minPrice: Double,
        maxPrice: Double,
        scaleMode: PriceScaleMode,
        basePrice: Double,
        handleRadiusPx: Float = 44f,
        bodyTolerancePx: Float = 36f
    ): DrawingGrabTarget? {
        if (selectedDrawing == null || !selectedDrawing.isVisible || selectedDrawing.isLocked || candles.isEmpty()) {
            return null
        }
        fun ptToOffset(pt: DrawingPoint): Offset {
            val idx = ChartMath.timeToIndex(pt.timeMs, candles)
            val x = ChartMath.indexToX(idx, candles.size, chartWidth, barSpacing, rightOffset)
            val y = ChartMath.priceToY(pt.price, minPrice, maxPrice, chartTop, chartHeight, scaleMode, basePrice)
            return Offset(x, y)
        }
        val pts = selectedDrawing.points.map(::ptToOffset)
        pts.forEachIndexed { index, anchor ->
            if (hypot((tap.x - anchor.x).toDouble(), (tap.y - anchor.y).toDouble()) <= handleRadiusPx) {
                return DrawingGrabTarget.AnchorHandle(selectedDrawing, index)
            }
        }
        val bodyHit = hitTestSingle(tap, selectedDrawing, pts, chartWidth, bodyTolerancePx)
        return if (bodyHit) DrawingGrabTarget.WholeDrawing(selectedDrawing) else null
    }

    /**
     * Returns the ID of the closest visible drawing within touch tolerance of [tap], or null.
     */
    fun hitTest(
        tap: Offset,
        drawings: List<ChartDrawing>,
        candles: List<Candle>,
        chartWidth: Float,
        chartTop: Float,
        chartHeight: Float,
        barSpacing: Float,
        rightOffset: Float,
        minPrice: Double,
        maxPrice: Double,
        scaleMode: PriceScaleMode,
        basePrice: Double,
        tolerancePx: Float = 36f
    ): String? {
        if (drawings.isEmpty() || candles.isEmpty()) return null
        fun ptToOffset(pt: DrawingPoint): Offset {
            val idx = ChartMath.timeToIndex(pt.timeMs, candles)
            val x = ChartMath.indexToX(idx, candles.size, chartWidth, barSpacing, rightOffset)
            val y = ChartMath.priceToY(pt.price, minPrice, maxPrice, chartTop, chartHeight, scaleMode, basePrice)
            return Offset(x, y)
        }

        for (drawing in drawings.asReversed()) {
            if (!drawing.isVisible || drawing.points.isEmpty()) continue
            val pts = drawing.points.map(::ptToOffset)
            if (hitTestSingle(tap, drawing, pts, chartWidth, tolerancePx)) return drawing.id
        }
        return null
    }

    private fun hitTestSingle(
        tap: Offset,
        drawing: ChartDrawing,
        pts: List<Offset>,
        chartWidth: Float,
        tolerancePx: Float
    ): Boolean {
        // Direct handle proximity check first
        if (pts.any { hypot((tap.x - it.x).toDouble(), (tap.y - it.y).toDouble()) <= tolerancePx * 1.15 }) {
            return true
        }
        return when (drawing.type) {
            DrawingType.HORIZONTAL_LINE -> abs(tap.y - pts[0].y) <= tolerancePx
            DrawingType.VERTICAL_LINE -> abs(tap.x - pts[0].x) <= tolerancePx
            DrawingType.TREND_LINE -> if (pts.size >= 2) {
                pointToSegmentDist(tap, pts[0], pts[1]) <= tolerancePx
            } else false
            DrawingType.RAY -> if (pts.size >= 2) {
                val p0 = pts[0]
                val p1 = pts[1]
                val dx = p1.x - p0.x
                val dy = p1.y - p0.y
                val end = if (abs(dx) > 0.1f) {
                    val targetX = if (dx > 0) chartWidth else 0f
                    val t = (targetX - p0.x) / dx
                    Offset(targetX, p0.y + dy * t)
                } else p1
                pointToSegmentDist(tap, p0, end) <= tolerancePx
            } else false
            DrawingType.RECTANGLE, DrawingType.MEASURE_RANGE,
            DrawingType.FIB_RETRACEMENT, DrawingType.LONG_POSITION, DrawingType.SHORT_POSITION -> if (pts.size >= 2) {
                val l = min(pts[0].x, pts[1].x) - tolerancePx * 0.6f
                val r = max(pts[0].x, pts[1].x) + tolerancePx * 0.6f
                val t = min(pts[0].y, pts[1].y) - tolerancePx * 0.6f
                val b = max(pts[0].y, pts[1].y) + tolerancePx * 0.6f
                tap.x in l..r && tap.y in t..b
            } else false
            DrawingType.TEXT_LABEL, DrawingType.ARROW_UP, DrawingType.ARROW_DOWN -> {
                hypot((tap.x - pts[0].x).toDouble(), (tap.y - pts[0].y).toDouble()) <= tolerancePx * 1.4
            }
        }
    }

    private fun pointToSegmentDist(p: Offset, a: Offset, b: Offset): Float {
        val dx = b.x - a.x
        val dy = b.y - a.y
        val lenSq = dx * dx + dy * dy
        if (lenSq < 1e-4f) return hypot((p.x - a.x).toDouble(), (p.y - a.y).toDouble()).toFloat()
        val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq).coerceIn(0f, 1f)
        val projX = a.x + t * dx
        val projY = a.y + t * dy
        return hypot((p.x - projX).toDouble(), (p.y - projY).toDouble()).toFloat()
    }

    private fun androidx.compose.ui.unit.Dp.toPx(scope: DrawScope): Float = with(scope) { this@toPx.toPx() }
}
