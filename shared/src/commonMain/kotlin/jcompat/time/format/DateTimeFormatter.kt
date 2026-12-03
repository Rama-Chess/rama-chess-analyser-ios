package jcompat.time.format

/** The patterns the app formats dates with: d, dd, M, MM, MMM, MMMM, yy, yyyy, and quoted text. English names. */
class DateTimeFormatter private constructor(private val pattern: String) {
    fun format(day: Int, month: Int, year: Int): String {
        val out = StringBuilder()
        var i = 0
        while (i < pattern.length) {
            val ch = pattern[i]
            if (ch == '\'') {
                val end = pattern.indexOf('\'', i + 1).let { if (it < 0) pattern.length else it }
                out.append(pattern, i + 1, end); i = end + 1; continue
            }
            var n = 1
            while (i + n < pattern.length && pattern[i + n] == ch) n++
            when (ch) {
                'd' -> out.append(if (n >= 2) day.toString().padStart(2, '0') else day.toString())
                'M', 'L' -> out.append(when (n) { 1 -> month.toString(); 2 -> month.toString().padStart(2, '0'); 3 -> NAMES[month - 1].take(3); else -> NAMES[month - 1] })
                'y', 'u' -> out.append(if (n == 2) (year % 100).toString().padStart(2, '0') else year.toString())
                else -> repeat(n) { out.append(ch) }
            }
            i += n
        }
        return out.toString()
    }

    companion object {
        private val NAMES = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
        fun ofPattern(pattern: String): DateTimeFormatter = DateTimeFormatter(pattern)
        fun ofPattern(pattern: String, locale: jcompat.util.Locale): DateTimeFormatter = DateTimeFormatter(pattern)
        fun monthName(month: Int): String = NAMES[month - 1]
    }
}
