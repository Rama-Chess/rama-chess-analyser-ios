// Look-alikes of android.net.Uri and the connectivity classes.
package android.net

class Uri private constructor(private val text: String) {
    val scheme: String? get() = text.substringBefore(':', "").takeIf { it.isNotEmpty() && ':' in text }

    private val afterScheme: String get() = if ("://" in text) text.substringAfter("://") else text.substringAfter(':', text)

    val authority: String?
        get() = if ("://" in text) afterScheme.substringBefore('/').substringBefore('?').substringBefore('#') else null

    val host: String? get() = authority?.substringAfterLast('@')?.substringBefore(':')?.takeIf { it.isNotEmpty() }
    /** The user:password part before '@' (null when there is none), as android.net.Uri. */
    val userInfo: String? get() = authority?.let { a -> if ('@' in a) a.substringBeforeLast('@') else null }
    /** The port, or -1 when the link has none (or it is not a number). */
    val port: Int get() = authority?.substringAfterLast('@')?.let { hp -> if (':' in hp) hp.substringAfterLast(':').toIntOrNull() ?: -1 else -1 } ?: -1

    val path: String?
        get() = if ("://" in text) {
            val rest = afterScheme.substringBefore('?').substringBefore('#')
            if ('/' in rest) "/" + rest.substringAfter('/') else ""
        } else null

    val encodedPath: String? get() = path
    val query: String? get() = text.substringBefore('#').substringAfter('?', "").takeIf { '?' in text }
    val encodedQuery: String? get() = query
    val fragment: String? get() = text.substringAfter('#', "").takeIf { '#' in text }
    val lastPathSegment: String? get() = pathSegments.lastOrNull()
    val pathSegments: List<String> get() = path.orEmpty().split('/').filter { it.isNotEmpty() }.map { decode(it) }
    val schemeSpecificPart: String? get() = text.substringAfter(':', "").takeIf { ':' in text }

    fun getQueryParameter(key: String): String? {
        val q = query ?: return null
        for (pair in q.split('&')) {
            val k = pair.substringBefore('=')
            if (decode(k) == key) return decode(pair.substringAfter('=', ""))
        }
        return null
    }

    val queryParameterNames: Set<String>
        get() = query?.split('&')?.filter { it.isNotEmpty() }?.map { decode(it.substringBefore('=')) }?.toSet() ?: emptySet()

    fun buildUpon(): Builder = Builder(text)

    override fun toString(): String = text
    override fun equals(other: Any?): Boolean = other is Uri && other.text == text
    override fun hashCode(): Int = text.hashCode()

    class Builder internal constructor(private var text: String = "") {
        constructor() : this("")

        fun scheme(scheme: String): Builder = apply { text = "$scheme://" + text.substringAfter("://", text) }
        fun authority(authority: String): Builder = apply {
            val scheme = text.substringBefore("://", "https")
            text = "$scheme://$authority"
        }

        fun appendPath(segment: String): Builder = apply {
            val (base, tail) = splitQuery()
            text = base.trimEnd('/') + "/" + encode(segment) + tail
        }

        fun appendEncodedPath(segment: String): Builder = apply {
            val (base, tail) = splitQuery()
            text = base.trimEnd('/') + "/" + segment.trimStart('/') + tail
        }

        fun appendQueryParameter(key: String, value: String): Builder = apply {
            text += (if ('?' in text) "&" else "?") + encode(key) + "=" + encode(value)
        }

        private fun splitQuery(): Pair<String, String> {
            val i = text.indexOf('?')
            return if (i < 0) text to "" else text.substring(0, i) to text.substring(i)
        }

        fun build(): Uri = Uri(text)
        override fun toString(): String = text
    }

    companion object {
        val EMPTY: Uri = Uri("")

        fun parse(uriString: String): Uri = Uri(uriString)

        fun fromParts(scheme: String, ssp: String, fragment: String?): Uri =
            Uri(scheme + ":" + ssp + if (fragment != null) "#$fragment" else "")

        fun fromFile(file: jcompat.io.File): Uri = Uri("file://" + file.toString().replace('\\', '/'))

        private const val UNRESERVED = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789_-!.~'()*"

        fun encode(s: String?): String = encode(s, null)

        fun encode(s: String?, allow: String?): String {
            if (s == null) return ""
            val sb = StringBuilder()
            for (b in s.encodeToByteArray()) {
                val c = (b.toInt() and 0xFF).toChar()
                if (b >= 0 && (c in UNRESERVED || (allow != null && c in allow))) sb.append(c)
                else {
                    sb.append('%')
                    sb.append("0123456789ABCDEF"[(b.toInt() shr 4) and 0xF])
                    sb.append("0123456789ABCDEF"[b.toInt() and 0xF])
                }
            }
            return sb.toString()
        }

        fun decode(s: String?): String {
            if (s == null) return ""
            if ('%' !in s) return s
            val out = ArrayList<Byte>(s.length)
            var i = 0
            while (i < s.length) {
                val c = s[i]
                if (c == '%' && i + 2 < s.length) {
                    val v = s.substring(i + 1, i + 3).toIntOrNull(16)
                    if (v != null) {
                        out.add(v.toByte())
                        i += 3
                        continue
                    }
                }
                for (b in c.toString().encodeToByteArray()) out.add(b)
                i++
            }
            return out.toByteArray().decodeToString()
        }
    }
}

class Network internal constructor()

/**
 * iOS port (nov04, network ON): the phone is described as online over Wi-Fi. The app only uses this
 * to skip a call it knows would fail; a call made with no real network still fails with an
 * IOException, which every caller already handles.
 */
class NetworkCapabilities internal constructor() {
    fun hasCapability(capability: Int): Boolean = capability == NET_CAPABILITY_INTERNET || capability == NET_CAPABILITY_VALIDATED
    fun hasTransport(transportType: Int): Boolean = transportType == TRANSPORT_WIFI

    companion object {
        const val NET_CAPABILITY_INTERNET = 12
        const val NET_CAPABILITY_VALIDATED = 16
        const val TRANSPORT_CELLULAR = 0
        const val TRANSPORT_WIFI = 1
        const val TRANSPORT_ETHERNET = 3
    }
}

class NetworkInfo internal constructor() {
    val isConnected: Boolean get() = true
    val isConnectedOrConnecting: Boolean get() = true
}

class ConnectivityManager private constructor() {
    open class NetworkCallback { open fun onAvailable(network: Network) {} }
    /** iOS port: never fires (a callback at once would make a failed ask retry in a tight loop); the next app start asks again. */
    fun registerDefaultNetworkCallback(callback: NetworkCallback) {}
    fun unregisterNetworkCallback(callback: NetworkCallback) {}
    val isActiveNetworkMetered: Boolean get() = false
    private val net = Network()
    val activeNetwork: Network? get() = net
    val activeNetworkInfo: NetworkInfo? get() = NetworkInfo()
    fun getNetworkCapabilities(network: Network?): NetworkCapabilities? = if (network != null) NetworkCapabilities() else null

    companion object {
        internal val instance = ConnectivityManager()
    }
}
