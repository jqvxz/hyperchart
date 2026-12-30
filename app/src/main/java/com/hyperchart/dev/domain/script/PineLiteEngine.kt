package com.hyperchart.dev.domain.script

import com.hyperchart.dev.domain.indicators.ComputedIndicator
import com.hyperchart.dev.domain.indicators.IndicatorEngine
import com.hyperchart.dev.domain.indicators.PlotHLine
import com.hyperchart.dev.domain.indicators.PlotSeries
import com.hyperchart.dev.domain.indicators.PlotSignalMarker
import com.hyperchart.dev.domain.model.Candle
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class PineExecutionResult(
    val computed: ComputedIndicator? = null,
    val error: String? = null
)

/**
 * Sandboxed PineLite (Pine Script v5 subset) parser and vectorized series evaluator.
 * Supports: indicator(), input.int/float(), assignments, tuple destructuring ([a,b,c]=...),
 * historical indexing (close[1]), ta.* & math.* functions, ternary expressions,
 * plot(), hline(), plotshape(), and bgcolor().
 */
object PineLiteEngine {

    private enum class TokType {
        IDENT, NUMBER, STRING,
        PLUS, MINUS, STAR, SLASH, PERCENT,
        GT, LT, GTE, LTE, EQ, NEQ, ASSIGN,
        LPAREN, RPAREN, LBRACKET, RBRACKET, COMMA, QUESTION, COLON,
        AND, OR, NOT, EOF
    }

    private data class Tok(val type: TokType, val text: String)

    private sealed class Value {
        data class Series(val data: DoubleArray) : Value()
        data class Str(val text: String) : Value()
        data class ColorVal(val argb: Long) : Value()
        data class Tuple(val items: List<Value>) : Value()
    }

    fun evaluate(scriptId: String, code: String, candles: List<Candle>): PineExecutionResult {
        if (candles.isEmpty()) {
            return PineExecutionResult(ComputedIndicator(scriptId, "Script", true))
        }
        return runCatching {
            val n = candles.size
            val env = mutableMapOf<String, Value>()
            val opens = DoubleArray(n) { candles[it].open }
            val highs = DoubleArray(n) { candles[it].high }
            val lows = DoubleArray(n) { candles[it].low }
            val closes = DoubleArray(n) { candles[it].close }
            val volumes = DoubleArray(n) { candles[it].volume }

            env["open"] = Value.Series(opens)
            env["high"] = Value.Series(highs)
            env["low"] = Value.Series(lows)
            env["close"] = Value.Series(closes)
            env["volume"] = Value.Series(volumes)
            env["hl2"] = Value.Series(DoubleArray(n) { (highs[it] + lows[it]) / 2.0 })
            env["hlc3"] = Value.Series(DoubleArray(n) { (highs[it] + lows[it] + closes[it]) / 3.0 })
            env["ohlc4"] = Value.Series(DoubleArray(n) { (opens[it] + highs[it] + lows[it] + closes[it]) / 4.0 })
            env["bar_index"] = Value.Series(DoubleArray(n) { it.toDouble() })
            env["ta.vwap"] = Value.Series(IndicatorEngine.vwap(highs, lows, closes, volumes))
            env["na"] = Value.Series(DoubleArray(n) { Double.NaN })
            env["true"] = Value.Series(DoubleArray(n) { 1.0 })
            env["false"] = Value.Series(DoubleArray(n) { 0.0 })

            // Built-in color & location constants
            val colorMap = mapOf(
                "color.blue" to 0xFF2962FFL,
                "color.red" to 0xFFF23645L,
                "color.green" to 0xFF089981L,
                "color.teal" to 0xFF089981L,
                "color.orange" to 0xFFFF9800L,
                "color.purple" to 0xFFAB47BCL,
                "color.yellow" to 0xFFFFEB3BL,
                "color.aqua" to 0xFF00BCD4L,
                "color.white" to 0xFFF0F3FAL,
                "color.gray" to 0xFF787B86L
            )
            colorMap.forEach { (k, v) -> env[k] = Value.ColorVal(v) }
            env["location.abovebar"] = Value.Str("abovebar")
            env["location.belowbar"] = Value.Str("belowbar")
            env["shape.triangleup"] = Value.Str("triangleup")
            env["shape.triangledown"] = Value.Str("triangledown")

            var title = "Custom Script"
            var isOverlay = true
            val plots = mutableListOf<PlotSeries>()
            val hLines = mutableListOf<PlotHLine>()
            val markers = mutableListOf<PlotSignalMarker>()
            val bgTints = mutableMapOf<Int, Long>()

            val ctx = EvalContext(
                n = n,
                highs = highs,
                lows = lows,
                closes = closes,
                volumes = volumes,
                env = env,
                onIndicator = { t, ov -> title = t; isOverlay = ov },
                onPlot = { plots += it },
                onHLine = { hLines += it },
                onMarker = { markers += it },
                onBgTint = { bar, color -> bgTints[bar] = color }
            )

            val lines = code.lines()
            for ((lineIdx, rawLine) in lines.withIndex()) {
                val stripped = stripComment(rawLine).trim()
                if (stripped.isEmpty()) continue
                try {
                    val tokens = tokenize(stripped)
                    if (tokens.size <= 1) continue
                    val parser = LineParser(tokens, ctx)
                    parser.executeStatement()
                } catch (e: Exception) {
                    return PineExecutionResult(error = "Line ${lineIdx + 1}: ${e.message ?: "Syntax error"}")
                }
            }

            PineExecutionResult(
                computed = ComputedIndicator(
                    id = scriptId,
                    title = title,
                    isOverlay = isOverlay,
                    series = plots,
                    hLines = hLines,
                    markers = markers,
                    bgTints = bgTints
                )
            )
        }.getOrElse { e ->
            PineExecutionResult(error = e.message ?: "Script evaluation error")
        }
    }

    private fun stripComment(line: String): String {
        var inString = false
        var quoteChar = '"'
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (inString) {
                if (c == quoteChar) inString = false
            } else {
                if (c == '"' || c == '\'') {
                    inString = true
                    quoteChar = c
                } else if (c == '/' && i + 1 < line.length && line[i + 1] == '/') {
                    return line.substring(0, i)
                }
            }
            i++
        }
        return line
    }

    private fun tokenize(input: String): List<Tok> {
        val out = mutableListOf<Tok>()
        var i = 0
        while (i < input.length) {
            val c = input[i]
            when {
                c.isWhitespace() -> i++
                c == '"' || c == '\'' -> {
                    val quote = c
                    val start = ++i
                    while (i < input.length && input[i] != quote) i++
                    out += Tok(TokType.STRING, input.substring(start, i))
                    if (i < input.length) i++
                }
                c.isDigit() || (c == '.' && i + 1 < input.length && input[i + 1].isDigit()) -> {
                    val start = i
                    while (i < input.length && (input[i].isDigit() || input[i] == '.')) i++
                    out += Tok(TokType.NUMBER, input.substring(start, i))
                }
                c.isLetter() || c == '_' -> {
                    val start = i
                    while (i < input.length && (input[i].isLetterOrDigit() || input[i] == '_' || input[i] == '.')) i++
                    val word = input.substring(start, i)
                    val type = when (word) {
                        "and" -> TokType.AND
                        "or" -> TokType.OR
                        "not" -> TokType.NOT
                        else -> TokType.IDENT
                    }
                    out += Tok(type, word)
                }
                c == '>' && i + 1 < input.length && input[i + 1] == '=' -> { out += Tok(TokType.GTE, ">="); i += 2 }
                c == '<' && i + 1 < input.length && input[i + 1] == '=' -> { out += Tok(TokType.LTE, "<="); i += 2 }
                c == '=' && i + 1 < input.length && input[i + 1] == '=' -> { out += Tok(TokType.EQ, "=="); i += 2 }
                c == '!' && i + 1 < input.length && input[i + 1] == '=' -> { out += Tok(TokType.NEQ, "!="); i += 2 }
                c == '+' -> { out += Tok(TokType.PLUS, "+"); i++ }
                c == '-' -> { out += Tok(TokType.MINUS, "-"); i++ }
                c == '*' -> { out += Tok(TokType.STAR, "*"); i++ }
                c == '/' -> { out += Tok(TokType.SLASH, "/"); i++ }
                c == '%' -> { out += Tok(TokType.PERCENT, "%"); i++ }
                c == '>' -> { out += Tok(TokType.GT, ">"); i++ }
                c == '<' -> { out += Tok(TokType.LT, "<"); i++ }
                c == '=' -> { out += Tok(TokType.ASSIGN, "="); i++ }
                c == '(' -> { out += Tok(TokType.LPAREN, "("); i++ }
                c == ')' -> { out += Tok(TokType.RPAREN, ")"); i++ }
                c == '[' -> { out += Tok(TokType.LBRACKET, "["); i++ }
                c == ']' -> { out += Tok(TokType.RBRACKET, "]"); i++ }
                c == ',' -> { out += Tok(TokType.COMMA, ","); i++ }
                c == '?' -> { out += Tok(TokType.QUESTION, "?"); i++ }
                c == ':' -> { out += Tok(TokType.COLON, ":"); i++ }
                else -> throw IllegalArgumentException("Unexpected character '$c'")
            }
        }
        out += Tok(TokType.EOF, "")
        return out
    }

    private class EvalContext(
        val n: Int,
        val highs: DoubleArray,
        val lows: DoubleArray,
        val closes: DoubleArray,
        val volumes: DoubleArray,
        val env: MutableMap<String, Value>,
        val onIndicator: (String, Boolean) -> Unit,
        val onPlot: (PlotSeries) -> Unit,
        val onHLine: (PlotHLine) -> Unit,
        val onMarker: (PlotSignalMarker) -> Unit,
        val onBgTint: (Int, Long) -> Unit
    ) {
        fun constSeries(v: Double): Value.Series = Value.Series(DoubleArray(n) { v })

        fun asSeries(v: Value): DoubleArray = when (v) {
            is Value.Series -> v.data
            else -> throw IllegalArgumentException("Expected numeric series")
        }

        fun asScalar(v: Value): Double = when (v) {
            is Value.Series -> v.data.lastOrNull() ?: 0.0
            else -> throw IllegalArgumentException("Expected numeric value")
        }

        fun asString(v: Value): String = when (v) {
            is Value.Str -> v.text
            is Value.Series -> "%.2f".format(v.data.lastOrNull() ?: 0.0)
            is Value.ColorVal -> "#%08X".format(v.argb)
            is Value.Tuple -> "tuple"
        }

        fun asColor(v: Value): Long = when (v) {
            is Value.ColorVal -> v.argb
            else -> 0xFF2962FFL
        }
    }

    private class LineParser(
        private val tokens: List<Tok>,
        private val ctx: EvalContext
    ) {
        private var pos = 0
        private fun peek(offset: Int = 0): Tok = tokens.getOrElse(pos + offset) { tokens.last() }
        private fun next(): Tok = tokens[pos++]
        private fun match(type: TokType): Boolean {
            if (peek().type == type) { pos++; return true }
            return false
        }

        fun executeStatement() {
            // Tuple destructuring: [a, b, c] = expr
            if (peek().type == TokType.LBRACKET) {
                next()
                val names = mutableListOf<String>()
                while (peek().type != TokType.RBRACKET && peek().type != TokType.EOF) {
                    names += next().text
                    match(TokType.COMMA)
                }
                if (!match(TokType.RBRACKET)) throw IllegalArgumentException("Expected ']'")
                if (!match(TokType.ASSIGN)) throw IllegalArgumentException("Expected '=' after tuple target")
                val rhs = parseExpr()
                val tuple = rhs as? Value.Tuple ?: throw IllegalArgumentException("Right-hand side is not a tuple")
                names.forEachIndexed { idx, name ->
                    if (idx < tuple.items.size && name != "_") {
                        ctx.env[name] = tuple.items[idx]
                    }
                }
                return
            }

            // Variable assignment: x = expr
            if (peek().type == TokType.IDENT && peek(1).type == TokType.ASSIGN) {
                val name = next().text
                next() // '='
                ctx.env[name] = parseExpr()
                return
            }

            // Standalone expression / function call (indicator, plot, hline, plotshape, bgcolor)
            parseExpr()
        }

        private fun parseExpr(): Value = parseTernary()

        private fun parseTernary(): Value {
            val cond = parseOr()
            if (!match(TokType.QUESTION)) return cond
            val whenTrue = parseExpr()
            if (!match(TokType.COLON)) throw IllegalArgumentException("Expected ':' in ternary expression")
            val whenFalse = parseExpr()
            val cArr = ctx.asSeries(cond)
            if (whenTrue is Value.ColorVal || whenFalse is Value.ColorVal) {
                // Return color series encoded in ColorVal if constant, else keep per-bar via special series or color
                val cTrue = (whenTrue as? Value.ColorVal)?.argb ?: 0L
                val cFalse = (whenFalse as? Value.ColorVal)?.argb ?: 0L
                return Value.Series(DoubleArray(ctx.n) { i ->
                    if (!cArr[i].isNaN() && cArr[i] != 0.0) cTrue.toDouble() else cFalse.toDouble()
                })
            }
            val tArr = ctx.asSeries(whenTrue)
            val fArr = ctx.asSeries(whenFalse)
            return Value.Series(DoubleArray(ctx.n) { i ->
                if (!cArr[i].isNaN() && cArr[i] != 0.0) tArr[i] else fArr[i]
            })
        }

        private fun parseOr(): Value {
            var left = parseAnd()
            while (match(TokType.OR)) {
                val right = parseAnd()
                val a = ctx.asSeries(left)
                val b = ctx.asSeries(right)
                left = Value.Series(DoubleArray(ctx.n) { i ->
                    if ((!a[i].isNaN() && a[i] != 0.0) || (!b[i].isNaN() && b[i] != 0.0)) 1.0 else 0.0
                })
            }
            return left
        }

        private fun parseAnd(): Value {
            var left = parseComparison()
            while (match(TokType.AND)) {
                val right = parseComparison()
                val a = ctx.asSeries(left)
                val b = ctx.asSeries(right)
                left = Value.Series(DoubleArray(ctx.n) { i ->
                    if ((!a[i].isNaN() && a[i] != 0.0) && (!b[i].isNaN() && b[i] != 0.0)) 1.0 else 0.0
                })
            }
            return left
        }

        private fun parseComparison(): Value {
            var left = parseAdditive()
            while (peek().type in setOf(TokType.GT, TokType.LT, TokType.GTE, TokType.LTE, TokType.EQ, TokType.NEQ)) {
                val op = next().type
                val right = parseAdditive()
                val a = ctx.asSeries(left)
                val b = ctx.asSeries(right)
                left = Value.Series(DoubleArray(ctx.n) { i ->
                    if (a[i].isNaN() || b[i].isNaN()) 0.0 else {
                        val ok = when (op) {
                            TokType.GT -> a[i] > b[i]
                            TokType.LT -> a[i] < b[i]
                            TokType.GTE -> a[i] >= b[i]
                            TokType.LTE -> a[i] <= b[i]
                            TokType.EQ -> a[i] == b[i]
                            TokType.NEQ -> a[i] != b[i]
                            else -> false
                        }
                        if (ok) 1.0 else 0.0
                    }
                })
            }
            return left
        }

        private fun parseAdditive(): Value {
            var left = parseMultiplicative()
            while (peek().type == TokType.PLUS || peek().type == TokType.MINUS) {
                val op = next().type
                val right = parseMultiplicative()
                val a = ctx.asSeries(left)
                val b = ctx.asSeries(right)
                left = Value.Series(DoubleArray(ctx.n) { i ->
                    if (op == TokType.PLUS) a[i] + b[i] else a[i] - b[i]
                })
            }
            return left
        }

        private fun parseMultiplicative(): Value {
            var left = parseUnary()
            while (peek().type == TokType.STAR || peek().type == TokType.SLASH || peek().type == TokType.PERCENT) {
                val op = next().type
                val right = parseUnary()
                val a = ctx.asSeries(left)
                val b = ctx.asSeries(right)
                left = Value.Series(DoubleArray(ctx.n) { i ->
                    when (op) {
                        TokType.STAR -> a[i] * b[i]
                        TokType.SLASH -> if (b[i] == 0.0) Double.NaN else a[i] / b[i]
                        else -> if (b[i] == 0.0) Double.NaN else a[i] % b[i]
                    }
                })
            }
            return left
        }

        private fun parseUnary(): Value {
            if (match(TokType.MINUS)) {
                val a = ctx.asSeries(parseUnary())
                return Value.Series(DoubleArray(ctx.n) { -a[it] })
            }
            if (match(TokType.NOT)) {
                val a = ctx.asSeries(parseUnary())
                return Value.Series(DoubleArray(ctx.n) { if (a[it].isNaN() || a[it] == 0.0) 1.0 else 0.0 })
            }
            return parsePostfix()
        }

        private fun parsePostfix(): Value {
            var v = parsePrimary()
            while (match(TokType.LBRACKET)) {
                val offset = ctx.asScalar(parseExpr()).toInt().coerceAtLeast(0)
                if (!match(TokType.RBRACKET)) throw IllegalArgumentException("Expected ']'")
                val src = ctx.asSeries(v)
                v = Value.Series(DoubleArray(ctx.n) { i -> if (i - offset >= 0) src[i - offset] else Double.NaN })
            }
            return v
        }

        private fun parsePrimary(): Value {
            val tok = peek()
            return when (tok.type) {
                TokType.NUMBER -> {
                    next()
                    ctx.constSeries(tok.text.toDouble())
                }
                TokType.STRING -> {
                    next()
                    Value.Str(tok.text)
                }
                TokType.LPAREN -> {
                    next()
                    val v = parseExpr()
                    if (!match(TokType.RPAREN)) throw IllegalArgumentException("Expected ')'")
                    v
                }
                TokType.IDENT -> {
                    next()
                    if (peek().type == TokType.LPAREN) {
                        parseCall(tok.text)
                    } else {
                        ctx.env[tok.text] ?: throw IllegalArgumentException("Unknown identifier '${tok.text}'")
                    }
                }
                else -> throw IllegalArgumentException("Unexpected token '${tok.text}'")
            }
        }

        private fun parseCall(name: String): Value {
            next() // '('
            val posArgs = mutableListOf<Value>()
            val namedArgs = mutableMapOf<String, Value>()
            while (peek().type != TokType.RPAREN && peek().type != TokType.EOF) {
                if (peek().type == TokType.IDENT && peek(1).type == TokType.ASSIGN) {
                    val argName = next().text
                    next() // '='
                    namedArgs[argName] = parseExpr()
                } else {
                    posArgs += parseExpr()
                }
                match(TokType.COMMA)
            }
            if (!match(TokType.RPAREN)) throw IllegalArgumentException("Expected ')' in call to $name")
            return evalFunction(name, posArgs, namedArgs)
        }

        private fun evalFunction(name: String, pos: List<Value>, named: Map<String, Value>): Value {
            fun arg(index: Int, key: String? = null): Value? =
                (key?.let { named[it] }) ?: pos.getOrNull(index)

            return when (name) {
                "indicator", "strategy" -> {
                    val title = arg(0, "title")?.let { ctx.asString(it) } ?: "Script"
                    val overlay = arg(1, "overlay")?.let { ctx.asScalar(it) != 0.0 } ?: true
                    ctx.onIndicator(title, overlay)
                    ctx.constSeries(1.0)
                }
                "input.int", "input.float", "input" -> {
                    val def = arg(0, "defval")?.let { ctx.asScalar(it) } ?: 14.0
                    ctx.constSeries(def)
                }
                "ta.sma", "sma" -> {
                    val src = ctx.asSeries(arg(0, "source") ?: throw IllegalArgumentException("ta.sma requires source"))
                    val len = ctx.asScalar(arg(1, "length") ?: ctx.constSeries(14.0)).toInt()
                    Value.Series(IndicatorEngine.sma(src, len))
                }
                "ta.ema", "ema" -> {
                    val src = ctx.asSeries(arg(0, "source") ?: throw IllegalArgumentException("ta.ema requires source"))
                    val len = ctx.asScalar(arg(1, "length") ?: ctx.constSeries(14.0)).toInt()
                    Value.Series(IndicatorEngine.ema(src, len))
                }
                "ta.wma", "wma" -> {
                    val src = ctx.asSeries(arg(0, "source") ?: throw IllegalArgumentException("ta.wma requires source"))
                    val len = ctx.asScalar(arg(1, "length") ?: ctx.constSeries(14.0)).toInt()
                    Value.Series(IndicatorEngine.wma(src, len))
                }
                "ta.rsi", "rsi" -> {
                    val src = ctx.asSeries(arg(0, "source") ?: throw IllegalArgumentException("ta.rsi requires source"))
                    val len = ctx.asScalar(arg(1, "length") ?: ctx.constSeries(14.0)).toInt()
                    Value.Series(IndicatorEngine.rsi(src, len))
                }
                "ta.stdev", "stdev" -> {
                    val src = ctx.asSeries(arg(0, "source") ?: throw IllegalArgumentException("ta.stdev requires source"))
                    val len = ctx.asScalar(arg(1, "length") ?: ctx.constSeries(20.0)).toInt()
                    Value.Series(IndicatorEngine.stdev(src, len))
                }
                "ta.atr", "atr" -> {
                    val len = ctx.asScalar(arg(0, "length") ?: ctx.constSeries(14.0)).toInt()
                    Value.Series(IndicatorEngine.atr(ctx.highs, ctx.lows, ctx.closes, len))
                }
                "ta.highest", "highest" -> {
                    val src = ctx.asSeries(arg(0) ?: throw IllegalArgumentException("ta.highest requires source"))
                    val len = ctx.asScalar(arg(1) ?: ctx.constSeries(14.0)).toInt()
                    Value.Series(IndicatorEngine.highest(src, len))
                }
                "ta.lowest", "lowest" -> {
                    val src = ctx.asSeries(arg(0) ?: throw IllegalArgumentException("ta.lowest requires source"))
                    val len = ctx.asScalar(arg(1) ?: ctx.constSeries(14.0)).toInt()
                    Value.Series(IndicatorEngine.lowest(src, len))
                }
                "ta.crossover", "crossover" -> {
                    val a = ctx.asSeries(arg(0) ?: throw IllegalArgumentException("ta.crossover requires 2 args"))
                    val b = ctx.asSeries(arg(1) ?: throw IllegalArgumentException("ta.crossover requires 2 args"))
                    Value.Series(DoubleArray(ctx.n) { i ->
                        if (i > 0 && !a[i].isNaN() && !b[i].isNaN() && !a[i - 1].isNaN() && !b[i - 1].isNaN() &&
                            a[i] > b[i] && a[i - 1] <= b[i - 1]
                        ) 1.0 else 0.0
                    })
                }
                "ta.crossunder", "crossunder" -> {
                    val a = ctx.asSeries(arg(0) ?: throw IllegalArgumentException("ta.crossunder requires 2 args"))
                    val b = ctx.asSeries(arg(1) ?: throw IllegalArgumentException("ta.crossunder requires 2 args"))
                    Value.Series(DoubleArray(ctx.n) { i ->
                        if (i > 0 && !a[i].isNaN() && !b[i].isNaN() && !a[i - 1].isNaN() && !b[i - 1].isNaN() &&
                            a[i] < b[i] && a[i - 1] >= b[i - 1]
                        ) 1.0 else 0.0
                    })
                }
                "ta.bb", "bb" -> {
                    val src = ctx.asSeries(arg(0) ?: Value.Series(ctx.closes))
                    val len = ctx.asScalar(arg(1) ?: ctx.constSeries(20.0)).toInt()
                    val mult = ctx.asScalar(arg(2) ?: ctx.constSeries(2.0))
                    val (mid, upper, lower) = IndicatorEngine.bollingerBands(src, len, mult)
                    Value.Tuple(listOf(Value.Series(mid), Value.Series(upper), Value.Series(lower)))
                }
                "ta.macd", "macd" -> {
                    val src = ctx.asSeries(arg(0) ?: Value.Series(ctx.closes))
                    val fast = ctx.asScalar(arg(1) ?: ctx.constSeries(12.0)).toInt()
                    val slow = ctx.asScalar(arg(2) ?: ctx.constSeries(26.0)).toInt()
                    val sig = ctx.asScalar(arg(3) ?: ctx.constSeries(9.0)).toInt()
                    val (m, s, h) = IndicatorEngine.macd(src, fast, slow, sig)
                    Value.Tuple(listOf(Value.Series(m), Value.Series(s), Value.Series(h)))
                }
                "math.abs", "abs" -> {
                    val a = ctx.asSeries(arg(0) ?: throw IllegalArgumentException("math.abs requires arg"))
                    Value.Series(DoubleArray(ctx.n) { abs(a[it]) })
                }
                "math.sqrt", "sqrt" -> {
                    val a = ctx.asSeries(arg(0) ?: throw IllegalArgumentException("math.sqrt requires arg"))
                    Value.Series(DoubleArray(ctx.n) { sqrt(a[it].coerceAtLeast(0.0)) })
                }
                "math.max", "max" -> {
                    val a = ctx.asSeries(arg(0) ?: throw IllegalArgumentException("math.max requires 2 args"))
                    val b = ctx.asSeries(arg(1) ?: throw IllegalArgumentException("math.max requires 2 args"))
                    Value.Series(DoubleArray(ctx.n) { max(a[it], b[it]) })
                }
                "math.min", "min" -> {
                    val a = ctx.asSeries(arg(0) ?: throw IllegalArgumentException("math.min requires 2 args"))
                    val b = ctx.asSeries(arg(1) ?: throw IllegalArgumentException("math.min requires 2 args"))
                    Value.Series(DoubleArray(ctx.n) { min(a[it], b[it]) })
                }
                "color.new" -> {
                    val base = ctx.asColor(arg(0) ?: Value.ColorVal(0xFF2962FFL))
                    val transp = ctx.asScalar(arg(1) ?: ctx.constSeries(0.0)).toInt().coerceIn(0, 100)
                    val alpha = (((100 - transp) / 100.0) * 255.0).toLong() and 0xFFL
                    Value.ColorVal((alpha shl 24) or (base and 0x00FFFFFFL))
                }
                "plot" -> {
                    val series = ctx.asSeries(arg(0, "series") ?: throw IllegalArgumentException("plot requires series"))
                    val title = arg(1, "title")?.let { ctx.asString(it) } ?: "Plot"
                    val color = arg(2, "color")?.let { ctx.asColor(it) } ?: 0xFF2962FFL
                    val lw = arg(3, "linewidth")?.let { ctx.asScalar(it).toFloat() } ?: 1.8f
                    val styleStr = named["style"]?.let { ctx.asString(it) } ?: ""
                    ctx.onPlot(PlotSeries(title, series, color, lw, isHistogram = styleStr.contains("hist", true)))
                    ctx.constSeries(1.0)
                }
                "hline" -> {
                    val price = ctx.asScalar(arg(0, "price") ?: throw IllegalArgumentException("hline requires price"))
                    val title = arg(1, "title")?.let { ctx.asString(it) } ?: price.toString()
                    val color = arg(2, "color")?.let { ctx.asColor(it) } ?: 0xFF787B86L
                    ctx.onHLine(PlotHLine(price, title, color))
                    ctx.constSeries(1.0)
                }
                "plotshape" -> {
                    val cond = ctx.asSeries(arg(0, "series") ?: throw IllegalArgumentException("plotshape requires series"))
                    val color = named["color"]?.let { ctx.asColor(it) } ?: 0xFF089981L
                    val text = named["text"]?.let { ctx.asString(it) } ?: ""
                    val loc = named["location"]?.let { ctx.asString(it) } ?: "belowbar"
                    val style = named["style"]?.let { ctx.asString(it) } ?: "triangleup"
                    val above = loc.contains("above", true)
                    val upArrow = !style.contains("down", true)
                    for (i in 0 until ctx.n) {
                        if (!cond[i].isNaN() && cond[i] != 0.0) {
                            ctx.onMarker(PlotSignalMarker(i, text, above, color, upArrow))
                        }
                    }
                    ctx.constSeries(1.0)
                }
                "bgcolor" -> {
                    val v = arg(0, "color") ?: return ctx.constSeries(0.0)
                    when (v) {
                        is Value.ColorVal -> {
                            for (i in 0 until ctx.n) ctx.onBgTint(i, v.argb)
                        }
                        is Value.Series -> {
                            for (i in 0 until ctx.n) {
                                val raw = v.data[i].toLong()
                                if (raw != 0L) ctx.onBgTint(i, raw)
                            }
                        }
                        else -> Unit
                    }
                    ctx.constSeries(1.0)
                }
                else -> throw IllegalArgumentException("Unknown function '$name'")
            }
        }
    }
}
