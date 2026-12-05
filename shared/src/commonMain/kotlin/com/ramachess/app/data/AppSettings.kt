package com.ramachess.app.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import jcompat.lang.System
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import jcompat.lang.format
import jcompat.lang.synchronized

/**
 * Process-wide user preferences (board theme, piece set, sound on/off), persisted via
 * SharedPreferences and exposed as Compose state so every screen reacts instantly — the same
 * roles `theme-loader.js` localStorage keys play on the website.
 */
object AppSettings {
    private const val PREFS = "ramachess_prefs"
    private const val KEY_BOARD = "boardThemeId"
    private const val KEY_PIECE = "pieceSetId"
    private const val KEY_SOUND = "soundEnabled"
    private const val KEY_BOTVOICE = "botVoiceEnabled"
    private const val KEY_SPEED = "pieceSpeed"
    private const val KEY_AUTOPLAY = "autoPlaySec"
    private const val KEY_THEME = "themeMode"
    private const val KEY_RESUME = "resumeGames"

    private var prefs: android.content.SharedPreferences? = null

    /** Kept so a settings change can reach things outside Compose - the home-screen widget. */
    private var appContext: Context? = null
    /** The app context once init() ran (null before) - for small stores that have no Context of their own. */
    fun context(): Context? = appContext

    /** Bumped whenever a resume game is saved/cleared so screens (Home, Play Bots) recompose. */
    var resumeRev by mutableStateOf(0)
        private set

    // Brown + Merida are what ramachess.com serves by default (theme-loader.js: _state =
    // { themeId:'brown', pieceSetId:'merida' }), so the app opens on the same board the
    // website does. Only affects someone who has never picked a set; an explicit choice is
    // already in prefs and still wins.
    var boardThemeId by mutableStateOf("brown")
        private set
    var pieceSetId by mutableStateOf("merida")
        private set
    var soundEnabled by mutableStateOf(true)
        private set
    /** Whether a bot speaks its chat lines aloud. Separate from [soundEnabled] so the move
     *  sounds can stay on while the opponent is told to be quiet. */
    var botVoiceEnabled by mutableStateOf(true)
        private set
    /** Bot games: show the eval bar over the board (the Play Bots setup page turns it on / off). */
    var botEvalBar by mutableStateOf(true)   // on by default (owner, oct22)
        private set
    /** "slow" | "normal" | "fast" — piece move animation speed. */
    var pieceSpeed by mutableStateOf("normal")
    /** How pieces move: only "standard" (owner, nov03: "Remove smooth and bounce piece animation everywhere.
     *  Only standard should remain."). Kept as a value so old readers (video options) still see "standard". */
    val pieceAnim: String = "standard"
    /** Online games (owner, oct26): ON = a player sees only how many watch, not who. Default ON. */
    var strictMode by mutableStateOf(true)
    /** Watchers chat (oct26), exactly like the Global chat: muted since (0 = not muted), and on / off. */
    fun spectChatMutedAt(): Long = prefs?.getLong("spect_chat_muted_at", 0L) ?: 0L
    fun setSpectChatMutedAt(ts: Long) { prefs?.edit()?.putLong("spect_chat_muted_at", ts)?.apply() }
    var spectChatEnabled by mutableStateOf(true)
    fun updateSpectChatEnabled(on: Boolean) { spectChatEnabled = on; prefs?.edit()?.putBoolean("spect_chat_on", on)?.apply() }
    fun updateStrictMode(on: Boolean) { strictMode = on; prefs?.edit()?.putBoolean("strict_mode", on)?.apply() }
    /** A tapped piece grows a little and a dragged one lifts bigger (owner, oct26: a toggle, his choice). */
    var pieceGrow by mutableStateOf(true)
        private set
    /** Seconds between moves when the Analyser auto-plays a game (1..5, default 2). */
    var autoPlaySec by mutableStateOf(3)        // owner oct22: 3 s by default
        private set
    /** "light" | "dark" | "system" — app-wide appearance (drives RamaChessTheme). */
    var themeMode by mutableStateOf("system")
        private set

    // In-app brand logo the user can pick: 0 = RamaChess logo, 1 = Leela Zero, 2 = AlphaZero.
    var appLogo by mutableStateOf(0)
        private set

    /** Online play: auto-promote to Queen (the website's rc_autoqueen option). */
    var autoQueen by mutableStateOf(false)
        private set

    // ── 3D board (oct26: sets are DOWNLOADED per set, see Sets3d) ─────────────────────────────────
    // Off by default: 3D needs a downloaded set, and a first launch must never look broken. New pref
    // keys (not the old pieces3d_*): the old ids "set1"/"clean1" were bundled sets that no longer exist.

    /** The board switch: 3D (Filament) instead of the 2D board, where a screen allows it. */
    var pieces3dEnabled by mutableStateOf(false)
        private set
    /** 3D camera (owner, oct26, from the Battle game's viewer): "clear" 56 deg | "low" 33 deg | "top" 78 deg. */
    var board3dView by mutableStateOf("clear")
    /** 3D view locked: no orbit / pan / zoom / twist, taps still play. */
    var board3dLock by mutableStateOf(false)
    /** Bumped by "Reset view" in Options; the 3D board blends back to its view. */
    var board3dResetTick by mutableStateOf(0)
    fun updateBoard3dView(v: String) { board3dView = v; prefs?.edit()?.putString("board3d_view2", v)?.apply() }
    fun updateBoard3dLock(on: Boolean) { board3dLock = on; prefs?.edit()?.putBoolean("board3d_lock", on)?.apply() }
    /** 3D game: show the captured pieces + material lead beside the board (owner nov04). */
    var board3dCaptured by mutableStateOf(true)
    /** 3D game full screen (owner nov04): only the board + View, Lock, Hint, Options - no bot panel, eval, chat. */
    var board3dFull by mutableStateOf(false)
    fun updateBoard3dFull(on: Boolean) { board3dFull = on; prefs?.edit()?.putBoolean("board3d_full", on)?.apply() }
    fun updateBoard3dCaptured(on: Boolean) { board3dCaptured = on; prefs?.edit()?.putBoolean("board3d_captured", on)?.apply() }
    /** What the 3D pieces are made of, for every set (owner, oct27): "plastic", "wood" or "marble". */
    var pieces3dMaterial by mutableStateOf("wood")
        private set
    fun updatePieces3dMaterial(v: String) { pieces3dMaterial = v; prefs?.edit()?.putString("pieces3d_material", v)?.apply() }
    /** Which downloaded 3D set the board uses (a [Sets3d] id such as "s3d_001"); "" = none chosen. */
    var pieces3dSetId by mutableStateOf("")
        private set

    // `update…` rather than `set…`: a `var` with a private setter already generates setPieces3dEnabled.
    fun updatePieces3dEnabled(on: Boolean) {
        pieces3dEnabled = on
        prefs?.edit()?.putBoolean("sets3d_on", on)?.apply()
    }
    /** This 3D board could not load: 2D for now. The saved choice stays, so the next app start tries 3D again. */
    fun pause3dForThisRun() { pieces3dEnabled = false }
    fun updatePieces3dSet(id: String) {
        pieces3dSetId = id
        prefs?.edit()?.putString("sets3d_active", id)?.apply()
    }

    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        pieces3dEnabled = p.getBoolean("sets3d_on", false)
        board3dView = p.getString("board3d_view2", "clear") ?: "clear"
        board3dLock = p.getBoolean("board3d_lock", false)
        board3dCaptured = p.getBoolean("board3d_captured", true)
        board3dFull = p.getBoolean("board3d_full", false)
        pieces3dMaterial = p.getString("pieces3d_material", "wood") ?: "wood"
        pieces3dSetId = p.getString("sets3d_active", "") ?: ""
        prefs = p
        appContext = context.applicationContext
        // The big JSON values live in their own files; old installs have them moved out of prefs here (background).
        PrefsFiles.start(context.applicationContext, p, listOf(KEY_ANALYSIS, KEY_LIB, KEY_REVIEW_HIST, KEY_PRAC_PGN), KEY_BOTCHAT)
        boardThemeId = p.getString(KEY_BOARD, "brown") ?: "brown"
        pieceSetId = p.getString(KEY_PIECE, "merida") ?: "merida"
        pieceSetId = com.ramachess.app.ui.theme.PieceSets.byId(pieceSetId).id   // a removed set (dec05) -> Merida
        soundEnabled = p.getBoolean(KEY_SOUND, true)
        botVoiceEnabled = p.getBoolean(KEY_BOTVOICE, true)
        botEvalBar = p.getBoolean("botEvalBar", true)
        pieceSpeed = p.getString(KEY_SPEED, "normal") ?: "normal"
        // Owner, nov03: Smooth / Bounce are gone - an old saved choice is reset to Standard.
        if (p.getString("pieceAnim", null) != null && p.getString("pieceAnim", null) != "standard") p.edit().putString("pieceAnim", "standard").apply()
        strictMode = p.getBoolean("strict_mode", true)
        spectChatEnabled = p.getBoolean("spect_chat_on", true)
        // The grow / glow on a picked piece is gone (owner nov05: "remove the pieces glow thing"): always off.
        pieceGrow = false
        boardCoords = p.getBoolean("boardCoords", true)
        autoPlaySec = p.getInt(KEY_AUTOPLAY, 3).coerceIn(1, 5)
        themeMode = p.getString(KEY_THEME, "system") ?: "system"
        appLogo = p.getInt("appLogoV1", 0)
        autoQueen = p.getBoolean("online_autoqueen", false)
        loadPuzzleState(p)
        BotPersonaStore.init(context)
        Unit
    }

    fun updateAutoQueen(on: Boolean) {
        autoQueen = on
        prefs?.edit()?.putBoolean("online_autoqueen", on)?.apply()
    }

    /** Resumable online game id (website's rc_online_active_game). Null clears it. */
    fun setActiveOnlineGame(gid: String?) {
        val was = activeOnlineGame()
        prefs?.edit()?.apply { if (gid == null) remove("online_active_game") else putString("online_active_game", gid) }?.apply()
        // Presence says "in a game" (owner, nov03: nobody can challenge a player who is playing).
        Unit   // Rama Chess Analyser: no online presence
    }
    fun activeOnlineGame(): String? = prefs?.getString("online_active_game", null)

    /**
     * The online game the board is CURRENTLY showing. Set while the game screen is on top, cleared in
     * its onDispose — which runs when the user navigates away, but NOT when the process is killed. So
     * on the next launch a non-null value means "the app was closed while you were in this game" →
     * drop the user straight back into it (playing if it's live, or its result if it ended meanwhile).
     */
    fun setOnlineGameForeground(gid: String?) {
        prefs?.edit()?.apply { if (gid == null) remove("online_game_fg") else putString("online_game_fg", gid) }?.apply()
    }
    fun onlineGameForeground(): String? = prefs?.getString("online_game_fg", null)

    /**
     * Games that ended but whose result we haven't managed to hand to /api/online-result.php yet.
     *
     * That call is what writes the game into `online_results` — the table BOTH the ratings and the
     * profile's Recent-games list are read from. It used to be fired from the live-game screen alone,
     * so a game that ended while neither player had the board open was never recorded at all: no Elo,
     * and the game silently missing from both players' history. Queueing the gid means any later run of
     * the app can retry it, and the endpoint is idempotent per gid, so retrying costs nothing.
     */
    // One lock for the read-modify-write (the result reporter, its retries and the flush ran it from
    // several threads and lost gids), and one list PER ACCOUNT so a queued gid is only ever re-POSTed
    // under the token of the account that played it.
    private val pendingLock = Any()
    private const val PENDING_LEGACY = "online_pending_results"
    private fun pendingKey(): String = SessionManager.userId?.let { "${PENDING_LEGACY}_$it" } ?: PENDING_LEGACY

    /** Caller holds [pendingLock]. Moves a pre-per-account list (it was the current account's) to its own key. */
    private fun readPendingLocked(): Set<String> {
        val p = prefs ?: return emptySet()
        val key = pendingKey()
        val own = p.getStringSet(key, emptySet())?.toSet() ?: emptySet()
        if (key == PENDING_LEGACY) return own
        val legacy = p.getStringSet(PENDING_LEGACY, null)?.toSet() ?: return own
        val merged = own + legacy
        p.edit().putStringSet(key, merged).remove(PENDING_LEGACY).apply()
        return merged
    }

    fun addPendingResult(gid: String) {
        if (gid.isBlank()) return
        synchronized(pendingLock) {
            val cur = readPendingLocked()
            if (gid in cur) return
            prefs?.edit()?.putStringSet(pendingKey(), cur + gid)?.apply()
        }
    }
    fun removePendingResult(gid: String) {
        synchronized(pendingLock) {
            val cur = readPendingLocked()
            if (gid !in cur) return
            prefs?.edit()?.putStringSet(pendingKey(), cur - gid)?.apply()
        }
    }
    /** Copied out — SharedPreferences hands back a live set that must never be mutated in place. */
    fun pendingResults(): Set<String> = synchronized(pendingLock) { readPendingLocked() }

    /** The last finished game we've already popped a result dialog for — stops it re-popping. */
    fun setResultShownGid(gid: String?) {
        prefs?.edit()?.apply { if (gid == null) remove("online_result_shown") else putString("online_result_shown", gid) }?.apply()
    }
    fun resultShownGid(): String? = prefs?.getString("online_result_shown", null)

    /**
     * Sign-out: forget the games. All of this is keyed to the ACCOUNT that played them, not the device,
     * and it lives in a different prefs file from SessionManager's — so signing out left it behind and
     * the next account on the phone inherited it: a "Resume game" card for a stranger's live game, and
     * a queued gid that gets re-POSTed under the new user's token forever (the server answers 403 "not
     * a player", which is not a success, so it never drained).
     *
     * The abort cool-off deliberately SURVIVES — it's a device penalty, and clearing it here would make
     * "sign out and back in" a one-tap way to skip it.
     */
    fun clearOnlineForSignOut() {
        prefs?.edit()
            ?.remove("online_active_game")
            ?.remove("online_game_fg")
            ?.remove(PENDING_LEGACY)   // per-account lists stay: each is only sent under its own account
            ?.remove("online_result_shown")
            ?.apply()
    }

    // ── Abort abuse: repeatedly aborting is how you deny someone a game without ever losing one ──
    // Timestamps of my recent aborts (epoch ms, newest last) and the expiry of any cool-off they earned.
    fun recentAborts(): List<Long> =
        (prefs?.getString("online_abort_ts", "") ?: "").split(',').mapNotNull { it.toLongOrNull() }
    fun setRecentAborts(ts: List<Long>) {
        prefs?.edit()?.putString("online_abort_ts", ts.joinToString(","))?.apply()
    }
    fun setOnlineBlockUntil(untilMs: Long) { prefs?.edit()?.putLong("online_block_until", untilMs)?.apply() }
    fun onlineBlockUntil(): Long = prefs?.getLong("online_block_until", 0L) ?: 0L

    /**
     * How many abort-bans this device has served — drives the escalating penalty. The duration
     * alternates 1 min, 5 min, 1 min, 5 min, … so index 0/2/4→1 min, 1/3/5→5 min. It only ever grows
     * (never reset): the point is that a repeat offender keeps hitting the longer ban.
     */
    fun abortBanCount(): Int = prefs?.getInt("online_abort_ban_count", 0) ?: 0
    fun setAbortBanCount(n: Int) { prefs?.edit()?.putInt("online_abort_ban_count", n)?.apply() }
    /** The length (ms) of the most recent ban, so the notice can say "1 minute" / "5 minutes". */
    fun lastBlockMs(): Long = prefs?.getLong("online_last_block_ms", 0L) ?: 0L
    fun setLastBlockMs(ms: Long) { prefs?.edit()?.putLong("online_last_block_ms", ms)?.apply() }

    /**
     * "Don't take any challenges" pause, as an epoch-ms expiry — the app twin of the website's
     * `localStorage.rc_chall_cooldown_until`. Device-local by design (web parity): the recipient
     * silently auto-declines while it's live, so no one can learn that you paused.
     */
    fun setChallengePauseUntil(untilMs: Long) {
        prefs?.edit()?.putLong("chall_pause_until", untilMs)?.apply()
    }
    fun challengePauseUntil(): Long = prefs?.getLong("chall_pause_until", 0L) ?: 0L

    /**
     * Global chat mute, as the epoch-ms instant it was muted (0 = not muted). Storing *when* rather
     * than a bare flag is what lets a muted chat freeze: nothing sent after this point is shown, and
     * no dot appears, until it's unmuted.
     */
    fun setGlobalChatMutedAt(ms: Long) { prefs?.edit()?.putLong("gchat_muted_at", ms)?.apply() }
    fun globalChatMutedAt(): Long = prefs?.getLong("gchat_muted_at", 0L) ?: 0L

    // Chat kill-switches. Muting silences a chat; DISABLING turns it off entirely — no messages in,
    // no way to send. Device-local, and separate per surface: someone may want the room off but still
    // talk to their opponent, or the reverse.
    fun setGlobalChatEnabled(on: Boolean) { prefs?.edit()?.putBoolean("gchat_enabled", on)?.apply() }
    /** Gambit board arrows & colours on the board — default on. */
    /** Practice Watch: seconds per move, 2..5, 3 by default — the website's setting, kept here too. */
    fun practiceWatchSec(): Int = (prefs?.getInt("practice_watch_sec", 3) ?: 3).coerceIn(2, 5)
    fun setPracticeWatchSec(s: Int) { prefs?.edit()?.putInt("practice_watch_sec", s.coerceIn(2, 5))?.apply() }
    /** Game Review "Explain": how many arrows the board shows (owner nov05: "User can adjust the number of arrows"), 1..6, default 3. */
    fun explainArrows(): Int = (prefs?.getInt("explain_arrows", 3) ?: 3).coerceIn(1, 6)
    fun setExplainArrows(n: Int) { prefs?.edit()?.putInt("explain_arrows", n.coerceIn(1, 6))?.apply() }

    fun gambitArtOn(): Boolean = prefs?.getBoolean("gambit_art_on", true) ?: true
    fun setGambitArtOn(on: Boolean) { prefs?.edit()?.putBoolean("gambit_art_on", on)?.apply() }
    fun globalChatEnabled(): Boolean = prefs?.getBoolean("gchat_enabled", true) ?: true

    fun setGameChatEnabled(on: Boolean) { prefs?.edit()?.putBoolean("gamechat_enabled", on)?.apply() }
    fun gameChatEnabled(): Boolean = prefs?.getBoolean("gamechat_enabled", true) ?: true

    /** Newest global-chat message I've actually looked at — drives the unread dot. */
    fun setGlobalChatSeenTs(ms: Long) { prefs?.edit()?.putLong("gchat_seen_ts", ms)?.apply() }
    fun globalChatSeenTs(): Long = prefs?.getLong("gchat_seen_ts", 0L) ?: 0L

    // ── Notification switches (Settings → Privacy) ────────────────────────────────
    // Checked at BOTH ends: the sender skips the push, and the receiver drops it if one slipped
    // through (a push in flight can outrun a settings change).
    fun setNotifyDm(on: Boolean) { prefs?.edit()?.putBoolean("notify_dm", on)?.apply() }
    fun notifyDm(): Boolean = prefs?.getBoolean("notify_dm", true) ?: true

    fun setNotifyFriendReq(on: Boolean) { prefs?.edit()?.putBoolean("notify_friend", on)?.apply() }
    fun notifyFriendReq(): Boolean = prefs?.getBoolean("notify_friend", true) ?: true

    fun setNotifyChallenge(on: Boolean) { prefs?.edit()?.putBoolean("notify_challenge", on)?.apply() }
    fun notifyChallenge(): Boolean = prefs?.getBoolean("notify_challenge", true) ?: true

    /** Daily puzzle reminder + the periodic "a bot wants to challenge you" nudge. */
    fun setNotifyDailyPuzzle(on: Boolean) { prefs?.edit()?.putBoolean("notify_daily", on)?.apply() }
    fun notifyDailyPuzzle(): Boolean = prefs?.getBoolean("notify_daily", true) ?: true

    fun setNotifyBotChallenge(on: Boolean) { prefs?.edit()?.putBoolean("notify_bot", on)?.apply() }
    fun notifyBotChallenge(): Boolean = prefs?.getBoolean("notify_bot", true) ?: true

    /**
     * Allow CHALLENGE alerts to reach me when the app is CLOSED (FCM push). Default ON.
     *
     * It defaulted OFF, and push.php's matching gate suppressed the push unless
     * notifPrefs/<uid>/challClosed was explicitly true — so unless a user found this switch and turned
     * it on, a challenge could never ring their phone. Nobody did, so closed-app challenges appeared
     * broken rather than switched off. The server now suppresses only on an explicit false, and this
     * default matches it, so the switch shows the state the server actually applies. Every other
     * notification here already defaults on; this was the odd one out.
     */
    fun setNotifyChallengeClosed(on: Boolean) { prefs?.edit()?.putBoolean("notify_chall_closed", on)?.apply() }
    fun notifyChallengeClosed(): Boolean = prefs?.getBoolean("notify_chall_closed", true) ?: true

    /** The switch that governs an incoming push of this `type` ("dm" | "friend" | "challenge" | …). */
    fun notifyForType(type: String): Boolean = when (type) {
        "dm" -> notifyDm()
        "friend" -> notifyFriendReq()
        "challenge" -> notifyChallenge()
        "daily" -> notifyDailyPuzzle()
        "bot" -> notifyBotChallenge()
        else -> true
    }

    // ── Onboarding, cached locally ────────────────────────────────────────────────
    // Onboarding is a one-way flag: an account that has finished the wizard never un-finishes. The
    // launch used to block the branded splash on a network read of profiles/<uid> EVERY time (up to a
    // 6s timeout) just to re-learn something that can't change. Remember it per-uid so a returning user
    // lands on Home immediately; the network check only runs for a uid we haven't confirmed yet.
    fun isOnboardedCached(uid: String): Boolean =
        prefs?.getStringSet("onboarded_uids", emptySet())?.contains(uid) == true

    fun setOnboardedCached(uid: String) {
        if (uid.isBlank()) return
        val cur = prefs?.getStringSet("onboarded_uids", emptySet())?.toSet() ?: emptySet()
        if (uid in cur) return
        prefs?.edit()?.putStringSet("onboarded_uids", cur + uid)?.apply()
    }

    fun setTheme(m: String) {
        themeMode = m
        prefs?.edit()?.putString(KEY_THEME, m)?.apply()
    }

    fun updateAppLogo(i: Int) {
        appLogo = i
        prefs?.edit()?.putInt("appLogoV1", i)?.apply()
    }

    /** Coil model for the currently-chosen in-app logo (Int resource or asset URI). */
    fun appLogoModel(): Any = when (appLogo) {
        1 -> "file:///android_asset/training/img/leela.webp"           // Leela Zero
        2 -> "file:///android_asset/bots/alphazero"                    // Alfa Bot (AlphaZero Style Bot art)
        else -> com.ramachess.app.R.mipmap.ic_launcher_logo            // RamaChess
    }

    fun updatePieceSpeed(s: String) {
        pieceSpeed = s
        prefs?.edit()?.putString(KEY_SPEED, s)?.apply()
    }

    fun updatePieceGrow(on: Boolean) { pieceGrow = on; prefs?.edit()?.putBoolean("pieceGrow", on)?.apply() }
    /** Board coordinates a-h / 1-8 on the game board, 2D and 3D (owner nov05: "coordinate board option - put it in Options"). */
    var boardCoords by mutableStateOf(true)
    fun updateBoardCoords(on: Boolean) { boardCoords = on; prefs?.edit()?.putBoolean("boardCoords", on)?.apply() }

    fun moveAnimMs(): Int = when (pieceSpeed) {
        "slow" -> 450
        "fast" -> 110
        else -> 250
    }

    fun updateAutoPlaySec(s: Int) {
        autoPlaySec = s.coerceIn(1, 5)
        prefs?.edit()?.putInt(KEY_AUTOPLAY, autoPlaySec)?.apply()
    }

    /** Analyser auto-play delay between moves, in milliseconds. */
    fun autoPlayMs(): Long = autoPlaySec * 1000L

    // ── Resume games (Continue) ─────────────────────────────────────────────
    // One in-progress game per bot, so the Home screen and the Play Bots panel can offer "Continue".
    // Keyed by botId ("rama" for the Rama engine). Finished/empty games are removed.

    /** Save (or update) the in-progress game for [botId]. Empty move list → clears it instead. */
    fun saveResumeGame(
        botId: String, variant: String, startFen: String, playerWhite: Boolean,
        ramaLevel: Int, movesUci: List<String>, fen: String
    ) {
        if (movesUci.isEmpty()) { clearResumeGame(botId); return }
        try {
            val all = org.json.JSONObject(prefs?.getString(KEY_RESUME, "{}") ?: "{}")
            val o = org.json.JSONObject()
                .put("botId", botId).put("variant", variant).put("startFen", startFen)
                .put("white", playerWhite).put("level", ramaLevel).put("fen", fen)
                .put("ts", System.currentTimeMillis())
                .put("moves", org.json.JSONArray(movesUci))
            all.put(botId, o)
            prefs?.edit()?.putString(KEY_RESUME, all.toString())?.apply()
            resumeRev++
        } catch (_: Exception) {}
    }

    fun clearResumeGame(botId: String) {
        try {
            val all = org.json.JSONObject(prefs?.getString(KEY_RESUME, "{}") ?: "{}")
            if (all.has(botId)) {
                all.remove(botId)
                prefs?.edit()?.putString(KEY_RESUME, all.toString())?.apply()
                resumeRev++
            }
        } catch (_: Exception) {}
    }

    /** The saved in-progress game for [botId], or null. */
    fun resumeGame(botId: String): org.json.JSONObject? = try {
        val all = org.json.JSONObject(prefs?.getString(KEY_RESUME, "{}") ?: "{}")
        if (all.has(botId)) all.getJSONObject(botId) else null
    } catch (_: Exception) { null }

    /** The most recently played in-progress game across all bots (for the Home "Continue" card). */
    fun mostRecentResume(): org.json.JSONObject? = try {
        val all = org.json.JSONObject(prefs?.getString(KEY_RESUME, "{}") ?: "{}")
        var best: org.json.JSONObject? = null
        val keys = all.keys()
        while (keys.hasNext()) {
            val o = all.getJSONObject(keys.next())
            if (best == null || o.optLong("ts") > best.optLong("ts")) best = o
        }
        best
    } catch (_: Exception) { null }

    fun setBoardTheme(id: String) {
        boardThemeId = id
        prefs?.edit()?.putString(KEY_BOARD, id)?.apply()
        redrawWidget()
    }

    fun setPieceSet(id: String) {
        pieceSetId = id
        prefs?.edit()?.putString(KEY_PIECE, id)?.apply()
        redrawWidget()
    }

    /**
     * The home-screen widget draws with these two settings, and it is not a Composable - nothing
     * recomposes it when they change. So the board and the pieces on the wallpaper follow the ones
     * in the app only if the change is pushed, which is what this does.
     */
    private fun redrawWidget() {
        val ctx = appContext ?: return
        try { com.ramachess.app.widget.PuzzleWidgetUi.draw(ctx) } catch (_: Throwable) {}
    }

    fun setSound(on: Boolean) {
        soundEnabled = on
        prefs?.edit()?.putBoolean(KEY_SOUND, on)?.apply()
    }

    fun turnBotEvalBar(on: Boolean) {
        botEvalBar = on
        prefs?.edit()?.putBoolean("botEvalBar", on)?.apply()
    }

    fun setBotVoice(on: Boolean) {
        botVoiceEnabled = on
        prefs?.edit()?.putBoolean(KEY_BOTVOICE, on)?.apply()
    }

    // ── Current working analysis (persists across app restart / RAM removal) ──
    private const val KEY_ANALYSIS = "analysisTreeV2"

    fun saveAnalysis(json: String) { PrefsFiles.put(KEY_ANALYSIS, json) }
    fun loadAnalysis(): String? = PrefsFiles.get(KEY_ANALYSIS)

    // ── Saved games library (full tree json + label) ──
    private const val KEY_LIB = "gamesLibraryV2"

    /** Returns saved games as (label, treeJson). */
    fun savedGamesFull(): List<Pair<String, String>> {
        val raw = PrefsFiles.get(KEY_LIB) ?: return emptyList()
        return try {
            val arr = org.json.JSONArray(raw)
            (0 until arr.length()).map { val o = arr.getJSONObject(it); o.optString("label") to o.optString("tree") }
        } catch (_: Exception) { emptyList() }
    }

    fun saveGameFull(label: String, treeJson: String) {
        val arr = try { org.json.JSONArray(PrefsFiles.get(KEY_LIB) ?: "[]") } catch (_: Exception) { org.json.JSONArray() }
        val date = jcompat.text.SimpleDateFormat("MMM d, yyyy", jcompat.util.Locale.US).format(jcompat.util.Date())
        val o = org.json.JSONObject().put("label", label).put("tree", treeJson).put("date", date)
        val newArr = org.json.JSONArray().put(o)
        // Never drop a game the user saved on purpose (second review oct22: a cap silently deleted them).
        for (i in 0 until arr.length()) newArr.put(arr.get(i))
        PrefsFiles.put(KEY_LIB, newArr.toString())
    }

    /** Raw saved-games array ({label, tree, date}) newest first. */
    fun savedGamesArray(): org.json.JSONArray =
        try { org.json.JSONArray(PrefsFiles.get(KEY_LIB) ?: "[]") } catch (_: Exception) { org.json.JSONArray() }

    fun deleteSavedGame(index: Int) {
        val arr = savedGamesArray()
        val newArr = org.json.JSONArray()
        for (i in 0 until arr.length()) if (i != index) newArr.put(arr.get(i))
        PrefsFiles.put(KEY_LIB, newArr.toString())
    }

    /** Delete several saved games at once (by index set). */
    fun deleteSavedGames(indices: Set<Int>) {
        val arr = savedGamesArray()
        val newArr = org.json.JSONArray()
        for (i in 0 until arr.length()) if (i !in indices) newArr.put(arr.get(i))
        PrefsFiles.put(KEY_LIB, newArr.toString())
    }

    /** Remove every saved game from the All Games PGN library. */
    fun clearSavedGames() { PrefsFiles.put(KEY_LIB, null) }

    // ── Global puzzle rating (Daily / Training / Rush share one rating) ──
    private const val KEY_RATING = "puzzleRatingV1"
    private const val KEY_NOTIFY = "dailyNotifyV1"
    private const val KEY_DAILY_DATE = "dailySolvedDateV1"
    private const val KEY_RUSH = "rushHistoryV1"

    /** User's puzzle Elo. Starts at 1500. */
    var puzzleRating by mutableStateOf(1500)
        private set
    var notificationsEnabled by mutableStateOf(true)   // daily reminders on by default (re-engagement)
        private set

    fun updatePuzzleRating(r: Int) {
        puzzleRating = r.coerceIn(100, 4000)
        prefs?.edit()?.putInt(accountKey(KEY_RATING), puzzleRating)?.apply()
    }

    /** The server has answered this account's one-time Puzzle seed (see SkillRating). */
    fun puzzleSeedDone(uid: String): Boolean = prefs?.getBoolean("puzzleSeedDoneV1@$uid", false) ?: false
    fun setPuzzleSeedDone(uid: String) { prefs?.edit()?.putBoolean("puzzleSeedDoneV1@$uid", true)?.apply() }

    fun setNotifications(on: Boolean) {
        notificationsEnabled = on
        prefs?.edit()?.putBoolean(KEY_NOTIFY, on)?.apply()
    }

    fun dailySolvedDate(): String = prefs?.getString(KEY_DAILY_DATE, "") ?: ""
    fun setDailySolvedDate(date: String) { prefs?.edit()?.putString(KEY_DAILY_DATE, date)?.apply() }

    /** Rush attempts as raw JSON objects (newest first). */
    fun rushHistory(): org.json.JSONArray =
        try { org.json.JSONArray(prefs?.getString(accountKey(KEY_RUSH), null) ?: "[]") } catch (_: Exception) { org.json.JSONArray() }

    fun addRushAttempt(obj: org.json.JSONObject) {
        val arr = rushHistory()
        val newArr = org.json.JSONArray().put(obj)
        for (i in 0 until arr.length()) newArr.put(arr.get(i))
        prefs?.edit()?.putString(accountKey(KEY_RUSH), newArr.toString())?.apply()
    }

    fun deleteRushAttempt(index: Int) {
        val arr = rushHistory()
        val newArr = org.json.JSONArray()
        for (i in 0 until arr.length()) if (i != index) newArr.put(arr.get(i))
        prefs?.edit()?.putString(accountKey(KEY_RUSH), newArr.toString())?.apply()
    }

    // ── Puzzle coach: how many moves of the engine's top line to draw after a
    // wrong move. Matches the website's "Guide arrows" setting (default 3, max 10).
    // V2: every phone starts again at 3 (owner: "every page's guide arrows should default to 3");
    // a value the stepper saves after that still sticks.
    private const val KEY_GUIDE_ARROWS = "puzzleGuideArrowsV2"
    var puzzleGuideArrows by mutableStateOf(3)
        private set

    fun updatePuzzleGuideArrows(n: Int) {
        puzzleGuideArrows = n.coerceIn(1, 10)
        prefs?.edit()?.putInt(KEY_GUIDE_ARROWS, puzzleGuideArrows)?.apply()
    }

    // ── Puzzle hub stats (match the website hub: Streak / Solved / Best) ──
    private const val KEY_STREAK = "dailyStreakV1"
    private const val KEY_SOLVED = "puzzlesSolvedV1"
    var dailyStreak by mutableStateOf(0)
        private set
    var puzzlesSolved by mutableStateOf(0)
        private set

    /** Total puzzles solved (Training) — call when a training puzzle is solved. */
    fun incPuzzlesSolved() {
        puzzlesSolved += 1
        prefs?.edit()?.putInt(accountKey(KEY_SOLVED), puzzlesSolved)?.apply()
    }

    // ── The streak counts CALENDAR DAYS (since oct21, see [streakDeadline]) ────────────────────
    // A finished Daily Puzzle counts, also when the app showed a move after 3 wrong ones (oct30).
    private const val KEY_STREAK_AT = "dailyStreakAtV1"
    /** Longest a solve can keep the streak alive (solved at 00:00, dies 48 h later); for sanity checks only. */
    const val STREAK_WINDOW_MS = 48L * 60 * 60 * 1000
    /** How long before the window closes the "don't break your streak" reminder fires. */
    const val STREAK_WARN_BEFORE_MS = 4L * 60 * 60 * 1000

    /** When the streak was last extended (epoch ms), or 0 if there has never been a solve. */
    fun dailyStreakAt(): Long = prefs?.getLong(KEY_STREAK_AT, 0L) ?: 0L

    /**
     * CALENDAR DAYS again (oct21, Play review: "Even if I solve it more than once, eg 3 times a day
     * separated by hours, I lose my streak... repeatedly"). The 24-hour window below punished anyone
     * who solved a little later than yesterday: 9:00 on Monday, 11:00 on Tuesday = 26 h = streak gone,
     * and solving again the same day did not help because a re-solve never moved the clock. Now the
     * rule is the one everybody expects: solve on a day, then again on the NEXT day. The streak lives
     * until local midnight at the end of the day after the last solve.
     */
    fun streakDeadline(at: Long): Long {
        if (at <= 0L) return 0L
        val c = jcompat.util.Calendar.getInstance()
        c.timeInMillis = at
        c.set(jcompat.util.Calendar.HOUR_OF_DAY, 0); c.set(jcompat.util.Calendar.MINUTE, 0)
        c.set(jcompat.util.Calendar.SECOND, 0); c.set(jcompat.util.Calendar.MILLISECOND, 0)
        c.add(jcompat.util.Calendar.DAY_OF_YEAR, 2)
        return c.timeInMillis
    }

    private fun sameLocalDay(a: Long, b: Long): Boolean =
        a > 0L && b > 0L && streakDeadline(a) == streakDeadline(b)

    /** The instant the streak dies unless another puzzle is solved. 0 when there is no streak. */
    fun streakExpiresAt(): Long = dailyStreakAt().let { if (it <= 0L || dailyStreak <= 0) 0L else streakDeadline(it) }

    /** Milliseconds left to save the streak; 0 when there is nothing to save. */
    fun streakMsLeft(): Long = streakExpiresAt().let { if (it == 0L) 0L else (it - System.currentTimeMillis()).coerceAtLeast(0L) }

    /**
     * Drop a streak whose day has run out. Called on load and every time the app comes to the
     * foreground, so the number on Home is the truth rather than the last number we happened to save.
     * Returns true if a streak was just lost.
     */
    fun refreshStreak(): Boolean {
        val at = dailyStreakAt()
        if (dailyStreak > 0 && at > 0L && System.currentTimeMillis() >= streakDeadline(at)) {
            dailyStreak = 0
            prefs?.edit()?.putInt(KEY_STREAK, 0)?.apply()
            return true
        }
        return false
    }

    /**
     * Today's puzzle was solved: extend the streak if the last solve was yesterday (still alive),
     * start a new one if a whole day was missed. Re-solving the SAME day's puzzle neither counts twice
     * nor moves the clock — otherwise one puzzle, re-solved every evening, would keep a streak alive.
     */
    fun recordDailyStreak(today: String) {
        // Solved before this account's rewards opened (adoptDailyStreak, slow network): the phone's streak is still the
        // last account's. Put it down now, or the adoption would wipe this solve as if it were that account's.
        val me = SessionManager.userId
        val streakOwner = prefs?.getString(KEY_STREAK_UID, null)
        if (me != null && !SessionManager.isGuest && streakOwner != null && streakOwner != me) {
            dailyStreak = 0
            prefs?.edit()?.putString(KEY_STREAK_UID, me)?.putInt(KEY_STREAK, 0)?.putLong(KEY_STREAK_AT, 0L)?.putString(KEY_DAILY_DATE, "")?.apply()
        }
        val now = System.currentTimeMillis()
        val lastAt = dailyStreakAt()
        val alreadyCounted = lastAt > 0L && (dailySolvedDate() == today || sameLocalDay(lastAt, now))
        dailyStreak = when {
            alreadyCounted -> dailyStreak.coerceAtLeast(1)
            lastAt > 0L && now < streakDeadline(lastAt) -> dailyStreak + 1   // solved yesterday
            else -> 1
        }
        prefs?.edit()
            ?.putInt(KEY_STREAK, dailyStreak)
            ?.putLong(KEY_STREAK_AT, if (alreadyCounted) lastAt else now)
            ?.apply()
        setDailySolvedDate(today)
    }

    /** The account the Daily Puzzle Streak on this phone belongs to. */
    private const val KEY_STREAK_UID = "dailyStreakUidV1"

    /**
     * The streak above is kept on the PHONE, but it belongs to an ACCOUNT: signing out and into another
     * account left the first one's streak on the Home chip, in the streaks pop-up - and it counted for the
     * new account's Daily Puzzle Hunter award. Called when [uid]'s rewards open here (AwardProgress), with
     * that account's own running streak and the moment (ms) of the solve that last extended it:
     *   - another account's streak is put down;
     *   - this account's own is taken up when it is longer and still inside its 24 hours (signed back
     *     in, or it was solved on the account's other phone).
     * A phone updated from a build without an owner keeps its streak for whoever is signed in.
     */
    fun adoptDailyStreak(uid: String, accountStreak: Int, accountAt: Long) {
        val p = prefs ?: return
        val owner = p.getString(KEY_STREAK_UID, null)
        val (streak, at) = adoptedStreak(owner, uid, dailyStreak, dailyStreakAt(), accountStreak, accountAt, System.currentTimeMillis())
        if (owner == uid && streak == dailyStreak) return
        val switched = owner != null && owner != uid
        val taken = (streak != dailyStreak || switched) && streak > 0
        dailyStreak = streak
        p.edit().putString(KEY_STREAK_UID, uid).putInt(KEY_STREAK, streak).putLong(KEY_STREAK_AT, at).apply()
        // The day of that solve is counted: solving the same day's puzzle again here must not add one more.
        if (taken) setDailySolvedDate(jcompat.text.SimpleDateFormat("yyyy-MM-dd", jcompat.util.Locale.US).format(jcompat.util.Date(at)))
        // The previous account's solved day went with its streak: this account's own first solve today must count.
        else if (switched) setDailySolvedDate("")
    }

    /** Best Puzzle Rush score across saved attempts. */
    fun rushBest(): Int {
        val arr = rushHistory(); var best = 0
        // Attempts are saved with "solved" (PuzzleRushScreen.finish); "score" is read for any older record.
        for (i in 0 until arr.length()) { val s = arr.optJSONObject(i)?.let { it.optInt("solved", it.optInt("score", 0)) } ?: 0; if (s > best) best = s }
        return best
    }

    // ── Free-tier daily counters (reset at UTC midnight, the server's day; kept per account) ──
    // Used by [com.ramachess.app.data.Entitlements] to enforce free puzzle / rush / review limits.
    private const val KEY_DAY_PUZZLE_DATE = "freeDayPuzzleDateV1"
    private const val KEY_DAY_PUZZLE_CNT  = "freeDayPuzzleCntV1"
    // Extra puzzles earned today by watching a rewarded ad (independent date key so it resets daily on its own).
    private const val KEY_DAY_PUZZLE_BONUS_DATE = "freeDayPuzzleBonusDateV1"
    private const val KEY_DAY_PUZZLE_BONUS_CNT  = "freeDayPuzzleBonusCntV1"
    // Rewarded ads watched today for puzzles (two a day, then Premium is the only way on).
    private const val KEY_DAY_PUZZLE_ADS_DATE = "freeDayPuzzleAdsDateV1"
    private const val KEY_DAY_PUZZLE_ADS_CNT  = "freeDayPuzzleAdsCntV1"
    private const val KEY_DAY_RUSH_DATE   = "freeDayRushDateV1"
    private const val KEY_DAY_RUSH_CNT    = "freeDayRushCntV1"
    private const val KEY_DAY_REVIEW_DATE = "freeDayReviewDateV1"
    private const val KEY_DAY_REVIEW_CNT  = "freeDayReviewCntV1"

    /** The day of the counters below: UTC like the server's (the streak keeps the phone's own calendar). */
    private fun today(): String = jcompat.time.LocalDate.now(jcompat.time.ZoneOffset.UTC).toString()

    private fun dayCount(dateKey: String, cntKey: String): Int {
        val p = prefs ?: return 0
        return if (p.getString(accountKey(dateKey), "") == today()) p.getInt(accountKey(cntKey), 0) else 0
    }
    private fun bumpDay(dateKey: String, cntKey: String) {
        val p = prefs ?: return
        val n = dayCount(dateKey, cntKey) + 1
        p.edit().putString(accountKey(dateKey), today()).putInt(accountKey(cntKey), n).apply()
    }

    /**
     * Updating from a build that counted by the phone's date: a date ahead of today's UTC day (India, 00:00-05:30) was
     * really spent in this UTC day, so it is kept under this day. Without this those counts would vanish and come back
     * at the next UTC midnight, on the wrong day. Runs once.
     */
    private fun moveDayCountersToUtc(p: android.content.SharedPreferences) {
        if (p.getBoolean("dayCountersUtcV1", false)) return
        val dateKeys = setOf(KEY_DAY_PUZZLE_DATE, KEY_DAY_PUZZLE_BONUS_DATE, KEY_DAY_PUZZLE_ADS_DATE, KEY_DAY_RUSH_DATE,
            KEY_DAY_REVIEW_DATE, "freeDayCustomDateV1", "trainerBonusDateV1", "trainerDayV1")
        val now = today()
        val e = p.edit().putBoolean("dayCountersUtcV1", true)
        for ((k, v) in p.all) if (k.substringBefore('@') in dateKeys && v is String && v > now) e.putString(k, now)
        e.apply()
    }

    /**
     * The server's own count of [feature] today replaces the phone's. The phone's count also holds what the gift pools
     * gave (the server's stops at the plan's limit, and [com.ramachess.app.data.gifts.Gifts.poolToday] adds those back).
     * [forUid] = who asked: an answer that lands after an account change is dropped.
     */
    fun syncDayUsed(forUid: String?, feature: String, used: Int, bonus: Int = -1) {
        val p = prefs ?: return
        if (forUid == null || forUid != SessionManager.userId || used < 0) return
        val (dateKey, cntKey) = when (feature) {
            "puzzle" -> KEY_DAY_PUZZLE_DATE to KEY_DAY_PUZZLE_CNT
            "rush" -> KEY_DAY_RUSH_DATE to KEY_DAY_RUSH_CNT
            "custom" -> "freeDayCustomDateV1" to "freeDayCustomCntV1"
            else -> return
        }
        val fromPools = 0   // no gifts in Rama Chess Analyser
        val e = p.edit().putString(accountKey(dateKey), today()).putInt(accountKey(cntKey), used + fromPools)
        if (feature == "puzzle" && bonus >= 0) e.putString(accountKey(KEY_DAY_PUZZLE_BONUS_DATE), today()).putInt(accountKey(KEY_DAY_PUZZLE_BONUS_CNT), bonus)
        e.apply()
    }

    /** A 402 from the puzzle server says where the day really stands (used, max, bonus): the phone takes it over. */
    fun syncDayFromDeny(forUid: String?, deny: org.json.JSONObject?) {
        val d = deny ?: return
        when (val f = d.optString("feature")) {
            "puzzle", "custom" -> if (d.has("used")) syncDayUsed(forUid, f, d.optInt("used", -1), d.optInt("bonus", -1))
            // (Not "rush": that 402 counts the puzzles of all runs, 400 a day, not the runs.)
            // The trainer's free answer has no "used": it comes only when the count has reached "max".
            "topic" -> if (d.optString("window", "day") == "day") syncTrainerUsed(forUid, d.optInt("used", d.optInt("max", -1)))
        }
    }

    /** The trainer's count is a set of positions; the server counts every fetch. The set is filled up to the server's number. */
    private fun syncTrainerUsed(forUid: String?, used: Int) {
        val p = prefs ?: return
        if (forUid == null || forUid != SessionManager.userId || used <= 0) return
        val cur = trainerToday()
        if (cur.size >= used) return
        val filled = cur.toMutableSet()
        var i = 1
        while (filled.size < used.coerceAtMost(1000)) filled.add("server:${i++}")
        p.edit().putString(accountKey("trainerDayV1"), today()).putStringSet(accountKey("trainerDayIdsV1"), filled).apply()
    }

    // ── Custom Puzzles filter (owner, oct21): the themes and Elo range picked last time ──
    fun customThemes(): Set<String> =
        prefs?.getString("customPuzzleThemesV1", null)?.split(",")?.filter { it.isNotBlank() }?.toSet() ?: setOf("fork")
    fun customMin(): Int = prefs?.getInt("customPuzzleMinV1", 1000) ?: 1000
    fun customMax(): Int = prefs?.getInt("customPuzzleMaxV1", 3000) ?: 3000
    fun setCustomFilter(themes: Set<String>, min: Int, max: Int) {
        prefs?.edit()?.putString("customPuzzleThemesV1", themes.joinToString(","))
            ?.putInt("customPuzzleMinV1", min)?.putInt("customPuzzleMaxV1", max)?.apply()
    }

    fun puzzlesToday(): Int = dayCount(KEY_DAY_PUZZLE_DATE, KEY_DAY_PUZZLE_CNT)
    fun incPuzzleToday() = bumpDay(KEY_DAY_PUZZLE_DATE, KEY_DAY_PUZZLE_CNT)
    /** Extra puzzles unlocked today by watching a rewarded ad (added on top of the free daily quota). */
    fun bonusPuzzlesToday(): Int = dayCount(KEY_DAY_PUZZLE_BONUS_DATE, KEY_DAY_PUZZLE_BONUS_CNT)
    fun addBonusPuzzles(n: Int) {
        val p = prefs ?: return
        val cur = dayCount(KEY_DAY_PUZZLE_BONUS_DATE, KEY_DAY_PUZZLE_BONUS_CNT)
        p.edit().putString(accountKey(KEY_DAY_PUZZLE_BONUS_DATE), today()).putInt(accountKey(KEY_DAY_PUZZLE_BONUS_CNT), cur + n).apply()
    }
    fun puzzleAdsToday(): Int = dayCount(KEY_DAY_PUZZLE_ADS_DATE, KEY_DAY_PUZZLE_ADS_CNT)
    fun setPuzzleAdsToday(n: Int) {
        prefs?.edit()?.putString(accountKey(KEY_DAY_PUZZLE_ADS_DATE), today())?.putInt(accountKey(KEY_DAY_PUZZLE_ADS_CNT), n)?.apply()
    }
    // New account (oct21): ask "what brought you here", then show Premium with the free trial - once per account.
    fun welcomeAskPending(uid: String): Boolean = prefs?.getBoolean("welcomeAskV1_$uid", false) ?: false
    fun setWelcomeAskPending(uid: String, on: Boolean) { prefs?.edit()?.putBoolean("welcomeAskV1_$uid", on)?.apply() }
    /** This account has had Premium before (any platform) - the 7-day trial is never offered again (owner, oct21). */
    fun hadPremium(uid: String?): Boolean = uid != null && (prefs?.getBoolean("hadPremiumV1_$uid", false) ?: false)
    fun markHadPremium(uid: String) { prefs?.edit()?.putBoolean("hadPremiumV1_$uid", true)?.apply() }
    fun customToday(): Int = dayCount("freeDayCustomDateV1", "freeDayCustomCntV1")
    fun incCustomToday() = bumpDay("freeDayCustomDateV1", "freeDayCustomCntV1")
    /** Opening / Gambit Trainer positions already given to this phone, per opening / gambit key. */
    fun topicSeen(key: String): Set<String> = prefs?.getStringSet("topicFreeV1_$key", null) ?: emptySet()
    fun addTopicSeen(key: String, id: String) {
        val cur = topicSeen(key); if (id in cur) return
        prefs?.edit()?.putStringSet("topicFreeV1_$key", cur + id)?.apply()
    }
    /** Opening + Gambit Trainer positions given TODAY (owner oct22: 5 a day in total for free users). */
    fun trainerToday(): Set<String> {
        val p = prefs ?: return emptySet()
        return if (p.getString(accountKey("trainerDayV1"), "") == today()) p.getStringSet(accountKey("trainerDayIdsV1"), null) ?: emptySet() else emptySet()
    }
    fun addTrainerToday(id: String) {
        val cur = trainerToday(); if (id in cur) return
        prefs?.edit()?.putString(accountKey("trainerDayV1"), today())?.putStringSet(accountKey("trainerDayIdsV1"), cur + id)?.apply()
    }
    fun rushToday(): Int = dayCount(KEY_DAY_RUSH_DATE, KEY_DAY_RUSH_CNT)
    fun incRushToday() = bumpDay(KEY_DAY_RUSH_DATE, KEY_DAY_RUSH_CNT)
    fun reviewsToday(): Int = dayCount(KEY_DAY_REVIEW_DATE, KEY_DAY_REVIEW_CNT)
    fun incReviewToday() = bumpDay(KEY_DAY_REVIEW_DATE, KEY_DAY_REVIEW_CNT)

    /**
     * A gift (data/gifts/Gifts.kt, oct22): +[n] on top of today's allowance of one counter, the server's feature
     * name (puzzle | rush | review | custom). Today's count goes DOWN by n (it may go below zero), so every
     * "x < cap" lock on this phone opens for n more today, whatever the plan.
     */
    /** Extra Opening / Gambit Trainer lines given today by gifts / items (see [creditToday]). */
    fun trainerBonusToday(): Int = dayCount("trainerBonusDateV1", "trainerBonusCntV1")

    fun creditToday(feature: String, n: Int) {
        val p = prefs ?: return
        val (dateKey, cntKey) = when (feature) {
            "puzzle" -> KEY_DAY_PUZZLE_DATE to KEY_DAY_PUZZLE_CNT
            "rush" -> KEY_DAY_RUSH_DATE to KEY_DAY_RUSH_CNT
            "review" -> KEY_DAY_REVIEW_DATE to KEY_DAY_REVIEW_CNT
            "custom" -> "freeDayCustomDateV1" to "freeDayCustomCntV1"
            // Opening / Gambit Trainer: today's lines are a SET of positions (seen ones stay free), so the extra is a
            // separate bonus that the trainer gates subtract (Entitlements.canTopic, TrainingPlan.canTopic).
            "topic" -> "trainerBonusDateV1" to "trainerBonusCntV1"
            else -> return
        }
        if (feature == "topic") { p.edit().putString(accountKey(dateKey), today()).putInt(accountKey(cntKey), dayCount(dateKey, cntKey) + n).apply(); return }
        p.edit().putString(accountKey(dateKey), today()).putInt(accountKey(cntKey), dayCount(dateKey, cntKey) - n).apply()
    }

    private fun loadPuzzleState(p: android.content.SharedPreferences) {
        moveDayCountersToUtc(p)
        reloadAccountProgress()
        notificationsEnabled = p.getBoolean(KEY_NOTIFY, true)
        dailyStreak = p.getInt(KEY_STREAK, 0)
        // An install from before the 24-hour window has a streak but no timestamp to measure it
        // against. Give it one now rather than resetting a streak the user has genuinely earned:
        // they get a full window from this launch, and the rule applies normally from then on.
        if (dailyStreak > 0 && p.getLong(KEY_STREAK_AT, 0L) <= 0L) {
            p.edit().putLong(KEY_STREAK_AT, System.currentTimeMillis()).apply()
        }
        refreshStreak()
        puzzleGuideArrows = p.getInt(KEY_GUIDE_ARROWS, 3).coerceIn(1, 10)
    }

    // ── Progress per account (owner's order, nov07): the next account on the phone must not inherit it ──
    private const val KEY_PROGRESS_OWNER = "progressOwnerV1"

    /**
     * The name to keep [key] under for the account now on this phone. The first real account seen after this update
     * ADOPTS the old unkeyed data: it goes on using the plain name, so nothing is copied and nothing can be lost.
     * Every other account gets "<key>@<uid>". Until there is a real account a guest also uses the plain name (signing
     * up keeps what it did, as before); after that, guests share "<key>@guest".
     */
    fun accountKey(key: String): String {
        val p = prefs ?: return key
        val uid = SessionManager.userId
        val guest = uid == null || SessionManager.isGuest
        val owner = p.getString(KEY_PROGRESS_OWNER, null)
        if (owner == null) {
            if (!guest) p.edit().putString(KEY_PROGRESS_OWNER, uid).apply()
            return key
        }
        return when {
            guest -> "$key@guest"
            uid == owner -> key
            else -> "$key@$uid"
        }
    }

    /** The in-memory copies of per-account values, for whoever is on the phone now. Called at every account change. */
    fun reloadAccountProgress() {
        val p = prefs ?: return
        puzzleRating = p.getInt(accountKey(KEY_RATING), 1500)
        puzzlesSolved = p.getInt(accountKey(KEY_SOLVED), 0)
    }

    /** The other prefs files that use [accountKey] (Video Maker's last job, the Opening and Gambit Trainer's solved counts). */
    private val ACCOUNT_KEYED_FILES = listOf("video_maker", "opening_trainer", "gambit_trainer")

    /**
     * A guest just signed up as a new account on a phone that already has an owner: what it did goes with it, and the
     * next guest does not see it. Never over the account's own data. Day counters stay: the server counts per uid, so the
     * new account starts its day at zero there.
     */
    fun moveGuestProgress() {
        val main = prefs ?: return
        val ctx = appContext ?: return
        val files = listOf(main) + ACCOUNT_KEYED_FILES.map { ctx.getSharedPreferences(it, Context.MODE_PRIVATE) }
        for (f in files) {
            val all = f.all
            val e = f.edit()
            for ((k, v) in all) {
                if (!k.endsWith("@guest")) continue
                val base = k.removeSuffix("@guest")
                if (base.startsWith("freeDay") || base.startsWith("trainerDay") || base.startsWith("trainerBonus")) continue
                val target = accountKey(base)
                if (target == k) continue
                val had = all[target]
                if (had != null && had != "" && had != "{}" && had != "[]" && (had as? Set<*>)?.isEmpty() != true) continue
                when (v) {
                    is String -> e.putString(target, v)
                    is Int -> e.putInt(target, v)
                    is Long -> e.putLong(target, v)
                    is Float -> e.putFloat(target, v)
                    is Boolean -> e.putBoolean(target, v)
                    is Set<*> -> e.putStringSet(target, v.filterIsInstance<String>().toSet())
                    else -> continue
                }
                e.remove(k)
            }
            e.apply()
        }
    }

    /**
     * The account was deleted: its progress on this phone goes too (Google may hand the same uid back, greeted as new).
     * Saved games are not account data here and stay; so do the day counters, which only mirror the server's.
     */
    fun clearAccountProgress() {
        val main = prefs ?: return
        val ctx = appContext ?: return
        val uid = SessionManager.userId ?: return
        if (SessionManager.isGuest) return
        val owner = main.getString(KEY_PROGRESS_OWNER, null) == uid
        val mainKeys = setOf(KEY_RATING, KEY_SOLVED, KEY_RUSH, KEY_OPEN_STATE, KEY_OPEN_HISTORY, KEY_OPEN_RESULTS, KEY_TRAINING,
            KEY_TRAINING_PROG, KEY_PRAC_STATE, KEY_PRAC_RESULTS, KEY_PRAC_HISTORY, "practice_favs_v1")
        for (f in listOf(main) + ACCOUNT_KEYED_FILES.map { ctx.getSharedPreferences(it, Context.MODE_PRIVATE) }) {
            val e = f.edit()
            for (k in f.all.keys) {
                val base = if (k.endsWith("@$uid")) k.removeSuffix("@$uid") else if (owner && '@' !in k) k else continue
                val progress = if (f === main) base in mainKeys else base == "last" || base.startsWith("solved:")
                if (progress) e.remove(k)
            }
            e.apply()
        }
    }

    // ── Opening Trainer: per-line saved state + global history ──
    private const val KEY_OPEN_STATE = "openingStateV1"
    private const val KEY_OPEN_HISTORY = "openingHistoryV1"
    private const val KEY_OPEN_RULES = "openingRulesShownV1"

    fun openingRulesShown(): Boolean = prefs?.getBoolean(KEY_OPEN_RULES, false) ?: false
    fun setOpeningRulesShown() { prefs?.edit()?.putBoolean(KEY_OPEN_RULES, true)?.apply() }

    fun openingState(slug: String): String? {
        return try {
            val obj = org.json.JSONObject(prefs?.getString(accountKey(KEY_OPEN_STATE), "{}") ?: "{}")
            if (obj.has(slug)) obj.getString(slug) else null
        } catch (_: Exception) { null }
    }

    fun saveOpeningState(slug: String, json: String) {
        try {
            val obj = org.json.JSONObject(prefs?.getString(accountKey(KEY_OPEN_STATE), "{}") ?: "{}")
            obj.put(slug, json)
            prefs?.edit()?.putString(accountKey(KEY_OPEN_STATE), obj.toString())?.apply()
        } catch (_: Exception) {}
    }

    fun clearOpeningState(slug: String) {
        try {
            val obj = org.json.JSONObject(prefs?.getString(accountKey(KEY_OPEN_STATE), "{}") ?: "{}")
            obj.remove(slug)
            prefs?.edit()?.putString(accountKey(KEY_OPEN_STATE), obj.toString())?.apply()
        } catch (_: Exception) {}
    }

    fun openingHistory(): org.json.JSONArray =
        try { org.json.JSONArray(prefs?.getString(accountKey(KEY_OPEN_HISTORY), null) ?: "[]") } catch (_: Exception) { org.json.JSONArray() }

    fun addOpeningHistory(obj: org.json.JSONObject) {
        val arr = openingHistory()
        val newArr = org.json.JSONArray().put(obj)
        for (i in 0 until minOf(arr.length(), 100)) newArr.put(arr.get(i))
        prefs?.edit()?.putString(accountKey(KEY_OPEN_HISTORY), newArr.toString())?.apply()
    }

    // ── Latest test result per line (keyed by slug; overwritten on each completion) ──
    // Shown as a compact badge on the branch (family lines) page.
    private const val KEY_OPEN_RESULTS = "openingResultsV1"

    /** Latest saved test result for a line, or null. Fields: accuracy, correct, half, failed, attempts, date. */
    fun openingResult(slug: String): org.json.JSONObject? {
        return try {
            val obj = org.json.JSONObject(prefs?.getString(accountKey(KEY_OPEN_RESULTS), "{}") ?: "{}")
            if (obj.has(slug)) obj.getJSONObject(slug) else null
        } catch (_: Exception) { null }
    }

    /** Save (overwrite) the latest result for a line. */
    fun saveOpeningResult(slug: String, result: org.json.JSONObject) {
        try {
            val obj = org.json.JSONObject(prefs?.getString(accountKey(KEY_OPEN_RESULTS), "{}") ?: "{}")
            obj.put(slug, result)
            prefs?.edit()?.putString(accountKey(KEY_OPEN_RESULTS), obj.toString())?.apply()
        } catch (_: Exception) {}
    }

    // ── Training (Play Like …): completed-puzzle history (works offline) ──
    private const val KEY_TRAINING = "trainingHistoryV1"
    private const val KEY_TRAINING_PROG = "trainingProgressV1"

    /** Stages completed per puzzle: "slug:gameId" -> {done, total}. Shown as "1/7 stages completed" in the list (owner). */
    var trainingProgressTick by mutableStateOf(0); private set
    fun trainingProgress(): org.json.JSONObject =
        try { org.json.JSONObject(prefs?.getString(accountKey(KEY_TRAINING_PROG), null) ?: "{}") } catch (_: Exception) { org.json.JSONObject() }
    fun setTrainingProgress(slug: String, gameId: String, done: Int, total: Int) {
        val all = trainingProgress()
        val k = "$slug:$gameId"
        val cur = all.optJSONObject(k)?.optInt("done") ?: 0
        all.put(k, org.json.JSONObject().put("done", maxOf(cur, done)).put("total", total).put("at", System.currentTimeMillis()))
        prefs?.edit()?.putString(accountKey(KEY_TRAINING_PROG), all.toString())?.apply()
        trainingProgressTick++
    }

    /** Completed Training puzzles as raw JSON objects (newest first). */
    fun trainingHistory(): org.json.JSONArray =
        try { org.json.JSONArray(prefs?.getString(accountKey(KEY_TRAINING), null) ?: "[]") } catch (_: Exception) { org.json.JSONArray() }

    /**
     * Upsert a completed Training puzzle keyed by "slug:gameId" (one row per puzzle, newest first,
     * capped at 200). Fields: slug, gameId, white, black, year, accuracy, perfect, timeSec,
     * wrongCount, hintsUsed, ideasUsed, completedAt.
     */
    fun addTrainingResult(obj: org.json.JSONObject) {
        val id = obj.optString("id")
        val arr = trainingHistory()
        val newArr = org.json.JSONArray().put(obj)
        var kept = 0
        for (i in 0 until arr.length()) {
            if (kept >= 199) break
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("id") == id) continue   // drop the previous entry for this puzzle
            newArr.put(o); kept++
        }
        prefs?.edit()?.putString(accountKey(KEY_TRAINING), newArr.toString())?.apply()
    }

    // ── Analyser game-review history (newest first, capped at 100). ──
    private const val KEY_REVIEW_HIST = "reviewHistoryV1"

    fun reviewHistory(): org.json.JSONArray =
        try { org.json.JSONArray(PrefsFiles.get(KEY_REVIEW_HIST) ?: "[]") } catch (_: Exception) { org.json.JSONArray() }

    /** Prepend a completed game review. Fields: label, date, wAcc, wElo, bAcc, bElo, moves, completedAt. */
    fun addReviewHistory(obj: org.json.JSONObject) {
        val arr = reviewHistory()
        val newArr = org.json.JSONArray().put(obj)
        var kept = 0
        for (i in 0 until arr.length()) {
            if (kept >= 99) break
            val o = arr.optJSONObject(i) ?: continue
            newArr.put(o); kept++
        }
        PrefsFiles.put(KEY_REVIEW_HIST, newArr.toString())
    }

    fun clearReviewHistory() { PrefsFiles.put(KEY_REVIEW_HIST, null) }

    /**
     * Write the whole review history back (the Review History pop-up after a delete or an Undo).
     * Each entry carries its own tree, review and stats, so dropping it here removes every byte of
     * that review; nothing else (files, thumbnails, server) holds a copy.
     */
    fun replaceReviewHistory(arr: org.json.JSONArray) {
        if (arr.length() == 0) clearReviewHistory()
        else PrefsFiles.put(KEY_REVIEW_HIST, arr.toString())
    }

    // ── Practice PGN cache: raw PGN text per gameId. Immutable → never expires; offline-safe. ──
    private const val KEY_PRAC_PGN = "practicePgnCacheV1"
    private const val PRAC_PGN_MAX = 50

    fun practicePgn(gameId: String): String? {
        return try {
            val obj = org.json.JSONObject(PrefsFiles.get(KEY_PRAC_PGN) ?: "{}")
            if (obj.has(gameId)) obj.getString(gameId) else null
        } catch (_: Exception) { null }
    }

    fun savePracticePgn(gameId: String, pgn: String) {
        try {
            val obj = org.json.JSONObject(PrefsFiles.get(KEY_PRAC_PGN) ?: "{}")
            obj.remove(gameId)          // re-put = newest (Android's JSONObject keeps insertion order)
            obj.put(gameId, pgn)
            // A cache read whole at every start: keep only the newest PRAC_PGN_MAX games; an evicted
            // one is simply fetched again when it is opened.
            while (obj.length() > PRAC_PGN_MAX) {
                val oldest = obj.keys().next()
                obj.remove(oldest)
            }
            PrefsFiles.put(KEY_PRAC_PGN, obj.toString())
        } catch (_: Exception) {}
    }

    // ── Practice (play a legend's real games): rules flag, per-game state, results, history ──
    private const val KEY_PRAC_RULES = "practiceRulesShownV1"
    private const val KEY_PRAC_STATE = "practiceStateV1"
    private const val KEY_PRAC_RESULTS = "practiceResultsV1"
    private const val KEY_PRAC_HISTORY = "practiceHistoryV1"

    fun practiceRulesShown(): Boolean = prefs?.getBoolean(KEY_PRAC_RULES, false) ?: false
    fun setPracticeRulesShown() { prefs?.edit()?.putBoolean(KEY_PRAC_RULES, true)?.apply() }

    /** In-progress test state for a game id (JSON), or null. Stale entries are dropped by the caller. */
    fun practiceState(gameId: String): String? {
        return try {
            val obj = org.json.JSONObject(prefs?.getString(accountKey(KEY_PRAC_STATE), "{}") ?: "{}")
            if (obj.has(gameId)) obj.getString(gameId) else null
        } catch (_: Exception) { null }
    }

    fun savePracticeState(gameId: String, json: String) {
        try {
            val obj = org.json.JSONObject(prefs?.getString(accountKey(KEY_PRAC_STATE), "{}") ?: "{}")
            obj.put(gameId, json)
            prefs?.edit()?.putString(accountKey(KEY_PRAC_STATE), obj.toString())?.apply()
        } catch (_: Exception) {}
    }

    fun clearPracticeState(gameId: String) {
        try {
            val obj = org.json.JSONObject(prefs?.getString(accountKey(KEY_PRAC_STATE), "{}") ?: "{}")
            obj.remove(gameId)
            prefs?.edit()?.putString(accountKey(KEY_PRAC_STATE), obj.toString())?.apply()
        } catch (_: Exception) {}
    }

    /** Every saved practice result, keyed by game id — the hub counts a player's tested games off it. */
    fun practiceResultsAll(): org.json.JSONObject =
        try { org.json.JSONObject(prefs?.getString(accountKey(KEY_PRAC_RESULTS), "{}") ?: "{}") } catch (_: Exception) { org.json.JSONObject() }

    /** The practice hub's favourite players — this phone's own, like the website's (its star is local too). */
    fun practiceFavs(): Set<String> = prefs?.getStringSet(accountKey("practice_favs_v1"), emptySet())?.toSet() ?: emptySet()
    fun setPracticeFavs(favs: Set<String>) { prefs?.edit()?.putStringSet(accountKey("practice_favs_v1"), favs)?.apply() }

    /** Latest saved test result for a game (fields: accuracy, correct, half, failed, date), or null. */
    fun practiceResult(gameId: String): org.json.JSONObject? {
        return try {
            val obj = org.json.JSONObject(prefs?.getString(accountKey(KEY_PRAC_RESULTS), "{}") ?: "{}")
            if (obj.has(gameId)) obj.getJSONObject(gameId) else null
        } catch (_: Exception) { null }
    }

    fun savePracticeResult(gameId: String, result: org.json.JSONObject) {
        try {
            val obj = org.json.JSONObject(prefs?.getString(accountKey(KEY_PRAC_RESULTS), "{}") ?: "{}")
            obj.put(gameId, result)
            prefs?.edit()?.putString(accountKey(KEY_PRAC_RESULTS), obj.toString())?.apply()
        } catch (_: Exception) {}
    }

    /** Completed practice tests, newest first (capped at 100). */
    fun practiceHistory(): org.json.JSONArray =
        try { org.json.JSONArray(prefs?.getString(accountKey(KEY_PRAC_HISTORY), null) ?: "[]") } catch (_: Exception) { org.json.JSONArray() }

    fun addPracticeHistory(obj: org.json.JSONObject) {
        val arr = practiceHistory()
        val newArr = org.json.JSONArray().put(obj)
        for (i in 0 until minOf(arr.length(), 99)) newArr.put(arr.get(i))
        prefs?.edit()?.putString(accountKey(KEY_PRAC_HISTORY), newArr.toString())?.apply()
    }

    // ── Stored bot chat ───────────────────────────────────────────────────────
    // Every line a bot says is kept so the player can scroll the conversation back, and so a
    // later text-to-speech pass can find which recorded line each entry refers to. `addr` is
    // the line's stable address from the persona file, e.g. "stockfish.blunder.02".
    // One file per bot, last 300 lines each ([PrefsFiles]); this key is only the old prefs copy it migrates.
    private const val KEY_BOTCHAT = "botChatLog"

    /** The stored transcript for [botId], oldest first. Each entry: {addr, m, ts}. Blocks: call it off the main thread. */
    fun botChatLog(botId: String): org.json.JSONArray = try {
        PrefsFiles.botLog(botId)
    } catch (_: Exception) { org.json.JSONArray() }

    /** Returns at once: BotChat calls this on the main thread for every line a bot says. */
    fun appendBotChat(botId: String, addr: String, text: String) {
        if (text.isBlank()) return
        PrefsFiles.botAppend(botId, addr, text, System.currentTimeMillis())
    }

    fun clearBotChat(botId: String) { PrefsFiles.botClear(botId) }
}

/**
 * Pure rule of [AppSettings.adoptDailyStreak] (file level: a unit test calls it without starting AppSettings):
 * the (streak, extended-at ms) this phone shows once [uid]'s rewards are open. [owner] = the account the
 * phone's streak belongs to, null on a phone updated from a build that kept none.
 */
internal fun adoptedStreak(owner: String?, uid: String, phoneStreak: Int, phoneAt: Long, accountStreak: Int, accountAt: Long, now: Long): Pair<Int, Long> {
    val mine = owner == null || owner == uid
    val streak = if (mine) phoneStreak else 0
    val at = if (mine) phoneAt else 0L
    val alive = accountAt > 0L && accountAt <= now && now < AppSettings.streakDeadline(accountAt)
    return if (accountStreak > streak && alive) accountStreak to maxOf(at, accountAt) else streak to at
}

/**
 * The moment a Daily Puzzle Streak last extended at [solvedAt] (epoch ms) dies: local midnight at the
 * END of the next calendar day. Solve on the 5th at any hour -> the 6th is the day to solve the next
 * one -> gone at 00:00 on the 7th.
 */
internal fun streakDeadline(solvedAt: Long): Long {
    val tz = kotlinx.datetime.TimeZone.currentSystemDefault()
    val day = kotlinx.datetime.Instant.fromEpochMilliseconds(solvedAt).toLocalDateTime(tz).date
    return day.plus(2, kotlinx.datetime.DateTimeUnit.DAY).atStartOfDayIn(tz).toEpochMilliseconds()
}

/** True when [a] and [b] (epoch ms) fall on the same local calendar day. */
internal fun sameLocalDay(a: Long, b: Long): Boolean {
    val tz = kotlinx.datetime.TimeZone.currentSystemDefault()
    return kotlinx.datetime.Instant.fromEpochMilliseconds(a).toLocalDateTime(tz).date ==
        kotlinx.datetime.Instant.fromEpochMilliseconds(b).toLocalDateTime(tz).date
}
