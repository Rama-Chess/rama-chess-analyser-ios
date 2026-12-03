// Look-alike of the OkHttp API, REAL network (nov04): requests are built exactly as on Android and
// sent through com.ramachess.platform.NetCore (Ktor: URLSession on the iPhone). Interceptors run in
// order as in OkHttp (the app's AuthInterceptor adds the login token there). Time-outs and the
// redirect switch are honoured; the HTTP cache, certificate pins and the dispatcher limits are not
// (the platform's TLS checks still apply).
package okhttp3

import kotlinx.coroutines.launch
import jcompat.io.File
import jcompat.io.IOException
import jcompat.io.InputStream
import jcompat.io.ByteArrayInputStream
import okio.Buffer
import okio.BufferedSource

class MediaType private constructor(private val text: String) {
    val type: String get() = text.substringBefore('/')
    val subtype: String get() = text.substringAfter('/').substringBefore(';').trim()
    override fun toString(): String = text

    companion object {
        fun String.toMediaType(): MediaType = MediaType(this)
        fun String.toMediaTypeOrNull(): MediaType? = if ('/' in this) MediaType(this) else null
        fun parse(text: String): MediaType? = text.toMediaTypeOrNull()
        fun get(text: String): MediaType = MediaType(text)
    }
}

class RequestBody private constructor(private val type: MediaType?, internal val bytes: ByteArray) {
    fun contentType(): MediaType? = type
    fun contentLength(): Long = bytes.size.toLong()

    companion object {
        fun String.toRequestBody(contentType: MediaType? = null): RequestBody =
            RequestBody(contentType, encodeToByteArray())

        fun ByteArray.toRequestBody(contentType: MediaType? = null): RequestBody = RequestBody(contentType, this)

        fun create(contentType: MediaType?, content: String): RequestBody = RequestBody(contentType, content.encodeToByteArray())
        fun create(content: String, contentType: MediaType?): RequestBody = RequestBody(contentType, content.encodeToByteArray())
        fun create(contentType: MediaType?, content: ByteArray): RequestBody = RequestBody(contentType, content)
    }
}

class FormBody private constructor() {
    class Builder {
        private val sb = StringBuilder()
        fun add(name: String, value: String): Builder = apply {
            if (sb.isNotEmpty()) sb.append('&')
            sb.append(android.net.Uri.encode(name)).append('=').append(android.net.Uri.encode(value))
        }

        fun build(): RequestBody = RequestBody.create(MediaType.get("application/x-www-form-urlencoded"), sb.toString())
    }
}

class Headers internal constructor(private val pairs: List<Pair<String, String>>) {
    val size: Int get() = pairs.size
    operator fun get(name: String): String? = pairs.lastOrNull { it.first.equals(name, ignoreCase = true) }?.second
    fun name(index: Int): String = pairs[index].first
    fun value(index: Int): String = pairs[index].second
    fun names(): Set<String> = pairs.map { it.first }.toSet()
    fun values(name: String): List<String> = pairs.filter { it.first.equals(name, ignoreCase = true) }.map { it.second }
    override fun toString(): String = pairs.joinToString("") { it.first + ": " + it.second + "\n" }
}

class HttpUrl internal constructor(private val text: String) {
    private val uri get() = android.net.Uri.parse(text)
    val scheme: String get() = uri.scheme.orEmpty()
    val host: String get() = uri.host.orEmpty()
    val encodedPath: String get() = uri.path.orEmpty()
    val encodedQuery: String? get() = uri.query
    fun queryParameter(name: String): String? = uri.getQueryParameter(name)
    override fun toString(): String = text

    fun newBuilder(): Builder = Builder(text)

    class Builder internal constructor(private var text: String) {
        /** Adds name=value to the query, both encoded (OkHttp's addQueryParameter). */
        fun addQueryParameter(name: String, value: String?): Builder = apply {
            val pair = android.net.Uri.encode(name) + "=" + android.net.Uri.encode(value.orEmpty())
            val hash = text.indexOf('#')
            val base = if (hash >= 0) text.substring(0, hash) else text
            val tail = if (hash >= 0) text.substring(hash) else ""
            text = base + (if ('?' in base) (if (base.endsWith("?") || base.endsWith("&")) "" else "&") else "?") + pair + tail
        }
        fun build(): HttpUrl = HttpUrl(text)
    }

    companion object {
        fun String.toHttpUrl(): HttpUrl = HttpUrl(this)
        fun String.toHttpUrlOrNull(): HttpUrl? = if (startsWith("http://") || startsWith("https://")) HttpUrl(this) else null
    }
}

class Request private constructor(
    val url: HttpUrl,
    val method: String,
    val headers: Headers,
    val body: RequestBody?,
) {
    fun header(name: String): String? = headers[name]
    fun newBuilder(): Builder = Builder(this)
    override fun toString(): String = "Request{method=$method, url=$url}"

    class Builder() {
        private var url: String = ""
        private var method: String = "GET"
        private var body: RequestBody? = null
        private val headers = ArrayList<Pair<String, String>>()

        internal constructor(from: Request) : this() {
            url = from.url.toString()
            method = from.method
            body = from.body
            for (i in 0 until from.headers.size) headers.add(from.headers.name(i) to from.headers.value(i))
        }

        fun url(url: String): Builder = apply { this.url = url }
        fun url(url: HttpUrl): Builder = apply { this.url = url.toString() }

        fun header(name: String, value: String): Builder = apply {
            headers.removeAll { it.first.equals(name, ignoreCase = true) }
            headers.add(name to value)
        }

        fun addHeader(name: String, value: String): Builder = apply { headers.add(name to value) }
        fun removeHeader(name: String): Builder = apply { headers.removeAll { it.first.equals(name, ignoreCase = true) } }
        fun get(): Builder = apply { method = "GET"; body = null }
        fun head(): Builder = apply { method = "HEAD"; body = null }
        fun post(body: RequestBody): Builder = apply { method = "POST"; this.body = body }
        fun put(body: RequestBody): Builder = apply { method = "PUT"; this.body = body }
        fun patch(body: RequestBody): Builder = apply { method = "PATCH"; this.body = body }
        fun delete(body: RequestBody? = null): Builder = apply { method = "DELETE"; this.body = body }
        fun method(method: String, body: RequestBody?): Builder = apply { this.method = method; this.body = body }
        fun cacheControl(cacheControl: CacheControl): Builder = this
        fun tag(tag: Any?): Builder = this

        fun build(): Request {
            check(url.isNotEmpty()) { "url == null" }
            return Request(HttpUrl(url), method, Headers(headers.toList()), body)
        }
    }
}

class CacheControl private constructor() {
    class Builder {
        fun noCache(): Builder = this
        fun noStore(): Builder = this
        fun onlyIfCached(): Builder = this
        fun maxAge(maxAge: Int, timeUnit: Any?): Builder = this
        fun maxStale(maxStale: Int, timeUnit: Any?): Builder = this
        fun build(): CacheControl = CacheControl()
    }

    companion object {
        val FORCE_NETWORK: CacheControl = CacheControl()
        val FORCE_CACHE: CacheControl = CacheControl()
    }
}

class ResponseBody internal constructor(private val type: MediaType?, private val bytes: ByteArray) : AutoCloseable {
    fun contentType(): MediaType? = type
    fun contentLength(): Long = bytes.size.toLong()
    fun string(): String = bytes.decodeToString()
    fun bytes(): ByteArray = bytes
    fun byteStream(): InputStream = ByteArrayInputStream(bytes)
    fun source(): BufferedSource = Buffer().apply { write(bytes) }
    override fun close() {}
}

class Response internal constructor(
    val request: Request,
    val code: Int,
    val message: String,
    val headers: Headers,
    val body: ResponseBody?,
) : AutoCloseable {
    val isSuccessful: Boolean get() = code in 200..299
    val isRedirect: Boolean get() = code in 300..399
    val networkResponse: Response? get() = null
    val cacheResponse: Response? get() = null

    fun header(name: String): String? = headers[name]
    fun header(name: String, defaultValue: String?): String? = headers[name] ?: defaultValue
    fun headers(name: String): List<String> = headers.values(name)
    fun peekBody(byteCount: Long): ResponseBody = ResponseBody(body?.contentType(), body?.bytes() ?: ByteArray(0))
    override fun close() {}
    override fun toString(): String = "Response{code=$code, message=$message, url=${request.url}}"
}

interface Callback {
    fun onFailure(call: Call, e: IOException)
    fun onResponse(call: Call, response: Response)
}

class Call internal constructor(private val request: Request, private val client: OkHttpClient = OkHttpClient()) {
    private var canceled = false
    private var executed = false

    fun request(): Request = request

    /** Sends the request (blocking, as OkHttp). Never call on the main thread. */
    fun execute(): Response {
        executed = true
        if (canceled) throw IOException("Canceled")
        return RealChain(client, this, 0, request).proceed(request)
    }

    /** Sends on a background thread; the callback runs on that thread, as in OkHttp. */
    fun enqueue(responseCallback: Callback) {
        executed = true
        netScope.launch {
            val r = try { execute() } catch (e: IOException) {
                responseCallback.onFailure(this@Call, e); return@launch
            } catch (e: Exception) {
                responseCallback.onFailure(this@Call, IOException(e.message ?: "network error")); return@launch
            }
            if (canceled) { r.close(); responseCallback.onFailure(this@Call, IOException("Canceled")); return@launch }
            responseCallback.onResponse(this@Call, r)
        }
    }

    fun cancel() { canceled = true }
    fun isCanceled(): Boolean = canceled
    fun isExecuted(): Boolean = executed
    fun clone(): Call = Call(request, client)

    internal companion object {
        val netScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default)
    }
}

/** The interceptors in order, then the network. */
private class RealChain(
    private val client: OkHttpClient,
    private val call: Call,
    private val index: Int,
    private val request: Request,
) : Interceptor.Chain {
    override fun request(): Request = request
    override fun call(): Call = call
    override fun proceed(request: Request): Response {
        if (index < client.interceptors.size) {
            return client.interceptors[index].intercept(RealChain(client, call, index + 1, request))
        }
        val headers = (0 until request.headers.size).map { request.headers.name(it) to request.headers.value(it) }
        val raw = com.ramachess.platform.NetCore.sendBlocking(
            method = request.method,
            url = request.url.toString(),
            headers = headers,
            body = request.body?.bytes,
            contentType = request.body?.contentType()?.toString(),
            connectMs = client.connectTimeoutMs,
            readMs = client.readTimeoutMs,
            callMs = client.callTimeoutMs,
            follow = client.followRedirects,
        )
        val h = Headers(raw.headers)
        val type = h["Content-Type"]?.let { MediaType.get(it) }
        return Response(request, raw.code, raw.message, h, ResponseBody(type, raw.body))
    }
}

fun interface Interceptor {
    fun intercept(chain: Chain): Response

    interface Chain {
        fun request(): Request
        fun proceed(request: Request): Response
        fun call(): Call
    }
}

class Cache(val directory: File, val maxSize: Long) {
    fun evictAll() {}
    fun delete() {}
    fun close() {}
}

class CertificatePinner private constructor() {
    class Builder {
        fun add(pattern: String, vararg pins: String): Builder = this
        fun build(): CertificatePinner = CertificatePinner()
    }

    companion object {
        val DEFAULT: CertificatePinner = CertificatePinner()
    }
}

class Dispatcher {
    var maxRequests: Int = 64
    var maxRequestsPerHost: Int = 5
    fun cancelAll() {}
}

class OkHttpClient internal constructor(
    val interceptors: List<Interceptor>,
    val cache: Cache?,
    internal val connectTimeoutMs: Long = 10_000,
    internal val readTimeoutMs: Long = 10_000,
    internal val callTimeoutMs: Long = 0,
    internal val followRedirects: Boolean = true,
) {
    constructor() : this(emptyList(), null)

    val dispatcher: Dispatcher = Dispatcher()

    fun newCall(request: Request): Call = Call(request, this)
    fun newBuilder(): Builder = Builder().also { b ->
        interceptors.forEach { b.addInterceptor(it) }; b.cache(cache)
        b.connectMs = connectTimeoutMs; b.readMs = readTimeoutMs; b.callMs = callTimeoutMs; b.follow = followRedirects
    }

    /** Time-outs take a java.util.concurrent.TimeUnit at the call sites (OkHttp's defaults: 10 s, no call limit). */
    class Builder {
        private val interceptors = ArrayList<Interceptor>()
        private var cache: Cache? = null
        internal var connectMs = 10_000L
        internal var readMs = 10_000L
        internal var callMs = 0L
        internal var follow = true

        private fun ms(t: Long, unit: Any?): Long = (unit as? jcompat.util.concurrent.TimeUnit)?.toMillis(t) ?: t

        fun connectTimeout(timeout: Long, unit: Any?): Builder = apply { connectMs = ms(timeout, unit) }
        fun readTimeout(timeout: Long, unit: Any?): Builder = apply { readMs = ms(timeout, unit) }
        fun writeTimeout(timeout: Long, unit: Any?): Builder = this
        fun callTimeout(timeout: Long, unit: Any?): Builder = apply { callMs = ms(timeout, unit) }
        fun pingInterval(interval: Long, unit: Any?): Builder = this
        fun addInterceptor(interceptor: Interceptor): Builder = apply { interceptors.add(interceptor) }
        fun addNetworkInterceptor(interceptor: Interceptor): Builder = apply { interceptors.add(interceptor) }
        fun certificatePinner(certificatePinner: CertificatePinner): Builder = this
        fun cache(cache: Cache?): Builder = apply { this.cache = cache }
        fun followRedirects(followRedirects: Boolean): Builder = apply { follow = followRedirects }
        fun followSslRedirects(followProtocolRedirects: Boolean): Builder = this
        fun retryOnConnectionFailure(retryOnConnectionFailure: Boolean): Builder = this
        fun dispatcher(dispatcher: Dispatcher): Builder = this
        fun build(): OkHttpClient = OkHttpClient(interceptors.toList(), cache, connectMs, readMs, callMs, follow)
    }
}
