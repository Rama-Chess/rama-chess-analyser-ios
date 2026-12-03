// Look-alike of the Google Play services Task API. A Task is either already finished
// (Tasks.forResult / forException / offline) or finished later by the Firebase look-alikes through
// TaskSource (nov04: real Auth + Database over REST). Listeners are called on the main thread, a
// moment later, the way the real library does it; Tasks.await blocks a background thread until done.
package com.google.android.gms.tasks

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** Thrown into every failed offline Task. */
class OfflineException(message: String = "offline") : Exception(message)

fun interface OnSuccessListener<T> {
    fun onSuccess(result: T)
}

fun interface OnFailureListener {
    fun onFailure(e: Exception)
}

fun interface OnCompleteListener<T> {
    fun onComplete(task: Task<T>)
}

fun interface OnCanceledListener {
    fun onCanceled()
}

internal object MainPoster {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun post(block: () -> Unit) {
        try {
            scope.launch {
                try {
                    block()
                } catch (e: Exception) {
                    println("W/OfflineStandIn: listener threw: $e")
                }
            }
        } catch (e: Throwable) {
            // No main dispatcher (a bare unit test): run it in place.
            block()
        }
    }
}

open class Task<T> internal constructor(
    private var value: T?,
    private var error: Exception?,
    private var done: Boolean = true,
) {
    private val waiting = ArrayList<() -> Unit>()
    private val latch = jcompat.util.concurrent.CountDownLatch(if (done) 0 else 1)

    val isComplete: Boolean get() = jcompat.lang.synchronized(this) { done }
    val isCanceled: Boolean get() = false
    val isSuccessful: Boolean get() = jcompat.lang.synchronized(this) { done && error == null }
    val exception: Exception? get() = jcompat.lang.synchronized(this) { error }

    @Suppress("UNCHECKED_CAST")
    val result: T
        get() {
            val (d, e, v) = jcompat.lang.synchronized(this) { Triple(done, error, value) }
            if (!d) throw IllegalStateException("Task is not yet complete")
            if (e != null) throw RuntimeExecutionException(e)
            return v as T
        }

    /** Coil-free chaining, as Play services: [block] runs when this task is done and its task becomes the result. */
    fun <R> continueWithTask(block: (Task<T>) -> Task<R>): Task<R> {
        val src = TaskCompletionSource<R>()
        addOnCompleteListener { t ->
            val next = try { block(t) } catch (e: Exception) { src.setException(e); return@addOnCompleteListener }
            next.addOnCompleteListener { n -> val e = n.exception; if (e != null) src.setException(e) else src.setResult(n.result) }
        }
        return src.task
    }

    /** Runs [block] on the main thread once this task is finished (now if it already is). */
    private fun whenDone(block: () -> Unit) {
        val now = jcompat.lang.synchronized(this) { if (done) true else { waiting.add(block); false } }
        if (now) MainPoster.post(block)
    }

    internal fun finish(v: T?, e: Exception?) {
        val run = jcompat.lang.synchronized(this) {
            if (done) return
            value = v; error = e; done = true
            ArrayList(waiting).also { waiting.clear() }
        }
        latch.countDown()
        run.forEach { MainPoster.post(it) }
    }

    /** Blocks until finished; false on time-out. Never call on the main thread. */
    internal fun block(ms: Long): Boolean = latch.await(ms, jcompat.util.concurrent.TimeUnit.MILLISECONDS)

    fun addOnSuccessListener(listener: OnSuccessListener<in T>): Task<T> {
        whenDone {
            @Suppress("UNCHECKED_CAST")
            if (error == null) listener.onSuccess(value as T)
        }
        return this
    }

    fun addOnFailureListener(listener: OnFailureListener): Task<T> {
        whenDone { error?.let { listener.onFailure(it) } }
        return this
    }

    fun addOnCompleteListener(listener: OnCompleteListener<T>): Task<T> {
        whenDone { listener.onComplete(this) }
        return this
    }

    /** Android passes the Activity first; the listener runs the same way here. */
    fun addOnCompleteListener(activity: Any?, listener: OnCompleteListener<T>): Task<T> = addOnCompleteListener(listener)
    fun addOnSuccessListener(activity: Any?, listener: OnSuccessListener<in T>): Task<T> = addOnSuccessListener(listener)
    fun addOnFailureListener(activity: Any?, listener: OnFailureListener): Task<T> = addOnFailureListener(listener)

    fun addOnCanceledListener(listener: OnCanceledListener): Task<T> = this

    /** Kotlin's kotlinx-coroutines-play-services await(), for code written with it. */
    suspend fun await(): T {
        if (!isComplete) kotlinx.coroutines.suspendCancellableCoroutine<Unit> { k -> whenDone { if (k.isActive) k.resumeWith(Result.success(Unit)) } }
        error?.let { throw it }
        @Suppress("UNCHECKED_CAST")
        return value as T
    }
}

/** What the real library wraps a failed Task's error in when you read result. */
class RuntimeExecutionException(cause: Exception) : RuntimeException(cause.message, cause)

/** A Task finished later by its maker (the real library's TaskCompletionSource). */
class TaskCompletionSource<T> {
    val task: Task<T> = Task(null, null, done = false)
    fun setResult(result: T) = task.finish(result, null)
    fun setException(e: Exception) = task.finish(null, e)
    fun trySetResult(result: T): Boolean { val was = task.isComplete; task.finish(result, null); return !was }
    fun trySetException(e: Exception): Boolean { val was = task.isComplete; task.finish(null, e); return !was }
}

object Tasks {
    fun <T> forResult(result: T): Task<T> = Task(result, null)

    /** Done when every task is; fails if any failed. */
    fun whenAll(tasks: Collection<Task<*>>): Task<Unit?> {
        val src = TaskCompletionSource<Unit?>()
        whenAllComplete(tasks).addOnCompleteListener {
            val e = tasks.firstNotNullOfOrNull { it.exception }
            if (e != null) src.setException(e) else src.setResult(null)
        }
        return src.task
    }

    /** Done when every task is, whatever their outcome; never fails. */
    fun whenAllComplete(tasks: Collection<Task<*>>): Task<List<Task<*>>> {
        val src = TaskCompletionSource<List<Task<*>>>()
        val list = tasks.toList()
        if (list.isEmpty()) { src.setResult(list); return src.task }
        val left = jcompat.util.concurrent.atomic.AtomicInteger(list.size)
        list.forEach { t -> t.addOnCompleteListener { if (left.decrementAndGet() == 0) src.setResult(list) } }
        return src.task
    }
    fun <T> forException(e: Exception): Task<T> = Task(null, e)

    /** The failure for something that has no network path on this platform yet. */
    fun <T> offline(): Task<T> = Task(null, OfflineException())

    /** A Task finished on a background thread by [work] (its exception = the Task's failure). */
    fun <T> background(work: () -> T): Task<T> {
        val src = TaskCompletionSource<T>()
        bg.launch {
            try { src.setResult(work()) } catch (e: Exception) { src.setException(e) }
        }
        return src.task
    }
    private val bg = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** Waits for the task (never on the main thread); the real library throws ExecutionException on failure. */
    fun <T> await(task: Task<T>): T {
        task.block(Long.MAX_VALUE / 4)
        task.exception?.let { throw jcompat.util.concurrent.ExecutionException(it.message, it) }
        return task.result
    }

    /** [unit] is a jcompat.util.concurrent.TimeUnit at the call sites. */
    fun <T> await(task: Task<T>, timeout: Long, unit: Any?): T {
        val ms = (unit as? jcompat.util.concurrent.TimeUnit)?.toMillis(timeout) ?: timeout
        if (!task.block(ms)) throw jcompat.util.concurrent.TimeoutException("Timed out waiting for Task")
        task.exception?.let { throw jcompat.util.concurrent.ExecutionException(it.message, it) }
        return task.result
    }
}
