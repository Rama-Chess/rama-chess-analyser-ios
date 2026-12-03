// The small platform layer under the jcompat.* look-alikes (files, threads, locks).
// Everything in jcompat is ordinary shared Kotlin over these few functions, so the part that
// cannot be compiled on the Windows laptop (the iOS actuals) stays as small as possible.
//   desktop actuals: PlatformBase.desktop.kt  (java.io, jcompat.lang.Thread)
//   iOS actuals:     PlatformBase.ios.kt      (NSFileManager, NSData, Worker, NSRecursiveLock)
package com.ramachess.platform

// ── Files (all by absolute path, '/' separated) ──────────────────────────────────────────────

/** Full path of a folder the app may write to; [kind] is "files" or "cache". Created if missing. */
expect fun platformAppDirPath(kind: String): String

expect fun platformFileExists(path: String): Boolean

expect fun platformFileIsDirectory(path: String): Boolean

/** Size in bytes; 0 when the file does not exist or is a folder. */
expect fun platformFileSize(path: String): Long

/** Last change time in ms since 1970, 0 when unknown (jcompat.io.File.lastModified). */
expect fun platformFileModified(path: String): Long

/** Free bytes on the volume holding [path] (jcompat.io.File.usableSpace). */
expect fun platformFreeBytes(path: String): Long

/** Creates the folder and any missing parents. True when the folder exists afterwards. */
expect fun platformFileMkdirs(path: String): Boolean

/** Deletes a file or an EMPTY folder. True when something was deleted. */
expect fun platformFileDelete(path: String): Boolean

/** Moves / renames, replacing nothing. True on success. */
expect fun platformFileRename(from: String, to: String): Boolean

/** Names (not paths) of what is directly inside the folder; null when it is not a folder. */
expect fun platformFileList(path: String): List<String>?

/** Reads a whole file, or null when it cannot be read. */
expect fun platformReadFile(path: String): ByteArray?

/** Writes (or appends to) a file. True on success. */
expect fun platformWriteFile(path: String, bytes: ByteArray, append: Boolean): Boolean

// ── Threads and locks ────────────────────────────────────────────────────────────────────────

/** Runs [block] on a new background thread. The block must not throw. */
expect fun platformStartThread(name: String?, block: () -> Unit)

/** Blocks the calling thread. */
expect fun platformSleepMs(ms: Long)

/** True on the UI thread. */
expect fun platformIsMainThread(): Boolean

/** An object that is equal for calls made on the same thread and different across threads. */
expect fun platformCurrentThreadKey(): Any

/**
 * Runs [block] while holding a lock, re-entrantly (a thread that holds it may take it again).
 *   desktop: the real JVM monitor of [lock]
 *   iOS:     ONE process-wide recursive lock, whatever [lock] is - coarser, but it can never
 *            deadlock against itself and every block the app guards is short
 */
expect inline fun <R> platformSynchronized(lock: Any, block: () -> R): R
