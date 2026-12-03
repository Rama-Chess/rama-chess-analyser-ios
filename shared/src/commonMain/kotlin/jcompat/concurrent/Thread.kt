package jcompat.concurrent

import jcompat.lang.Runnable
import jcompat.lang.Thread

/**
 * Look-alike of kotlin.concurrent.thread (JVM only): makes a background thread running [block]
 * and, unless [start] is false, starts it. [contextClassLoader] is ignored.
 */
fun thread(
    start: Boolean = true,
    isDaemon: Boolean = false,
    contextClassLoader: Any? = null,
    name: String? = null,
    priority: Int = -1,
    block: () -> Unit,
): Thread {
    val t = Thread(Runnable { block() }, name)
    t.isDaemon = isDaemon
    if (priority > 0) t.priority = priority
    if (start) t.start()
    return t
}
