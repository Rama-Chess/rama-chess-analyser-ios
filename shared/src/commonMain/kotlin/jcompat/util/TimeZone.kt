package jcompat.util

import jcompat.lang.System
import kotlinx.datetime.offsetAt

/** java.util.TimeZone over kotlinx-datetime. */
class TimeZone private constructor(internal val zone: kotlinx.datetime.TimeZone) {
    val id: String get() = zone.id
    fun getID(): String = zone.id
    /** Offset from UTC in ms at [date] (ms since 1970), daylight saving included. */
    fun getOffset(date: Long): Int =
        zone.offsetAt(kotlinx.datetime.Instant.fromEpochMilliseconds(date)).totalSeconds * 1000
    val rawOffset: Int get() = getOffset(System.currentTimeMillis())
    companion object {
        fun getDefault(): TimeZone = TimeZone(kotlinx.datetime.TimeZone.currentSystemDefault())
        /** Unknown ids give UTC, as Java gives GMT. */
        fun getTimeZone(id: String): TimeZone =
            TimeZone(runCatching { kotlinx.datetime.TimeZone.of(id) }.getOrDefault(kotlinx.datetime.TimeZone.UTC))
    }
}
