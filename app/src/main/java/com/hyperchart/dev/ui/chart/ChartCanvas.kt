package com.hyperchart.dev.ui.chart

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.hyperchart.dev.data.local.GridMode
import com.hyperchart.dev.domain.indicators.ComputedIndicator
import com.hyperchart.dev.domain.indicators.IndicatorEngine
import com.hyperchart.dev.domain.model.Candle
import com.hyperchart.dev.domain.model.ChartDrawing
import com.hyperchart.dev.domain.model.ChartType
import com.hyperchart.dev.domain.model.DrawingPoint
import com.hyperchart.dev.domain.model.DrawingType
import com.hyperchart.dev.domain.model.PriceScaleMode
import com.hyperchart.dev.domain.model.Timeframe
import com.hyperchart.dev.ui.theme.LocalHyperChartColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun MultiPaneChartCanvas(
    symbol: String,
    candles: List<Candle>,
    compareCandles: List<Candle>,
    compareSymbol: String?,
    timeframe: Timeframe,
    chartType: ChartType,
    viewport: ChartViewportState,
    indicators: List<ComputedIndicator>,
    drawings: List<ChartDrawing>,
    activeDrawingTool: DrawingType?,
    pendingDrawingPoints: List<DrawingPoint>,
    selectedDrawingId: String?,
    drawingColorHex: Long = 0xFF2962FF,
    drawingStrokeWidthDp: Float = 2f,
    drawingIsDashed: Boolean = false,
    gridMode: GridMode = GridMode.BOTH,
    showVolume: Boolean = true,
    showLivePriceLine: Boolean = true,
    showCountdown: Boolean = true,
    showHighLowLabels: Boolean = true,
    hapticsEnabled: Boolean = true,
    crosshairIndex: Int?,
    onCrosshairChanged: (Int?) -> Unit,
    onDrawingTap: (DrawingPoint) -> Unit,
    onCommitDirectDrawing: (List<DrawingPoint>) -> Unit = {},
    onUpdateDrawingPoints: (String, List<DrawingPoint>) -> Unit = { _, _ -> },
    onSelectDrawing: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalHyperChartColors.current
    val textMeasurer = rememberTextMeasurer()
    val haptic = LocalHapticFeedback.current
    val coroutineScope = rememberCoroutineScope()

    // Zero-allocation frame caches
    val labelCache = remember(colors.isDark) { LinkedHashMap<String, TextLayoutResult>(180) }
    val reusableLinePath = remember { Path() }
    val reusableFillPath = remember { Path() }
    val reusableScratchPath = remember { Path() }

    fun measureCached(text: String, style: TextStyle): TextLayoutResult {
        val key = "${style.fontSize.value}_${style.color.value}_$text"
        return labelCache[key] ?: textMeasurer.measure(text, style).also {
            if (labelCache.size > 220) labelCache.clear()
            labelCache[key] = it
        }
    }

    val renderCandles = remember(candles, chartType) {
        if (chartType == ChartType.HEIKIN_ASHI) IndicatorEngine.toHeikinAshi(candles) else candles
    }

    val overlayIndicators = remember(indicators) { indicators.filter { it.isOverlay } }
    val subPaneIndicators = remember(indicators) { indicators.filter { !it.isOverlay }.take(2) }

    // Stable references so live WebSocket ticks NEVER cancel an active touch pan/zoom/draw gesture
    val currentCandles by rememberUpdatedState(renderCandles)
    val currentDrawings by rememberUpdatedState(drawings)
    val currentTool by rememberUpdatedState(activeDrawingTool)
    val currentPendingPts by rememberUpdatedState(pendingDrawingPoints)
    val currentSelectedId by rememberUpdatedState(selectedDrawingId)
    val currentSubPaneCount by rememberUpdatedState(subPaneIndicators.size)
    val currentCrosshair by rememberUpdatedState(crosshairIndex)
    val currentHaptics by rememberUpdatedState(hapticsEnabled)

    var flingJob by remember { mutableStateOf<Job?>(null) }

    var canvasSize by remember { mutableStateOf(Size.Zero) }
    var dragCreateStart by remember { mutableStateOf<DrawingPoint?>(null) }
    var livePreviewPoint by remember { mutableStateOf<DrawingPoint?>(null) }
    val axisWidthDp = 70.dp
    val timeAxisHeightDp = 24.dp

    val showHGrid = gridMode == GridMode.BOTH || gridMode == GridMode.HORIZONTAL
    val showVGrid = gridMode == GridMode.BOTH || gridMode == GridMode.VERTICAL

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.chartCanvas)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                // Unified stable gesture pipeline (never resets on live ticks + 120Hz inertial fling)
                .pointerInput(Unit) {
                    val axisPx = axisWidthDp.toPx()
                    val timePx = timeAxisHeightDp.toPx()
                    val handleRadiusPx = 42.dp.toPx()
                    val bodyTolPx = 34.dp.toPx()
                    val decaySpec = exponentialDecay<Float>(frictionMultiplier = 1.55f)

                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        flingJob?.cancel()
                        val candlesSnap = currentCandles
                        if (candlesSnap.isEmpty()) return@awaitEachGesture

                        val chartW = (size.width - axisPx).coerceAtLeast(1f)
                        val totalH = (size.height - timePx).coerceAtLeast(1f)
                        val subCnt = currentSubPaneCount
                        val mainH = if (subCnt == 0) totalH else totalH * (1f - 0.23f * subCnt)

                        fun offsetToPoint(o: Offset): DrawingPoint {
                            val vis = ChartMath.visibleRange(candlesSnap.size, chartW, viewport.barSpacingPx, viewport.rightOffsetBars)
                            val (minP, maxP) = ChartMath.computeVisiblePriceBounds(
                                candlesSnap, vis,
                                viewport.manualPriceScaleFactor, viewport.manualPricePanRatio, viewport.isAutoScale
                            )
                            val baseP = candlesSnap.getOrNull(vis.first)?.close ?: 1.0
                            val idx = ChartMath.xToIndex(o.x, candlesSnap.size, chartW, viewport.barSpacingPx, viewport.rightOffsetBars)
                            val tMs = ChartMath.indexToTime(idx, candlesSnap)
                            val p = ChartMath.yToPrice(o.y, minP, maxP, 0f, mainH, viewport.scaleMode, baseP)
                            return DrawingPoint(tMs, p)
                        }

                        // 1. Active Drawing Tool Mode: STRICTLY LOCKS OUT 1-finger background chart movement!
                        val tool = currentTool
                        if (tool != null) {
                            if (down.position.x > chartW || down.position.y > mainH) {
                                // Ignore touches outside main plot area without panning the chart while drawing
                                down.consume()
                                return@awaitEachGesture
                            }
                            down.consume()
                            val startPt = offsetToPoint(down.position)
                            val existingPending = currentPendingPts
                            var draggedDistance = 0f
                            var lastPos = down.position
                            var wasPinch = false

                            if (tool.requiredPoints == 1) {
                                livePreviewPoint = startPt
                            } else if (existingPending.isNotEmpty()) {
                                livePreviewPoint = startPt
                            } else {
                                dragCreateStart = startPt
                                livePreviewPoint = startPt
                            }

                            do {
                                val event = awaitPointerEvent()
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount >= 2) {
                                    // Allow 2-finger pinch zoom ONLY (zero background pan)
                                    wasPinch = true
                                    dragCreateStart = null
                                    livePreviewPoint = null
                                    val zoom = event.calculateZoom()
                                    val centroid = event.calculateCentroid(useCurrent = false)
                                    if (abs(zoom - 1f) > 0.002f && centroid != Offset.Unspecified) {
                                        viewport.zoomAt(zoom, centroid.x, chartW, currentCandles.size)
                                    }
                                    event.changes.forEach { it.consume() }
                                } else if (!wasPinch) {
                                    val ch = event.changes.firstOrNull() ?: break
                                    val clampedPos = Offset(
                                        ch.position.x.coerceIn(0f, chartW),
                                        ch.position.y.coerceIn(0f, mainH)
                                    )
                                    draggedDistance += (ch.position - lastPos).getDistance()
                                    lastPos = ch.position
                                    ch.consume()
                                    if (ch.pressed) {
                                        livePreviewPoint = offsetToPoint(clampedPos)
                                    }
                                }
                            } while (event.changes.any { it.pressed })

                            if (!wasPinch) {
                                val finalPt = livePreviewPoint ?: startPt
                                if (currentHaptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                when {
                                    tool.requiredPoints == 1 -> {
                                        onDrawingTap(finalPt)
                                    }
                                    existingPending.isNotEmpty() -> {
                                        // Complete 2nd point of a 2-tap drawing
                                        onDrawingTap(finalPt)
                                    }
                                    draggedDistance > 14f -> {
                                        // Complete 1-stroke drag-to-draw
                                        onCommitDirectDrawing(listOf(startPt, finalPt))
                                    }
                                    else -> {
                                        // First tap of a 2-tap drawing
                                        onDrawingTap(startPt)
                                    }
                                }
                            }
                            dragCreateStart = null
                            livePreviewPoint = null
                            return@awaitEachGesture
                        }

                        // 2. Grab & Drag anchor handle or body of any unlocked drawing (zero background chart pan)
                        if (down.position.x <= chartW && down.position.y <= mainH && currentDrawings.isNotEmpty()) {
                            val vis = ChartMath.visibleRange(candlesSnap.size, chartW, viewport.barSpacingPx, viewport.rightOffsetBars)
                            val (minP, maxP) = ChartMath.computeVisiblePriceBounds(
                                candlesSnap, vis,
                                viewport.manualPriceScaleFactor, viewport.manualPricePanRatio, viewport.isAutoScale
                            )
                            val baseP = candlesSnap.getOrNull(vis.first)?.close ?: 1.0
                            val preSelected = currentSelectedId?.let { id -> currentDrawings.firstOrNull { it.id == id } }
                            val grab = DrawingRenderer.findGrabTarget(
                                tap = down.position,
                                selectedDrawing = preSelected,
                                candles = candlesSnap,
                                chartWidth = chartW,
                                chartTop = 0f,
                                chartHeight = mainH,
                                barSpacing = viewport.barSpacingPx,
                                rightOffset = viewport.rightOffsetBars,
                                minPrice = minP,
                                maxPrice = maxP,
                                scaleMode = viewport.scaleMode,
                                basePrice = baseP,
                                handleRadiusPx = handleRadiusPx,
                                bodyTolerancePx = bodyTolPx
                            ) ?: run {
                                // Also allow grabbing an unselected unlocked drawing directly on first touch!
                                val hitId = DrawingRenderer.hitTest(
                                    tap = down.position,
                                    drawings = currentDrawings,
                                    candles = candlesSnap,
                                    chartWidth = chartW,
                                    chartTop = 0f,
                                    chartHeight = mainH,
                                    barSpacing = viewport.barSpacingPx,
                                    rightOffset = viewport.rightOffsetBars,
                                    minPrice = minP,
                                    maxPrice = maxP,
                                    scaleMode = viewport.scaleMode,
                                    basePrice = baseP,
                                    tolerancePx = 28.dp.toPx()
                                )
                                val hitDrawing = hitId?.let { id -> currentDrawings.firstOrNull { it.id == id } }
                                if (hitDrawing != null && !hitDrawing.isLocked) {
                                    onSelectDrawing(hitDrawing.id)
                                    DrawingRenderer.findGrabTarget(
                                        tap = down.position,
                                        selectedDrawing = hitDrawing,
                                        candles = candlesSnap,
                                        chartWidth = chartW,
                                        chartTop = 0f,
                                        chartHeight = mainH,
                                        barSpacing = viewport.barSpacingPx,
                                        rightOffset = viewport.rightOffsetBars,
                                        minPrice = minP,
                                        maxPrice = maxP,
                                        scaleMode = viewport.scaleMode,
                                        basePrice = baseP,
                                        handleRadiusPx = handleRadiusPx,
                                        bodyTolerancePx = bodyTolPx
                                    )
                                } else null
                            }

                            if (grab != null) {
                                val targetDrawing = when (grab) {
                                    is DrawingGrabTarget.AnchorHandle -> grab.drawing
                                    is DrawingGrabTarget.WholeDrawing -> grab.drawing
                                }
                                down.consume()
                                if (currentHaptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                val origPoints = targetDrawing.points
                                val startIndex = ChartMath.xToIndex(down.position.x, candlesSnap.size, chartW, viewport.barSpacingPx, viewport.rightOffsetBars)
                                val startPrice = ChartMath.yToPrice(down.position.y, minP, maxP, 0f, mainH, viewport.scaleMode, baseP)
                                val origIndices = origPoints.map { ChartMath.timeToIndex(it.timeMs, candlesSnap) }

                                do {
                                    val event = awaitPointerEvent()
                                    if (event.changes.count { it.pressed } >= 2) break
                                    val ch = event.changes.firstOrNull() ?: break
                                    ch.consume()
                                    if (ch.pressed) {
                                        val clamped = Offset(ch.position.x.coerceIn(0f, chartW), ch.position.y.coerceIn(0f, mainH))
                                        when (grab) {
                                            is DrawingGrabTarget.AnchorHandle -> {
                                                val newPt = offsetToPoint(clamped)
                                                val updated = origPoints.mapIndexed { idx, pt ->
                                                    if (idx == grab.pointIndex) newPt else pt
                                                }
                                                onUpdateDrawingPoints(targetDrawing.id, updated)
                                            }
                                            is DrawingGrabTarget.WholeDrawing -> {
                                                val curIdx = ChartMath.xToIndex(clamped.x, candlesSnap.size, chartW, viewport.barSpacingPx, viewport.rightOffsetBars)
                                                val curPrice = ChartMath.yToPrice(clamped.y, minP, maxP, 0f, mainH, viewport.scaleMode, baseP)
                                                val dIdx = curIdx - startIndex
                                                val dPrice = curPrice - startPrice
                                                val updated = origPoints.mapIndexed { idx, pt ->
                                                    DrawingPoint(
                                                        timeMs = ChartMath.indexToTime(origIndices[idx] + dIdx, candlesSnap),
                                                        price = pt.price + dPrice
                                                    )
                                                }
                                                onUpdateDrawingPoints(targetDrawing.id, updated)
                                            }
                                        }
                                    }
                                } while (event.changes.any { it.pressed })
                                return@awaitEachGesture
                            }
                        }

                        // 3. Smooth Chart Pan, Pinch-Zoom, Price Axis Scale & Inertial Momentum Fling
                        val velocityTracker = VelocityTracker()
                        var wasMultiTouch = false
                        var movedSignificantly = false
                        val startedOnAxis = down.position.x > chartW
                        velocityTracker.addPosition(down.uptimeMillis, down.position)

                        do {
                            val event = awaitPointerEvent()
                            val pressedCount = event.changes.count { it.pressed }
                            if (pressedCount >= 2) wasMultiTouch = true

                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val centroid = event.calculateCentroid(useCurrent = false)

                            if (abs(zoom - 1f) > 0.002f || pan.getDistance() > 1.5f) {
                                movedSignificantly = true
                            }

                            if (movedSignificantly) {
                                if (startedOnAxis && !wasMultiTouch) {
                                    viewport.scalePriceAxis(pan.y)
                                } else {
                                    if (abs(zoom - 1f) > 0.002f && centroid != Offset.Unspecified) {
                                        viewport.zoomAt(zoom, centroid.x, chartW, currentCandles.size)
                                    }
                                    if (abs(pan.x) > 0.1f) {
                                        viewport.panByPixels(pan.x, currentCandles.size)
                                    }
                                }
                                event.changes.forEach { ch ->
                                    if (ch.positionChanged()) {
                                        if (!wasMultiTouch && !startedOnAxis) {
                                            velocityTracker.addPosition(ch.uptimeMillis, ch.position)
                                        }
                                        ch.consume()
                                    }
                                }
                            }
                        } while (event.changes.any { it.pressed })

                        // Launch smooth 120Hz exponential inertia glide after 1-finger horizontal swipe
                        if (movedSignificantly && !wasMultiTouch && !startedOnAxis) {
                            val vx = velocityTracker.calculateVelocity().x.coerceIn(-7500f, 7500f)
                            if (abs(vx) > 140f) {
                                flingJob = coroutineScope.launch {
                                    var prevVal = 0f
                                    Animatable(0f).animateDecay(vx, decaySpec) {
                                        val dx = value - prevVal
                                        prevVal = value
                                        viewport.panByPixels(dx, currentCandles.size)
                                    }
                                }
                            }
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { offset ->
                            flingJob?.cancel()
                            val axisPx = axisWidthDp.toPx()
                            val chartW = (size.width - axisPx).coerceAtLeast(1f)
                            if (offset.x > chartW) {
                                viewport.resetPriceScale()
                            } else {
                                viewport.resetView()
                            }
                        },
                        onLongPress = { offset ->
                            flingJob?.cancel()
                            val candlesSnap = currentCandles
                            val axisPx = axisWidthDp.toPx()
                            val chartW = (size.width - axisPx).coerceAtLeast(1f)
                            if (offset.x <= chartW && candlesSnap.isNotEmpty()) {
                                val idx = ChartMath.xToIndex(
                                    offset.x, candlesSnap.size, chartW,
                                    viewport.barSpacingPx, viewport.rightOffsetBars
                                ).roundToInt().coerceIn(0, candlesSnap.lastIndex)
                                if (currentHaptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onCrosshairChanged(idx)
                            }
                        },
                        onTap = { offset ->
                            flingJob?.cancel()
                            val candlesSnap = currentCandles
                            val drawingsSnap = currentDrawings
                            val tool = currentTool
                            val axisPx = axisWidthDp.toPx()
                            val timePx = timeAxisHeightDp.toPx()
                            val chartW = (size.width - axisPx).coerceAtLeast(1f)
                            val totalH = (size.height - timePx).coerceAtLeast(1f)
                            val subCnt = currentSubPaneCount
                            val mainH = if (subCnt == 0) totalH else totalH * (1f - 0.24f * subCnt)

                            if (tool != null) {
                                // Handled exclusively by the primary drawing gesture pass above (prevents double-tap placement)
                                return@detectTapGestures
                            } else if (currentCrosshair != null) {
                                onCrosshairChanged(null)
                            } else if (offset.x <= chartW && offset.y <= mainH && candlesSnap.isNotEmpty() && drawingsSnap.isNotEmpty()) {
                                val visible = ChartMath.visibleRange(candlesSnap.size, chartW, viewport.barSpacingPx, viewport.rightOffsetBars)
                                val (minP, maxP) = ChartMath.computeVisiblePriceBounds(
                                    candlesSnap, visible,
                                    viewport.manualPriceScaleFactor, viewport.manualPricePanRatio, viewport.isAutoScale
                                )
                                val baseP = candlesSnap.getOrNull(visible.first)?.close ?: 1.0
                                val hitId = DrawingRenderer.hitTest(
                                    tap = offset,
                                    drawings = drawingsSnap,
                                    candles = candlesSnap,
                                    chartWidth = chartW,
                                    chartTop = 0f,
                                    chartHeight = mainH,
                                    barSpacing = viewport.barSpacingPx,
                                    rightOffset = viewport.rightOffsetBars,
                                    minPrice = minP,
                                    maxPrice = maxP,
                                    scaleMode = viewport.scaleMode,
                                    basePrice = baseP
                                )
                                if (hitId != null && currentHaptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectDrawing(hitId)
                            } else {
                                onSelectDrawing(null)
                            }
                        }
                    )
                }
        ) {
            canvasSize = size
            val axisW = axisWidthDp.toPx()
            val timeH = timeAxisHeightDp.toPx()
            val chartW = (size.width - axisW).coerceAtLeast(1f)
            val usableH = (size.height - timeH).coerceAtLeast(1f)
            val subCount = subPaneIndicators.size
            val mainH = if (subCount == 0) usableH else usableH * (1f - 0.23f * subCount)
            val subH = if (subCount == 0) 0f else (usableH - mainH) / subCount

            if (renderCandles.isEmpty()) return@Canvas

            val visible = ChartMath.visibleRange(renderCandles.size, chartW, viewport.barSpacingPx, viewport.rightOffsetBars)
            if (visible.isEmpty()) return@Canvas

            val (minPrice, maxPrice) = ChartMath.computeVisiblePriceBounds(
                renderCandles, visible,
                viewport.manualPriceScaleFactor, viewport.manualPricePanRatio, viewport.isAutoScale
            )
            val basePrice = renderCandles[visible.first].close

            // 1. Background grid lines (price & time)
            val priceStep = ChartMath.niceStep(maxPrice - minPrice, 6)
            val firstTick = kotlin.math.ceil(minPrice / priceStep) * priceStep
            var tickP = firstTick
            while (tickP <= maxPrice) {
                val y = ChartMath.priceToY(tickP, minPrice, maxPrice, 0f, mainH, viewport.scaleMode, basePrice)
                if (y in 12f..(mainH - 12f)) {
                    if (showHGrid) {
                        drawLine(colors.gridLine, Offset(0f, y), Offset(chartW, y), strokeWidth = 1f)
                    }
                    val label = if (viewport.scaleMode == PriceScaleMode.PERCENT) {
                        val pct = ((tickP - basePrice) / basePrice.coerceAtLeast(1e-6)) * 100.0
                        "${"%.1f".format(pct)}%"
                    } else {
                        ChartMath.formatPrice(tickP)
                    }
                    val measured = measureCached(
                        label,
                        TextStyle(color = colors.textMuted, fontSize = 11.sp, fontFeatureSettings = "tnum")
                    )
                    drawText(measured, topLeft = Offset(chartW + 8f, y - measured.size.height / 2f))
                }
                tickP += priceStep
            }

            // Vertical time grid & bottom time axis labels
            val labelEveryBars = max(1, (86.dp.toPx() / viewport.barSpacingPx).roundToInt())
            val timeFormatter = timeFormatterFor(timeframe)
            val zone = ZoneId.systemDefault()
            for (i in visible) {
                if (i % labelEveryBars == 0) {
                    val x = ChartMath.indexToX(i.toFloat(), renderCandles.size, chartW, viewport.barSpacingPx, viewport.rightOffsetBars)
                    if (x in 16f..(chartW - 16f)) {
                        if (showVGrid) {
                            drawLine(colors.gridLine, Offset(x, 0f), Offset(x, usableH), strokeWidth = 1f)
                        }
                        val tStr = timeFormatter.format(Instant.ofEpochMilli(renderCandles[i].timeMs).atZone(zone))
                        val m = measureCached(tStr, TextStyle(color = colors.textMuted, fontSize = 11.sp))
                        drawText(m, topLeft = Offset(x - m.size.width / 2f, usableH + 5f))
                    }
                }
            }

            // 2. Script background tints
            overlayIndicators.forEach { ind ->
                if (ind.bgTints.isNotEmpty()) {
                    for (i in visible) {
                        ind.bgTints[i]?.let { tint ->
                            val x = ChartMath.indexToX(i.toFloat(), renderCandles.size, chartW, viewport.barSpacingPx, viewport.rightOffsetBars)
                            drawRect(
                                color = Color(tint),
                                topLeft = Offset(x - viewport.barSpacingPx / 2f, 0f),
                                size = Size(viewport.barSpacingPx, mainH)
                            )
                        }
                    }
                }
            }

            // 3. Volume histogram overlay (bottom 15% of main pane)
            if (showVolume) {
                var maxVol = 0.0
                for (i in visible) maxVol = max(maxVol, renderCandles[i].volume)
                if (maxVol > 0.0) {
                    val volMaxH = mainH * 0.16f
                    val barW = (viewport.barSpacingPx * 0.65f).coerceAtLeast(1.5f)
                    for (i in visible) {
                        val c = renderCandles[i]
                        val x = ChartMath.indexToX(i.toFloat(), renderCandles.size, chartW, viewport.barSpacingPx, viewport.rightOffsetBars)
                        val h = ((c.volume / maxVol) * volMaxH).toFloat()
                        val col = if (c.close >= c.open) colors.bullish.copy(alpha = 0.24f) else colors.bearish.copy(alpha = 0.24f)
                        drawRect(col, Offset(x - barW / 2f, mainH - h), Size(barW, h))
                    }
                }
            }

            // 4. Overlay indicator bands (Bollinger / Ichimoku)
            overlayIndicators.forEach { ind ->
                ind.bands.forEach { band ->
                    drawBandFill(
                        band.upper, band.lower, visible, renderCandles.size, chartW,
                        viewport.barSpacingPx, viewport.rightOffsetBars,
                        minPrice, maxPrice, 0f, mainH, viewport.scaleMode, basePrice,
                        Color(band.colorHex).copy(alpha = band.alpha),
                        reusableScratchPath
                    )
                }
            }

            // 5. Price Series (Candles / Hollow / Bars / Line / Area)
            drawPriceSeries(
                candles = renderCandles,
                visible = visible,
                chartType = chartType,
                chartW = chartW,
                mainH = mainH,
                barSpacing = viewport.barSpacingPx,
                rightOffset = viewport.rightOffsetBars,
                minPrice = minPrice,
                maxPrice = maxPrice,
                scaleMode = viewport.scaleMode,
                basePrice = basePrice,
                bullColor = colors.bullish,
                bearColor = colors.bearish,
                accentColor = colors.accent,
                bgColor = colors.chartCanvas,
                linePath = reusableLinePath,
                fillPath = reusableFillPath
            )

            // 6. Compare symbol overlay (normalized to main symbol's first visible bar)
            if (compareCandles.size > 2 && compareSymbol != null) {
                val cmpBase = compareCandles.first().close.coerceAtLeast(1e-6)
                val path = Path()
                var started = false
                for (i in visible) {
                    val cIdx = ChartMath.timeToIndex(renderCandles[i].timeMs, compareCandles).roundToInt()
                    if (cIdx in compareCandles.indices) {
                        val normPrice = basePrice * (compareCandles[cIdx].close / cmpBase)
                        val x = ChartMath.indexToX(i.toFloat(), renderCandles.size, chartW, viewport.barSpacingPx, viewport.rightOffsetBars)
                        val y = ChartMath.priceToY(normPrice, minPrice, maxPrice, 0f, mainH, viewport.scaleMode, basePrice)
                        if (!started) { path.moveTo(x, y); started = true } else path.lineTo(x, y)
                    }
                }
                if (started) {
                    drawPath(path, Color(0xFFFF9800), style = Stroke(width = 2.dp.toPx()))
                }
            }

            // 7. Overlay indicator lines & PineLite markers
            overlayIndicators.forEach { ind ->
                ind.series.forEach { s ->
                    drawPlotSeries(
                        s, visible, renderCandles.size, chartW,
                        viewport.barSpacingPx, viewport.rightOffsetBars,
                        minPrice, maxPrice, 0f, mainH, viewport.scaleMode, basePrice,
                        colors.bullish, colors.bearish, reusableScratchPath
                    )
                }
                ind.markers.forEach { m ->
                    if (m.barIndex in visible) {
                        val c = renderCandles[m.barIndex]
                        val x = ChartMath.indexToX(m.barIndex.toFloat(), renderCandles.size, chartW, viewport.barSpacingPx, viewport.rightOffsetBars)
                        val anchorPrice = if (m.isAboveBar) c.high else c.low
                        val y = ChartMath.priceToY(anchorPrice, minPrice, maxPrice, 0f, mainH, viewport.scaleMode, basePrice) +
                            if (m.isAboveBar) -14f else 14f
                        val col = Color(m.colorHex)
                        val tri = Path().apply {
                            if (m.isUpArrow) {
                                moveTo(x, y - 6f); lineTo(x - 6f, y + 5f); lineTo(x + 6f, y + 5f); close()
                            } else {
                                moveTo(x, y + 6f); lineTo(x - 6f, y - 5f); lineTo(x + 6f, y - 5f); close()
                            }
                        }
                        drawPath(tri, col)
                        if (m.text.isNotEmpty()) {
                            val tm = textMeasurer.measure(m.text, TextStyle(color = col, fontSize = 9.sp))
                            val ty = if (m.isAboveBar) y - tm.size.height - 8f else y + 7f
                            drawText(tm, topLeft = Offset(x - tm.size.width / 2f, ty))
                        }
                    }
                }
            }

            // 8. Interactive Vector Drawings (including live drag-to-draw rubber-band preview)
            val effectivePendingPts = dragCreateStart?.let { listOf(it) } ?: pendingDrawingPoints
            DrawingRenderer.drawAll(
                scope = this,
                drawings = drawings,
                pendingTool = activeDrawingTool,
                pendingPoints = effectivePendingPts,
                livePreviewPoint = livePreviewPoint,
                previewColorHex = drawingColorHex,
                previewStrokeWidthDp = drawingStrokeWidthDp,
                previewIsDashed = drawingIsDashed,
                selectedDrawingId = selectedDrawingId,
                candles = renderCandles,
                chartWidth = chartW,
                chartTop = 0f,
                chartHeight = mainH,
                barSpacing = viewport.barSpacingPx,
                rightOffset = viewport.rightOffsetBars,
                minPrice = minPrice,
                maxPrice = maxPrice,
                scaleMode = viewport.scaleMode,
                basePrice = basePrice,
                textMeasurer = textMeasurer
            )

            // Optional High / Low extreme markers on visible chart range
            if (showHighLowLabels && visible.count() >= 5) {
                var hiIdx = visible.first
                var loIdx = visible.first
                for (i in visible) {
                    if (renderCandles[i].high > renderCandles[hiIdx].high) hiIdx = i
                    if (renderCandles[i].low < renderCandles[loIdx].low) loIdx = i
                }
                val hiX = ChartMath.indexToX(hiIdx.toFloat(), renderCandles.size, chartW, viewport.barSpacingPx, viewport.rightOffsetBars)
                val hiY = ChartMath.priceToY(renderCandles[hiIdx].high, minPrice, maxPrice, 0f, mainH, viewport.scaleMode, basePrice)
                val hiTxt = measureCached("Hi ${ChartMath.formatPrice(renderCandles[hiIdx].high)}", TextStyle(color = colors.textSecondary, fontSize = 10.sp, fontFeatureSettings = "tnum"))
                drawText(hiTxt, topLeft = Offset((hiX - hiTxt.size.width / 2f).coerceIn(4f, (chartW - hiTxt.size.width - 4f).coerceAtLeast(4f)), (hiY - hiTxt.size.height - 3f).coerceAtLeast(2f)))

                val loX = ChartMath.indexToX(loIdx.toFloat(), renderCandles.size, chartW, viewport.barSpacingPx, viewport.rightOffsetBars)
                val loY = ChartMath.priceToY(renderCandles[loIdx].low, minPrice, maxPrice, 0f, mainH, viewport.scaleMode, basePrice)
                val loTxt = measureCached("Lo ${ChartMath.formatPrice(renderCandles[loIdx].low)}", TextStyle(color = colors.textSecondary, fontSize = 10.sp, fontFeatureSettings = "tnum"))
                drawText(loTxt, topLeft = Offset((loX - loTxt.size.width / 2f).coerceIn(4f, (chartW - loTxt.size.width - 4f).coerceAtLeast(4f)), (loY + 3f).coerceAtMost(mainH - loTxt.size.height - 2f)))
            }

            // 9. Live current-price dotted line & TradingView right-axis badge + bar countdown (Screenshot 1)
            val lastCandle = renderCandles.last()
            val liveY = ChartMath.priceToY(lastCandle.close, minPrice, maxPrice, 0f, mainH, viewport.scaleMode, basePrice)
            val isBull = lastCandle.close >= lastCandle.open
            val liveColor = if (isBull) colors.bullish else colors.bearish
            if (showLivePriceLine && liveY in 0f..mainH) {
                drawLine(
                    color = liveColor.copy(alpha = 0.75f),
                    start = Offset(0f, liveY),
                    end = Offset(chartW, liveY),
                    strokeWidth = 1.2f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
                )
                val priceStr = ChartMath.formatPrice(lastCandle.close)
                val pMeasured = measureCached(
                    priceStr,
                    TextStyle(color = Color.White, fontSize = 11.sp, fontFeatureSettings = "tnum")
                )
                val extraCountdownH = if (showCountdown && timeframe.durationMs <= 86_400_000L) 13f else 0f
                val pillH = pMeasured.size.height + 8f + extraCountdownH
                drawRoundRect(
                    color = liveColor,
                    topLeft = Offset(chartW + 2f, liveY - pillH / 2f),
                    size = Size(axisW - 4f, pillH),
                    cornerRadius = CornerRadius(4f, 4f)
                )
                drawText(pMeasured, topLeft = Offset(chartW + 7f, liveY - pillH / 2f + 4f))

                if (extraCountdownH > 0f) {
                    val remMs = ((lastCandle.timeMs + timeframe.durationMs) - System.currentTimeMillis()).coerceAtLeast(0L)
                    val mins = (remMs / 60_000L) % 60L
                    val secs = (remMs / 1_000L) % 60L
                    val hrs = remMs / 3_600_000L
                    val cdStr = if (hrs > 0) "%02d:%02d:%02d".format(hrs, mins, secs) else "%02d:%02d".format(mins, secs)
                    val cdM = measureCached(cdStr, TextStyle(color = Color.White.copy(alpha = 0.88f), fontSize = 9.sp, fontFeatureSettings = "tnum"))
                    drawText(cdM, topLeft = Offset(chartW + 7f, liveY - pillH / 2f + pMeasured.size.height + 4f))
                }

                // Symbol mini-tag left of price pill (matching DJI | 50,461.04 in Screenshot 1)
                val symShort = symbol.removePrefix("^").removeSuffix("=X").take(5)
                val sMeasured = measureCached(symShort, TextStyle(color = Color.White, fontSize = 10.sp))
                val sW = sMeasured.size.width + 10f
                val tagH = pMeasured.size.height + 8f
                drawRoundRect(
                    color = liveColor.copy(alpha = 0.9f),
                    topLeft = Offset(chartW - sW - 4f, liveY - tagH / 2f),
                    size = Size(sW, tagH),
                    cornerRadius = CornerRadius(4f, 4f)
                )
                drawText(sMeasured, topLeft = Offset(chartW - sW + 1f, liveY - sMeasured.size.height / 2f))
            }

            // 10. Synchronized Sub-Panes (RSI, MACD, Stochastic, ATR, PineLite overlay=false)
            subPaneIndicators.forEachIndexed { idx, sub ->
                val paneTop = mainH + idx * subH
                drawLine(colors.border, Offset(0f, paneTop), Offset(size.width, paneTop), strokeWidth = 1f)

                var sMin = sub.fixedMin ?: Double.POSITIVE_INFINITY
                var sMax = sub.fixedMax ?: Double.NEGATIVE_INFINITY
                if (sub.fixedMin == null || sub.fixedMax == null) {
                    sub.series.forEach { ser ->
                        for (i in visible) {
                            val v = ser.values.getOrNull(i) ?: Double.NaN
                            if (!v.isNaN()) {
                                if (sub.fixedMin == null) sMin = min(sMin, v)
                                if (sub.fixedMax == null) sMax = max(sMax, v)
                            }
                        }
                    }
                    if (sMin == Double.POSITIVE_INFINITY || sMax == Double.NEGATIVE_INFINITY) { sMin = 0.0; sMax = 100.0 }
                    val pad = (sMax - sMin).coerceAtLeast(1e-4) * 0.12
                    if (sub.fixedMin == null) sMin -= pad
                    if (sub.fixedMax == null) sMax += pad
                }

                // HLines (e.g. RSI 70/30)
                sub.hLines.forEach { hl ->
                    val y = ChartMath.priceToY(hl.value, sMin, sMax, paneTop + 6f, subH - 12f, PriceScaleMode.LINEAR, 1.0)
                    if (y in paneTop..(paneTop + subH)) {
                        drawLine(
                            color = Color(hl.colorHex).copy(alpha = 0.45f),
                            start = Offset(0f, y),
                            end = Offset(chartW, y),
                            strokeWidth = 1f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                        )
                        val hm = textMeasurer.measure(hl.label, TextStyle(color = colors.textMuted, fontSize = 10.sp))
                        drawText(hm, topLeft = Offset(chartW + 8f, y - hm.size.height / 2f))
                    }
                }

                sub.series.forEach { s ->
                    drawPlotSeries(
                        s, visible, renderCandles.size, chartW,
                        viewport.barSpacingPx, viewport.rightOffsetBars,
                        sMin, sMax, paneTop + 6f, subH - 12f, PriceScaleMode.LINEAR, 1.0,
                        colors.bullish, colors.bearish, reusableScratchPath
                    )
                }

                // Sub-pane title label
                val titleM = textMeasurer.measure(sub.title, TextStyle(color = colors.textSecondary, fontSize = 10.sp))
                drawText(titleM, topLeft = Offset(8f, paneTop + 4f))
            }

            // Axis separator borders
            drawLine(colors.border, Offset(chartW, 0f), Offset(chartW, usableH), strokeWidth = 1f)
            drawLine(colors.border, Offset(0f, usableH), Offset(size.width, usableH), strokeWidth = 1f)

            // 11. Interactive Crosshair
            crosshairIndex?.takeIf { it in renderCandles.indices }?.let { cIdx ->
                val c = renderCandles[cIdx]
                val cx = ChartMath.indexToX(cIdx.toFloat(), renderCandles.size, chartW, viewport.barSpacingPx, viewport.rightOffsetBars)
                val cy = ChartMath.priceToY(c.close, minPrice, maxPrice, 0f, mainH, viewport.scaleMode, basePrice)
                val dash = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                drawLine(colors.crosshair, Offset(cx, 0f), Offset(cx, usableH), strokeWidth = 1f, pathEffect = dash)
                drawLine(colors.crosshair, Offset(0f, cy), Offset(chartW, cy), strokeWidth = 1f, pathEffect = dash)
                drawCircle(colors.accent, radius = 4.5f, center = Offset(cx, cy))

                // Crosshair Y price pill
                val pText = ChartMath.formatPrice(c.close)
                val pm = textMeasurer.measure(pText, TextStyle(color = Color.White, fontSize = 11.sp, fontFeatureSettings = "tnum"))
                drawRoundRect(
                    color = Color(0xFF363A45),
                    topLeft = Offset(chartW + 2f, cy - pm.size.height / 2f - 4f),
                    size = Size(axisW - 4f, pm.size.height + 8f),
                    cornerRadius = CornerRadius(4f, 4f)
                )
                drawText(pm, topLeft = Offset(chartW + 7f, cy - pm.size.height / 2f))

                // Crosshair X time pill
                val tStr = CROSSHAIR_TIME_FMT.format(Instant.ofEpochMilli(c.timeMs).atZone(zone))
                val tm = measureCached(tStr, TextStyle(color = Color.White, fontSize = 10.sp))
                val tx = (cx - tm.size.width / 2f).coerceIn(4f, (chartW - tm.size.width - 8f).coerceAtLeast(4f))
                drawRoundRect(
                    color = Color(0xFF363A45),
                    topLeft = Offset(tx - 4f, usableH + 2f),
                    size = Size(tm.size.width + 8f, timeH - 4f),
                    cornerRadius = CornerRadius(4f, 4f)
                )
                drawText(tm, topLeft = Offset(tx, usableH + 5f))
            }
        }
    }
}

private fun DrawScope.drawPriceSeries(
    candles: List<Candle>,
    visible: IntRange,
    chartType: ChartType,
    chartW: Float,
    mainH: Float,
    barSpacing: Float,
    rightOffset: Float,
    minPrice: Double,
    maxPrice: Double,
    scaleMode: PriceScaleMode,
    basePrice: Double,
    bullColor: Color,
    bearColor: Color,
    accentColor: Color,
    bgColor: Color,
    linePath: Path,
    fillPath: Path
) {
    // Decimate when zoomed way out so >400 bars never overdraw the same pixel columns
    val stride = if (barSpacing < 2.2f && (visible.last - visible.first) > 360) {
        max(1, (2.2f / barSpacing).roundToInt())
    } else 1

    when (chartType) {
        ChartType.LINE, ChartType.AREA -> {
            linePath.rewind()
            fillPath.rewind()
            var firstX = 0f
            var lastX = 0f
            var started = false
            var i = visible.first
            while (i <= visible.last) {
                val x = ChartMath.indexToX(i.toFloat(), candles.size, chartW, barSpacing, rightOffset)
                val y = ChartMath.priceToY(candles[i].close, minPrice, maxPrice, 0f, mainH, scaleMode, basePrice)
                if (!started) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, mainH)
                    fillPath.lineTo(x, y)
                    firstX = x
                    started = true
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
                lastX = x
                i += stride
            }
            if (started) {
                if (chartType == ChartType.AREA) {
                    fillPath.lineTo(lastX, mainH)
                    fillPath.lineTo(firstX, mainH)
                    fillPath.close()
                    drawPath(
                        fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(accentColor.copy(alpha = 0.28f), accentColor.copy(alpha = 0.0f)),
                            startY = 0f,
                            endY = mainH
                        )
                    )
                }
                drawPath(linePath, accentColor, style = Stroke(width = 2.dp.toPx()))
            }
        }
        ChartType.BAR -> {
            val tickW = (barSpacing * 0.35f).coerceAtLeast(2f)
            val strokeW = (barSpacing * 0.14f).coerceIn(1.2f, 2.5f)
            for (i in visible) {
                val c = candles[i]
                val x = ChartMath.indexToX(i.toFloat(), candles.size, chartW, barSpacing, rightOffset)
                val yO = ChartMath.priceToY(c.open, minPrice, maxPrice, 0f, mainH, scaleMode, basePrice)
                val yH = ChartMath.priceToY(c.high, minPrice, maxPrice, 0f, mainH, scaleMode, basePrice)
                val yL = ChartMath.priceToY(c.low, minPrice, maxPrice, 0f, mainH, scaleMode, basePrice)
                val yC = ChartMath.priceToY(c.close, minPrice, maxPrice, 0f, mainH, scaleMode, basePrice)
                val col = if (c.close >= c.open) bullColor else bearColor
                drawLine(col, Offset(x, yH), Offset(x, yL), strokeWidth = strokeW)
                drawLine(col, Offset(x - tickW, yO), Offset(x, yO), strokeWidth = strokeW)
                drawLine(col, Offset(x, yC), Offset(x + tickW, yC), strokeWidth = strokeW)
            }
        }
        ChartType.CANDLESTICK, ChartType.HOLLOW_CANDLES, ChartType.HEIKIN_ASHI -> {
            val bodyW = (barSpacing * stride * 0.66f).coerceIn(1.5f, 36f)
            val wickW = (barSpacing * 0.1f).coerceIn(1f, 2.2f)
            var i = visible.first
            while (i <= visible.last) {
                val c = candles[i]
                val x = ChartMath.indexToX(i.toFloat(), candles.size, chartW, barSpacing, rightOffset)
                val yO = ChartMath.priceToY(c.open, minPrice, maxPrice, 0f, mainH, scaleMode, basePrice)
                val yH = ChartMath.priceToY(c.high, minPrice, maxPrice, 0f, mainH, scaleMode, basePrice)
                val yL = ChartMath.priceToY(c.low, minPrice, maxPrice, 0f, mainH, scaleMode, basePrice)
                val yC = ChartMath.priceToY(c.close, minPrice, maxPrice, 0f, mainH, scaleMode, basePrice)
                val isBull = c.close >= c.open
                val col = if (isBull) bullColor else bearColor
                drawLine(col, Offset(x, yH), Offset(x, yL), strokeWidth = wickW)
                val top = min(yO, yC)
                val h = abs(yC - yO).coerceAtLeast(1.2f)
                if (chartType == ChartType.HOLLOW_CANDLES && isBull) {
                    drawRect(bgColor, Offset(x - bodyW / 2f, top), Size(bodyW, h))
                    drawRect(col, Offset(x - bodyW / 2f, top), Size(bodyW, h), style = Stroke(width = 1.4f))
                } else {
                    drawRect(col, Offset(x - bodyW / 2f, top), Size(bodyW, h))
                }
                i += stride
            }
        }
    }
}

private fun DrawScope.drawPlotSeries(
    series: com.hyperchart.dev.domain.indicators.PlotSeries,
    visible: IntRange,
    totalBars: Int,
    chartW: Float,
    barSpacing: Float,
    rightOffset: Float,
    minVal: Double,
    maxVal: Double,
    topPx: Float,
    heightPx: Float,
    scaleMode: PriceScaleMode,
    basePrice: Double,
    bullColor: Color,
    bearColor: Color,
    scratchPath: Path
) {
    if (series.isHistogram) {
        val zeroY = ChartMath.priceToY(0.0, minVal, maxVal, topPx, heightPx, PriceScaleMode.LINEAR, 1.0)
        val barW = (barSpacing * 0.55f).coerceAtLeast(1.5f)
        for (i in visible) {
            val v = series.values.getOrNull(i) ?: continue
            if (v.isNaN()) continue
            val x = ChartMath.indexToX(i.toFloat(), totalBars, chartW, barSpacing, rightOffset)
            val y = ChartMath.priceToY(v, minVal, maxVal, topPx, heightPx, PriceScaleMode.LINEAR, 1.0)
            val col = if (v >= 0.0) bullColor.copy(alpha = 0.65f) else bearColor.copy(alpha = 0.65f)
            drawRect(col, Offset(x - barW / 2f, min(y, zeroY)), Size(barW, abs(y - zeroY).coerceAtLeast(1f)))
        }
        return
    }

    if (series.isDots) {
        val col = Color(series.colorHex)
        for (i in visible) {
            val v = series.values.getOrNull(i) ?: continue
            if (v.isNaN()) continue
            val x = ChartMath.indexToX(i.toFloat(), totalBars, chartW, barSpacing, rightOffset)
            val y = ChartMath.priceToY(v, minVal, maxVal, topPx, heightPx, scaleMode, basePrice)
            drawCircle(col, radius = 2.5f, center = Offset(x, y))
        }
        return
    }

    scratchPath.rewind()
    var started = false
    for (i in visible) {
        val v = series.values.getOrNull(i) ?: Double.NaN
        if (v.isNaN()) {
            started = false
            continue
        }
        val x = ChartMath.indexToX(i.toFloat(), totalBars, chartW, barSpacing, rightOffset)
        val y = ChartMath.priceToY(v, minVal, maxVal, topPx, heightPx, scaleMode, basePrice)
        if (!started) { scratchPath.moveTo(x, y); started = true } else scratchPath.lineTo(x, y)
    }
    val effect = if (series.isDashed) PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f) else null
    drawPath(
        path = scratchPath,
        color = Color(series.colorHex),
        style = Stroke(width = series.strokeWidthDp.dp.toPx(), pathEffect = effect)
    )
}

private fun DrawScope.drawBandFill(
    upper: DoubleArray,
    lower: DoubleArray,
    visible: IntRange,
    totalBars: Int,
    chartW: Float,
    barSpacing: Float,
    rightOffset: Float,
    minVal: Double,
    maxVal: Double,
    topPx: Float,
    heightPx: Float,
    scaleMode: PriceScaleMode,
    basePrice: Double,
    color: Color,
    scratchPath: Path
) {
    var firstIdx = -1
    var lastIdx = -1
    scratchPath.rewind()
    for (i in visible) {
        val u = upper.getOrNull(i) ?: Double.NaN
        val l = lower.getOrNull(i) ?: Double.NaN
        if (!u.isNaN() && !l.isNaN()) {
            val x = ChartMath.indexToX(i.toFloat(), totalBars, chartW, barSpacing, rightOffset)
            val y = ChartMath.priceToY(u, minVal, maxVal, topPx, heightPx, scaleMode, basePrice)
            if (firstIdx == -1) {
                firstIdx = i
                scratchPath.moveTo(x, y)
            } else {
                scratchPath.lineTo(x, y)
            }
            lastIdx = i
        }
    }
    if (firstIdx == -1 || firstIdx == lastIdx) return
    for (i in lastIdx downTo firstIdx) {
        val l = lower.getOrNull(i) ?: Double.NaN
        val u = upper.getOrNull(i) ?: Double.NaN
        if (!u.isNaN() && !l.isNaN()) {
            val x = ChartMath.indexToX(i.toFloat(), totalBars, chartW, barSpacing, rightOffset)
            val y = ChartMath.priceToY(l, minVal, maxVal, topPx, heightPx, scaleMode, basePrice)
            scratchPath.lineTo(x, y)
        }
    }
    scratchPath.close()
    drawPath(scratchPath, color)
}

private val FMT_INTRADAY = DateTimeFormatter.ofPattern("HH:mm")
private val FMT_HOURLY = DateTimeFormatter.ofPattern("dd MMM")
private val FMT_DAILY = DateTimeFormatter.ofPattern("MMM yy")
private val FMT_WEEKLY = DateTimeFormatter.ofPattern("yyyy")
private val CROSSHAIR_TIME_FMT = DateTimeFormatter.ofPattern("dd MMM HH:mm")

private fun timeFormatterFor(timeframe: Timeframe): DateTimeFormatter = when (timeframe) {
    Timeframe.M1, Timeframe.M5, Timeframe.M15, Timeframe.M30 -> FMT_INTRADAY
    Timeframe.H1, Timeframe.H4 -> FMT_HOURLY
    Timeframe.D1 -> FMT_DAILY
    Timeframe.W1, Timeframe.MO1 -> FMT_WEEKLY
}
