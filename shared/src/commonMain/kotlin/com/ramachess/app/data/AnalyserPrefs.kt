package com.ramachess.app.data

import android.content.Context

/**
 * The Analyser's engine settings the user picked: Depth, Memory (Hash) and CPU cores.
 *
 * Owner, nov03: "If the user picks a Depth, Memory and CPU cores and presses done, it should be
 * selected forever until the user changes it himself." So they are kept on the phone and loaded
 * every time the Analyser opens, also after the app restarts. Only the user's own picks are saved
 * here; safety fallbacks (engine stuck, engine vs engine) never write to it.
 */
object AnalyserPrefs {
    private const val PREFS = "ramachess_prefs"
    private const val KEY_DEPTH = "analyser_depth"
    private const val KEY_HASH = "analyser_hash_mb"
    private const val KEY_CPU = "analyser_cpu"

    private fun prefs() = AppSettings.context()?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun depth(def: Int): Int = prefs()?.getInt(KEY_DEPTH, def) ?: def
    fun hashMb(def: Int): Int = prefs()?.getInt(KEY_HASH, def) ?: def
    fun cpu(def: Int): Int = prefs()?.getInt(KEY_CPU, def) ?: def

    fun saveDepth(v: Int) { prefs()?.edit()?.putInt(KEY_DEPTH, v)?.apply() }
    fun saveHashMb(v: Int) { prefs()?.edit()?.putInt(KEY_HASH, v)?.apply() }
    fun saveCpu(v: Int) { prefs()?.edit()?.putInt(KEY_CPU, v)?.apply() }
}
