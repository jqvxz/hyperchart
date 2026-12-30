package com.hyperchart.dev.domain.script

import com.hyperchart.dev.data.local.CustomScriptEntity

object BuiltInScripts {
    val all: List<CustomScriptEntity> = listOf(
        CustomScriptEntity(
            name = "Golden / Death Cross Signals",
            description = "Plots EMA 50 & EMA 200 with automatic BUY / SELL crossover markers.",
            isOverlay = true,
            isBuiltIn = true,
            code = """
//@version=5
indicator("Golden / Death Cross", overlay=true)
fastLen = input.int(20, "Fast EMA")
slowLen = input.int(50, "Slow EMA")
fastEma = ta.ema(close, fastLen)
slowEma = ta.ema(close, slowLen)
plot(fastEma, title="Fast EMA", color=color.blue, linewidth=2)
plot(slowEma, title="Slow EMA", color=color.orange, linewidth=2)
bull = ta.crossover(fastEma, slowEma)
bear = ta.crossunder(fastEma, slowEma)
plotshape(bull, style=shape.triangleup, location=location.belowbar, color=color.green, text="BUY")
plotshape(bear, style=shape.triangledown, location=location.abovebar, color=color.red, text="SELL")
            """.trimIndent()
        ),
        CustomScriptEntity(
            name = "EMA Ribbon (8 / 13 / 21 / 34 / 55)",
            description = "Five-layer Fibonacci EMA trend ribbon for momentum clarity.",
            isOverlay = true,
            isBuiltIn = true,
            code = """
//@version=5
indicator("EMA Ribbon", overlay=true)
plot(ta.ema(close, 8), title="EMA 8", color=color.aqua, linewidth=1)
plot(ta.ema(close, 13), title="EMA 13", color=color.blue, linewidth=1)
plot(ta.ema(close, 21), title="EMA 21", color=color.purple, linewidth=1)
plot(ta.ema(close, 34), title="EMA 34", color=color.orange, linewidth=2)
plot(ta.ema(close, 55), title="EMA 55", color=color.red, linewidth=2)
            """.trimIndent()
        ),
        CustomScriptEntity(
            name = "Bollinger Breakout Strategy",
            description = "20-period Bollinger Bands with breakout entry markers.",
            isOverlay = true,
            isBuiltIn = true,
            code = """
//@version=5
indicator("BB Breakout", overlay=true)
[mid, upper, lower] = ta.bb(close, 20, 2.0)
plot(upper, title="Upper BB", color=color.blue, linewidth=1)
plot(mid, title="Basis", color=color.orange, linewidth=1)
plot(lower, title="Lower BB", color=color.blue, linewidth=1)
longSig = ta.crossover(close, lower)
shortSig = ta.crossunder(close, upper)
plotshape(longSig, style=shape.triangleup, location=location.belowbar, color=color.green, text="LONG")
plotshape(shortSig, style=shape.triangledown, location=location.abovebar, color=color.red, text="SHORT")
            """.trimIndent()
        ),
        CustomScriptEntity(
            name = "RSI Extreme Reversal",
            description = "14-period RSI pane with overbought (70) and oversold (30) zones.",
            isOverlay = false,
            isBuiltIn = true,
            code = """
//@version=5
indicator("RSI Reversal", overlay=false)
r = ta.rsi(close, 14)
plot(r, title="RSI 14", color=color.purple, linewidth=2)
hline(70, "Overbought", color=color.red)
hline(50, "Midline", color=color.gray)
hline(30, "Oversold", color=color.green)
            """.trimIndent()
        ),
        CustomScriptEntity(
            name = "VWAP Mean-Reversion Bands",
            description = "VWAP center line with +/- 1.5 standard deviation dynamic bands.",
            isOverlay = true,
            isBuiltIn = true,
            code = """
//@version=5
indicator("VWAP Bands", overlay=true)
v = ta.vwap
sd = ta.stdev(close, 20)
plot(v, title="VWAP", color=color.aqua, linewidth=2)
plot(v + sd * 1.5, title="VWAP +1.5SD", color=color.green, linewidth=1)
plot(v - sd * 1.5, title="VWAP -1.5SD", color=color.red, linewidth=1)
            """.trimIndent()
        ),
        CustomScriptEntity(
            name = "MACD Momentum Shift",
            description = "Classic MACD (12, 26, 9) sub-pane with signal crossover tracking.",
            isOverlay = false,
            isBuiltIn = true,
            code = """
//@version=5
indicator("MACD Shift", overlay=false)
[m, s, h] = ta.macd(close, 12, 26, 9)
plot(m, title="MACD", color=color.blue, linewidth=2)
plot(s, title="Signal", color=color.orange, linewidth=2)
hline(0, "Zero", color=color.gray)
            """.trimIndent()
        )
    )
}
