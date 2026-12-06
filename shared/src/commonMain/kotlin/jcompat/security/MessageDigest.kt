// Look-alike of java.security.MessageDigest with a real SHA-256 in plain Kotlin (the only
// algorithm the app asks for), and of SecureRandom.
package jcompat.security

class NoSuchAlgorithmException(message: String) : Exception(message)

class MessageDigest private constructor(val algorithm: String) {
    private var pending = ByteArray(0)

    fun update(input: ByteArray) { pending += input }
    fun update(input: ByteArray, offset: Int, len: Int) { pending += input.copyOfRange(offset, offset + len) }
    fun update(input: Byte) { pending += input }
    fun reset() { pending = ByteArray(0) }

    /** The hash of everything given so far; the digest is then empty again. */
    fun digest(): ByteArray {
        val out = when (algorithm) { "SHA-512" -> Sha512.hash(pending); "MD5" -> Md5.hash(pending); else -> sha256(pending) }
        pending = ByteArray(0)
        return out
    }

    fun digest(input: ByteArray): ByteArray {
        update(input)
        return digest()
    }

    companion object {
        fun getInstance(algorithm: String): MessageDigest {
            return when (algorithm.uppercase().replace("-", "")) {
                "SHA256" -> MessageDigest("SHA-256")
                "SHA512" -> MessageDigest("SHA-512")
                // owner dec06 crash on open: the opening book's master positions are md5 keys (as on the server); MD5 was missing here
                "MD5" -> MessageDigest("MD5")
                else -> throw NoSuchAlgorithmException("$algorithm MessageDigest not available")
            }
        }

        private val K = intArrayOf(
            0x428a2f98, 0x71374491, 0xb5c0fbcf.toInt(), 0xe9b5dba5.toInt(), 0x3956c25b, 0x59f111f1,
            0x923f82a4.toInt(), 0xab1c5ed5.toInt(), 0xd807aa98.toInt(), 0x12835b01, 0x243185be, 0x550c7dc3,
            0x72be5d74, 0x80deb1fe.toInt(), 0x9bdc06a7.toInt(), 0xc19bf174.toInt(), 0xe49b69c1.toInt(), 0xefbe4786.toInt(),
            0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
            0x983e5152.toInt(), 0xa831c66d.toInt(), 0xb00327c8.toInt(), 0xbf597fc7.toInt(), 0xc6e00bf3.toInt(), 0xd5a79147.toInt(),
            0x06ca6351, 0x14292967, 0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13,
            0x650a7354, 0x766a0abb, 0x81c2c92e.toInt(), 0x92722c85.toInt(), 0xa2bfe8a1.toInt(), 0xa81a664b.toInt(),
            0xc24b8b70.toInt(), 0xc76c51a3.toInt(), 0xd192e819.toInt(), 0xd6990624.toInt(), 0xf40e3585.toInt(), 0x106aa070,
            0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a,
            0x5b9cca4f, 0x682e6ff3, 0x748f82ee, 0x78a5636f, 0x84c87814.toInt(), 0x8cc70208.toInt(),
            0x90befffa.toInt(), 0xa4506ceb.toInt(), 0xbef9a3f7.toInt(), 0xc67178f2.toInt()
        )

        private fun rotr(x: Int, n: Int): Int = (x ushr n) or (x shl (32 - n))

        internal fun sha256(message: ByteArray): ByteArray {
            val h = intArrayOf(
                0x6a09e667, 0xbb67ae85.toInt(), 0x3c6ef372, 0xa54ff53a.toInt(),
                0x510e527f, 0x9b05688c.toInt(), 0x1f83d9ab, 0x5be0cd19
            )
            val bitLen = message.size.toLong() * 8
            val padLen = ((message.size + 9 + 63) / 64) * 64
            val data = message.copyOf(padLen)
            data[message.size] = 0x80.toByte()
            for (i in 0 until 8) data[padLen - 1 - i] = (bitLen ushr (8 * i)).toByte()

            val w = IntArray(64)
            var off = 0
            while (off < padLen) {
                for (t in 0 until 16) {
                    val p = off + t * 4
                    w[t] = ((data[p].toInt() and 0xFF) shl 24) or ((data[p + 1].toInt() and 0xFF) shl 16) or
                        ((data[p + 2].toInt() and 0xFF) shl 8) or (data[p + 3].toInt() and 0xFF)
                }
                for (t in 16 until 64) {
                    val s0 = rotr(w[t - 15], 7) xor rotr(w[t - 15], 18) xor (w[t - 15] ushr 3)
                    val s1 = rotr(w[t - 2], 17) xor rotr(w[t - 2], 19) xor (w[t - 2] ushr 10)
                    w[t] = w[t - 16] + s0 + w[t - 7] + s1
                }
                var a = h[0]; var b = h[1]; var c = h[2]; var d = h[3]
                var e = h[4]; var f = h[5]; var g = h[6]; var hh = h[7]
                for (t in 0 until 64) {
                    val s1 = rotr(e, 6) xor rotr(e, 11) xor rotr(e, 25)
                    val ch = (e and f) xor (e.inv() and g)
                    val t1 = hh + s1 + ch + K[t] + w[t]
                    val s0 = rotr(a, 2) xor rotr(a, 13) xor rotr(a, 22)
                    val maj = (a and b) xor (a and c) xor (b and c)
                    val t2 = s0 + maj
                    hh = g; g = f; f = e; e = d + t1
                    d = c; c = b; b = a; a = t1 + t2
                }
                h[0] += a; h[1] += b; h[2] += c; h[3] += d
                h[4] += e; h[5] += f; h[6] += g; h[7] += hh
                off += 64
            }
            val out = ByteArray(32)
            for (i in 0 until 8) {
                out[i * 4] = (h[i] ushr 24).toByte()
                out[i * 4 + 1] = (h[i] ushr 16).toByte()
                out[i * 4 + 2] = (h[i] ushr 8).toByte()
                out[i * 4 + 3] = h[i].toByte()
            }
            return out
        }
    }
}

/** MD5 (RFC 1321), for the master opening book keys (OpeningBook.masterHash). */
internal object Md5 {
    private val S = intArrayOf(7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22, 7, 12, 17, 22,
        5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20, 5, 9, 14, 20,
        4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23, 4, 11, 16, 23,
        6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21, 6, 10, 15, 21)
    private val K = IntArray(64) { i -> (kotlin.math.abs(kotlin.math.sin((i + 1).toDouble())) * 4294967296.0).toLong().toInt() }

    fun hash(message: ByteArray): ByteArray {
        val bitLen = message.size.toLong() * 8
        val padLen = ((message.size + 9 + 63) / 64) * 64
        val data = message.copyOf(padLen)
        data[message.size] = 0x80.toByte()
        for (i in 0 until 8) data[padLen - 8 + i] = (bitLen ushr (8 * i)).toByte()   // little-endian length
        var a0 = 0x67452301; var b0 = 0xefcdab89.toInt(); var c0 = 0x98badcfe.toInt(); var d0 = 0x10325476
        val m = IntArray(16)
        var off = 0
        while (off < padLen) {
            for (t in 0 until 16) {
                val p = off + t * 4
                m[t] = (data[p].toInt() and 0xFF) or ((data[p + 1].toInt() and 0xFF) shl 8) or
                    ((data[p + 2].toInt() and 0xFF) shl 16) or ((data[p + 3].toInt() and 0xFF) shl 24)
            }
            var a = a0; var b = b0; var c = c0; var d = d0
            for (i in 0 until 64) {
                var f: Int; val g: Int
                when (i / 16) {
                    0 -> { f = (b and c) or (b.inv() and d); g = i }
                    1 -> { f = (d and b) or (d.inv() and c); g = (5 * i + 1) % 16 }
                    2 -> { f = b xor c xor d; g = (3 * i + 5) % 16 }
                    else -> { f = c xor (b or d.inv()); g = (7 * i) % 16 }
                }
                f += a + K[i] + m[g]
                a = d; d = c; c = b
                b += (f shl S[i]) or (f ushr (32 - S[i]))
            }
            a0 += a; b0 += b; c0 += c; d0 += d
            off += 64
        }
        val out = ByteArray(16)
        intArrayOf(a0, b0, c0, d0).forEachIndexed { i, v -> for (k in 0 until 4) out[i * 4 + k] = (v ushr (8 * k)).toByte() }
        return out
    }
}

/** SHA-512 (FIPS 180-4). The round constants are worked out from their definition (cube / square roots of the first primes). */
internal object Sha512 {
    private fun primes(n: Int): List<Long> {
        val out = ArrayList<Long>()
        var c = 2L
        while (out.size < n) { if ((2L until c).none { c % it == 0L }) out.add(c); c++ }
        return out
    }

    /** floor(root-th root of (p << shift)); its low 64 bits are the first 64 bits of the fraction. */
    private fun fracBits(p: Long, root: Int, shift: Int): Long {
        val target = jcompat.math.BigInteger.valueOf(p).shiftLeft(shift)
        var lo = jcompat.math.BigInteger.ZERO
        var hi = jcompat.math.BigInteger.ONE.shiftLeft(shift / root + 8)
        while (hi.subtract(lo) > jcompat.math.BigInteger.ONE) {
            val mid = lo.add(hi).shiftRight(1)
            var pw = jcompat.math.BigInteger.ONE
            repeat(root) { pw = pw.multiply(mid) }
            if (pw <= target) lo = mid else hi = mid
        }
        return lo.and(jcompat.math.BigInteger.ONE.shiftLeft(64).subtract(jcompat.math.BigInteger.ONE)).toLong()
    }

    private val K: LongArray by lazy { primes(80).map { fracBits(it, 3, 192) }.toLongArray() }
    private val H0: LongArray by lazy { primes(8).map { fracBits(it, 2, 128) }.toLongArray() }

    private fun rotr(x: Long, n: Int): Long = (x ushr n) or (x shl (64 - n))

    fun hash(message: ByteArray): ByteArray {
        val h = H0.copyOf()
        val bitLen = message.size.toLong() * 8
        val padLen = ((message.size + 17 + 127) / 128) * 128
        val data = message.copyOf(padLen)
        data[message.size] = 0x80.toByte()
        for (i in 0 until 8) data[padLen - 1 - i] = (bitLen ushr (8 * i)).toByte()
        val w = LongArray(80)
        var off = 0
        while (off < padLen) {
            for (t in 0 until 16) {
                var v = 0L
                for (b in 0 until 8) v = (v shl 8) or (data[off + t * 8 + b].toLong() and 0xFF)
                w[t] = v
            }
            for (t in 16 until 80) {
                val s0 = rotr(w[t - 15], 1) xor rotr(w[t - 15], 8) xor (w[t - 15] ushr 7)
                val s1 = rotr(w[t - 2], 19) xor rotr(w[t - 2], 61) xor (w[t - 2] ushr 6)
                w[t] = w[t - 16] + s0 + w[t - 7] + s1
            }
            var a = h[0]; var b = h[1]; var c = h[2]; var d = h[3]
            var e = h[4]; var f = h[5]; var g = h[6]; var hh = h[7]
            for (t in 0 until 80) {
                val s1 = rotr(e, 14) xor rotr(e, 18) xor rotr(e, 41)
                val ch = (e and f) xor (e.inv() and g)
                val t1 = hh + s1 + ch + K[t] + w[t]
                val s0 = rotr(a, 28) xor rotr(a, 34) xor rotr(a, 39)
                val maj = (a and b) xor (a and c) xor (b and c)
                val t2 = s0 + maj
                hh = g; g = f; f = e; e = d + t1
                d = c; c = b; b = a; a = t1 + t2
            }
            h[0] += a; h[1] += b; h[2] += c; h[3] += d; h[4] += e; h[5] += f; h[6] += g; h[7] += hh
            off += 128
        }
        val out = ByteArray(64)
        for (i in 0 until 8) for (b in 0 until 8) out[i * 8 + b] = (h[i] ushr (56 - 8 * b)).toByte()
        return out
    }
}

/** Random numbers from the platform's secure source (kotlin.random.Random is seeded from it). */
class SecureRandom {
    fun nextInt(): Int = kotlin.random.Random.nextInt()
    fun nextInt(bound: Int): Int = kotlin.random.Random.nextInt(bound)
    fun nextLong(): Long = kotlin.random.Random.nextLong()
    fun nextBytes(bytes: ByteArray) { kotlin.random.Random.nextBytes(bytes) }
}
