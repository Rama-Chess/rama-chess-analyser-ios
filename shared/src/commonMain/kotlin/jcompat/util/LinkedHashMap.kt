package jcompat.util

/**
 * Look-alike of java.util.LinkedHashMap for the one thing Kotlin's own LinkedHashMap cannot do in
 * shared code: be subclassed as a small "least recently used" cache
 * (`object : LinkedHashMap<K, V>(16, 0.75f, true) { override fun removeEldestEntry(...) = size > MAX }`).
 *
 * With [accessOrder] true, reading an entry moves it to the end, so the first entry is always the
 * one unused for longest. After every put, [removeEldestEntry] is asked whether that first entry
 * should go. Not thread-safe by itself (the app guards it with synchronized, as on Android).
 */
open class LinkedHashMap<K, V>(
    initialCapacity: Int = 16,
    loadFactor: Float = 0.75f,
    private val accessOrder: Boolean = false,
) : MutableMap<K, V> {
    private val inner = kotlin.collections.LinkedHashMap<K, V>(initialCapacity, loadFactor)

    /** Return true to have the oldest entry dropped after an insert. Default: never. */
    protected open fun removeEldestEntry(eldest: MutableMap.MutableEntry<K, V>): Boolean = false

    override val size: Int get() = inner.size
    override fun isEmpty(): Boolean = inner.isEmpty()
    override fun containsKey(key: K): Boolean = inner.containsKey(key)
    override fun containsValue(value: V): Boolean = inner.containsValue(value)

    override fun get(key: K): V? {
        if (!inner.containsKey(key)) return null
        if (accessOrder) {
            // Move to the end: it is now the most recently used.
            @Suppress("UNCHECKED_CAST")
            val v = inner.remove(key) as V
            inner[key] = v
            return v
        }
        return inner[key]
    }

    override fun put(key: K, value: V): V? {
        val had = inner.containsKey(key)
        val old = if (had && accessOrder) inner.remove(key) else inner[key]
        inner[key] = value
        if (!had) {
            val eldest = inner.entries.iterator().next()
            if (removeEldestEntry(eldest)) inner.remove(eldest.key)
        }
        return old
    }

    override fun putAll(from: Map<out K, V>) {
        for ((k, v) in from) put(k, v)
    }

    override fun remove(key: K): V? = inner.remove(key)
    override fun clear() = inner.clear()

    override val keys: MutableSet<K> get() = inner.keys
    override val values: MutableCollection<V> get() = inner.values
    override val entries: MutableSet<MutableMap.MutableEntry<K, V>> get() = inner.entries

    override fun equals(other: Any?): Boolean = inner == other
    override fun hashCode(): Int = inner.hashCode()
    override fun toString(): String = inner.toString()
}
