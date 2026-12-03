// Look-alikes of java.util.concurrent.atomic. Real: each call is made under a lock.
package jcompat.util.concurrent.atomic

import jcompat.lang.synchronized

class AtomicInteger(initialValue: Int = 0) {
    private var value = initialValue

    fun get(): Int = synchronized(this) { value }
    fun set(newValue: Int) { synchronized(this) { value = newValue } }
    fun getAndSet(newValue: Int): Int = synchronized(this) { val old = value; value = newValue; old }
    fun compareAndSet(expect: Int, update: Int): Boolean = synchronized(this) {
        if (value == expect) { value = update; true } else false
    }
    fun incrementAndGet(): Int = synchronized(this) { ++value }
    fun decrementAndGet(): Int = synchronized(this) { --value }
    fun getAndIncrement(): Int = synchronized(this) { value++ }
    fun getAndDecrement(): Int = synchronized(this) { value-- }
    fun addAndGet(delta: Int): Int = synchronized(this) { value += delta; value }
    fun getAndAdd(delta: Int): Int = synchronized(this) { val old = value; value += delta; old }
    override fun toString(): String = get().toString()
}

class AtomicLong(initialValue: Long = 0L) {
    private var value = initialValue

    fun get(): Long = synchronized(this) { value }
    fun set(newValue: Long) { synchronized(this) { value = newValue } }
    fun getAndSet(newValue: Long): Long = synchronized(this) { val old = value; value = newValue; old }
    fun compareAndSet(expect: Long, update: Long): Boolean = synchronized(this) {
        if (value == expect) { value = update; true } else false
    }
    fun incrementAndGet(): Long = synchronized(this) { ++value }
    fun decrementAndGet(): Long = synchronized(this) { --value }
    fun getAndIncrement(): Long = synchronized(this) { value++ }
    fun addAndGet(delta: Long): Long = synchronized(this) { value += delta; value }
    override fun toString(): String = get().toString()
}

class AtomicBoolean(initialValue: Boolean = false) {
    private var value = initialValue

    fun get(): Boolean = synchronized(this) { value }
    fun set(newValue: Boolean) { synchronized(this) { value = newValue } }
    fun getAndSet(newValue: Boolean): Boolean = synchronized(this) { val old = value; value = newValue; old }
    fun compareAndSet(expect: Boolean, update: Boolean): Boolean = synchronized(this) {
        if (value == expect) { value = update; true } else false
    }
    override fun toString(): String = get().toString()
}

class AtomicReference<V>(initialValue: V) {
    private var value = initialValue

    fun get(): V = synchronized(this) { value }
    fun set(newValue: V) { synchronized(this) { value = newValue } }
    fun getAndSet(newValue: V): V = synchronized(this) { val old = value; value = newValue; old }
    fun compareAndSet(expect: V, update: V): Boolean = synchronized(this) {
        if (value === expect) { value = update; true } else false
    }
    override fun toString(): String = get().toString()
}
