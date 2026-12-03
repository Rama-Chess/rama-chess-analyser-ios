package com.ramachess.app.data

import android.os.SystemClock
import android.util.Log
import kotlin.concurrent.Volatile

/**
 * Start-up and Analyser timing (owner, nov03: "App opening has lagging. Clicking Analyser takes time to load").
 *
 * Read on the phone with:
 *   adb logcat -s StartPerf AnalyserPerf
 *
 * StartPerf lines: `<step> <ms> ms (+<since process start> ms)`. Main-thread steps of Application.onCreate,
 * MainActivity.onCreate, the first frame, Home's first composition, and every warm-up step (rc-warmup thread,
 * marked "bg"). "+N ms" is the time since the process was forked, so the first frame line says how long the
 * user waited for a picture.
 *
 * AnalyserPerf lines: `<step> +<ms since the tap / screen open> ms`: tap, first composition, first frame,
 * engine READY, first engine line. Cheap (a few log lines per start), kept in release builds too.
 */
object PerfLog {
    private const val START = "StartPerf"
    private const val ANALYSER = "AnalyserPerf"

    /** Milliseconds since the process started (fork), or -1 before API 24. */
    fun sinceProcessStart(): Long =
        -1L   // iOS port: no process start time here

    fun start(step: String, ms: Long, bg: Boolean = false) {
        Log.i(START, "${if (bg) "bg " else ""}$step $ms ms (+${sinceProcessStart()} ms)")
    }

    /** Runs [block] on the calling thread and logs how long it took. */
    inline fun <T> time(step: String, bg: Boolean = false, block: () -> T): T {
        val t0 = SystemClock.uptimeMillis()
        try { return block() } finally { start(step, SystemClock.uptimeMillis() - t0, bg) }
    }

    @Volatile private var firstFrameLogged = false
    /** Once per process: the first frame of the first activity was drawn. */
    fun firstFrame(what: String) {
        if (firstFrameLogged) return
        firstFrameLogged = true
        Log.i(START, "FIRST FRAME $what (+${sinceProcessStart()} ms since process start)")
    }

    @Volatile private var homeLogged = false
    fun homeComposed() {
        if (homeLogged) return
        homeLogged = true
        Log.i(START, "Home first composition done (+${sinceProcessStart()} ms)")
    }

    @Volatile private var homeFrameLogged = false
    fun homeFirstFrame() {
        if (homeFrameLogged) return
        homeFrameLogged = true
        Log.i(START, "Home first frame drawn (+${sinceProcessStart()} ms)")
    }

    // ── Analyser ──
    /** uptime of the last tap that opens the Analyser (tab, menu, a Home card); 0 = none. */
    @Volatile private var analyserTapAt = 0L
    @Volatile private var analyserOpenAt = 0L

    fun analyserTap(from: String) {
        analyserTapAt = SystemClock.uptimeMillis()
        Log.i(ANALYSER, "tap ($from)")
    }

    /** The Analyser's first composition starts. Times after this count from the tap when it was fresh (< 5 s). */
    fun analyserOpen() {
        val now = SystemClock.uptimeMillis()
        if (now - analyserTapAt > 5_000) analyserTapAt = 0L
        analyserOpenAt = if (analyserTapAt > 0) analyserTapAt else now
        Log.i(ANALYSER, "composition start +${now - analyserOpenAt} ms")
    }

    fun analyser(step: String) {
        val base = analyserOpenAt.takeIf { it > 0 } ?: return
        Log.i(ANALYSER, "$step +${SystemClock.uptimeMillis() - base} ms")
    }

    /** One timed part of the Analyser's first composition (main thread). */
    inline fun <T> analyserPart(step: String, block: () -> T): T {
        val t0 = SystemClock.uptimeMillis()
        try { return block() } finally {
            val d = SystemClock.uptimeMillis() - t0
            if (d >= 2) Log.i("AnalyserPerf", "  $step took $d ms (main thread)")
        }
    }
}
