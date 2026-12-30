package com.hyperchart.dev.data.remote

import com.hyperchart.dev.domain.model.LiveTick
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64

/**
 * Dependency-free wire-format Protobuf decoder for Yahoo Finance real-time PricingData messages.
 */
object YahooPricingProtoDecoder {

    private data class VarintResult(val value: Long, val nextPos: Int)
    private data class StringResult(val value: String, val nextPos: Int)

    fun decodeBase64(base64Payload: String): LiveTick? = runCatching {
        val bytes = Base64.getDecoder().decode(base64Payload.trim())
        decode(bytes)
    }.getOrNull()

    fun decode(bytes: ByteArray): LiveTick? {
        if (bytes.isEmpty()) return null
        var pos = 0
        var symbol = ""
        var price = Float.NaN
        var timeMs = System.currentTimeMillis()
        var changePct = 0f
        var dayVolume = 0L
        var change = 0f

        while (pos < bytes.size) {
            val tagRes = readVarint(bytes, pos) ?: break
            pos = tagRes.nextPos
            val fieldNumber = (tagRes.value ushr 3).toInt()
            val wireType = (tagRes.value and 0x07L).toInt()

            when {
                fieldNumber == 1 && wireType == 2 -> {
                    val str = readString(bytes, pos) ?: break
                    symbol = str.value
                    pos = str.nextPos
                }
                fieldNumber == 2 && wireType == 5 -> {
                    if (pos + 4 > bytes.size) break
                    price = readFloatLE(bytes, pos)
                    pos += 4
                }
                fieldNumber == 3 && wireType == 0 -> {
                    val v = readVarint(bytes, pos) ?: break
                    timeMs = decodeZigZag64(v.value)
                    pos = v.nextPos
                }
                fieldNumber == 8 && wireType == 5 -> {
                    if (pos + 4 > bytes.size) break
                    changePct = readFloatLE(bytes, pos)
                    pos += 4
                }
                fieldNumber == 9 && wireType == 0 -> {
                    val v = readVarint(bytes, pos) ?: break
                    dayVolume = decodeZigZag64(v.value)
                    pos = v.nextPos
                }
                fieldNumber == 12 && wireType == 5 -> {
                    if (pos + 4 > bytes.size) break
                    change = readFloatLE(bytes, pos)
                    pos += 4
                }
                else -> {
                    pos = skipField(bytes, pos, wireType) ?: break
                }
            }
        }

        if (symbol.isBlank() || price.isNaN() || price <= 0f) return null
        val normalizedTime = if (timeMs in 1_000_000_000L..9_999_999_999L) timeMs * 1000L else timeMs
        return LiveTick(
            symbol = symbol,
            price = price.toDouble(),
            change = change.toDouble(),
            changePercent = changePct.toDouble(),
            volume = dayVolume,
            timeMs = normalizedTime
        )
    }

    private fun readVarint(bytes: ByteArray, start: Int): VarintResult? {
        var result = 0L
        var shift = 0
        var pos = start
        while (pos < bytes.size && shift < 64) {
            val b = bytes[pos++].toInt() and 0xFF
            result = result or ((b and 0x7F).toLong() shl shift)
            if ((b and 0x80) == 0) return VarintResult(result, pos)
            shift += 7
        }
        return null
    }

    private fun readString(bytes: ByteArray, start: Int): StringResult? {
        val lenRes = readVarint(bytes, start) ?: return null
        val len = lenRes.value.toInt()
        val end = lenRes.nextPos + len
        if (len < 0 || end > bytes.size) return null
        return StringResult(String(bytes, lenRes.nextPos, len, Charsets.UTF_8), end)
    }

    private fun readFloatLE(bytes: ByteArray, offset: Int): Float =
        ByteBuffer.wrap(bytes, offset, 4).order(ByteOrder.LITTLE_ENDIAN).float

    private fun decodeZigZag64(n: Long): Long = (n ushr 1) xor -(n and 1L)

    private fun skipField(bytes: ByteArray, pos: Int, wireType: Int): Int? = when (wireType) {
        0 -> readVarint(bytes, pos)?.nextPos
        1 -> if (pos + 8 <= bytes.size) pos + 8 else null
        2 -> {
            val len = readVarint(bytes, pos) ?: return null
            val next = len.nextPos + len.value.toInt()
            if (next <= bytes.size) next else null
        }
        5 -> if (pos + 4 <= bytes.size) pos + 4 else null
        else -> null
    }
}
