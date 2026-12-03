// Look-alike of android.util.Log so the app's logging lines compile unchanged on iOS.
package android.util

object Log {
    private fun out(level: String, tag: String?, msg: String?, tr: Throwable?): Int {
        println("$level/$tag: $msg" + if (tr != null) "\n" + tr.stackTraceToString() else "")
        return 0
    }

    fun v(tag: String?, msg: String?, tr: Throwable? = null): Int = out("V", tag, msg, tr)
    fun d(tag: String?, msg: String?, tr: Throwable? = null): Int = out("D", tag, msg, tr)
    fun i(tag: String?, msg: String?, tr: Throwable? = null): Int = out("I", tag, msg, tr)
    fun w(tag: String?, msg: String?, tr: Throwable? = null): Int = out("W", tag, msg, tr)
    fun w(tag: String?, tr: Throwable?): Int = out("W", tag, tr?.message, tr)
    fun e(tag: String?, msg: String?, tr: Throwable? = null): Int = out("E", tag, msg, tr)
    fun getStackTraceString(tr: Throwable?): String = tr?.stackTraceToString() ?: ""
}
