// Look-alike of java.time.format.TextStyle + Month.getDisplayName (English names, as the app's
// Android build shows them for Locale.ENGLISH / US).
package jcompat.time.format

import jcompat.util.Locale
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.Month

enum class TextStyle { FULL, FULL_STANDALONE, SHORT, SHORT_STANDALONE, NARROW, NARROW_STANDALONE }

private fun cap(s: String) = s.lowercase().replaceFirstChar { it.uppercase() }

private fun styled(full: String, style: TextStyle): String = when (style) {
    TextStyle.FULL, TextStyle.FULL_STANDALONE -> full
    TextStyle.SHORT, TextStyle.SHORT_STANDALONE -> full.take(3)
    TextStyle.NARROW, TextStyle.NARROW_STANDALONE -> full.take(1)
}

fun Month.getDisplayName(style: TextStyle, locale: Locale): String = styled(cap(name), style)
fun DayOfWeek.getDisplayName(style: TextStyle, locale: Locale): String = styled(cap(name), style)
