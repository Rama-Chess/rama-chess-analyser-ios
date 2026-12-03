// Look-alikes of java.text (SimpleDateFormat, DateFormat, NumberFormat) and of kotlin.text's
// JVM-only Charsets. Real implementations, in the device's own time zone.
// Month / weekday names and number grouping are always English / US, whatever Locale is given.
package jcompat.text

import jcompat.util.Date
import jcompat.util.Locale
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.offsetAt
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.toInstant

/** Only UTF-8 text is read and written here; the other names exist so the app's code compiles. */
class Charset internal constructor(val name: String) {
    override fun toString(): String = name
}

object Charsets {
    val UTF_8: Charset = Charset("UTF-8")
    val ISO_8859_1: Charset = Charset("ISO-8859-1")
    val US_ASCII: Charset = Charset("US-ASCII")
}

private val MONTHS = arrayOf(
    "January", "February", "March", "April", "May", "June",
    "July", "August", "September", "October", "November", "December"
)

private fun dayName(d: DayOfWeek): String = when (d) {
    DayOfWeek.MONDAY -> "Monday"
    DayOfWeek.TUESDAY -> "Tuesday"
    DayOfWeek.WEDNESDAY -> "Wednesday"
    DayOfWeek.THURSDAY -> "Thursday"
    DayOfWeek.FRIDAY -> "Friday"
    DayOfWeek.SATURDAY -> "Saturday"
    else -> "Sunday"
}

private fun zeroPad(v: Int, width: Int): String = v.toString().padStart(width, '0')

/**
 * Formats a moment with a java.text.SimpleDateFormat pattern. Letters understood:
 *   y year (yy = two digits)   M month (M, MM numbers; MMM "Jan"; MMMM "January")   d day of month
 *   D day of year   E weekday (EEEE full)   a AM/PM   H hour 0-23   k hour 1-24   h hour 1-12
 *   K hour 0-11   m minute   s second   S millisecond   Z zone as +0530   X zone as +05:30 / Z
 * and 'quoted text' ('' is one quote). Any other letter is an error, as in Java.
 */
internal fun formatDatePattern(pattern: String, epochMs: Long, zone: TimeZone): String {
    val instant = Instant.fromEpochMilliseconds(epochMs)
    val t: LocalDateTime = instant.toLocalDateTime(zone)
    val out = StringBuilder()
    var i = 0
    while (i < pattern.length) {
        val c = pattern[i]
        if (c == '\'') {
            // quoted literal
            if (i + 1 < pattern.length && pattern[i + 1] == '\'') {
                out.append('\'')
                i += 2
                continue
            }
            i++
            while (i < pattern.length) {
                if (pattern[i] == '\'') {
                    if (i + 1 < pattern.length && pattern[i + 1] == '\'') {
                        out.append('\'')
                        i += 2
                        continue
                    }
                    break
                }
                out.append(pattern[i])
                i++
            }
            i++   // closing quote
            continue
        }
        if (!(c in 'a'..'z' || c in 'A'..'Z')) {
            out.append(c)
            i++
            continue
        }
        var n = 1
        while (i + n < pattern.length && pattern[i + n] == c) n++
        i += n
        when (c) {
            'y' -> out.append(if (n == 2) zeroPad(((t.year % 100) + 100) % 100, 2) else zeroPad(t.year, n))
            'M', 'L' -> when {
                n >= 4 -> out.append(MONTHS[t.monthNumber - 1])
                n == 3 -> out.append(MONTHS[t.monthNumber - 1].substring(0, 3))
                else -> out.append(zeroPad(t.monthNumber, n))
            }
            'd' -> out.append(zeroPad(t.dayOfMonth, n))
            'D' -> out.append(zeroPad(t.dayOfYear, n))
            'E' -> dayName(t.dayOfWeek).let { out.append(if (n >= 4) it else it.substring(0, 3)) }
            'a' -> out.append(if (t.hour < 12) "AM" else "PM")
            'H' -> out.append(zeroPad(t.hour, n))
            'k' -> out.append(zeroPad(if (t.hour == 0) 24 else t.hour, n))
            'h' -> out.append(zeroPad(if (t.hour % 12 == 0) 12 else t.hour % 12, n))
            'K' -> out.append(zeroPad(t.hour % 12, n))
            'm' -> out.append(zeroPad(t.minute, n))
            's' -> out.append(zeroPad(t.second, n))
            'S' -> out.append(zeroPad(t.nanosecond / 1_000_000, n))
            'Z', 'X' -> {
                val total = zone.offsetAt(instant).totalSeconds
                if (c == 'X' && total == 0) out.append('Z')
                else {
                    val a = kotlin.math.abs(total)
                    out.append(if (total < 0) '-' else '+').append(zeroPad(a / 3600, 2))
                    if (c == 'X' && n >= 3) out.append(':')
                    if (c == 'Z' || n >= 2) out.append(zeroPad((a % 3600) / 60, 2))
                }
            }
            else -> throw IllegalArgumentException("Illegal pattern character '$c'")
        }
    }
    return out.toString()
}

open class DateFormat internal constructor(protected val pattern: String) {
    /** The zone the text is written in (Java: setTimeZone); the phone's own by default. */
    var timeZone: jcompat.util.TimeZone = jcompat.util.TimeZone.getDefault()

    fun format(date: Date): String = formatDatePattern(pattern, date.time, timeZone.zone)

    /** Milliseconds since 1970, as Java's format(Object) accepts. */
    fun format(time: Long): String = formatDatePattern(pattern, time, timeZone.zone)

    companion object {
        const val FULL = 0
        const val LONG = 1
        const val MEDIUM = 2
        const val SHORT = 3
        const val DEFAULT = 2

        private fun datePattern(style: Int): String = when (style) {
            FULL -> "EEEE, MMMM d, yyyy"
            LONG -> "MMMM d, yyyy"
            SHORT -> "M/d/yy"
            else -> "MMM d, yyyy"
        }

        private fun timePattern(style: Int): String = when (style) {
            SHORT -> "h:mm a"
            else -> "h:mm:ss a"
        }

        fun getDateInstance(style: Int = DEFAULT): DateFormat = DateFormat(datePattern(style))
        fun getDateInstance(style: Int, locale: Locale): DateFormat = DateFormat(datePattern(style))
        fun getTimeInstance(style: Int = DEFAULT): DateFormat = DateFormat(timePattern(style))
        fun getDateTimeInstance(dateStyle: Int = DEFAULT, timeStyle: Int = DEFAULT): DateFormat =
            DateFormat(datePattern(dateStyle) + ", " + timePattern(timeStyle))
        fun getDateTimeInstance(dateStyle: Int, timeStyle: Int, locale: Locale): DateFormat =
            getDateTimeInstance(dateStyle, timeStyle)
    }
}

class SimpleDateFormat(pattern: String, locale: Locale = Locale.getDefault()) : DateFormat(pattern) {
    fun toPattern(): String = pattern
    /** Java: strict when false. The parser below is always strict about digits and ranges. */
    var isLenient: Boolean = true

    /** Numbers only (y M d H m s S) plus literal characters, as the app uses it. Null when the text does not fit. */
    fun parse(text: String): Date? {
        var y = 1970; var mo = 1; var d = 1; var h = 0; var mi = 0; var se = 0; var ms = 0
        var i = 0; var k = 0
        while (k < pattern.length) {
            val c = pattern[k]
            var n = 1
            while (k + n < pattern.length && pattern[k + n] == c) n++
            if (c in "yMdHmsS") {
                val start = i
                val max = if (n >= 3 || c == 'y') (if (c == 'y') 4 else n) else 2
                while (i < text.length && i - start < max && text[i].isDigit()) i++
                val v = text.substring(start, i).toIntOrNull() ?: return null
                when (c) { 'y' -> y = v; 'M' -> mo = v; 'd' -> d = v; 'H' -> h = v; 'm' -> mi = v; 's' -> se = v; 'S' -> ms = v }
            } else {
                repeat(n) { if (i >= text.length || text[i] != c) return null; i++ }
            }
            k += n
        }
        if (mo !in 1..12 || d !in 1..31 || h !in 0..23 || mi !in 0..59 || se !in 0..60) return null
        return runCatching {
            val ldt = kotlinx.datetime.LocalDateTime(y, mo, d, h, mi, se, ms * 1_000_000)
            Date(ldt.toInstant(timeZone.zone).toEpochMilliseconds())
        }.getOrNull()
    }
}

/** Whole numbers and decimals with US grouping: 1,234,567. */
class NumberFormat private constructor(private val integerOnly: Boolean) {
    var isGroupingUsed: Boolean = true
    var maximumFractionDigits: Int = if (integerOnly) 0 else 3
    var minimumFractionDigits: Int = 0
    /** Set for a currency format: its symbol goes in front. */
    var currency: jcompat.util.Currency? = null

    private fun group(digits: String): String {
        if (!isGroupingUsed || digits.length <= 3) return digits
        val sb = StringBuilder()
        val first = digits.length % 3
        if (first > 0) sb.append(digits.substring(0, first))
        var k = first
        while (k < digits.length) {
            if (sb.isNotEmpty()) sb.append(',')
            sb.append(digits.substring(k, k + 3))
            k += 3
        }
        return sb.toString()
    }

    fun format(number: Long): String {
        val body = group(if (number == Long.MIN_VALUE) "9223372036854775808" else kotlin.math.abs(number).toString())
        val frac = if (minimumFractionDigits > 0) "." + "0".repeat(minimumFractionDigits) else ""
        return (if (number < 0) "-" else "") + body + frac
    }

    fun format(number: Int): String = format(number.toLong())

    fun format(number: Double): String {
        if (number.isNaN()) return "NaN"
        if (number.isInfinite()) return if (number < 0) "-∞" else "∞"
        val text = jcompat.lang.fixed(kotlin.math.abs(number), maximumFractionDigits)
        val whole = text.substringBefore('.')
        var frac = text.substringAfter('.', "")
        while (frac.length > minimumFractionDigits && frac.endsWith('0')) frac = frac.dropLast(1)
        val body = group(whole) + if (frac.isNotEmpty()) ".$frac" else ""
        val isZero = body.all { it == '0' || it == '.' || it == ',' }
        return (if (number < 0 && !isZero) "-" else "") + (currency?.symbol ?: "") + body
    }

    fun format(number: Number): String = when (number) {
        is Double -> format(number)
        is Float -> format(number.toDouble())
        else -> format(number.toLong())
    }

    companion object {
        fun getInstance(): NumberFormat = NumberFormat(false)
        fun getInstance(locale: Locale): NumberFormat = NumberFormat(false)
        fun getNumberInstance(): NumberFormat = NumberFormat(false)
        fun getNumberInstance(locale: Locale): NumberFormat = NumberFormat(false)
        fun getIntegerInstance(): NumberFormat = NumberFormat(true)
        fun getIntegerInstance(locale: Locale): NumberFormat = NumberFormat(true)
        fun getCurrencyInstance(): NumberFormat = NumberFormat(false).apply { maximumFractionDigits = 2; minimumFractionDigits = 2 }
        fun getCurrencyInstance(locale: Locale): NumberFormat = getCurrencyInstance()
    }
}
