// Look-alike of java.util.zip.ZipInputStream. STUB: there is no unzip code yet. The only user is
// the bot voice pack download, which cannot run in this offline version (the download itself
// fails first). Opening a zip here gives a stream with no entries, which that code reports as
// "pack was empty".
// TODO(online): a real inflater (or NSData decompression on iOS) when voice packs come back.
package jcompat.util.zip

import jcompat.io.InputStream

class ZipEntry(val name: String) {
    val isDirectory: Boolean get() = name.endsWith("/")
    var size: Long = -1
    var compressedSize: Long = -1
    var time: Long = -1
}

class ZipException(message: String? = null) : jcompat.io.IOException(message)

class ZipInputStream(private val source: InputStream) : InputStream() {
    /** Always null: no entries can be read yet. */
    val nextEntry: ZipEntry? get() = null

    fun closeEntry() {}

    override fun read(): Int = -1

    override fun close() = source.close()
}
