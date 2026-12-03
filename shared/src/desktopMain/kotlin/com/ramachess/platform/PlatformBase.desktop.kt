package com.ramachess.platform

import java.io.File
import java.io.FileOutputStream

actual fun platformAppDirPath(kind: String): String {
    val dir = File(System.getProperty("user.home"), ".ramachess-desktop/$kind")
    dir.mkdirs()
    return dir.absolutePath.replace('\\', '/')
}

actual fun platformFileExists(path: String): Boolean = File(path).exists()

actual fun platformFileIsDirectory(path: String): Boolean = File(path).isDirectory

actual fun platformFileSize(path: String): Long = File(path).let { if (it.isFile) it.length() else 0L }

actual fun platformFileModified(path: String): Long = File(path).lastModified()

actual fun platformFreeBytes(path: String): Long = File(path).usableSpace

actual fun platformFileMkdirs(path: String): Boolean = File(path).let { it.mkdirs() || it.isDirectory }

actual fun platformFileDelete(path: String): Boolean = File(path).delete()

actual fun platformFileRename(from: String, to: String): Boolean {
    val src = File(from)
    val dst = File(to)
    if (!src.exists()) return false
    // As on Android (POSIX rename): an existing FILE at the destination is replaced. Windows'
    // own rename refuses, so it is removed first.
    if (dst.isFile) dst.delete()
    return src.renameTo(dst)
}

actual fun platformFileList(path: String): List<String>? = File(path).list()?.toList()

actual fun platformReadFile(path: String): ByteArray? =
    try { File(path).takeIf { it.isFile }?.readBytes() } catch (e: Exception) { null }

actual fun platformWriteFile(path: String, bytes: ByteArray, append: Boolean): Boolean =
    try {
        FileOutputStream(File(path), append).use { it.write(bytes) }
        true
    } catch (e: Exception) {
        false
    }

actual fun platformStartThread(name: String?, block: () -> Unit) {
    val t = Thread { block() }
    if (name != null) t.name = name
    t.isDaemon = true
    t.start()
}

actual fun platformSleepMs(ms: Long) {
    if (ms > 0) Thread.sleep(ms)
}

actual fun platformIsMainThread(): Boolean = javax.swing.SwingUtilities.isEventDispatchThread()

actual fun platformCurrentThreadKey(): Any = Thread.currentThread()

actual inline fun <R> platformSynchronized(lock: Any, block: () -> R): R = synchronized(lock, block)
