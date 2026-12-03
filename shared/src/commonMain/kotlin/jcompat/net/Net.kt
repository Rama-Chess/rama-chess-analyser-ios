// Look-alikes of java.net.URL / HttpURLConnection / URLEncoder.
// REAL network (nov04): the request goes out the first time the answer is asked for (responseCode,
// inputStream, connect), through com.ramachess.platform.NetCore - URLSession on the iPhone.
// URLEncoder / URLDecoder are real.
package jcompat.net

import jcompat.io.ByteArrayOutputStream
import jcompat.io.IOException
import jcompat.io.InputStream
import jcompat.io.OutputStream

class MalformedURLException(message: String? = null) : IOException(message)

class UnknownHostException(message: String? = null) : IOException(message)

class SocketTimeoutException(message: String? = null) : IOException(message)

open class URLConnection internal constructor(val url: URL) {
    var connectTimeout: Int = 0
    var readTimeout: Int = 0
    var useCaches: Boolean = true
    var doOutput: Boolean = false
    var doInput: Boolean = true
    protected val requestProperties = LinkedHashMap<String, String>()

    fun setRequestProperty(key: String, value: String) { requestProperties[key] = value }
    fun addRequestProperty(key: String, value: String) { requestProperties[key] = value }
    fun getRequestProperty(key: String): String? = requestProperties[key]

    /** What the app writes before asking for the answer (a POST body). */
    private val written = ByteArrayOutputStream()
    internal open val method: String get() = if (doOutput) "POST" else "GET"
    internal open val follow: Boolean get() = true
    private var answer: com.ramachess.platform.NetCore.Raw? = null

    /** Sends once, the first time anything about the answer is read. */
    internal fun answer(): com.ramachess.platform.NetCore.Raw {
        answer?.let { return it }
        val body = if (doOutput || written.size() > 0) written.toByteArray() else null
        val r = com.ramachess.platform.NetCore.sendBlocking(
            method = method,
            url = url.toString(),
            headers = requestProperties.entries.map { it.key to it.value },
            body = body,
            contentType = requestProperties.entries.firstOrNull { it.key.equals("Content-Type", true) }?.value,
            connectMs = connectTimeout.toLong().takeIf { it > 0 } ?: 15_000,
            readMs = readTimeout.toLong().takeIf { it > 0 } ?: 15_000,
            follow = follow,
        )
        answer = r
        return r
    }

    open fun connect() { answer() }
    /** The body; for an HTTP error (4xx / 5xx) Java throws here and gives the body through errorStream. */
    open val inputStream: InputStream get() {
        val r = answer()
        if (r.code >= 400) throw if (r.code == 404) FileNotFoundExceptionNet(url.toString()) else IOException("Server returned HTTP response code: ${r.code} for URL: $url")
        return jcompat.io.ByteArrayInputStream(r.body)
    }
    @kotlin.jvm.JvmName("openInputStream") fun getInputStream(): InputStream = inputStream   // the name clashes with the property getter on the JVM
    open val outputStream: OutputStream get() = written
    open val contentLength: Int get() = answer().body.size
    open val contentType: String? get() = getHeaderField("Content-Type")
    fun getHeaderField(name: String): String? = answer().headers.lastOrNull { it.first.equals(name, true) }?.second
}

/** java.io.FileNotFoundException is what Java's HttpURLConnection throws for a 404. */
private fun FileNotFoundExceptionNet(url: String): IOException = jcompat.io.FileNotFoundException(url)

class HttpURLConnection internal constructor(url: URL) : URLConnection(url) {
    var requestMethod: String = "GET"
    var instanceFollowRedirects: Boolean = true
    override val method: String get() = if (requestMethod == "GET" && doOutput) "POST" else requestMethod
    override val follow: Boolean get() = instanceFollowRedirects

    val responseCode: Int get() = answer().code
    val responseMessage: String get() = answer().message
    /** The body of an error answer (4xx / 5xx), else null - as Java. */
    val errorStream: InputStream? get() = runCatching { answer() }.getOrNull()?.takeIf { it.code >= 400 }?.let { jcompat.io.ByteArrayInputStream(it.body) }

    fun disconnect() {}

    companion object {
        const val HTTP_OK = 200
        const val HTTP_NOT_MODIFIED = 304
        const val HTTP_NOT_FOUND = 404
    }
}

class URL(private val spec: String) {
    init {
        if (!spec.contains(":")) throw MalformedURLException("no protocol: $spec")
    }

    val protocol: String get() = spec.substringBefore(':')
    val host: String get() = spec.substringAfter("://", "").substringBefore('/').substringBefore('?').substringAfterLast('@').substringBefore(':')
    val path: String get() = spec.substringAfter("://", "").let { if ('/' in it) "/" + it.substringAfter('/').substringBefore('?').substringBefore('#') else "" }
    val query: String? get() = if ('?' in spec) spec.substringAfter('?').substringBefore('#') else null
    private val authority: String get() = spec.substringAfter("://", "").substringBefore('/').substringBefore('?').substringBefore('#')
    val userInfo: String? get() = if ('@' in authority) authority.substringBeforeLast('@') else null
    val port: Int get() = authority.substringAfterLast('@').let { if (':' in it) it.substringAfterLast(':').toIntOrNull() ?: -1 else -1 }

    /** Gives an HttpURLConnection for http(s) links, as Java does; nothing is contacted yet. */
    fun openConnection(): URLConnection = HttpURLConnection(this)

    fun openStream(): InputStream = openConnection().inputStream

    /** Kotlin-JVM's URL.readText(). */
    fun readText(): String = openConnection().inputStream.readBytes().decodeToString()

    fun toExternalForm(): String = spec
    override fun toString(): String = spec
    override fun equals(other: Any?): Boolean = other is URL && other.spec == spec
    override fun hashCode(): Int = spec.hashCode()
}

object URLEncoder {
    /** application/x-www-form-urlencoded, UTF-8: letters, digits and . - * _ stay, space becomes +. */
    fun encode(s: String, enc: String = "UTF-8"): String {
        val sb = StringBuilder(s.length + 8)
        for (b in s.encodeToByteArray()) {
            val v = b.toInt() and 0xFF
            val c = v.toChar()
            if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c == '.' || c == '-' || c == '*' || c == '_') sb.append(c)
            else if (c == ' ') sb.append('+')
            else sb.append('%').append("0123456789ABCDEF"[v shr 4]).append("0123456789ABCDEF"[v and 15])
        }
        return sb.toString()
    }

    fun encode(s: String, charset: jcompat.text.Charset): String = encode(s, "UTF-8")
}

object URLDecoder {
    fun decode(s: String, enc: String = "UTF-8"): String {
        val out = ArrayList<Byte>(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '+') {
                out.add(' '.code.toByte())
                i++
            } else if (c == '%' && i + 2 < s.length && s.substring(i + 1, i + 3).toIntOrNull(16) != null) {
                out.add(s.substring(i + 1, i + 3).toInt(16).toByte())
                i += 3
            } else {
                for (b in c.toString().encodeToByteArray()) out.add(b)
                i++
            }
        }
        return out.toByteArray().decodeToString()
    }
}


/**
 * java.net.URI for the checks the app makes (scheme, user info, host, port, raw path). Parsed by
 * RFC 3986's own split: scheme ":" ["//" authority] path ["?" query] ["#" fragment]. A link Java
 * would refuse (spaces, backslashes, a bad port) throws here too.
 */
class URI(private val str: String) {
    val scheme: String?
    val rawAuthority: String?
    val rawUserInfo: String?
    val host: String?
    val port: Int
    val rawPath: String?
    val rawQuery: String?
    val rawFragment: String?

    init {
        if (str.any { it == ' ' || it == '\\' || it == '"' || it == '<' || it == '>' || it.isISOControl() }) throw IllegalArgumentException("Illegal character in: $str")
        val m = Regex("^(?:([A-Za-z][A-Za-z0-9+.-]*):)?(?://([^/?#]*))?([^?#]*)(?:\\?([^#]*))?(?:#(.*))?$").find(str)
            ?: throw IllegalArgumentException("Malformed URI: $str")
        scheme = m.groups[1]?.value
        rawAuthority = m.groups[2]?.value
        rawPath = m.groups[3]?.value
        rawQuery = m.groups[4]?.value
        rawFragment = m.groups[5]?.value
        val a = rawAuthority
        rawUserInfo = if (a != null && '@' in a) a.substringBeforeLast('@') else null
        val hp = a?.substringAfterLast('@')
        if (hp != null && hp.startsWith("[")) {   // IPv6 literal
            host = hp.substringBefore(']') + "]"
            val rest = hp.substringAfter(']')
            port = if (rest.startsWith(":") && rest.length > 1) rest.drop(1).toIntOrNull() ?: throw IllegalArgumentException("Bad port: $str") else -1
        } else {
            host = hp?.substringBefore(':')?.takeIf { it.isNotEmpty() }
            port = if (hp != null && ':' in hp && hp.substringAfter(':').isNotEmpty()) hp.substringAfter(':').toIntOrNull() ?: throw IllegalArgumentException("Bad port: $str") else -1
        }
    }

    val userInfo: String? get() = rawUserInfo?.let { URLDecoder.decode(it, "UTF-8") }
    val path: String? get() = rawPath?.let { URLDecoder.decode(it, "UTF-8") }
    val query: String? get() = rawQuery?.let { URLDecoder.decode(it, "UTF-8") }
    override fun toString(): String = str
    override fun equals(other: Any?): Boolean = other is URI && other.str == str
    override fun hashCode(): Int = str.hashCode()
}
