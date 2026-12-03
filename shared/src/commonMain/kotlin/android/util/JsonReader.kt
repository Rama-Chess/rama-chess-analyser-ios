// Look-alikes of android.util.JsonReader / JsonToken / Base64. Real implementations.
package android.util

import jcompat.io.Reader

enum class JsonToken { BEGIN_ARRAY, END_ARRAY, BEGIN_OBJECT, END_OBJECT, NAME, STRING, NUMBER, BOOLEAN, NULL, END_DOCUMENT }

/**
 * A pull parser over JSON text. [source] is the Reader the Android code passes; it is read to the
 * end at once and closed.
 */
class JsonReader(source: Reader) : AutoCloseable {
    private val s: String = source.use { it.readText() }
    private var i = 0

    // One entry per open container: 'o' = object expecting a name, 'v' = object expecting a value,
    // 'a' = array.
    private val stack = ArrayList<Char>()
    var isLenient: Boolean = false

    private fun fail(msg: String): Nothing = throw IllegalStateException("$msg at character $i")

    private fun skipWs() {
        while (i < s.length) {
            val c = s[i]
            if (c == ' ' || c == '\n' || c == '\r' || c == '\t' || c == ',' || c == '﻿') i++ else break
        }
    }

    private fun skipColon() {
        while (i < s.length && (s[i] == ' ' || s[i] == '\n' || s[i] == '\r' || s[i] == '\t')) i++
        if (i < s.length && s[i] == ':') i++ else fail("Expected ':'")
    }

    fun peek(): JsonToken {
        skipWs()
        if (i >= s.length) return JsonToken.END_DOCUMENT
        val c = s[i]
        if (stack.isNotEmpty() && stack.last() == 'o' && c != '}') return JsonToken.NAME
        return when (c) {
            '{' -> JsonToken.BEGIN_OBJECT
            '}' -> JsonToken.END_OBJECT
            '[' -> JsonToken.BEGIN_ARRAY
            ']' -> JsonToken.END_ARRAY
            '"' -> JsonToken.STRING
            't', 'f' -> JsonToken.BOOLEAN
            'n' -> JsonToken.NULL
            else -> JsonToken.NUMBER
        }
    }

    private fun valueDone() {
        if (stack.isNotEmpty() && stack.last() == 'v') stack[stack.size - 1] = 'o'
    }

    fun beginObject() {
        if (peek() != JsonToken.BEGIN_OBJECT) fail("Expected BEGIN_OBJECT but was ${peek()}")
        i++
        stack.add('o')
    }

    fun endObject() {
        if (peek() != JsonToken.END_OBJECT) fail("Expected END_OBJECT but was ${peek()}")
        i++
        stack.removeAt(stack.size - 1)
        valueDone()
    }

    fun beginArray() {
        if (peek() != JsonToken.BEGIN_ARRAY) fail("Expected BEGIN_ARRAY but was ${peek()}")
        i++
        stack.add('a')
    }

    fun endArray() {
        if (peek() != JsonToken.END_ARRAY) fail("Expected END_ARRAY but was ${peek()}")
        i++
        stack.removeAt(stack.size - 1)
        valueDone()
    }

    fun hasNext(): Boolean {
        val t = peek()
        return t != JsonToken.END_OBJECT && t != JsonToken.END_ARRAY && t != JsonToken.END_DOCUMENT
    }

    private fun readQuoted(): String {
        if (i >= s.length || s[i] != '"') fail("Expected a string")
        i++
        val start = i
        // Fast path: no escapes.
        while (i < s.length) {
            val c = s[i]
            if (c == '"') {
                val out = s.substring(start, i)
                i++
                return out
            }
            if (c == '\\') break
            i++
        }
        val sb = StringBuilder(s.substring(start, i))
        while (i < s.length) {
            val c = s[i++]
            when (c) {
                '"' -> return sb.toString()
                '\\' -> {
                    if (i >= s.length) fail("Unterminated escape")
                    when (val e = s[i++]) {
                        'n' -> sb.append('\n')
                        't' -> sb.append('\t')
                        'r' -> sb.append('\r')
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'u' -> {
                            if (i + 4 > s.length) fail("Unterminated \\u escape")
                            sb.append(s.substring(i, i + 4).toInt(16).toChar())
                            i += 4
                        }
                        else -> sb.append(e)
                    }
                }
                else -> sb.append(c)
            }
        }
        fail("Unterminated string")
    }

    private fun readLiteral(): String {
        val start = i
        while (i < s.length && s[i] !in ",]} \n\r\t") i++
        return s.substring(start, i)
    }

    fun nextName(): String {
        if (peek() != JsonToken.NAME) fail("Expected NAME but was ${peek()}")
        val name = readQuoted()
        skipColon()
        stack[stack.size - 1] = 'v'
        return name
    }

    fun nextString(): String {
        val out = when (peek()) {
            JsonToken.STRING -> readQuoted()
            JsonToken.NUMBER -> readLiteral()
            else -> fail("Expected a string but was ${peek()}")
        }
        valueDone()
        return out
    }

    fun nextBoolean(): Boolean {
        if (peek() != JsonToken.BOOLEAN) fail("Expected a boolean but was ${peek()}")
        val out = readLiteral() == "true"
        valueDone()
        return out
    }

    fun nextNull() {
        if (peek() != JsonToken.NULL) fail("Expected null but was ${peek()}")
        readLiteral()
        valueDone()
    }

    fun nextDouble(): Double = nextString().toDouble()
    fun nextLong(): Long = nextString().let { it.toLongOrNull() ?: it.toDouble().toLong() }
    fun nextInt(): Int = nextString().let { it.toIntOrNull() ?: it.toDouble().toInt() }

    fun skipValue() {
        when (peek()) {
            JsonToken.NAME -> { nextName(); skipValue() }
            JsonToken.BEGIN_OBJECT -> {
                beginObject()
                while (hasNext()) { nextName(); skipValue() }
                endObject()
            }
            JsonToken.BEGIN_ARRAY -> {
                beginArray()
                while (hasNext()) skipValue()
                endArray()
            }
            JsonToken.STRING -> { readQuoted(); valueDone() }
            JsonToken.NUMBER, JsonToken.BOOLEAN, JsonToken.NULL -> { readLiteral(); valueDone() }
            else -> fail("Nothing to skip")
        }
    }

    override fun close() {}
}

object Base64 {
    const val DEFAULT = 0
    const val NO_PADDING = 1
    const val NO_WRAP = 2
    const val URL_SAFE = 8

    private const val STD = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
    private const val URL = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"

    fun encodeToString(input: ByteArray, flags: Int): String {
        val table = if (flags and URL_SAFE != 0) URL else STD
        val pad = flags and NO_PADDING == 0
        val wrap = flags and NO_WRAP == 0
        val sb = StringBuilder((input.size + 2) / 3 * 4)
        var i = 0
        var lineLen = 0
        while (i < input.size) {
            val b0 = input[i].toInt() and 0xFF
            val b1 = if (i + 1 < input.size) input[i + 1].toInt() and 0xFF else -1
            val b2 = if (i + 2 < input.size) input[i + 2].toInt() and 0xFF else -1
            sb.append(table[b0 shr 2])
            sb.append(table[((b0 and 3) shl 4) or (if (b1 >= 0) b1 shr 4 else 0)])
            if (b1 >= 0) sb.append(table[((b1 and 15) shl 2) or (if (b2 >= 0) b2 shr 6 else 0)]) else if (pad) sb.append('=')
            if (b2 >= 0) sb.append(table[b2 and 63]) else if (pad) sb.append('=')
            i += 3
            lineLen += 4
            if (wrap && lineLen >= 76) {
                sb.append('\n')
                lineLen = 0
            }
        }
        if (wrap && lineLen > 0) sb.append('\n')
        return sb.toString()
    }

    fun encode(input: ByteArray, flags: Int): ByteArray = encodeToString(input, flags).encodeToByteArray()

    fun decode(str: String, flags: Int): ByteArray {
        val out = ArrayList<Byte>(str.length * 3 / 4)
        var buf = 0
        var bits = 0
        for (c in str) {
            val v = when (c) {
                in 'A'..'Z' -> c - 'A'
                in 'a'..'z' -> c - 'a' + 26
                in '0'..'9' -> c - '0' + 52
                '+', '-' -> 62
                '/', '_' -> 63
                else -> -1
            }
            if (v < 0) continue
            buf = (buf shl 6) or v
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.add(((buf shr bits) and 0xFF).toByte())
            }
        }
        return out.toByteArray()
    }

    fun decode(input: ByteArray, flags: Int): ByteArray = decode(input.decodeToString(), flags)
}

class DisplayMetrics {
    var density: Float = 1f
    var scaledDensity: Float = 1f
    var densityDpi: Int = 160
    var widthPixels: Int = 0
    var heightPixels: Int = 0
}
