// Rama Chess Analyser - GPL-3.0. Backup of the user's notes in THEIR iCloud (owner dec03: no login, "Backup note yes").
package com.ramachess.app.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import jcompat.lang.synchronized

/** The platform's cloud key-value store (iOS: iCloud key-value storage of the user's Apple ID). */
interface CloudStore {
    fun get(key: String): String?
    /** null removes the key. */
    fun put(key: String, value: String?)
}

/**
 * Mirrors the user's notes to iCloud and brings them back on a new iPhone or after the app was deleted:
 *  - saved games / analyses library, the analysis on the board, the Game Review history
 * Nothing goes to any server of ours. iCloud key-value storage holds 1 MB per app in all, so each value is
 * capped ([MAX_BYTES]); the library comes first. Without iCloud (signed out, or desktop) nothing happens.
 */
object CloudBackup {
    /** PrefsFiles keys backed up, most important first. */
    val KEYS = listOf("gamesLibraryV2", "analysisTreeV2", "reviewHistoryV1")
    private const val MAX_BYTES = 300_000

    @kotlin.concurrent.Volatile var store: CloudStore? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val pending = HashMap<String, String?>()
    private var flushing = false

    /** Start-up: a key that is empty on this phone but present in iCloud comes back (new phone, reinstall). */
    fun restore() {
        val s = store ?: return
        scope.launch {
            delay(3_000)   // after start-up; iOS has pulled the iCloud values by then
            for (k in KEYS) runCatching {
                if (PrefsFiles.get(k).isNullOrEmpty()) s.get(k)?.takeIf { it.isNotEmpty() }?.let { PrefsFiles.put(k, it) }
            }
        }
    }

    /** Called by PrefsFiles.put for every write: backed-up keys are sent to iCloud a few seconds later (one write per burst). */
    fun saved(key: String, value: String?) {
        if (key !in KEYS || store == null) return
        synchronized(pending) {
            pending[key] = value
            if (flushing) return
            flushing = true
        }
        scope.launch {
            delay(5_000)
            val batch = synchronized(pending) { val b = HashMap(pending); pending.clear(); flushing = false; b }
            val s = store ?: return@launch
            for ((k, v) in batch) runCatching {
                if (v == null || v.length <= MAX_BYTES) s.put(k, v)   // too big for iCloud key-value: kept on the phone only
            }
        }
    }
}

/** The platform's iCloud store, or null where there is none. */
expect fun platformCloudStore(): CloudStore?
