// Look-alike of Java's String.format / Kotlin-JVM's "…".format(…), in plain Kotlin.
// Supported, which covers every format string in the app (%d %02d %04d %,d %s %.1f %.2f %.0f
// %+.2f %02x %08X) and the common rest:
//   conversions  d  s S  f  x X  c  b  e E  %  n
//   flags        -  +  (space)  0  ,  #
//   width, .precision, and explicit argument positions (%1$s)
// Numbers are always written the US way (1,234.5), whatever Locale is passed.
package jcompat.lang

import jcompat.util.Locale

fun String.format(vararg args: Any?): String = formatImpl(this, args)

@Suppress("UNUSED_PARAMETER")
fun String.format(locale: Locale?, vararg args: Any?): String = formatImpl(this, args)

fun String.Companion.format(format: String, vararg args: Any?): String = formatImpl(format, args)

@Suppress("UNUSED_PARAMETER")
fun String.Companion.format(locale: Locale?, format: String, vararg args: Any?): String = formatImpl(format, args)

private fun formatImpl(fmt: String, args: Array<out Any?>): String {
    val out = StringBuilder(fmt.length + 16)
    var i = 0
    var nextArg = 0
    while (i < fmt.length) {
        val c = fmt[i]
        if (c != '%') {
            out.append(c)
            i++
            continue
        }
        var j = i + 1
        if (j >= fmt.length) throw IllegalArgumentException("Format string ends with %")

        // argument index: digits followed by '$'
        var explicitIndex = -1
        run {
            var k = j
            while (k < fmt.length && fmt[k].isDigit()) k++
            if (k > j && k < fmt.length && fmt[k] == '$') {
                explicitIndex = fmt.substring(j, k).toInt() - 1
                j = k + 1
            }
        }
        // flags
        var left = false
        var plus = false
        var space = false
        var zero = false
        var group = false
        var alt = false
        while (j < fmt.length) {
            when (fmt[j]) {
                '-' -> left = true
                '+' -> plus = true
                ' ' -> space = true
                '0' -> zero = true
                ',' -> group = true
                '#' -> alt = true
                else -> break
            }
            j++
        }
        // width
        var width = -1
        run {
            val start = j
            while (j < fmt.length && fmt[j].isDigit()) j++
            if (j > start) width = fmt.substring(start, j).toInt()
        }
        // precision
        var precision = -1
        if (j < fmt.length && fmt[j] == '.') {
            j++
            val start = j
            while (j < fmt.length && fmt[j].isDigit()) j++
            precision = if (j > start) fmt.substring(start, j).toInt() else 0
        }
        if (j >= fmt.length) throw IllegalArgumentException("Unfinished format specifier in \"$fmt\"")
        val conv = fmt[j]
        i = j + 1

        if (conv == '%') {
            out.append(pad("%", width, left, false))
            continue
        }
        if (conv == 'n') {
            out.append('\n')
            continue
        }
        val index = if (explicitIndex >= 0) explicitIndex else nextArg++
        if (index >= args.size) throw IllegalArgumentException("Format specifier '%$conv' has no argument")
        val arg = args[index]

        val text: String = when (conv) {
            'd' -> when (arg) {
                null -> "null"
                is Byte, is Short, is Int, is Long -> {
                    val v = (arg as Number).toLong()
                    signed(v < 0, digits(if (v == Long.MIN_VALUE) "9223372036854775808" else kotlin.math.abs(v).toString(), group), plus, space)
                }
                else -> throw IllegalArgumentException("%d needs a whole number, got ${arg::class.simpleName}")
            }
            'x', 'X' -> when (arg) {
                null -> "null"
                is Byte -> hex((arg.toLong() and 0xFF), conv, alt)
                is Short -> hex((arg.toLong() and 0xFFFF), conv, alt)
                is Int -> hex((arg.toLong() and 0xFFFFFFFFL), conv, alt)
                is Long -> (if (alt) "0x" else "") + arg.toULong().toString(16).let { if (conv == 'X') it.uppercase() else it }
                else -> throw IllegalArgumentException("%$conv needs a whole number, got ${arg::class.simpleName}")
            }
            'f' -> when (arg) {
                null -> "null"
                is Number -> {
                    val v = arg.toDouble()
                    if (v.isNaN()) "NaN"
                    else if (v.isInfinite()) signed(v < 0, "Infinity", plus, space)
                    else {
                        val body = fixed(kotlin.math.abs(v), if (precision < 0) 6 else precision)
                        val intPart = body.substringBefore('.')
                        val frac = if ('.' in body) "." + body.substringAfter('.') else ""
                        val negative = v < 0 || (v == 0.0 && 1.0 / v < 0)
                        signed(negative, digits(intPart, group) + frac, plus, space)
                    }
                }
                else -> throw IllegalArgumentException("%f needs a number, got ${arg::class.simpleName}")
            }
            'e', 'E' -> when (arg) {
                null -> "null"
                is Number -> {
                    val v = arg.toDouble()
                    val s = signed(v < 0, scientific(kotlin.math.abs(v), if (precision < 0) 6 else precision), plus, space)
                    if (conv == 'E') s.uppercase() else s
                }
                else -> throw IllegalArgumentException("%e needs a number, got ${arg::class.simpleName}")
            }
            's', 'S' -> {
                var s = arg.toString()
                if (precision >= 0 && s.length > precision) s = s.substring(0, precision)
                if (conv == 'S') s.uppercase() else s
            }
            'c' -> when (arg) {
                null -> "null"
                is Char -> arg.toString()
                is Int -> Character.toChars(arg).concatToString()
                else -> arg.toString()
            }
            'b', 'B' -> {
                val s = when (arg) {
                    null -> "false"
                    is Boolean -> arg.toString()
                    else -> "true"
                }
                if (conv == 'B') s.uppercase() else s
            }
            else -> throw IllegalArgumentException("Unknown format conversion '%$conv'")
        }
        val numeric = conv == 'd' || conv == 'f' || conv == 'x' || conv == 'X' || conv == 'e' || conv == 'E'
        out.append(pad(text, width, left, zero && numeric && arg != null))
    }
    return out.toString()
}

private fun signed(negative: Boolean, body: String, plus: Boolean, space: Boolean): String =
    when {
        negative -> "-$body"
        plus -> "+$body"
        space -> " $body"
        else -> body
    }

/** Adds thousands separators to a run of digits when asked. */
private fun digits(d: String, group: Boolean): String {
    if (!group || d.length <= 3) return d
    val sb = StringBuilder(d.length + d.length / 3)
    val first = d.length % 3
    if (first > 0) sb.append(d.substring(0, first))
    var k = first
    while (k < d.length) {
        if (sb.isNotEmpty()) sb.append(',')
        sb.append(d.substring(k, k + 3))
        k += 3
    }
    return sb.toString()
}

private fun hex(v: Long, conv: Char, alt: Boolean): String {
    val s = v.toString(16)
    return (if (alt) "0x" else "") + if (conv == 'X') s.uppercase() else s
}

/** Pads to [width]; zero padding goes between the sign and the digits, as Java does. */
private fun pad(text: String, width: Int, left: Boolean, zero: Boolean): String {
    if (width < 0 || text.length >= width) return text
    val n = width - text.length
    return when {
        left -> text + " ".repeat(n)
        zero -> {
            val signLen = if (text.startsWith("-") || text.startsWith("+") || text.startsWith(" ")) 1 else 0
            text.substring(0, signLen) + "0".repeat(n) + text.substring(signLen)
        }
        else -> " ".repeat(n) + text
    }
}

/**
 * [v] (not negative, finite) with exactly [precision] digits after the point.
 *
 * Done the way Java's Formatter does it: take the SHORTEST decimal text that names the double
 * (what toString() prints: 1.005, not 1.00499999999999989...), and round that half-up. So
 * "%.2f" of 1.005 is 1.01 here as on Android.
 */
internal fun fixed(v: Double, precision: Int): String {
    val p = precision.coerceAtLeast(0)
    // 1. The shortest decimal digits and where the decimal point sits among them.
    val text = v.toString()
    val mantissa: String
    var exp = 0
    val e = text.indexOfFirst { it == 'E' || it == 'e' }
    if (e >= 0) {
        mantissa = text.substring(0, e)
        exp = text.substring(e + 1).toInt()
    } else mantissa = text
    val dot = mantissa.indexOf('.')
    val rawDigits = if (dot >= 0) mantissa.substring(0, dot) + mantissa.substring(dot + 1) else mantissa
    // number = 0.<digits> x 10^pointPos
    var pointPos = (if (dot >= 0) dot else mantissa.length) + exp
    val lead = rawDigits.indexOfFirst { it != '0' }
    if (lead < 0) return if (p == 0) "0" else "0." + "0".repeat(p)
    val digits = rawDigits.substring(lead)
    pointPos -= lead

    // 2. All the digits before the point and [p] + 1 after it.
    val sb = StringBuilder()
    if (pointPos <= 0) sb.append('0')
    else for (i in 0 until pointPos) sb.append(if (i < digits.length) digits[i] else '0')
    val intLen = sb.length
    for (k in 0..p) {
        val idx = pointPos + k
        sb.append(if (idx in digits.indices) digits[idx] else '0')
    }
    // 3. Round half-up on the extra digit.
    val roundUp = sb[sb.length - 1] >= '5'
    sb.setLength(sb.length - 1)
    if (roundUp) {
        var i = sb.length - 1
        while (i >= 0) {
            if (sb[i] == '9') { sb[i] = '0'; i-- } else { sb[i] = sb[i] + 1; break }
        }
        if (i < 0) sb.insert(0, '1')
    }
    val newIntLen = sb.length - p
    check(newIntLen >= intLen)
    return if (p == 0) sb.toString() else sb.substring(0, newIntLen) + "." + sb.substring(newIntLen)
}

private fun scientific(v: Double, precision: Int): String {
    if (v == 0.0) return fixed(0.0, precision) + "e+00"
    var exp = kotlin.math.floor(kotlin.math.log10(v)).toInt()
    var mant = v / pow10(exp)
    var body = fixed(mant, precision)
    if (body.startsWith("10")) {          // rounding carried into a new digit
        exp += 1
        mant = v / pow10(exp)
        body = fixed(mant, precision)
    }
    val e = kotlin.math.abs(exp)
    return body + "e" + (if (exp < 0) "-" else "+") + (if (e < 10) "0$e" else e.toString())
}

private fun pow10(n: Int): Double {
    var r = 1.0
    repeat(kotlin.math.abs(n)) { r *= 10.0 }
    return if (n >= 0) r else 1.0 / r
}
