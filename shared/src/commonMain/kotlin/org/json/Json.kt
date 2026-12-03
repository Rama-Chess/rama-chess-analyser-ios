// A small pure-Kotlin copy of the Android org.json API, so the app's data code runs unchanged on iOS.
// Behaviour follows Android's org.json: opt* never throws, get* throws JSONException, numbers coerce.
package org.json

class JSONException(message: String) : RuntimeException(message)

private fun toIntOrNull(v: Any?): Int? = when (v) {
    is Int -> v
    is Number -> v.toInt()
    is String -> v.toDoubleOrNull()?.toInt()
    else -> null
}

private fun toLongOrNull(v: Any?): Long? = when (v) {
    is Long -> v
    is Number -> v.toLong()
    is String -> v.toLongOrNull() ?: v.toDoubleOrNull()?.toLong()
    else -> null
}

private fun toDoubleOrNull(v: Any?): Double? = when (v) {
    is Double -> v
    is Number -> v.toDouble()
    is String -> v.toDoubleOrNull()
    else -> null
}

private fun toBooleanOrNull(v: Any?): Boolean? = when (v) {
    is Boolean -> v
    is String -> when {
        v.equals("true", ignoreCase = true) -> true
        v.equals("false", ignoreCase = true) -> false
        else -> null
    }
    else -> null
}

private fun toStringOrNull(v: Any?): String? = when (v) {
    null -> null
    is String -> v
    else -> valueToString(v)
}

private fun numberToString(n: Number): String {
    if (n is Double || n is Float) {
        val d = n.toDouble()
        if (d.isNaN() || d.isInfinite()) throw JSONException("Forbidden numeric value: $d")
        if (d == d.toLong().toDouble() && kotlin.math.abs(d) < 1e15) return d.toLong().toString()
        return d.toString()
    }
    return n.toString()
}

private fun valueToString(v: Any?): String = when (v) {
    null, JSONObject.NULL -> "null"
    is Number -> numberToString(v)
    else -> v.toString()
}

private fun wrap(v: Any?): Any? = when (v) {
    null -> JSONObject.NULL
    is JSONObject, is JSONArray, JSONObject.NULL -> v
    is Map<*, *> -> JSONObject(v)
    is Collection<*> -> JSONArray(v)
    is Array<*> -> JSONArray(v.toList())
    else -> v
}

private fun quote(s: String, out: StringBuilder) {
    out.append('"')
    for (c in s) {
        when (c) {
            '"' -> out.append("\\\"")
            '\\' -> out.append("\\\\")
            '/' -> out.append("\\/")
            '\b' -> out.append("\\b")
            '\u000C' -> out.append("\\f")
            '\n' -> out.append("\\n")
            '\r' -> out.append("\\r")
            '\t' -> out.append("\\t")
            else -> if (c.code < 0x20) {
                out.append("\\u").append(c.code.toString(16).padStart(4, '0'))
            } else out.append(c)
        }
    }
    out.append('"')
}

private fun write(v: Any?, out: StringBuilder, indent: Int, level: Int) {
    when (v) {
        null, JSONObject.NULL -> out.append("null")
        is JSONObject -> v.writeTo(out, indent, level)
        is JSONArray -> v.writeTo(out, indent, level)
        is String -> quote(v, out)
        is Number -> out.append(numberToString(v))
        is Boolean -> out.append(v.toString())
        else -> quote(v.toString(), out)
    }
}

private fun newline(out: StringBuilder, indent: Int, level: Int) {
    if (indent > 0) {
        out.append('\n')
        repeat(indent * level) { out.append(' ') }
    }
}

class JSONObject {
    private val map = LinkedHashMap<String, Any>()

    constructor()

    constructor(json: String) {
        val v = JSONTokener(json).nextValue()
        if (v !is JSONObject) throw JSONException("Value is not a JSONObject")
        map.putAll(v.map)
    }

    constructor(copyFrom: Map<*, *>) {
        for ((k, v) in copyFrom) {
            if (k == null) throw NullPointerException("key == null")
            map[k.toString()] = wrap(v) ?: NULL
        }
    }

    constructor(tokener: JSONTokener) {
        val v = tokener.nextValue()
        if (v !is JSONObject) throw JSONException("Value is not a JSONObject")
        map.putAll(v.map)
    }

    fun length(): Int = map.size

    fun put(name: String, value: Boolean): JSONObject { map[name] = value; return this }
    fun put(name: String, value: Double): JSONObject { map[name] = value; return this }
    fun put(name: String, value: Int): JSONObject { map[name] = value; return this }
    fun put(name: String, value: Long): JSONObject { map[name] = value; return this }
    fun put(name: String, value: Any?): JSONObject {
        if (value == null) map.remove(name) else map[name] = value
        return this
    }

    fun putOpt(name: String?, value: Any?): JSONObject {
        if (name == null || value == null) return this
        return put(name, value)
    }

    fun accumulate(name: String, value: Any?): JSONObject {
        val current = map[name] ?: return put(name, value)
        if (current is JSONArray) current.put(value) else map[name] = JSONArray().put(current).put(value)
        return this
    }

    fun remove(name: String?): Any? = if (name == null) null else map.remove(name)

    fun isNull(name: String?): Boolean {
        val v = map[name]
        return v == null || v === NULL
    }

    fun has(name: String?): Boolean = map.containsKey(name)

    fun get(name: String): Any = map[name] ?: throw JSONException("No value for $name")
    fun opt(name: String?): Any? = map[name]

    fun getBoolean(name: String): Boolean =
        toBooleanOrNull(get(name)) ?: throw JSONException("Value at $name is not a boolean")
    fun optBoolean(name: String?): Boolean = optBoolean(name, false)
    fun optBoolean(name: String?, fallback: Boolean): Boolean = toBooleanOrNull(opt(name)) ?: fallback

    fun getDouble(name: String): Double =
        toDoubleOrNull(get(name)) ?: throw JSONException("Value at $name is not a double")
    fun optDouble(name: String?): Double = optDouble(name, Double.NaN)
    fun optDouble(name: String?, fallback: Double): Double = toDoubleOrNull(opt(name)) ?: fallback

    fun getInt(name: String): Int =
        toIntOrNull(get(name)) ?: throw JSONException("Value at $name is not an int")
    fun optInt(name: String?): Int = optInt(name, 0)
    fun optInt(name: String?, fallback: Int): Int = toIntOrNull(opt(name)) ?: fallback

    fun getLong(name: String): Long =
        toLongOrNull(get(name)) ?: throw JSONException("Value at $name is not a long")
    fun optLong(name: String?): Long = optLong(name, 0L)
    fun optLong(name: String?, fallback: Long): Long = toLongOrNull(opt(name)) ?: fallback

    fun getString(name: String): String =
        toStringOrNull(get(name)) ?: throw JSONException("Value at $name is not a string")
    fun optString(name: String?): String = optString(name, "")
    fun optString(name: String?, fallback: String): String = toStringOrNull(opt(name)) ?: fallback

    fun getJSONArray(name: String): JSONArray =
        get(name) as? JSONArray ?: throw JSONException("Value at $name is not a JSONArray")
    fun optJSONArray(name: String?): JSONArray? = opt(name) as? JSONArray

    fun getJSONObject(name: String): JSONObject =
        get(name) as? JSONObject ?: throw JSONException("Value at $name is not a JSONObject")
    fun optJSONObject(name: String?): JSONObject? = opt(name) as? JSONObject

    fun keys(): Iterator<String> = map.keys.toList().iterator()
    fun keySet(): Set<String> = map.keys
    fun names(): JSONArray? = if (map.isEmpty()) null else JSONArray(map.keys.toList())

    fun toJSONArray(names: JSONArray?): JSONArray? {
        if (names == null || names.length() == 0) return null
        val out = JSONArray()
        for (i in 0 until names.length()) out.put(opt(toStringOrNull(names.opt(i))))
        return out
    }

    override fun toString(): String = StringBuilder().also { writeTo(it, 0, 0) }.toString()
    fun toString(indentSpaces: Int): String = StringBuilder().also { writeTo(it, indentSpaces, 0) }.toString()

    internal fun writeTo(out: StringBuilder, indent: Int, level: Int) {
        if (map.isEmpty()) { out.append("{}"); return }
        out.append('{')
        var first = true
        for ((k, v) in map) {
            if (!first) out.append(',')
            first = false
            newline(out, indent, level + 1)
            quote(k, out)
            out.append(':')
            if (indent > 0) out.append(' ')
            write(v, out, indent, level + 1)
        }
        newline(out, indent, level)
        out.append('}')
    }

    companion object {
        // NULL is a C macro; give the exported Objective-C property another name.
        @OptIn(kotlin.experimental.ExperimentalObjCName::class)
        @kotlin.native.ObjCName("jsonNull")
        val NULL: Any = object {
            override fun equals(other: Any?): Boolean = other == null || other === this
            override fun hashCode(): Int = 0
            override fun toString(): String = "null"
        }

        fun quote(data: String?): String {
            if (data == null) return "\"\""
            return StringBuilder().also { quote(data, it) }.toString()
        }

        fun wrap(o: Any?): Any? = org.json.wrap(o)
    }
}

class JSONArray {
    private val list = ArrayList<Any?>()

    constructor()

    constructor(json: String) {
        val v = JSONTokener(json).nextValue()
        if (v !is JSONArray) throw JSONException("Value is not a JSONArray")
        list.addAll(v.list)
    }

    constructor(copyFrom: Collection<*>?) {
        copyFrom?.forEach { list.add(wrap(it)) }
    }

    constructor(tokener: JSONTokener) {
        val v = tokener.nextValue()
        if (v !is JSONArray) throw JSONException("Value is not a JSONArray")
        list.addAll(v.list)
    }

    fun length(): Int = list.size

    fun put(value: Boolean): JSONArray { list.add(value); return this }
    fun put(value: Double): JSONArray { list.add(value); return this }
    fun put(value: Int): JSONArray { list.add(value); return this }
    fun put(value: Long): JSONArray { list.add(value); return this }
    fun put(value: Any?): JSONArray { list.add(value); return this }

    fun put(index: Int, value: Any?): JSONArray {
        while (list.size <= index) list.add(null)
        list[index] = value
        return this
    }

    fun isNull(index: Int): Boolean {
        val v = opt(index)
        return v == null || v === JSONObject.NULL
    }

    fun get(index: Int): Any {
        if (index < 0 || index >= list.size) throw JSONException("Index $index out of range [0..${list.size})")
        return list[index] ?: throw JSONException("Value at $index is null.")
    }

    fun opt(index: Int): Any? = if (index < 0 || index >= list.size) null else list[index]

    fun remove(index: Int): Any? = if (index < 0 || index >= list.size) null else list.removeAt(index)

    fun getBoolean(index: Int): Boolean =
        toBooleanOrNull(get(index)) ?: throw JSONException("Value at $index is not a boolean")
    fun optBoolean(index: Int): Boolean = optBoolean(index, false)
    fun optBoolean(index: Int, fallback: Boolean): Boolean = toBooleanOrNull(opt(index)) ?: fallback

    fun getDouble(index: Int): Double =
        toDoubleOrNull(get(index)) ?: throw JSONException("Value at $index is not a double")
    fun optDouble(index: Int): Double = optDouble(index, Double.NaN)
    fun optDouble(index: Int, fallback: Double): Double = toDoubleOrNull(opt(index)) ?: fallback

    fun getInt(index: Int): Int =
        toIntOrNull(get(index)) ?: throw JSONException("Value at $index is not an int")
    fun optInt(index: Int): Int = optInt(index, 0)
    fun optInt(index: Int, fallback: Int): Int = toIntOrNull(opt(index)) ?: fallback

    fun getLong(index: Int): Long =
        toLongOrNull(get(index)) ?: throw JSONException("Value at $index is not a long")
    fun optLong(index: Int): Long = optLong(index, 0L)
    fun optLong(index: Int, fallback: Long): Long = toLongOrNull(opt(index)) ?: fallback

    fun getString(index: Int): String =
        toStringOrNull(get(index)) ?: throw JSONException("Value at $index is not a string")
    fun optString(index: Int): String = optString(index, "")
    fun optString(index: Int, fallback: String): String = toStringOrNull(opt(index)) ?: fallback

    fun getJSONArray(index: Int): JSONArray =
        get(index) as? JSONArray ?: throw JSONException("Value at $index is not a JSONArray")
    fun optJSONArray(index: Int): JSONArray? = opt(index) as? JSONArray

    fun getJSONObject(index: Int): JSONObject =
        get(index) as? JSONObject ?: throw JSONException("Value at $index is not a JSONObject")
    fun optJSONObject(index: Int): JSONObject? = opt(index) as? JSONObject

    fun join(separator: String): String =
        list.joinToString(separator) { v -> StringBuilder().also { write(v, it, 0, 0) }.toString() }

    override fun toString(): String = StringBuilder().also { writeTo(it, 0, 0) }.toString()
    fun toString(indentSpaces: Int): String = StringBuilder().also { writeTo(it, indentSpaces, 0) }.toString()

    internal fun writeTo(out: StringBuilder, indent: Int, level: Int) {
        if (list.isEmpty()) { out.append("[]"); return }
        out.append('[')
        var first = true
        for (v in list) {
            if (!first) out.append(',')
            first = false
            newline(out, indent, level + 1)
            write(v, out, indent, level + 1)
        }
        newline(out, indent, level)
        out.append(']')
    }

    override fun equals(other: Any?): Boolean = other is JSONArray && other.list == list
    override fun hashCode(): Int = list.hashCode()
}

class JSONTokener(input: String) {
    // A leading byte-order mark is skipped, as on Android.
    private val src: String = if (input.startsWith("﻿")) input.substring(1) else input
    private var pos = 0

    fun more(): Boolean = pos < src.length

    fun nextValue(): Any {
        val c = nextClean()
        return when (c) {
            -1 -> throw syntaxError("End of input")
            '{'.code -> readObject()
            '['.code -> readArray()
            '\''.code, '"'.code -> nextString(c.toChar())
            else -> { pos--; readLiteral() }
        }
    }

    private fun nextClean(): Int {
        while (pos < src.length) {
            val c = src[pos++]
            when (c) {
                '\t', ' ', '\n', '\r' -> continue
                '/' -> {
                    if (pos == src.length) return c.code
                    when (src[pos]) {
                        '*' -> {
                            pos++
                            val end = src.indexOf("*/", pos)
                            if (end == -1) throw syntaxError("Unterminated comment")
                            pos = end + 2
                        }
                        '/' -> { pos++; skipToEndOfLine() }
                        else -> return c.code
                    }
                }
                '#' -> skipToEndOfLine()
                else -> return c.code
            }
        }
        return -1
    }

    private fun skipToEndOfLine() {
        while (pos < src.length) {
            val c = src[pos]
            if (c == '\r' || c == '\n') { pos++; break }
            pos++
        }
    }

    private fun nextString(quote: Char): String {
        var builder: StringBuilder? = null
        var start = pos
        while (pos < src.length) {
            val c = src[pos++]
            if (c == quote) {
                return if (builder == null) src.substring(start, pos - 1)
                else builder.append(src, start, pos - 1).toString()
            }
            if (c == '\\') {
                if (pos == src.length) throw syntaxError("Unterminated escape sequence")
                if (builder == null) builder = StringBuilder()
                builder.append(src, start, pos - 1)
                builder.append(readEscape())
                start = pos
            }
        }
        throw syntaxError("Unterminated string")
    }

    private fun readEscape(): Char {
        return when (val escaped = src[pos++]) {
            'u' -> {
                if (pos + 4 > src.length) throw syntaxError("Unterminated escape sequence")
                val hex = src.substring(pos, pos + 4)
                pos += 4
                (hex.toIntOrNull(16) ?: throw syntaxError("Invalid escape sequence: $hex")).toChar()
            }
            't' -> '\t'
            'b' -> '\b'
            'n' -> '\n'
            'r' -> '\r'
            'f' -> '\u000C'
            else -> escaped
        }
    }

    private fun readLiteral(): Any {
        val literal = nextToInternal("{}[]/\\:,=;# \t\u000C")
        if (literal.isEmpty()) throw syntaxError("Expected literal value")
        if (literal.equals("null", ignoreCase = true)) return JSONObject.NULL
        if (literal.equals("true", ignoreCase = true)) return true
        if (literal.equals("false", ignoreCase = true)) return false

        if (literal.indexOf('.') == -1) {
            var base = 10
            var number = literal
            if (number.startsWith("0x") || number.startsWith("0X")) {
                number = number.substring(2); base = 16
            } else if (number.startsWith("0") && number.length > 1) {
                number = number.substring(1); base = 8
            }
            val asLong = number.toLongOrNull(base)
            if (asLong != null) {
                return if (asLong <= Int.MAX_VALUE && asLong >= Int.MIN_VALUE) asLong.toInt() else asLong
            }
        }
        literal.toDoubleOrNull()?.let { return it }
        return literal
    }

    private fun nextToInternal(excluded: String): String {
        val start = pos
        while (pos < src.length) {
            val c = src[pos]
            if (c == '\r' || c == '\n' || excluded.indexOf(c) != -1) return src.substring(start, pos)
            pos++
        }
        return src.substring(start)
    }

    private fun readObject(): JSONObject {
        val result = JSONObject()
        val first = nextClean()
        if (first == '}'.code) return result
        if (first != -1) pos--

        while (true) {
            val name = nextValue()
            if (name !is String) throw syntaxError("Names must be strings, but $name is not")

            val separator = nextClean()
            if (separator != ':'.code && separator != '='.code) throw syntaxError("Expected ':' after $name")
            if (pos < src.length && src[pos] == '>') pos++

            result.put(name, nextValue())

            when (nextClean()) {
                '}'.code -> return result
                ';'.code, ','.code -> continue
                else -> throw syntaxError("Unterminated object")
            }
        }
    }

    private fun readArray(): JSONArray {
        val result = JSONArray()
        var hasTrailingSeparator = false

        while (true) {
            when (nextClean()) {
                -1 -> throw syntaxError("Unterminated array")
                ']'.code -> {
                    if (hasTrailingSeparator) result.put(null as Any?)
                    return result
                }
                ','.code, ';'.code -> {
                    result.put(null as Any?)
                    hasTrailingSeparator = true
                    continue
                }
                else -> pos--
            }

            result.put(nextValue())

            when (nextClean()) {
                ']'.code -> return result
                ','.code, ';'.code -> { hasTrailingSeparator = true; continue }
                else -> throw syntaxError("Unterminated array")
            }
        }
    }

    fun syntaxError(message: String): JSONException = JSONException("$message at character $pos of JSON")

    override fun toString(): String = " at character $pos of JSON"
}
