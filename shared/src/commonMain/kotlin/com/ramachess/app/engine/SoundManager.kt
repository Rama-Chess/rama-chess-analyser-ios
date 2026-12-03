package com.ramachess.app.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.ramachess.app.R
import com.ramachess.app.data.AppSettings
import jcompat.lang.synchronized
import kotlin.concurrent.Volatile
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

/**
 * Plays the real RamaChess sound effects (res/raw, copied from the site's /sound/ folder) on the
 * same events the website triggers them: move, capture, check, game start, promotion, confirmation,
 * error. Respects the global sound on/off setting.
 */
object SoundManager {
    // [init] runs on a background warm-up thread while the UI may already be calling [play], so both
    // fields must be safely published: @Volatile on the pool (assigned last, after every id is in the
    // map) plus a concurrent map for the ids.
    @Volatile private var soundPool: SoundPool? = null
    private val ids = jcompat.util.concurrent.ConcurrentHashMap<String, Int>()

    fun init(context: Context) { synchronized(this) {   // iOS port: was @Synchronized (JVM only); the same lock, taken by hand
        if (soundPool != null) return
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        val pool = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(attrs).build()
        val ctx = context.applicationContext
        ids["move"] = pool.load(ctx, R.raw.move, 1)
        ids["capture"] = pool.load(ctx, R.raw.capture, 1)
        ids["check"] = pool.load(ctx, R.raw.check, 1)
        ids["promotion"] = pool.load(ctx, R.raw.promotion, 1)
        ids["castle"] = pool.load(ctx, R.raw.castle, 1)
        ids["draw"] = pool.load(ctx, R.raw.draw, 1)
        ids["mycheck"] = pool.load(ctx, R.raw.mycheck, 1)   // I give check (owner nov15); opponent's check = "check"       // own draw sound (owner nov15)   // own castling sound (owner nov15)
        ids["newgame"] = pool.load(ctx, R.raw.newgame, 1)
        ids["error"] = pool.load(ctx, R.raw.error, 1)
        ids["confirmation"] = pool.load(ctx, R.raw.confirmation, 1)
        // Online-play sounds (same files the website's /play-online pages use).
        ids["victory"] = pool.load(ctx, R.raw.victory, 1)
        ids["defeat"] = pool.load(ctx, R.raw.defeat, 1)
        ids["lowtime"] = pool.load(ctx, R.raw.lowtime, 1)
        ids["notify"] = pool.load(ctx, R.raw.notify, 1)
        ids["gift"] = pool.load(ctx, R.raw.gift, 1)   // free-trial gift chime (oct21)
        soundPool = pool
    } }

    /** True while the 3D board sweeps through many moves (|< / >|): only the animation, no per-move sounds (owner nov05). */
    @Volatile var silent = false

    private fun play(name: String, vol: Float = 1f) {
        if (!AppSettings.soundEnabled || silent) return
        val pool = soundPool ?: return
        ids[name]?.let { pool.play(it, vol, vol, 1, 0, 1f) }
    }

    // Board sounds (move/capture/castle/check/promotion) that come almost together - the bot's reply and my premove
    // fired at once (owner nov15) - are spaced GAP_MS apart so they are two clean knocks, not one blurred one.
    private const val GAP_MS = 120L
    private val clock = kotlin.time.TimeSource.Monotonic
    private var nextFree = clock.markNow()
    private val gapScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main)
    private fun board(name: String, vol: Float = 1f) {
        val wait = synchronized(this) {
            val now = clock.markNow()
            val w = maxOf(0L, -nextFree.elapsedNow().inWholeMilliseconds)
            // Already one sound waiting (fast stepping / autoplay): drop this one, never pile up late sounds.
            if (w > GAP_MS) -1L else { nextFree = now + (w + GAP_MS).milliseconds; w }
        }
        if (wait < 0L) return
        if (wait == 0L) play(name, vol)
        else gapScope.launch { kotlinx.coroutines.delay(wait); play(name, vol) }
    }

    /**
     * The ONE sound for a played move, owner's order (nov15): checkmate > check > capture (en passant + capture-promotion
     * count as capture) > castling > promotion > move. [mate]: 1 = I mated (win), -1 = I got mated (lose), 0 = no mate,
     * 2 = mate seen from no side (analysis / replay) = the win sound.
     */
    fun forMove(mate: Int, check: Boolean, capture: Boolean, castle: Boolean, promotion: Boolean, mine: Boolean = false) = when {
        mate == -1 -> defeat()
        mate != 0 -> play("victory")
        check -> if (mine) myCheck() else check()
        capture -> capture()
        castle -> castle()
        promotion -> promotion()
        else -> move()
    }

    /** The same from SAN (analysis boards, replays): '#' mate, '+' check, 'x' capture, O-O castle, '=' promotion. */
    fun forSan(san: String) = forMove(if ('#' in san) 2 else 0, '+' in san, 'x' in san, san.startsWith("O-O") || san.startsWith("0-0"), '=' in san)

    fun move() = board("move")
    fun capture() = board("capture")
    /** Castling: its own short double knock, king then rook (owner nov15 "Castling (double sound)"); old file = move. */
    fun castle() = board(if ((ids["castle"] ?: 0) != 0) "castle" else "move")
    fun check() = board("check")
    /** I gave the check (owner nov15: different from the opponent's check). */
    fun myCheck() = board(if ((ids["mycheck"] ?: 0) != 0) "mycheck" else "check")
    fun promotion() = board("promotion")
    fun newGame() = play("newgame")
    fun error() = play("error")
    fun confirmation() = play("confirmation")
    fun victory() = play("victory")
    /** A drawn game (owner nov15 "Draw sound effect also needed"); old file = confirmation. */
    fun draw() = play(if ((ids["draw"] ?: 0) != 0) "draw" else "confirmation")
    // Loss sound softened right down (was 0.45×, felt harsh). Swap R.raw.defeat for a nicer clip if
    // you have one — drop it in res/raw as defeat.mp3.
    fun defeat() = play("defeat", 0.22f)
    fun lowTime() = play("lowtime")
    fun gift() = play("gift", 0.7f)
    fun notifyPing() = play("notify")         // NOT named notify() — that clashes with Object.notify()
}
