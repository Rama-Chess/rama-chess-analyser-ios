// Look-alike of java.math.BigInteger: the operations the app's Ed25519 check uses (sign + magnitude, base 2^32 limbs).
// Written for correctness over speed; one signature check is a few thousand operations on 256..512-bit numbers.
package jcompat.math

class BigInteger private constructor(private val sign: Int, private val mag: IntArray) : Comparable<BigInteger> {

    /** Decimal text, optional leading '-'. */
    constructor(text: String) : this(parseSign(text), parseMag(text))

    /** [signum] and a big-endian magnitude, as Java's BigInteger(int, byte[]). */
    constructor(signum: Int, magnitude: ByteArray) : this(if (isZero(fromBytes(magnitude))) 0 else signum, fromBytes(magnitude))

    fun signum(): Int = sign
    fun negate(): BigInteger = make(-sign, mag)

    fun add(o: BigInteger): BigInteger = when {
        o.sign == 0 -> this
        sign == 0 -> o
        sign == o.sign -> make(sign, magAdd(mag, o.mag))
        else -> {
            val c = magCompare(mag, o.mag)
            when {
                c == 0 -> ZERO
                c > 0 -> make(sign, magSub(mag, o.mag))
                else -> make(o.sign, magSub(o.mag, mag))
            }
        }
    }

    fun subtract(o: BigInteger): BigInteger = add(o.negate())

    fun multiply(o: BigInteger): BigInteger = if (sign == 0 || o.sign == 0) ZERO else make(sign * o.sign, magMul(mag, o.mag))

    /** Always 0 <= result < m, as Java. */
    fun mod(m: BigInteger): BigInteger {
        require(m.sign > 0) { "modulus not positive" }
        val r = make(1, magMod(mag, m.mag))
        return if (sign < 0 && r.sign != 0) m.subtract(r) else r
    }

    fun modPow(exponent: BigInteger, m: BigInteger): BigInteger {
        require(exponent.sign >= 0) { "negative exponent" }
        var result = ONE.mod(m)
        var base = mod(m)
        val bits = exponent.bitLength()
        for (i in 0 until bits) {
            if (exponent.testBit(i)) result = result.multiply(base).mod(m)
            base = base.multiply(base).mod(m)
        }
        return result
    }

    fun shiftLeft(n: Int): BigInteger = if (sign == 0) ZERO else make(sign, magShl(mag, n))
    fun shiftRight(n: Int): BigInteger {
        require(sign >= 0) { "shiftRight of a negative number is not needed here" }
        return make(sign, magShr(mag, n))
    }

    fun testBit(n: Int): Boolean {
        require(sign >= 0) { "testBit of a negative number is not needed here" }
        val limb = n ushr 5
        return limb < mag.size && (mag[limb] ushr (n and 31)) and 1 != 0
    }

    fun and(o: BigInteger): BigInteger {
        require(sign >= 0 && o.sign >= 0) { "and of negative numbers is not needed here" }
        val n = minOf(mag.size, o.mag.size)
        return make(1, IntArray(n) { mag[it] and o.mag[it] })
    }

    fun bitLength(): Int = if (mag.isEmpty()) 0 else (mag.size - 1) * 32 + (32 - mag.last().countLeadingZeroBits())

    override fun compareTo(other: BigInteger): Int = when {
        sign != other.sign -> sign.compareTo(other.sign)
        else -> sign * magCompare(mag, other.mag)
    }

    override fun equals(other: Any?): Boolean = other is BigInteger && compareTo(other) == 0
    override fun hashCode(): Int = mag.contentHashCode() * 31 + sign

    override fun toString(): String {
        if (sign == 0) return "0"
        var m = mag.copyOf()
        val digits = StringBuilder()
        while (!isZero(m)) {
            var rem = 0L
            for (i in m.indices.reversed()) {
                val cur = (rem shl 32) or (m[i].toLong() and MASK)
                m[i] = (cur / 10).toInt()
                rem = cur % 10
            }
            digits.append(rem)
            m = trim(m)
        }
        if (sign < 0) digits.append('-')
        return digits.reverse().toString()
    }

    fun toInt(): Int = if (mag.isEmpty()) 0 else mag[0] * sign
    fun toLong(): Long {
        val lo = if (mag.isNotEmpty()) mag[0].toLong() and MASK else 0L
        val hi = if (mag.size > 1) mag[1].toLong() and MASK else 0L
        return ((hi shl 32) or lo) * sign
    }

    companion object {
        private const val MASK = 0xFFFFFFFFL
        val ZERO = BigInteger(0, IntArray(0))
        val ONE = valueOf(1)
        val TWO = valueOf(2)
        val TEN = valueOf(10)

        fun valueOf(v: Long): BigInteger {
            if (v == 0L) return ZERO
            val a = if (v < 0) -v else v
            return make(if (v < 0) -1 else 1, intArrayOf(a.toInt(), (a ushr 32).toInt()))
        }

        private fun make(sign: Int, mag: IntArray): BigInteger {
            val t = trim(mag)
            return if (t.isEmpty()) BigInteger(0, t) else BigInteger(sign, t)
        }

        private fun trim(a: IntArray): IntArray {
            var n = a.size
            while (n > 0 && a[n - 1] == 0) n--
            return if (n == a.size) a else a.copyOf(n)
        }

        private fun isZero(a: IntArray) = a.all { it == 0 }

        private fun parseSign(t: String): Int {
            val neg = t.startsWith("-")
            return if (parseMag(t).isEmpty()) 0 else if (neg) -1 else 1
        }

        private fun parseMag(t: String): IntArray {
            var m = IntArray(0)
            for (ch in t.removePrefix("-").removePrefix("+")) {
                require(ch in '0'..'9') { "not a number: $t" }
                m = magAddSmall(magMulSmall(m, 10), ch - '0')
            }
            return trim(m)
        }

        private fun fromBytes(b: ByteArray): IntArray {
            val n = (b.size + 3) / 4
            val out = IntArray(n)
            for (i in b.indices) {
                val fromEnd = b.size - 1 - i
                out[fromEnd / 4] = out[fromEnd / 4] or ((b[i].toInt() and 0xFF) shl (8 * (fromEnd % 4)))
            }
            return trim(out)
        }

        private fun magCompare(a: IntArray, b: IntArray): Int {
            if (a.size != b.size) return a.size.compareTo(b.size)
            for (i in a.indices.reversed()) {
                val x = a[i].toLong() and MASK; val y = b[i].toLong() and MASK
                if (x != y) return x.compareTo(y)
            }
            return 0
        }

        private fun magAdd(a: IntArray, b: IntArray): IntArray {
            val n = maxOf(a.size, b.size)
            val out = IntArray(n + 1)
            var carry = 0L
            for (i in 0 until n) {
                val s = (if (i < a.size) a[i].toLong() and MASK else 0L) + (if (i < b.size) b[i].toLong() and MASK else 0L) + carry
                out[i] = s.toInt(); carry = s ushr 32
            }
            out[n] = carry.toInt()
            return trim(out)
        }

        /** a - b, a >= b. */
        private fun magSub(a: IntArray, b: IntArray): IntArray {
            val out = IntArray(a.size)
            var borrow = 0L
            for (i in a.indices) {
                var d = (a[i].toLong() and MASK) - (if (i < b.size) b[i].toLong() and MASK else 0L) - borrow
                if (d < 0) { d += 1L shl 32; borrow = 1 } else borrow = 0
                out[i] = d.toInt()
            }
            return trim(out)
        }

        private fun magMul(a: IntArray, b: IntArray): IntArray {
            val out = IntArray(a.size + b.size)
            for (i in a.indices) {
                var carry = 0L
                val x = a[i].toLong() and MASK
                for (j in b.indices) {
                    val t = x * (b[j].toLong() and MASK) + (out[i + j].toLong() and MASK) + carry
                    out[i + j] = t.toInt(); carry = t ushr 32
                }
                var k = i + b.size
                while (carry != 0L) {
                    val t = (out[k].toLong() and MASK) + carry
                    out[k] = t.toInt(); carry = t ushr 32; k++
                }
            }
            return trim(out)
        }

        private fun magMulSmall(a: IntArray, f: Int): IntArray {
            val out = IntArray(a.size + 1)
            var carry = 0L
            for (i in a.indices) { val t = (a[i].toLong() and MASK) * f + carry; out[i] = t.toInt(); carry = t ushr 32 }
            out[a.size] = carry.toInt()
            return trim(out)
        }

        private fun magAddSmall(a: IntArray, v: Int): IntArray = magAdd(a, intArrayOf(v))

        private fun magShl(a: IntArray, n: Int): IntArray {
            val limbs = n ushr 5; val bits = n and 31
            val out = IntArray(a.size + limbs + 1)
            for (i in a.indices) {
                val v = a[i].toLong() and MASK
                val shifted = v shl bits
                out[i + limbs] = out[i + limbs] or shifted.toInt()
                out[i + limbs + 1] = out[i + limbs + 1] or (shifted ushr 32).toInt()
            }
            return trim(out)
        }

        private fun magShr(a: IntArray, n: Int): IntArray {
            val limbs = n ushr 5; val bits = n and 31
            if (limbs >= a.size) return IntArray(0)
            val out = IntArray(a.size - limbs)
            for (i in out.indices) {
                val lo = (a[i + limbs].toLong() and MASK) ushr bits
                val hi = if (bits != 0 && i + limbs + 1 < a.size) (a[i + limbs + 1].toLong() and MASK) shl (32 - bits) else 0L
                out[i] = (lo or hi).toInt()
            }
            return trim(out)
        }

        /** a mod m by binary long division (a, m >= 0, m > 0). */
        private fun magMod(a: IntArray, m: IntArray): IntArray {
            if (magCompare(a, m) < 0) return a
            var r = IntArray(0)
            val bits = if (a.isEmpty()) 0 else (a.size - 1) * 32 + (32 - a.last().countLeadingZeroBits())
            for (i in bits - 1 downTo 0) {
                r = magShl(r, 1)
                if ((a[i ushr 5] ushr (i and 31)) and 1 != 0) r = if (r.isEmpty()) intArrayOf(1) else r.also { it[0] = it[0] or 1 }
                if (magCompare(r, m) >= 0) r = magSub(r, m)
            }
            return r
        }
    }
}
