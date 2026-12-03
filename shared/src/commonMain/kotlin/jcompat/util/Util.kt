// Look-alikes of java.util: Date, Calendar, Locale, Random, Collections.synchronizedSet, and the
// sorted map behind Kotlin-JVM's sortedMapOf(). Real implementations. Dates use kotlinx-datetime
// and the device's own time zone.
package jcompat.util

import jcompat.lang.System
import jcompat.lang.synchronized
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

/** A moment in time: milliseconds since 1970. */
class Date(var time: Long = System.currentTimeMillis()) : Comparable<Date> {
    fun before(other: Date): Boolean = time < other.time
    fun after(other: Date): Boolean = time > other.time
    override fun compareTo(other: Date): Int = time.compareTo(other.time)
    override fun equals(other: Any?): Boolean = other is Date && other.time == time
    override fun hashCode(): Int = time.hashCode()
    override fun toString(): String = Instant.fromEpochMilliseconds(time).toString()
}

/**
 * Only the language tag is kept. Dates and numbers are always written the English / US way for
 * now (TODO(iOS): localised month names through NSDateFormatter if a language needs them).
 */
class Locale(val language: String, val country: String = "") {
    override fun toString(): String = if (country.isEmpty()) language else language + "_" + country
    fun toLanguageTag(): String = if (country.isEmpty()) language else "$language-$country"
    fun getDisplayLanguage(inLocale: Locale): String = nameOf(language) ?: language
    override fun equals(other: Any?): Boolean = other is Locale && other.language == language && other.country == country
    override fun hashCode(): Int = toString().hashCode()

    companion object {
        val US = Locale("en", "US")
        val UK = Locale("en", "GB")
        val ENGLISH = Locale("en")
        val ROOT = Locale("")

        fun getDefault(): Locale = US
        fun forLanguageTag(tag: String): Locale = Locale(tag.substringBefore('-').lowercase(), tag.substringAfter('-', "").uppercase())
        private val NAMES = mapOf("en" to "English", "hi" to "Hindi", "bn" to "Bengali", "es" to "Spanish", "fr" to "French", "de" to "German",
            "pt" to "Portuguese", "ru" to "Russian", "ar" to "Arabic", "zh" to "Chinese", "ja" to "Japanese", "ko" to "Korean", "it" to "Italian",
            "tr" to "Turkish", "id" to "Indonesian", "ta" to "Tamil", "te" to "Telugu", "mr" to "Marathi", "gu" to "Gujarati", "kn" to "Kannada",
            "ml" to "Malayalam", "pa" to "Punjabi", "ur" to "Urdu", "fa" to "Persian", "vi" to "Vietnamese", "th" to "Thai", "pl" to "Polish",
            "uk" to "Ukrainian", "nl" to "Dutch", "sv" to "Swedish", "el" to "Greek", "he" to "Hebrew", "ro" to "Romanian", "hu" to "Hungarian",
            "cs" to "Czech", "ms" to "Malay", "fil" to "Filipino", "sw" to "Swahili", "ne" to "Nepali", "si" to "Sinhala", "az" to "Azerbaijani",
            "kk" to "Kazakh", "uz" to "Uzbek", "hy" to "Armenian", "ka" to "Georgian", "sr" to "Serbian", "hr" to "Croatian", "bg" to "Bulgarian")
        internal fun nameOf(code: String): String? = NAMES[code]
    }
}

/** The current moment (or the one set through [timeInMillis]) broken into local-time fields. */
class Calendar private constructor(var timeInMillis: Long) {
    private fun local(): LocalDateTime =
        Instant.fromEpochMilliseconds(timeInMillis).toLocalDateTime(TimeZone.currentSystemDefault())

    var time: Date
        get() = Date(timeInMillis)
        set(value) { timeInMillis = value.time }

    fun get(field: Int): Int {
        val t = local()
        return when (field) {
            YEAR -> t.year
            MONTH -> t.monthNumber - 1                 // Java months start at 0
            DAY_OF_MONTH -> t.dayOfMonth
            DAY_OF_YEAR -> t.dayOfYear
            DAY_OF_WEEK -> when (t.dayOfWeek) {        // Java: Sunday = 1 ... Saturday = 7
                DayOfWeek.SUNDAY -> 1
                DayOfWeek.MONDAY -> 2
                DayOfWeek.TUESDAY -> 3
                DayOfWeek.WEDNESDAY -> 4
                DayOfWeek.THURSDAY -> 5
                DayOfWeek.FRIDAY -> 6
                else -> 7
            }
            HOUR_OF_DAY -> t.hour
            HOUR -> t.hour % 12
            AM_PM -> if (t.hour < 12) 0 else 1
            MINUTE -> t.minute
            SECOND -> t.second
            MILLISECOND -> t.nanosecond / 1_000_000
            else -> throw IllegalArgumentException("Calendar field $field is not supported")
        }
    }

    /** Sets one local-time field, keeping the others. */
    fun set(field: Int, value: Int) {
        val t = local()
        val n = when (field) {
            YEAR -> LocalDateTime(value, t.monthNumber, t.dayOfMonth, t.hour, t.minute, t.second, t.nanosecond)
            MONTH -> LocalDateTime(t.year, value + 1, t.dayOfMonth, t.hour, t.minute, t.second, t.nanosecond)
            DAY_OF_MONTH -> LocalDateTime(t.year, t.monthNumber, value, t.hour, t.minute, t.second, t.nanosecond)
            HOUR_OF_DAY -> LocalDateTime(t.year, t.monthNumber, t.dayOfMonth, value, t.minute, t.second, t.nanosecond)
            MINUTE -> LocalDateTime(t.year, t.monthNumber, t.dayOfMonth, t.hour, value, t.second, t.nanosecond)
            SECOND -> LocalDateTime(t.year, t.monthNumber, t.dayOfMonth, t.hour, t.minute, value, t.nanosecond)
            MILLISECOND -> LocalDateTime(t.year, t.monthNumber, t.dayOfMonth, t.hour, t.minute, t.second, value * 1_000_000)
            else -> throw IllegalArgumentException("Calendar field $field cannot be set")
        }
        timeInMillis = n.toInstant(TimeZone.currentSystemDefault()).toEpochMilliseconds()
    }

    /** Adds whole days / hours / minutes / seconds / milliseconds. */
    fun add(field: Int, amount: Int) {
        timeInMillis += when (field) {
            DAY_OF_MONTH, DAY_OF_YEAR -> amount * 86_400_000L
            HOUR_OF_DAY, HOUR -> amount * 3_600_000L
            MINUTE -> amount * 60_000L
            SECOND -> amount * 1000L
            MILLISECOND -> amount.toLong()
            else -> throw IllegalArgumentException("Calendar field $field cannot be added to")
        }
    }

    companion object {
        const val YEAR = 1
        const val MONTH = 2
        const val DAY_OF_MONTH = 5
        const val DATE = 5
        const val DAY_OF_YEAR = 6
        const val DAY_OF_WEEK = 7
        const val AM_PM = 9
        const val HOUR = 10
        const val HOUR_OF_DAY = 11
        const val MINUTE = 12
        const val SECOND = 13
        const val MILLISECOND = 14

        fun getInstance(): Calendar = Calendar(System.currentTimeMillis())
        fun getInstance(locale: Locale): Calendar = getInstance()
    }
}

/**
 * java.util.Random, bit for bit: the same seed gives the same numbers as on Android (the
 * four-player game picks a forced step from a seeded Random, so both phones must agree).
 */
open class Random(seed: Long = System.nanoTime() xor kotlin.random.Random.nextLong()) {
    private var seed: Long = (seed xor MULTIPLIER) and MASK
    private var nextNextGaussian = 0.0
    private var haveNextNextGaussian = false

    fun setSeed(seed: Long) {
        this.seed = (seed xor MULTIPLIER) and MASK
        haveNextNextGaussian = false
    }

    protected fun next(bits: Int): Int {
        seed = (seed * MULTIPLIER + 0xBL) and MASK
        return (seed ushr (48 - bits)).toInt()
    }

    fun nextInt(): Int = next(32)

    fun nextInt(bound: Int): Int {
        require(bound > 0) { "bound must be positive" }
        var r = next(31)
        val m = bound - 1
        if (bound and m == 0) return ((bound.toLong() * r.toLong()) shr 31).toInt()
        var u = r
        while (true) {
            r = u % bound
            if (u - r + m >= 0) break
            u = next(31)
        }
        return r
    }

    fun nextLong(): Long = (next(32).toLong() shl 32) + next(32)
    fun nextBoolean(): Boolean = next(1) != 0
    fun nextFloat(): Float = next(24) / (1 shl 24).toFloat()
    fun nextDouble(): Double = ((next(26).toLong() shl 27) + next(27)) * DOUBLE_UNIT

    fun nextGaussian(): Double {
        if (haveNextNextGaussian) {
            haveNextNextGaussian = false
            return nextNextGaussian
        }
        var v1: Double
        var v2: Double
        var s: Double
        do {
            v1 = 2 * nextDouble() - 1
            v2 = 2 * nextDouble() - 1
            s = v1 * v1 + v2 * v2
        } while (s >= 1 || s == 0.0)
        val multiplier = kotlin.math.sqrt(-2 * kotlin.math.ln(s) / s)
        nextNextGaussian = v2 * multiplier
        haveNextNextGaussian = true
        return v1 * multiplier
    }

    fun nextBytes(bytes: ByteArray) {
        var i = 0
        while (i < bytes.size) {
            var rnd = nextInt()
            var n = minOf(bytes.size - i, 4)
            while (n-- > 0) {
                bytes[i++] = rnd.toByte()
                rnd = rnd shr 8
            }
        }
    }

    companion object {
        private const val MULTIPLIER = 0x5DEECE66DL
        private val MASK = (1L shl 48) - 1
        private val DOUBLE_UNIT = 1.0 / (1L shl 53).toDouble()
    }
}

/** A set whose every call is made under one lock. Iterating gives a snapshot. */
class SynchronizedSet<E>(private val inner: MutableSet<E>) : MutableSet<E> {
    override val size: Int get() = synchronized(this) { inner.size }
    override fun isEmpty(): Boolean = synchronized(this) { inner.isEmpty() }
    override fun contains(element: E): Boolean = synchronized(this) { inner.contains(element) }
    override fun containsAll(elements: Collection<E>): Boolean = synchronized(this) { inner.containsAll(elements) }
    override fun add(element: E): Boolean = synchronized(this) { inner.add(element) }
    override fun addAll(elements: Collection<E>): Boolean = synchronized(this) { inner.addAll(elements) }
    override fun remove(element: E): Boolean = synchronized(this) { inner.remove(element) }
    override fun removeAll(elements: Collection<E>): Boolean = synchronized(this) { inner.removeAll(elements.toSet()) }
    override fun retainAll(elements: Collection<E>): Boolean = synchronized(this) { inner.retainAll(elements.toSet()) }
    override fun clear() = synchronized(this) { inner.clear() }
    override fun iterator(): MutableIterator<E> = synchronized(this) { inner.toMutableList() }.iterator()
    override fun toString(): String = synchronized(this) { inner.toString() }
}

object Collections {
    fun <E> synchronizedSet(s: MutableSet<E>): MutableSet<E> = SynchronizedSet(s)
    fun <E> emptyList(): List<E> = kotlin.collections.emptyList()
    fun <E> unmodifiableList(list: List<E>): List<E> = list.toList()
}

/**
 * A map that always lists its entries in key order (java.util.TreeMap, as far as the app uses
 * it). Small maps only: the order is worked out when the map is read.
 */
class TreeMap<K : Comparable<K>, V> : MutableMap<K, V> {
    private val inner = HashMap<K, V>()

    override val size: Int get() = inner.size
    override fun isEmpty(): Boolean = inner.isEmpty()
    override fun containsKey(key: K): Boolean = inner.containsKey(key)
    override fun containsValue(value: V): Boolean = inner.containsValue(value)
    override fun get(key: K): V? = inner[key]
    override fun put(key: K, value: V): V? = inner.put(key, value)
    override fun putAll(from: Map<out K, V>) = inner.putAll(from)
    override fun remove(key: K): V? = inner.remove(key)
    override fun clear() = inner.clear()

    private fun sortedKeys(): List<K> = inner.keys.sorted()

    override val keys: MutableSet<K> get() = LinkedHashSet(sortedKeys())
    override val values: MutableCollection<V> get() = sortedKeys().mapTo(ArrayList()) { inner.getValue(it) }
    override val entries: MutableSet<MutableMap.MutableEntry<K, V>>
        get() {
            val out = LinkedHashMap<K, V>()
            for (k in sortedKeys()) out[k] = inner.getValue(k)
            return out.entries
        }

    fun firstKey(): K = sortedKeys().firstOrNull() ?: throw NoSuchElementException()
    fun lastKey(): K = sortedKeys().lastOrNull() ?: throw NoSuchElementException()
    override fun toString(): String = entries.joinToString(", ", "{", "}") { "${it.key}=${it.value}" }
}

/** Kotlin-JVM's sortedMapOf(): an empty map kept in key order. */
fun <K : Comparable<K>, V> sortedMapOf(): TreeMap<K, V> = TreeMap()

fun <K : Comparable<K>, V> sortedMapOf(vararg pairs: Pair<K, V>): TreeMap<K, V> =
    TreeMap<K, V>().also { it.putAll(pairs) }

/** java.util.UUID: random (version 4) ids only, written the Java way (8-4-4-4-12 hex). */
class UUID private constructor(private val text: String) {
    override fun toString(): String = text
    override fun equals(other: Any?): Boolean = other is UUID && other.text == text
    override fun hashCode(): Int = text.hashCode()
    companion object {
        @OptIn(kotlin.uuid.ExperimentalUuidApi::class)
        fun randomUUID(): UUID = UUID(kotlin.uuid.Uuid.random().toString())
        fun fromString(s: String): UUID = UUID(s.lowercase())
    }
}


/** Kotlin-JVM's Map.toSortedMap(): a copy in key order (a plain ordered map here, not a TreeMap). */
fun <K : Comparable<K>, V> Map<out K, V>.toSortedMap(): Map<K, V> =
    entries.sortedBy { it.key }.associate { it.key to it.value }

/** The same, in the order of [comparator]. */
fun <K, V> Map<out K, V>.toSortedMap(comparator: Comparator<in K>): Map<K, V> =
    entries.sortedWith { a, b -> comparator.compare(a.key, b.key) }.associate { it.key to it.value }

object Arrays {
    /** Same contract as java.util.Arrays: the index, or -(insertion point) - 1. */
    fun binarySearch(a: LongArray, key: Long): Int {
        var lo = 0
        var hi = a.size - 1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            val v = a[mid]
            when {
                v < key -> lo = mid + 1
                v > key -> hi = mid - 1
                else -> return mid
            }
        }
        return -(lo + 1)
    }
}
