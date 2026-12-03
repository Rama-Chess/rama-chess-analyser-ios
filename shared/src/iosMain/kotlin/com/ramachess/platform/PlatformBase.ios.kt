// NEVER COMPILED on the Windows laptop - written by hand, to be checked on the Mac runner.
// iOS side of the small platform layer under jcompat.* (see PlatformBase.kt in commonMain).
@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package com.ramachess.platform

import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.BooleanVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
// Star import on purpose: some Objective-C methods arrive as members and some (those declared in
// categories) as extension functions that need an import - the star covers both without guessing.
import platform.Foundation.*
import platform.posix.memcpy

// ── NSData <-> ByteArray ─────────────────────────────────────────────────────────────────────

internal fun NSData.toByteArray(): ByteArray {
    val size = length.toInt()
    val out = ByteArray(size)
    if (size > 0) {
        out.usePinned { pinned -> memcpy(pinned.addressOf(0), bytes, length) }
    }
    return out
}

internal fun ByteArray.toNSData(): NSData {
    if (isEmpty()) return NSData()
    return usePinned { pinned -> NSData.create(bytes = pinned.addressOf(0), length = size.toULong()) }
}

// ── Files ────────────────────────────────────────────────────────────────────────────────────

actual fun platformAppDirPath(kind: String): String {
    val found = NSSearchPathForDirectoriesInDomains(
        if (kind == "cache") NSCachesDirectory else NSDocumentDirectory, NSUserDomainMask, true
    )
    val base = (found.firstOrNull() as? String) ?: ""
    val dir = "$base/ramachess-$kind"
    NSFileManager.defaultManager.createDirectoryAtPath(
        dir, withIntermediateDirectories = true, attributes = null, error = null
    )
    return dir
}

actual fun platformFileExists(path: String): Boolean = NSFileManager.defaultManager.fileExistsAtPath(path)

actual fun platformFileIsDirectory(path: String): Boolean = memScoped {
    val isDir = alloc<BooleanVar>()
    isDir.value = false
    NSFileManager.defaultManager.fileExistsAtPath(path, isDirectory = isDir.ptr) && isDir.value
}

actual fun platformFileSize(path: String): Long {
    if (platformFileIsDirectory(path)) return 0L
    val attrs = NSFileManager.defaultManager.attributesOfItemAtPath(path, error = null) ?: return 0L
    // The size arrives as an NSNumber, which Kotlin/Native hands over as a Kotlin number.
    val size: Any? = attrs[NSFileSize]
    return when (size) {
        is Long -> size
        is Number -> size.toLong()
        is NSNumber -> size.longLongValue
        else -> 0L
    }
}

actual fun platformFileMkdirs(path: String): Boolean {
    if (platformFileIsDirectory(path)) return true
    return NSFileManager.defaultManager.createDirectoryAtPath(
        path, withIntermediateDirectories = true, attributes = null, error = null
    )
}

actual fun platformFileDelete(path: String): Boolean {
    val fm = NSFileManager.defaultManager
    if (!fm.fileExistsAtPath(path)) return false
    // removeItemAtPath deletes a folder WITH its contents; java.io.File.delete() must not.
    if (platformFileIsDirectory(path)) {
        val inside = fm.contentsOfDirectoryAtPath(path, error = null)
        if (inside != null && inside.isNotEmpty()) return false
    }
    return fm.removeItemAtPath(path, error = null)
}

actual fun platformFileRename(from: String, to: String): Boolean {
    val fm = NSFileManager.defaultManager
    if (!fm.fileExistsAtPath(from)) return false
    // java.io.File.renameTo replaces an existing FILE on POSIX systems; moveItemAtPath does not.
    if (fm.fileExistsAtPath(to) && !platformFileIsDirectory(to)) fm.removeItemAtPath(to, error = null)
    return fm.moveItemAtPath(from, toPath = to, error = null)
}

actual fun platformFileList(path: String): List<String>? {
    if (!platformFileIsDirectory(path)) return null
    val names = NSFileManager.defaultManager.contentsOfDirectoryAtPath(path, error = null) ?: return null
    val out = ArrayList<String>(names.size)
    for (n in names) {
        val s = n as? String
        if (s != null) out.add(s)
    }
    return out
}

actual fun platformReadFile(path: String): ByteArray? {
    if (platformFileIsDirectory(path)) return null
    val data = NSData.dataWithContentsOfFile(path) ?: return null
    return data.toByteArray()
}

actual fun platformWriteFile(path: String, bytes: ByteArray, append: Boolean): Boolean {
    val data = bytes.toNSData()
    if (append && NSFileManager.defaultManager.fileExistsAtPath(path)) {
        val handle = NSFileHandle.fileHandleForWritingAtPath(path) ?: return false
        handle.seekToEndOfFile()
        handle.writeData(data)
        handle.closeFile()
        return true
    }
    return data.writeToFile(path, atomically = true)
}

// ── Threads and locks ────────────────────────────────────────────────────────────────────────

actual fun platformStartThread(name: String?, block: () -> Unit) {
    NSThread.detachNewThreadWithBlock {
        block()
    }
}

actual fun platformSleepMs(ms: Long) {
    if (ms > 0) NSThread.sleepForTimeInterval(ms.toDouble() / 1000.0)
}

actual fun platformIsMainThread(): Boolean = NSThread.isMainThread

/** NSThread objects are equal only to themselves, so they work as map keys per thread. */
actual fun platformCurrentThreadKey(): Any = NSThread.currentThread

/** The ONE lock behind every synchronized { } on iOS. Recursive, so nested blocks are fine. */
@PublishedApi
internal val processWideLock = NSRecursiveLock()

actual inline fun <R> platformSynchronized(lock: Any, block: () -> R): R {
    processWideLock.lock()
    try {
        return block()
    } finally {
        processWideLock.unlock()
    }
}

actual fun platformFileModified(path: String): Long {
    val attrs = NSFileManager.defaultManager.attributesOfItemAtPath(path, error = null) ?: return 0L
    val date = attrs[NSFileModificationDate] as? NSDate ?: return 0L
    return (date.timeIntervalSince1970 * 1000.0).toLong()
}

actual fun platformFreeBytes(path: String): Long {
    val attrs = NSFileManager.defaultManager.attributesOfFileSystemForPath(path, error = null) ?: return 0L
    return when (val v: Any? = attrs[NSFileSystemFreeSize]) {
        is Long -> v
        is Number -> v.toLong()
        is NSNumber -> v.longLongValue
        else -> 0L
    }
}
