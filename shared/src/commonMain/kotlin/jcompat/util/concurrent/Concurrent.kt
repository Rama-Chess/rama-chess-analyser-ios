// Look-alikes of java.util.concurrent: TimeUnit, ConcurrentHashMap, LinkedBlockingQueue,
// CountDownLatch, a fixed thread pool. Real implementations: every one of them locks (through
// jcompat.lang.synchronized) and the blocking calls really wait. Waiting is done by checking
// every couple of milliseconds, which is plenty for what the app does with them (the variant
// engine's output queue, one start-up latch, a search over a handful of threads).
package jcompat.util.concurrent

import com.ramachess.platform.platformSleepMs
import jcompat.lang.Runnable
import jcompat.lang.System
import jcompat.lang.Thread
import jcompat.lang.synchronized

enum class TimeUnit(private val millis: Double) {
    NANOSECONDS(1e-6), MICROSECONDS(1e-3), MILLISECONDS(1.0), SECONDS(1000.0),
    MINUTES(60_000.0), HOURS(3_600_000.0), DAYS(86_400_000.0);

    fun toMillis(duration: Long): Long = (duration * millis).toLong()
    fun toSeconds(duration: Long): Long = (duration * millis / 1000.0).toLong()
    fun toMinutes(duration: Long): Long = (duration * millis / 60_000.0).toLong()
    fun toHours(duration: Long): Long = (duration * millis / 3_600_000.0).toLong()
    fun toDays(duration: Long): Long = (duration * millis / 86_400_000.0).toLong()
    fun toNanos(duration: Long): Long = (duration * millis * 1e6).toLong()
    fun sleep(timeout: Long) = platformSleepMs(toMillis(timeout))
}

open class TimeoutException(message: String? = null) : Exception(message)

open class ExecutionException(message: String? = null, cause: Throwable? = null) : Exception(message, cause)

/** How long a waiting call sleeps between two looks. */
private const val WAIT_STEP_MS = 2L

/**
 * A map every call of which is made under one lock. Reading keys / values / entries gives a
 * snapshot. It is a class of its own (not a MutableMap) so that putIfAbsent is really atomic on
 * every platform.
 */
class ConcurrentHashMap<K, V : Any>(initialCapacity: Int = 16) {
    private val inner = HashMap<K, V>(initialCapacity)

    val size: Int get() = synchronized(this) { inner.size }
    fun isEmpty(): Boolean = synchronized(this) { inner.isEmpty() }
    fun isNotEmpty(): Boolean = !isEmpty()
    fun containsKey(key: K): Boolean = synchronized(this) { inner.containsKey(key) }
    operator fun contains(key: K): Boolean = containsKey(key)
    fun containsValue(value: V): Boolean = synchronized(this) { inner.containsValue(value) }
    operator fun get(key: K): V? = synchronized(this) { inner[key] }
    operator fun set(key: K, value: V) { synchronized(this) { inner[key] = value } }
    fun put(key: K, value: V): V? = synchronized(this) { inner.put(key, value) }
    fun putAll(from: Map<out K, V>) { synchronized(this) { inner.putAll(from) } }
    fun remove(key: K): V? = synchronized(this) { inner.remove(key) }
    fun clear() { synchronized(this) { inner.clear() } }

    val keys: Set<K> get() = synchronized(this) { LinkedHashSet(inner.keys) }
    val values: List<V> get() = synchronized(this) { ArrayList(inner.values) }
    val entries: Set<Map.Entry<K, V>> get() = synchronized(this) { LinkedHashMap(inner).entries }

    /** A copy of the whole map as it is now. */
    fun toMap(): Map<K, V> = synchronized(this) { LinkedHashMap(inner) }
    operator fun iterator(): Iterator<Map.Entry<K, V>> = entries.iterator()
    fun forEach(action: (Map.Entry<K, V>) -> Unit) = entries.forEach(action)
    fun count(predicate: (Map.Entry<K, V>) -> Boolean): Int = entries.count(predicate)
    fun count(): Int = size

    /** Stores [value] only when the key has none yet; returns what was there before (null = stored). */
    fun putIfAbsent(key: K, value: V): V? = synchronized(this) {
        val old = inner[key]
        if (old == null) inner[key] = value
        old
    }

    fun getOrDefault(key: K, defaultValue: V): V = synchronized(this) { inner[key] ?: defaultValue }

    /**
     * The value for [key], made by [defaultValue] when there is none. As on the JVM, the value is
     * made OUTSIDE the lock (two threads may both make one; the first stored wins).
     */
    fun getOrPut(key: K, defaultValue: () -> V): V {
        get(key)?.let { return it }
        val made = defaultValue()
        return putIfAbsent(key, made) ?: made
    }

    fun computeIfAbsent(key: K, mappingFunction: (K) -> V): V = getOrPut(key) { mappingFunction(key) }

    companion object {
        /** A thread-safe set (Java: a key set view of a new ConcurrentHashMap). */
        fun <E> newKeySet(): MutableSet<E> = jcompat.util.SynchronizedSet(mutableSetOf())
    }

    override fun toString(): String = synchronized(this) { inner.toString() }
}

/** A queue threads hand items through; poll(timeout) and take() wait for one to arrive. */
class LinkedBlockingQueue<E : Any> {
    private val items = ArrayDeque<E>()

    val size: Int get() = synchronized(this) { items.size }
    fun isEmpty(): Boolean = synchronized(this) { items.isEmpty() }
    fun isNotEmpty(): Boolean = !isEmpty()

    fun put(e: E) { synchronized(this) { items.addLast(e) } }
    fun offer(e: E): Boolean { put(e); return true }
    fun add(e: E): Boolean { put(e); return true }

    /** The head of the queue, or null at once when it is empty. */
    fun poll(): E? = synchronized(this) { items.removeFirstOrNull() }
    fun peek(): E? = synchronized(this) { items.firstOrNull() }

    /** Waits up to [timeout] for an item; null when none came. */
    fun poll(timeout: Long, unit: TimeUnit): E? {
        val end = System.currentTimeMillis() + unit.toMillis(timeout)
        while (true) {
            poll()?.let { return it }
            if (System.currentTimeMillis() >= end) return null
            platformSleepMs(WAIT_STEP_MS)
        }
    }

    /** Waits for an item, however long it takes. */
    fun take(): E {
        while (true) {
            poll()?.let { return it }
            platformSleepMs(WAIT_STEP_MS)
        }
    }

    fun clear() { synchronized(this) { items.clear() } }
}

class CountDownLatch(count: Int) {
    private var remaining = count

    val count: Long get() = synchronized(this) { remaining.toLong() }

    fun countDown() { synchronized(this) { if (remaining > 0) remaining-- } }

    /** Waits until the count reaches zero. */
    fun await() {
        while (count > 0) platformSleepMs(WAIT_STEP_MS)
    }

    /** Waits up to [timeout]; true when the count reached zero in time. */
    fun await(timeout: Long, unit: TimeUnit): Boolean {
        val end = System.currentTimeMillis() + unit.toMillis(timeout)
        while (count > 0) {
            if (System.currentTimeMillis() >= end) return false
            platformSleepMs(WAIT_STEP_MS)
        }
        return true
    }
}

fun interface Callable<V> {
    fun call(): V
}

/** The result of a task; get() waits for it and rethrows what the task threw. */
class Future<V> internal constructor() {
    private var done = false
    private var value: V? = null
    private var error: Throwable? = null

    internal fun complete(v: V?, e: Throwable?) {
        synchronized(this) { value = v; error = e; done = true }
    }

    val isDone: Boolean get() = synchronized(this) { done }
    fun isCancelled(): Boolean = false
    fun cancel(mayInterruptIfRunning: Boolean): Boolean = false

    @Suppress("UNCHECKED_CAST")
    fun get(): V {
        while (!isDone) platformSleepMs(WAIT_STEP_MS)
        error?.let { throw ExecutionException(it.message, it) }
        return value as V
    }

    fun get(timeout: Long, unit: TimeUnit): V {
        val end = System.currentTimeMillis() + unit.toMillis(timeout)
        while (!isDone) {
            if (System.currentTimeMillis() >= end) throw TimeoutException()
            platformSleepMs(WAIT_STEP_MS)
        }
        return get()
    }
}

/**
 * A pool of up to [threads] worker threads. Threads are started for each batch of work and end
 * with it (the app makes a pool, runs a search on it and shuts it down).
 */
class ExecutorService internal constructor(private val threads: Int) {
    @kotlin.concurrent.Volatile
    private var shutdown = false

    val isShutdown: Boolean get() = shutdown

    /** Runs every task, on up to [threads] threads at once, and returns when all have finished. */
    fun <T> invokeAll(tasks: Collection<Callable<T>>): List<Future<T>> {
        val list = tasks.toList()
        val futures = list.map { Future<T>() }
        if (list.isEmpty()) return futures
        var next = 0
        val lock = Any()
        val workers = minOf(threads.coerceAtLeast(1), list.size)
        val latch = CountDownLatch(workers)
        repeat(workers) { w ->
            Thread({
                try {
                    while (true) {
                        val i = synchronized(lock) { if (next < list.size) next++ else -1 }
                        if (i < 0) break
                        if (shutdown) { futures[i].complete(null, IllegalStateException("pool was shut down")); continue }
                        try {
                            futures[i].complete(list[i].call(), null)
                        } catch (e: Throwable) {
                            futures[i].complete(null, e)
                        }
                    }
                } finally {
                    latch.countDown()
                }
            }, "pool-worker-$w").start()
        }
        latch.await()
        return futures
    }

    fun <T> submit(task: Callable<T>): Future<T> {
        val f = Future<T>()
        Thread({
            try { f.complete(task.call(), null) } catch (e: Throwable) { f.complete(null, e) }
        }, "pool-task").start()
        return f
    }

    fun execute(command: Runnable) {
        Thread({ command.run() }, "pool-task").start()
    }

    fun shutdown() { shutdown = true }

    /** Tasks not yet started are skipped; running ones finish on their own. */
    fun shutdownNow(): List<Runnable> { shutdown = true; return emptyList() }

    fun awaitTermination(timeout: Long, unit: TimeUnit): Boolean = true
}

object Executors {
    fun newFixedThreadPool(nThreads: Int): ExecutorService = ExecutorService(nThreads)
    fun newSingleThreadExecutor(): ExecutorService = ExecutorService(1)
    /** The thread factory (names, daemon flag) means nothing here; one worker, as in Java. */
    fun newSingleThreadExecutor(threadFactory: (Runnable) -> Any?): ExecutorService = ExecutorService(1)
    fun newCachedThreadPool(): ExecutorService = ExecutorService(64)
}

/**
 * java.util.concurrent.ConcurrentSkipListMap: a map kept in key order, every call under one lock.
 * [values] / [keys] / [entries] are snapshots in key order (Java's are live views, but the app only
 * reads them once).
 */
class ConcurrentSkipListMap<K : Comparable<K>, V : Any> {
    private val inner = HashMap<K, V>()
    val size: Int get() = synchronized(this) { inner.size }
    fun isEmpty(): Boolean = size == 0
    operator fun get(key: K): V? = synchronized(this) { inner[key] }
    operator fun set(key: K, value: V) { synchronized(this) { inner[key] = value } }
    fun put(key: K, value: V): V? = synchronized(this) { inner.put(key, value) }
    fun remove(key: K): V? = synchronized(this) { inner.remove(key) }
    fun clear() { synchronized(this) { inner.clear() } }
    val keys: List<K> get() = synchronized(this) { inner.keys.sorted() }
    val values: List<V> get() = synchronized(this) { inner.keys.sorted().map { inner.getValue(it) } }
    val entries: List<Map.Entry<K, V>> get() = synchronized(this) { inner.entries.sortedBy { it.key }.map { e -> object : Map.Entry<K, V> { override val key = e.key; override val value = e.value } } }
}
