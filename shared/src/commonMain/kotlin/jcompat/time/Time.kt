// Look-alikes of java.time.LocalDate / ZoneOffset. Real implementations over kotlinx-datetime.
package jcompat.time

import kotlinx.datetime.Clock
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.Month
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn

open class ZoneId internal constructor(internal val zone: TimeZone) {
    override fun toString(): String = zone.id

    companion object {
        fun systemDefault(): ZoneId = ZoneId(TimeZone.currentSystemDefault())
        fun of(zoneId: String): ZoneId = ZoneId(TimeZone.of(zoneId))
    }
}

class ZoneOffset private constructor(zone: TimeZone) : ZoneId(zone) {
    companion object {
        val UTC: ZoneOffset = ZoneOffset(TimeZone.UTC)
    }
}

/** A calendar date with no time of day. */
class LocalDate private constructor(internal val d: kotlinx.datetime.LocalDate) : Comparable<LocalDate> {
    val year: Int get() = d.year
    val monthValue: Int get() = d.monthNumber
    /** The month as an enum; `.name` is "JANUARY" ... "DECEMBER", as in Java. */
    val month: Month get() = d.month
    val dayOfMonth: Int get() = d.dayOfMonth
    fun format(f: jcompat.time.format.DateTimeFormatter): String = f.format(d.dayOfMonth, d.monthNumber, d.year)
    val dayOfYear: Int get() = d.dayOfYear
    val dayOfWeek: DayOfWeek get() = d.dayOfWeek

    /** Days since 1970-01-01. */
    fun toEpochDay(): Long = d.toEpochDays().toLong()

    fun isAfter(other: LocalDate): Boolean = d > other.d
    fun isBefore(other: LocalDate): Boolean = d < other.d
    fun isEqual(other: LocalDate): Boolean = d == other.d

    fun plusDays(days: Long): LocalDate = ofEpochDay(toEpochDay() + days)
    fun minusDays(days: Long): LocalDate = ofEpochDay(toEpochDay() - days)

    override fun compareTo(other: LocalDate): Int = d.compareTo(other.d)
    override fun equals(other: Any?): Boolean = other is LocalDate && other.d == d
    override fun hashCode(): Int = d.hashCode()

    /** ISO form, 2026-01-31. */
    override fun toString(): String = d.toString()

    companion object {
        /** Far enough in the past to sort before any real date (Java's is year -999999999). */
        val MIN: LocalDate = LocalDate(kotlinx.datetime.LocalDate(-99999, 1, 1))
        val MAX: LocalDate = LocalDate(kotlinx.datetime.LocalDate(99999, 12, 31))

        /** Today in the device's time zone. */
        fun now(): LocalDate = LocalDate(Clock.System.todayIn(TimeZone.currentSystemDefault()))

        /** Today in the given zone, e.g. ZoneOffset.UTC. */
        fun now(zone: ZoneId): LocalDate = LocalDate(Clock.System.todayIn(zone.zone))

        fun of(year: Int, month: Int, dayOfMonth: Int): LocalDate =
            LocalDate(kotlinx.datetime.LocalDate(year, month, dayOfMonth))

        fun ofEpochDay(epochDay: Long): LocalDate =
            LocalDate(kotlinx.datetime.LocalDate.fromEpochDays(epochDay.toInt()))

        /** Reads the ISO form 2026-01-31; throws when the text is not a date. */
        fun parse(text: CharSequence): LocalDate = LocalDate(kotlinx.datetime.LocalDate.parse(text.toString()))
    }
}

/** java.time.Instant: just what the app uses (parse an ISO-8601 moment, read the epoch). */
class Instant private constructor(private val i: kotlinx.datetime.Instant) : Comparable<Instant> {
    fun toEpochMilli(): Long = i.toEpochMilliseconds()
    val epochSecond: Long get() = i.epochSeconds
    override fun compareTo(other: Instant): Int = i.compareTo(other.i)
    override fun toString(): String = i.toString()
    companion object {
        fun parse(text: CharSequence): Instant = Instant(kotlinx.datetime.Instant.parse(text.toString()))
        fun ofEpochMilli(ms: Long): Instant = Instant(kotlinx.datetime.Instant.fromEpochMilliseconds(ms))
        fun now(): Instant = Instant(kotlinx.datetime.Clock.System.now())
    }
}
