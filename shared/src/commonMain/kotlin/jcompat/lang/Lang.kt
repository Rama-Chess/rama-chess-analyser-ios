// jcompat = look-alikes of the java.* classes the Android app's files use, in plain multiplatform
// Kotlin, so the same files compile for iOS. A file that used `java.util.X` now imports
// `jcompat.util.X`; names that came from java.lang without an import (System, Math, Runtime,
// Thread, Runnable...) get an `import jcompat.lang.X` line. Only the members the app calls exist.
package jcompat.lang

import com.ramachess.platform.platformCpuCount
import com.ramachess.platform.platformCurrentThreadKey
import com.ramachess.platform.platformSleepMs
import com.ramachess.platform.platformStartThread
import com.ramachess.platform.platformSynchronized
import kotlin.math.pow
import kotlin.time.TimeSource
import kotlinx.datetime.Clock

object System {
    private val monotonicStart = TimeSource.Monotonic.markNow()

    /** Milliseconds since 1970 (wall clock). */
    fun currentTimeMillis(): Long = Clock.System.now().toEpochMilliseconds()

    /** Nanoseconds on a clock that never jumps; only differences mean anything. */
    fun nanoTime(): Long = monotonicStart.elapsedNow().inWholeNanoseconds
}

object Math {
    fun signum(f: Float): Float = kotlin.math.sign(f)
    fun signum(d: Double): Double = kotlin.math.sign(d)
    const val PI: Double = kotlin.math.PI
    const val E: Double = kotlin.math.E

    fun toRadians(deg: Double): Double = deg / 180.0 * kotlin.math.PI
    fun toDegrees(rad: Double): Double = rad * 180.0 / kotlin.math.PI
    fun sin(a: Double): Double = kotlin.math.sin(a)
    fun cos(a: Double): Double = kotlin.math.cos(a)
    fun tan(a: Double): Double = kotlin.math.tan(a)
    fun atan2(y: Double, x: Double): Double = kotlin.math.atan2(y, x)
    fun sqrt(a: Double): Double = kotlin.math.sqrt(a)
    fun pow(a: Double, b: Double): Double = a.pow(b)
    fun exp(a: Double): Double = kotlin.math.exp(a)
    fun log(a: Double): Double = kotlin.math.ln(a)
    fun log10(a: Double): Double = kotlin.math.log10(a)
    fun floor(a: Double): Double = kotlin.math.floor(a)
    fun ceil(a: Double): Double = kotlin.math.ceil(a)
    fun abs(a: Int): Int = if (a < 0) -a else a
    fun abs(a: Long): Long = if (a < 0) -a else a
    fun abs(a: Float): Float = kotlin.math.abs(a)
    fun abs(a: Double): Double = kotlin.math.abs(a)
    fun max(a: Int, b: Int): Int = if (a >= b) a else b
    fun max(a: Long, b: Long): Long = if (a >= b) a else b
    fun max(a: Float, b: Float): Float = kotlin.math.max(a, b)
    fun max(a: Double, b: Double): Double = kotlin.math.max(a, b)
    fun min(a: Int, b: Int): Int = if (a <= b) a else b
    fun min(a: Long, b: Long): Long = if (a <= b) a else b
    fun min(a: Float, b: Float): Float = kotlin.math.min(a, b)
    fun min(a: Double, b: Double): Double = kotlin.math.min(a, b)

    /** Java's Math.round: the nearest whole number, halves go UP (towards positive infinity). */
    fun round(a: Float): Int {
        if (a.isNaN()) return 0
        val f = kotlin.math.floor(a.toDouble() + 0.5)
        return if (f >= Int.MAX_VALUE) Int.MAX_VALUE else if (f <= Int.MIN_VALUE) Int.MIN_VALUE else f.toInt()
    }

    fun round(a: Double): Long {
        if (a.isNaN()) return 0L
        val f = kotlin.math.floor(a + 0.5)
        return if (f >= Long.MAX_VALUE.toDouble()) Long.MAX_VALUE else if (f <= Long.MIN_VALUE.toDouble()) Long.MIN_VALUE else f.toLong()
    }

    /** Remainder that is never negative for a positive [y] (Java's Math.floorMod). */
    fun floorMod(x: Int, y: Int): Int = x.mod(y)
    fun floorMod(x: Long, y: Long): Long = x.mod(y)
    fun floorDiv(x: Int, y: Int): Int = x.floorDiv(y)

    /** A random number from 0.0 (inclusive) to 1.0 (exclusive). */
    fun random(): Double = kotlin.random.Random.nextDouble()
}

class Runtime private constructor() {
    fun availableProcessors(): Int = platformCpuCount().coerceAtLeast(1)

    companion object {
        private val instance = Runtime()
        fun getRuntime(): Runtime = instance
    }
}

fun interface Runnable {
    fun run()
}

/** Thrown by nothing here (threads are not interrupted); the app only names it in catch clauses. */
open class InterruptedException(message: String? = null) : Exception(message)

/**
 * A background thread. Only what the app uses: make, name, start, sleep. Every thread is a
 * "daemon" (it never keeps the app alive). An exception that escapes the block is printed and
 * ends that thread only - it must never take the app down (on iOS it otherwise would).
 */
open class Thread private constructor(private val target: Runnable?, name: String?, @Suppress("UNUSED_PARAMETER") marker: Unit) {
    constructor() : this(null, null, Unit)
    constructor(target: Runnable) : this(target, null, Unit)
    constructor(target: Runnable, name: String?) : this(target, name, Unit)

    var name: String = name ?: "Thread"
    var priority: Int = NORM_PRIORITY
    var isDaemon: Boolean = true

    @kotlin.concurrent.Volatile
    private var alive = false

    val isAlive: Boolean get() = alive

    open fun run() {
        target?.run()
    }

    fun start() {
        alive = true
        platformStartThread(name) {
            try {
                run()
            } catch (e: Throwable) {
                println("W/Thread: uncaught exception in thread \"$name\": " + e.stackTraceToString())
            } finally {
                alive = false
            }
        }
    }

    /** Waits until the thread has finished. */
    fun join() {
        while (alive) platformSleepMs(2)
    }

    fun interrupt() {}

    companion object {
        const val MIN_PRIORITY = 1
        const val NORM_PRIORITY = 5
        const val MAX_PRIORITY = 10

        fun sleep(millis: Long) = platformSleepMs(millis)
    }
}

/** One value per thread, made on first use by [initialValue]. */
open class ThreadLocal<T> {
    private val values = HashMap<Any, Any?>()

    protected open fun initialValue(): T? = null

    @Suppress("UNCHECKED_CAST")
    fun get(): T? {
        val key = platformCurrentThreadKey()
        return platformSynchronized(values) {
            if (!values.containsKey(key)) values[key] = initialValue()
            values[key] as T?
        }
    }

    fun set(value: T?) {
        val key = platformCurrentThreadKey()
        platformSynchronized(values) { values[key] = value }
    }

    fun remove() {
        val key = platformCurrentThreadKey()
        platformSynchronized(values) { values.remove(key) }
    }
}

object Character {
    /** The UTF-16 chars of one Unicode code point (two for anything above U+FFFF). */
    fun toChars(codePoint: Int): CharArray =
        if (codePoint < 0x10000) charArrayOf(codePoint.toChar())
        else {
            val v = codePoint - 0x10000
            charArrayOf((0xD800 + (v shr 10)).toChar(), (0xDC00 + (v and 0x3FF)).toChar())
        }

    fun isDigit(c: Char): Boolean = c.isDigit()
    fun isLetter(c: Char): Boolean = c.isLetter()
    fun isUpperCase(c: Char): Boolean = c.isUpperCase()
    fun isLowerCase(c: Char): Boolean = c.isLowerCase()
    fun isWhitespace(c: Char): Boolean = c.isWhitespace()
    fun toUpperCase(c: Char): Char = c.uppercaseChar()
    fun toLowerCase(c: Char): Char = c.lowercaseChar()
    fun getNumericValue(c: Char): Int = c.digitToIntOrNull(36) ?: -1
}

/**
 * `synchronized(lock) { }` for shared code: really locks on every platform (see
 * com.ramachess.platform.platformSynchronized). Also what the app's former @Synchronized
 * functions now wrap their bodies in.
 */
@OptIn(kotlin.contracts.ExperimentalContracts::class)
inline fun <R> synchronized(lock: Any, block: () -> R): R {
    // Same promise as kotlin.synchronized: the block runs exactly once, right here (so it may
    // assign a `val` declared outside it).
    kotlin.contracts.contract { callsInPlace(block, kotlin.contracts.InvocationKind.EXACTLY_ONCE) }
    return platformSynchronized(lock, block)
}

/** The String's UTF-8 bytes (what `"x".toByteArray()` gives on the JVM). */
fun String.toByteArray(): ByteArray = encodeToByteArray()

/** What `x.javaClass` gives here: just enough to ask for the class name (for log lines). */
class JavaClassName internal constructor(private val kClass: kotlin.reflect.KClass<*>) {
    val simpleName: String get() = kClass.simpleName ?: "Object"
    val name: String get() = kClass.simpleName ?: "Object"
    override fun toString(): String = "class " + name
}

/** Look-alike of Kotlin-JVM's `x.javaClass`. */
val <T : Any> T.javaClass: JavaClassName get() = JavaClassName(this::class)

/**
 * Look-alike of Kotlin-JVM's `Foo::class.java`. There is no java.lang.Class here: the Kotlin
 * class itself is handed on, which is what the stand-ins that take a "Class" expect.
 */
val <T : Any> kotlin.reflect.KClass<T>.java: kotlin.reflect.KClass<T> get() = this

/** Kotlin-JVM's String(chars). */
fun String(chars: CharArray): String = chars.concatToString()

/** Kotlin-JVM's String(bytes, charset). Only UTF-8 text is used in the app. */
@Suppress("UNUSED_PARAMETER")
fun String(bytes: ByteArray, charset: jcompat.text.Charset): String = bytes.decodeToString()

/** Kotlin-JVM's String(bytes): UTF-8. */
fun String(bytes: ByteArray): String = bytes.decodeToString()

/** String.toByteArray(Charsets.UTF_8) - every charset the app names is UTF-8. */
fun String.toByteArray(charset: jcompat.text.Charset): ByteArray = encodeToByteArray()

/** java.lang.Integer's static helpers that the app calls. */
object Integer {
    const val MAX_VALUE: Int = Int.MAX_VALUE
    const val MIN_VALUE: Int = Int.MIN_VALUE
    fun signum(i: Int): Int = if (i > 0) 1 else if (i < 0) -1 else 0
    fun toHexString(i: Int): String = i.toUInt().toString(16)
    fun toBinaryString(i: Int): String = i.toUInt().toString(2)
    fun bitCount(i: Int): Int = i.countOneBits()
    fun parseInt(s: String): Int = s.toInt()
    fun parseInt(s: String, radix: Int): Int = s.toInt(radix)
    fun valueOf(s: String): Int = s.toInt()
    fun compare(a: Int, b: Int): Int = a.compareTo(b)
}
