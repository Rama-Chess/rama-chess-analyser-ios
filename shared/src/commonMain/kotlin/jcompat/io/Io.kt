// Look-alikes of java.io (File, streams, readers, IOException) in plain Kotlin, over the small
// path-based file functions in com.ramachess.platform. Real implementations: files are really
// read and written on every platform.
//
// The kotlin.io helpers the app calls on these types on Android (readText, writeText, use,
// bufferedReader, copyTo, deleteRecursively, ...) are JVM-only extension functions; here they are
// ordinary members with the same names, so the calling code is unchanged.
//
// Streams are simple: a FileInputStream reads the whole file when opened, a FileOutputStream
// writes when flushed / closed. The app only moves small files (JSON caches, pictures, sounds).
package jcompat.io

import com.ramachess.platform.platformFileDelete
import com.ramachess.platform.platformFileExists
import com.ramachess.platform.platformFileIsDirectory
import com.ramachess.platform.platformFileList
import com.ramachess.platform.platformFileMkdirs
import com.ramachess.platform.platformFileRename
import com.ramachess.platform.platformFileSize
import com.ramachess.platform.platformReadFile
import com.ramachess.platform.platformWriteFile
import jcompat.text.Charset
import jcompat.text.Charsets

open class IOException(message: String? = null, cause: Throwable? = null) : Exception(message, cause)

open class FileNotFoundException(message: String? = null) : IOException(message)

class UncheckedIOException(message: String? = null, cause: Throwable? = null) : RuntimeException(message, cause)

/** java.io.Closeable; `use { }` comes from Kotlin's own AutoCloseable.use. */
interface Closeable : AutoCloseable

class File(pathname: String) : Comparable<File> {
    /** Always '/'-separated, no trailing '/'. */
    val path: String = normalise(pathname)

    constructor(parent: File?, child: String) : this(if (parent == null) child else join(parent.path, child))
    constructor(parent: String?, child: String) : this(if (parent == null) child else join(parent, child))

    val absolutePath: String get() = path
    val isAbsolute: Boolean get() = path.startsWith("/")
    val canonicalPath: String get() = path
    val absoluteFile: File get() = this
    val name: String get() = path.substringAfterLast('/')
    val nameWithoutExtension: String get() = name.substringBeforeLast('.', name)
    val extension: String get() = name.substringAfterLast('.', "")
    val parent: String? get() = if ('/' in path) path.substringBeforeLast('/').ifEmpty { "/" } else null
    val parentFile: File? get() = parent?.let { File(it) }

    fun exists(): Boolean = platformFileExists(path)
    val isDirectory: Boolean get() = platformFileIsDirectory(path)
    val isFile: Boolean get() = platformFileExists(path) && !platformFileIsDirectory(path)
    fun length(): Long = platformFileSize(path)
    fun lastModified(): Long = com.ramachess.platform.platformFileModified(path)
    val usableSpace: Long get() = com.ramachess.platform.platformFreeBytes(path)
    val freeSpace: Long get() = usableSpace
    fun mkdirs(): Boolean = platformFileMkdirs(path)
    fun mkdir(): Boolean = platformFileMkdirs(path)

    /** Deletes a file or an EMPTY folder. */
    fun delete(): Boolean = platformFileDelete(path)
    fun createNewFile(): Boolean { if (exists()) return false; writeBytes(ByteArray(0)); return true }

    fun renameTo(dest: File): Boolean = platformFileRename(path, dest.path)

    /** Always true where a file exists: there is no exec bit to ask about in shared code. */
    fun canExecute(): Boolean = exists()
    fun canRead(): Boolean = exists()
    fun setExecutable(executable: Boolean, ownerOnly: Boolean = true): Boolean = exists()

    fun list(): Array<String>? = platformFileList(path)?.toTypedArray()
    fun listFiles(): Array<File>? = platformFileList(path)?.map { File(this, it) }?.toTypedArray()
    fun listFiles(filter: (File) -> Boolean): Array<File>? =
        platformFileList(path)?.map { File(this, it) }?.filter(filter)?.toTypedArray()

    fun readBytes(): ByteArray = platformReadFile(path) ?: throw FileNotFoundException("$path (cannot be read)")
    fun readText(charset: Charset = Charsets.UTF_8): String = readBytes().decodeToString()
    fun readLines(charset: Charset = Charsets.UTF_8): List<String> = readText().lines()

    fun writeBytes(array: ByteArray) {
        if (!platformWriteFile(path, array, false)) throw IOException("$path (cannot be written)")
    }

    fun writeText(text: String, charset: Charset = Charsets.UTF_8) = writeBytes(text.encodeToByteArray())

    fun appendBytes(array: ByteArray) {
        if (!platformWriteFile(path, array, true)) throw IOException("$path (cannot be written)")
    }

    fun appendText(text: String, charset: Charset = Charsets.UTF_8) = appendBytes(text.encodeToByteArray())

    fun inputStream(): FileInputStream = FileInputStream(this)
    fun outputStream(): FileOutputStream = FileOutputStream(this)
    fun bufferedReader(charset: Charset = Charsets.UTF_8): BufferedReader = BufferedReader(StringReader(readText()))

    /** This file / folder and everything under it, children before their parent. */
    fun walkBottomUp(): Sequence<File> = sequence {
        if (isDirectory) for (child in listFiles().orEmpty()) yieldAll(child.walkBottomUp())
        yield(this@File)
    }

    fun walkTopDown(): Sequence<File> = sequence {
        yield(this@File)
        if (isDirectory) for (child in listFiles().orEmpty()) yieldAll(child.walkTopDown())
    }

    /** Deletes this and everything under it. True when nothing is left. */
    fun deleteRecursively(): Boolean {
        var ok = true
        for (f in walkBottomUp().toList()) if (!f.delete() && f.exists()) ok = false
        return ok
    }

    override fun compareTo(other: File): Int = path.compareTo(other.path)
    override fun equals(other: Any?): Boolean = other is File && other.path == path
    override fun hashCode(): Int = path.hashCode()
    override fun toString(): String = path

    companion object {
        const val separator: String = "/"
        const val separatorChar: Char = '/'

        private fun normalise(p: String): String {
            val s = p.replace('\\', '/')
            return if (s.length > 1 && s.endsWith('/') && !s.endsWith(":/")) s.trimEnd('/') else s
        }

        private fun join(parent: String, child: String): String {
            val a = normalise(parent)
            val b = child.replace('\\', '/').trimStart('/')
            return if (a.isEmpty()) b else if (a.endsWith('/')) a + b else "$a/$b"
        }
    }
}

// ── Input ────────────────────────────────────────────────────────────────────────────────────

abstract class InputStream : Closeable {
    /** The next byte (0..255), or -1 at the end. */
    abstract fun read(): Int

    open fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        var n = 0
        while (n < len) {
            val v = read()
            if (v < 0) break
            b[off + n] = v.toByte()
            n++
        }
        return if (n == 0) -1 else n
    }

    fun read(b: ByteArray): Int = read(b, 0, b.size)

    open fun available(): Int = 0

    /** Everything that is left. */
    open fun readBytes(): ByteArray {
        val out = ByteArrayOutputStream()
        copyTo(out)
        return out.toByteArray()
    }

    fun readAllBytes(): ByteArray = readBytes()

    /** Copies everything that is left into [out]; returns the number of bytes. */
    fun copyTo(out: OutputStream, bufferSize: Int = 8192): Long {
        val buf = ByteArray(bufferSize.coerceAtLeast(1))
        var total = 0L
        while (true) {
            val n = read(buf, 0, buf.size)
            if (n < 0) break
            out.write(buf, 0, n)
            total += n
        }
        return total
    }

    /** Already in memory or cheap to read: buffering adds nothing. */
    fun buffered(bufferSize: Int = 8192): InputStream = this

    fun reader(charset: Charset = Charsets.UTF_8): Reader = StringReader(readBytes().decodeToString())
    fun bufferedReader(charset: Charset = Charsets.UTF_8): BufferedReader = BufferedReader(reader(charset))

    override fun close() {}
}

open class ByteArrayInputStream(private val buf: ByteArray) : InputStream() {
    private var pos = 0

    override fun read(): Int = if (pos < buf.size) buf[pos++].toInt() and 0xFF else -1

    override fun read(b: ByteArray, off: Int, len: Int): Int {
        if (len == 0) return 0
        if (pos >= buf.size) return -1
        val n = minOf(len, buf.size - pos)
        buf.copyInto(b, off, pos, pos + n)
        pos += n
        return n
    }

    override fun available(): Int = buf.size - pos

    override fun readBytes(): ByteArray {
        val out = buf.copyOfRange(pos, buf.size)
        pos = buf.size
        return out
    }
}

/** Reads the whole file when it is opened. Throws FileNotFoundException when it cannot. */
class FileInputStream(file: File) : ByteArrayInputStream(file.readBytes()) {
    constructor(path: String) : this(File(path))
}

// ── Output ───────────────────────────────────────────────────────────────────────────────────

abstract class OutputStream : Closeable {
    abstract fun write(b: Int)

    open fun write(b: ByteArray, off: Int, len: Int) {
        for (i in off until off + len) write(b[i].toInt())
    }

    fun write(b: ByteArray) = write(b, 0, b.size)

    open fun flush() {}
    override fun close() {}

    fun buffered(bufferSize: Int = 8192): OutputStream = this
    fun writer(charset: Charset = Charsets.UTF_8): OutputStreamWriter = OutputStreamWriter(this)
    fun bufferedWriter(charset: Charset = Charsets.UTF_8): BufferedWriter = BufferedWriter(OutputStreamWriter(this))
}

open class ByteArrayOutputStream(size: Int = 32) : OutputStream() {
    private var buf = ByteArray(size.coerceAtLeast(16))
    private var count = 0

    private fun ensure(extra: Int) {
        if (count + extra > buf.size) buf = buf.copyOf(maxOf(buf.size * 2, count + extra))
    }

    override fun write(b: Int) {
        ensure(1)
        buf[count++] = b.toByte()
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
        ensure(len)
        b.copyInto(buf, count, off, off + len)
        count += len
    }

    fun toByteArray(): ByteArray = buf.copyOf(count)
    fun size(): Int = count
    fun reset() { count = 0 }
    override fun toString(): String = buf.decodeToString(0, count)
    fun toString(charsetName: String): String = toString()
}

/** Collects what is written and puts it in the file on flush() / close(). */
/** `out.fd.sync()`: writes what is pending. The platform write decides how durable it is. */
class FileDescriptor internal constructor(private val onSync: () -> Unit) { fun sync() = onSync() }

class FileOutputStream(private val file: File, private val append: Boolean = false) : OutputStream() {
    val fd: FileDescriptor get() = FileDescriptor { flush() }
    constructor(path: String) : this(File(path), false)

    private val pending = ByteArrayOutputStream()
    private var first = true
    private var closed = false

    override fun write(b: Int) = pending.write(b)
    override fun write(b: ByteArray, off: Int, len: Int) = pending.write(b, off, len)

    override fun flush() {
        if (pending.size() == 0 && !first) return
        val bytes = pending.toByteArray()
        pending.reset()
        val ok = platformWriteFile(file.path, bytes, append || !first)
        first = false
        if (!ok) throw IOException("${file.path} (cannot be written)")
    }

    override fun close() {
        if (closed) return
        closed = true
        flush()
    }
}

// ── Text ─────────────────────────────────────────────────────────────────────────────────────

abstract class Reader : Closeable {
    /** Everything that is left, as one String. */
    abstract fun readText(): String

    override fun close() {}

    fun buffered(bufferSize: Int = 8192): BufferedReader = if (this is BufferedReader) this else BufferedReader(this)
}

class StringReader(private val s: String) : Reader() {
    private var used = false

    override fun readText(): String {
        if (used) return ""
        used = true
        return s
    }
}

class InputStreamReader(private val input: InputStream, charset: Charset = Charsets.UTF_8) : Reader() {
    constructor(input: InputStream, charsetName: String) : this(input, Charsets.UTF_8)

    override fun readText(): String = input.readBytes().decodeToString()
    override fun close() = input.close()
}

open class BufferedReader(private val source: Reader, size: Int = 8192) : Reader() {
    private var text: String? = null
    private var pos = 0

    private fun load(): String = text ?: source.readText().also { text = it }

    override fun readText(): String {
        val t = load()
        val out = t.substring(pos)
        pos = t.length
        return out
    }

    /** The next line without its line break; null at the end. */
    fun readLine(): String? {
        val t = load()
        if (pos >= t.length) return null
        var end = pos
        while (end < t.length && t[end] != '\n' && t[end] != '\r') end++
        val line = t.substring(pos, end)
        pos = if (end < t.length && t[end] == '\r' && end + 1 < t.length && t[end + 1] == '\n') end + 2
        else if (end < t.length) end + 1 else end
        return line
    }

    fun lineSequence(): Sequence<String> = generateSequence { readLine() }
    fun readLines(): List<String> = lineSequence().toList()
    fun forEachLine(action: (String) -> Unit) { while (true) action(readLine() ?: break) }
    inline fun <T> useLines(block: (Sequence<String>) -> T): T = try { block(lineSequence()) } finally { close() }

    override fun close() = source.close()
}

abstract class Writer : Closeable {
    abstract fun write(str: String)
    fun write(c: Int) = write(c.toChar().toString())
    fun append(csq: CharSequence?): Writer { write(csq.toString()); return this }
    open fun flush() {}
    override fun close() {}
}

open class OutputStreamWriter(private val out: OutputStream, charset: Charset = Charsets.UTF_8) : Writer() {
    constructor(out: OutputStream, charsetName: String) : this(out, Charsets.UTF_8)

    override fun write(str: String) = out.write(str.encodeToByteArray())
    override fun flush() = out.flush()
    override fun close() = out.close()
}

open class BufferedWriter(private val out: Writer, size: Int = 8192) : Writer() {
    override fun write(str: String) = out.write(str)
    fun newLine() = out.write("\n")
    override fun flush() = out.flush()
    override fun close() = out.close()
}

class StringWriter : Writer() {
    private val sb = StringBuilder()
    override fun write(str: String) { sb.append(str) }
    override fun toString(): String = sb.toString()
}

/** Prints to the log; the app's `e.printStackTrace()` style calls use the Throwable's own method. */
class PrintWriter(private val out: Writer) : Writer() {
    override fun write(str: String) = out.write(str)
    fun print(s: Any?) = out.write(s.toString())
    fun println(s: Any? = "") = out.write(s.toString() + "\n")
    override fun flush() = out.flush()
    override fun close() = out.close()
}
