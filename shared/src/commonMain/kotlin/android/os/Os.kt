// Look-alikes of android.os.Build / Bundle / Looper / Handler.
package android.os

import jcompat.lang.Runnable
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

object Build {
    const val MANUFACTURER = "Apple"
    const val MODEL = "iOS device"
    const val BRAND = "Apple"
    const val DEVICE = "ios"
    const val PRODUCT = "ios"
    const val HARDWARE = "ios"
    const val FINGERPRINT = "ios"
    const val TAGS = "release-keys"
    val SUPPORTED_ABIS: Array<String> = arrayOf("arm64-v8a")

    object VERSION {
        /** High enough that every "is this API available" check in the app takes the modern path. */
        const val SDK_INT = 36
        const val RELEASE = "16"
    }

    object VERSION_CODES {
        const val M = 23
        const val N = 24
        const val N_MR1 = 25
        const val O = 26
        const val O_MR1 = 27
        const val P = 28
        const val Q = 29
        const val R = 30
        const val S = 31
        const val S_V2 = 32
        const val TIRAMISU = 33
        const val UPSIDE_DOWN_CAKE = 34
        const val VANILLA_ICE_CREAM = 35
    }
}

object SystemClock {
    private val start = kotlin.time.TimeSource.Monotonic.markNow()

    /** Milliseconds on a clock that never jumps (counted from app start, not from boot). */
    fun elapsedRealtime(): Long = start.elapsedNow().inWholeMilliseconds
    fun uptimeMillis(): Long = elapsedRealtime()
}

class Bundle {
    private val map = LinkedHashMap<String, Any?>()

    fun putString(key: String, value: String?) { map[key] = value }
    fun putInt(key: String, value: Int) { map[key] = value }
    fun putLong(key: String, value: Long) { map[key] = value }
    fun putBoolean(key: String, value: Boolean) { map[key] = value }
    fun putFloat(key: String, value: Float) { map[key] = value }
    fun getString(key: String): String? = map[key] as? String
    fun getString(key: String, defaultValue: String): String = map[key] as? String ?: defaultValue
    fun getInt(key: String): Int = map[key] as? Int ?: 0
    fun getInt(key: String, defaultValue: Int): Int = map[key] as? Int ?: defaultValue
    fun getLong(key: String): Long = map[key] as? Long ?: 0L
    fun getLong(key: String, defaultValue: Long): Long = map[key] as? Long ?: defaultValue
    fun getBoolean(key: String): Boolean = map[key] as? Boolean ?: false
    fun getBoolean(key: String, defaultValue: Boolean): Boolean = map[key] as? Boolean ?: defaultValue
    fun containsKey(key: String): Boolean = map.containsKey(key)
    fun keySet(): Set<String> = map.keys
    fun isEmpty(): Boolean = map.isEmpty()
}

class Looper private constructor() {
    companion object {
        private val main = Looper()
        fun getMainLooper(): Looper = main
        /** The main looper on the UI thread; null on any other thread (none of them has a looper here). */
        fun myLooper(): Looper? = if (com.ramachess.platform.platformIsMainThread()) main else null
    }
}

/** Runs posted blocks on the main thread. The same block object can be removed again. */
class Handler(looper: Looper? = null) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val pending = ArrayList<Pair<Any, Job>>()

    fun post(r: Runnable): Boolean = postDelayed(r, 0L)

    // [pending] is only ever touched on the main thread (inside the launched blocks), so posting
    // from a background thread is safe.
    fun postDelayed(r: Runnable, delayMillis: Long): Boolean {
        scope.launch {
            val job = coroutineContext[Job]!!
            pending.add(r to job)
            try {
                if (delayMillis > 0) delay(delayMillis)
            } finally {
                pending.removeAll { it.second === job }
            }
            r.run()
        }
        return true
    }

    fun removeCallbacks(r: Runnable) {
        scope.launch {
            pending.filter { it.first === r }.forEach { it.second.cancel() }
        }
    }

    fun removeCallbacksAndMessages(token: Any?) {
        scope.launch {
            val me = coroutineContext[Job]
            pending.toList().filter { it.second !== me }.forEach { it.second.cancel() }
        }
    }
}
