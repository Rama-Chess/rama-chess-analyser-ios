package com.ramachess.platform

import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpRequestTimeoutException
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.timeout
import io.ktor.client.request.headers
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.readRawBytes
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.request.prepareRequest
import io.ktor.utils.io.readUTF8Line
import io.ktor.utils.io.readAvailable
import io.ktor.http.ContentType
import io.ktor.http.HttpMethod
import io.ktor.http.HttpHeaders
import io.ktor.http.content.ByteArrayContent
import jcompat.io.IOException
import jcompat.lang.synchronized
import jcompat.net.SocketTimeoutException
import kotlinx.coroutines.runBlocking

/**
 * The one real HTTP path of the iOS port. The OkHttp look-alike (okhttp3.Call) and the
 * java.net look-alike (jcompat.net.HttpURLConnection) both end here. Ktor picks the platform's
 * engine by itself: CIO on the desktop, Apple's URLSession (Darwin) on the iPhone.
 *
 * Errors come out as the java.io types the Android code already catches: a time-out as
 * SocketTimeoutException, everything else (no network, DNS, TLS) as IOException.
 */
object NetCore {
    class Raw(
        val code: Int,
        val message: String,
        val headers: List<Pair<String, String>>,
        val body: ByteArray,
    )

    private data class Key(val connectMs: Long, val readMs: Long, val follow: Boolean)
    private val clients = HashMap<Key, HttpClient>()

    /** One client per time-out / redirect setting (OkHttp builds a client per setting too). */
    private fun client(k: Key): HttpClient = synchronized(clients) {
        clients.getOrPut(k) {
            HttpClient {
                expectSuccess = false              // a 404 is an answer, not an exception (as OkHttp)
                followRedirects = k.follow
                install(HttpTimeout)
            }
        }
    }

    /** Headers Ktor sets itself from the body; giving them by hand throws in Ktor. */
    private val BODY_HEADERS = setOf(HttpHeaders.ContentType.lowercase(), HttpHeaders.ContentLength.lowercase())

    suspend fun send(
        method: String,
        url: String,
        headers: List<Pair<String, String>>,
        body: ByteArray?,
        contentType: String?,
        connectMs: Long = 10_000,
        readMs: Long = 10_000,
        callMs: Long = 0,
        follow: Boolean = true,
    ): Raw {
        try {
            val resp = client(Key(connectMs, readMs, follow)).request(url) {
                this.method = HttpMethod.parse(method.uppercase())
                headers {
                    for ((n, v) in headers) if (n.lowercase() !in BODY_HEADERS) append(n, v)
                }
                if (body != null) {
                    val ct = (contentType ?: headers.lastOrNull { it.first.equals("Content-Type", true) }?.second)
                        ?.let { runCatching { ContentType.parse(it) }.getOrNull() } ?: ContentType.Application.OctetStream
                    setBody(ByteArrayContent(body, ct))
                }
                timeout {
                    if (connectMs > 0) connectTimeoutMillis = connectMs
                    if (readMs > 0) socketTimeoutMillis = readMs
                    if (callMs > 0) requestTimeoutMillis = callMs
                }
            }
            val bytes = resp.readRawBytes()
            val hs = ArrayList<Pair<String, String>>()
            resp.headers.entries().forEach { (n, vs) -> vs.forEach { hs.add(n to it) } }
            return Raw(resp.status.value, resp.status.description, hs, bytes)
        } catch (e: HttpRequestTimeoutException) {
            throw SocketTimeoutException(e.message ?: "timeout")
        } catch (e: IOException) {
            throw e
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // Ktor's own time-outs (connect / socket) have their own types per engine: name-check them.
            val n = e::class.simpleName.orEmpty()
            if ("Timeout" in n) throw SocketTimeoutException(e.message ?: "timeout")
            throw IOException(e.message ?: n.ifEmpty { "network error" })
        }
    }

    /**
     * A long-lived GET that hands over the answer line by line (Server-Sent Events). Returns the HTTP
     * status; [onLine] gets every line until the server closes, [isActive] turns false, or the
     * connection is idle for [idleMs]. Errors come out like [send]'s.
     */
    suspend fun streamLines(
        url: String,
        headers: List<Pair<String, String>>,
        idleMs: Long = 90_000,
        onStatus: (Int) -> Unit = {},
        onLine: (String) -> Unit,
    ): Int {
        try {
            var status = 0
            client(Key(15_000, idleMs, true)).prepareRequest(url) {
                this.method = HttpMethod.Get
                headers { for ((n, v) in headers) append(n, v) }
                timeout { connectTimeoutMillis = 15_000; socketTimeoutMillis = idleMs; requestTimeoutMillis = HttpTimeoutConfigInfinite }
            }.execute { resp ->
                status = resp.status.value
                onStatus(status)
                if (status !in 200..299) return@execute
                val ch = resp.bodyAsChannel()
                while (true) {
                    val line = ch.readUTF8Line() ?: break
                    onLine(line)
                }
            }
            return status
        } catch (e: HttpRequestTimeoutException) {
            throw SocketTimeoutException(e.message ?: "timeout")
        } catch (e: IOException) {
            throw e
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val n = e::class.simpleName.orEmpty()
            if ("Timeout" in n) throw SocketTimeoutException(e.message ?: "timeout")
            throw IOException(e.message ?: n.ifEmpty { "network error" })
        }
    }

    /**
     * owner dec05 "download shows 0% for long": [send] reads the WHOLE answer into memory first (an engine brain is
     * 20-150 MB), so the progress stayed at 0 % until the end and a slow line timed out with nothing saved. This GET
     * hands the body over piece by piece: [onHead] gets the status + headers (false = do not read the body),
     * [onBytes] every piece as it arrives (false = stop). Only the socket idle time is limited, not the whole call.
     */
    fun downloadBlocking(
        url: String,
        headers: List<Pair<String, String>>,
        idleMs: Long,
        onHead: (Int, (String) -> String?) -> Boolean,
        onBytes: (ByteArray, Int) -> Boolean,
    ): Unit = runBlocking {
        try {
            client(Key(20_000, idleMs, true)).prepareRequest(url) {
                this.method = HttpMethod.Get
                headers { for ((n, v) in headers) append(n, v) }
                timeout { connectTimeoutMillis = 20_000; socketTimeoutMillis = idleMs; requestTimeoutMillis = HttpTimeoutConfigInfinite }
            }.execute { resp ->
                if (!onHead(resp.status.value) { resp.headers[it] }) return@execute
                val ch = resp.bodyAsChannel()
                val buf = ByteArray(1 shl 16)
                while (true) {
                    val n = ch.readAvailable(buf, 0, buf.size)
                    if (n < 0) break
                    if (n > 0 && !onBytes(buf, n)) break
                }
            }
        } catch (e: HttpRequestTimeoutException) {
            throw SocketTimeoutException(e.message ?: "timeout")
        } catch (e: IOException) {
            throw e
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            val n = e::class.simpleName.orEmpty()
            if ("Timeout" in n) throw SocketTimeoutException(e.message ?: "timeout")
            throw IOException(e.message ?: n.ifEmpty { "network error" })
        }
    }

    private val HttpTimeoutConfigInfinite: Long = Long.MAX_VALUE

    /** The blocking form, for the Android-style calls (OkHttp execute(), URLConnection). Never call on the main thread. */
    fun sendBlocking(
        method: String,
        url: String,
        headers: List<Pair<String, String>>,
        body: ByteArray?,
        contentType: String?,
        connectMs: Long = 10_000,
        readMs: Long = 10_000,
        callMs: Long = 0,
        follow: Boolean = true,
    ): Raw = runBlocking { send(method, url, headers, body, contentType, connectMs, readMs, callMs, follow) }
}
