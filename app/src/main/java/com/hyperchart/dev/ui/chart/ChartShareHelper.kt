package com.hyperchart.dev.ui.chart

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.core.content.FileProvider
import com.hyperchart.dev.domain.model.Candle
import com.hyperchart.dev.domain.model.Timeframe
import java.io.File
import java.io.FileOutputStream

object ChartShareHelper {

    fun shareChartSnapshot(
        context: Context,
        symbol: String,
        name: String,
        timeframe: Timeframe,
        candles: List<Candle>,
        isDark: Boolean
    ) {
        if (candles.isEmpty()) return
        val w = 1200
        val h = 720
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(if (isDark) 0xFF0D0E12.toInt() else 0xFFFFFFFF.toInt())

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (isDark) 0xFFF0F3FA.toInt() else 0xFF131722.toInt()
            textSize = 36f
            isFakeBoldText = true
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF787B86.toInt()
            textSize = 24f
        }
        val last = candles.last()
        c.drawText("$symbol · ${timeframe.label} · ${ChartMath.formatPrice(last.close)}", 36f, 56f, textPaint)
        c.drawText("$name — HyperChart", 36f, 92f, subPaint)

        val visible = candles.takeLast(80)
        val minP = visible.minOf { it.low } * 0.995
        val maxP = visible.maxOf { it.high } * 1.005
        val range = (maxP - minP).coerceAtLeast(1e-5)
        val top = 120f
        val plotH = h - 180f
        val left = 36f
        val plotW = w - 120f
        val step = plotW / visible.size.coerceAtLeast(1)

        val bullPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF089981.toInt(); strokeWidth = 2.5f }
        val bearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFF23645.toInt(); strokeWidth = 2.5f }

        visible.forEachIndexed { idx, bar ->
            val x = left + idx * step + step / 2f
            fun py(p: Double) = (top + plotH * (1.0 - (p - minP) / range)).toFloat()
            val paint = if (bar.close >= bar.open) bullPaint else bearPaint
            c.drawLine(x, py(bar.high), x, py(bar.low), paint)
            val yO = py(bar.open)
            val yC = py(bar.close)
            c.drawRect(x - step * 0.32f, minOf(yO, yC), x + step * 0.32f, maxOf(yO, yC).coerceAtLeast(minOf(yO, yC) + 2f), paint)
        }

        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "hyperchart_${symbol.replace(Regex("[^A-Za-z0-9]"), "_")}.png")
        FileOutputStream(file).use { bmp.compress(Bitmap.CompressFormat.PNG, 95, it) }

        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, "$symbol (${timeframe.label}) — ${ChartMath.formatPrice(last.close)} via HyperChart")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Chart Snapshot"))
    }

    fun shareLayoutJson(context: Context, layoutName: String, jsonPayload: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "HyperChart Layout: $layoutName")
            putExtra(Intent.EXTRA_TEXT, jsonPayload)
        }
        context.startActivity(Intent.createChooser(intent, "Share Chart Layout"))
    }
}
