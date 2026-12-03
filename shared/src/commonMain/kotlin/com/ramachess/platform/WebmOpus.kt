// iOS port: the bot voices are WebM (Matroska) files with Opus audio, which AVAudioPlayer cannot open.
// This file is pure Kotlin (no platform code) so it is checked on the desktop (RAMACHESS_WEBMCHECK=1):
//  - [WebmOpus.demux]  pulls the Opus track out of a .webm: OpusHead (channels, pre-skip) + every packet;
//  - [WebmOpus.toWav]  wraps decoded 16-bit PCM as a .wav (AVAudioPlayer plays that);
//  - [WebmOpus.toCaf]  re-wraps the Opus packets, undecoded, as a .caf (Apple's own Opus container,
//                       iOS 11+) - the fallback when no decoder is registered.
// The decoding itself is iOS-only (iosMain WebmVoice.ios.kt -> Swift OpusDecoder.swift, Apple's decoder).
package com.ramachess.platform

/** The Opus track of a WebM file. [packets] are raw Opus packets in play order. */
class OpusTrack(
    val channels: Int,
    /** Samples (at 48 kHz) to drop from the start of the decoded audio (OpusHead pre-skip). */
    val preSkip: Int,
    /** The rate of the original recording (information only; Opus always decodes at 48 kHz). */
    val inputSampleRate: Int,
    val packets: List<ByteArray>,
    /** Samples (at 48 kHz) to drop from the end (Matroska DiscardPadding of the last block). */
    val endTrim: Int = 0,
) {
    /** Samples at 48 kHz in each packet, read from its TOC byte. */
    val packetSamples: IntArray = IntArray(packets.size) { WebmOpus.opusPacketSamples(packets[it]) }

    /** All samples at 48 kHz before the pre-skip is dropped. */
    val totalSamples: Long get() = packetSamples.fold(0L) { a, b -> a + b }

    /** The most common packet length in samples (960 = 20 ms). */
    val typicalPacketSamples: Int get() =
        packetSamples.toList().groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: 960

    val isConstantPacketSize: Boolean get() = packetSamples.all { it == packetSamples.firstOrNull() }

    /** Samples that are really heard: pre-skip and end trim removed. */
    val validSamples: Long get() = maxOf(0L, totalSamples - preSkip - endTrim)

    /** Play length in seconds (pre-skip and end trim removed). */
    val durationSeconds: Double get() = validSamples / 48000.0
}

object WebmOpus {
    // Matroska / EBML element ids (with their length-marker bits, as written in the file)
    private const val ID_EBML = 0x1A45DFA3L
    private const val ID_SEGMENT = 0x18538067L
    private const val ID_CLUSTER = 0x1F43B675L
    private const val ID_TRACKS = 0x1654AE6BL
    private const val ID_TRACK_ENTRY = 0xAEL
    private const val ID_TRACK_NUMBER = 0xD7L
    private const val ID_CODEC_ID = 0x86L
    private const val ID_CODEC_PRIVATE = 0x63A2L
    private const val ID_AUDIO = 0xE1L
    private const val ID_CHANNELS = 0x9FL
    private const val ID_BLOCK_GROUP = 0xA0L
    private const val ID_BLOCK = 0xA1L
    private const val ID_SIMPLE_BLOCK = 0xA3L
    private const val ID_DISCARD_PADDING = 0x75A2L

    /** Master elements whose children are read in place (also when their size is "unknown", as a live recorder writes them). */
    private val ENTER = setOf(ID_SEGMENT, ID_CLUSTER, ID_TRACKS, ID_TRACK_ENTRY, ID_AUDIO, ID_BLOCK_GROUP)

    fun isWebm(data: ByteArray): Boolean =
        data.size >= 4 && (data[0].toInt() and 0xFF) == 0x1A && (data[1].toInt() and 0xFF) == 0x45 &&
            (data[2].toInt() and 0xFF) == 0xDF && (data[3].toInt() and 0xFF) == 0xA3

    private class Entry {
        var number = -1L
        var codec = ""
        var codecPrivate: ByteArray? = null
        var channels = 0
    }

    /** Returns the Opus track, or null when [data] is not a WebM with Opus audio. Never throws. */
    fun demux(data: ByteArray): OpusTrack? = try { demuxOrThrow(data) } catch (e: Exception) { null }

    private fun demuxOrThrow(data: ByteArray): OpusTrack? {
        if (!isWebm(data)) return null
        val entries = ArrayList<Entry>()
        var current: Entry? = null
        // Blocks are kept by track number until the tracks are known (Tracks comes first in practice).
        val blocks = ArrayList<Pair<Long, ByteArray>>()
        var discardNs = 0L          // DiscardPadding of the latest Opus BlockGroup (only the last one counts)
        var p = 0
        val end = data.size
        while (p < end) {
            val idLen = vintLength(data, p) ?: break
            if (idLen > 4 || p + idLen > end) break
            var id = 0L
            for (i in 0 until idLen) id = (id shl 8) or (data[p + i].toLong() and 0xFF)
            p += idLen
            val sizeLen = vintLength(data, p) ?: break
            if (sizeLen > 8 || p + sizeLen > end) break
            var size = (data[p].toLong() and 0xFF) and (0xFF shr sizeLen).toLong()
            var allOnes = size == (0xFF shr sizeLen).toLong()
            for (i in 1 until sizeLen) {
                val b = data[p + i].toLong() and 0xFF
                if (b != 0xFFL) allOnes = false
                size = (size shl 8) or b
            }
            p += sizeLen
            val unknown = allOnes
            if (id in ENTER) {
                if (id == ID_TRACK_ENTRY) { current = Entry(); entries += current }
                continue                       // read the children next
            }
            if (unknown) break                 // an unknown-size element we do not understand: stop here
            if (size < 0 || p + size > end) break   // a cut-off file: keep what was read so far
            val s = size.toInt()
            when (id) {
                ID_EBML -> {}                  // header: nothing needed
                ID_TRACK_NUMBER -> current?.number = readUInt(data, p, s)
                ID_CODEC_ID -> current?.codec = data.decodeToString(p, p + s).trimEnd('\u0000')
                ID_CODEC_PRIVATE -> current?.codecPrivate = data.copyOfRange(p, p + s)
                ID_CHANNELS -> current?.channels = readUInt(data, p, s).toInt()
                ID_SIMPLE_BLOCK, ID_BLOCK -> { readBlock(data, p, s, blocks); discardNs = 0 }
                ID_DISCARD_PADDING -> if (s in 1..8) {
                    var v = data[p].toLong()                      // signed big-endian
                    for (i in 1 until s) v = (v shl 8) or (data[p + i].toLong() and 0xFF)
                    discardNs = v
                }
            }
            p += s
        }
        val opus = entries.firstOrNull { it.codec == "A_OPUS" } ?: return null
        val head = opus.codecPrivate
        var channels = opus.channels
        var preSkip = 0
        var rate = 48000
        if (head != null && head.size >= 19 && head.decodeToString(0, 8) == "OpusHead") {
            channels = head[9].toInt() and 0xFF
            preSkip = (head[10].toInt() and 0xFF) or ((head[11].toInt() and 0xFF) shl 8)
            rate = (head[12].toInt() and 0xFF) or ((head[13].toInt() and 0xFF) shl 8) or
                ((head[14].toInt() and 0xFF) shl 16) or ((head[15].toInt() and 0xFF) shl 24)
        }
        if (channels <= 0) channels = 1
        val packets = blocks.filter { it.first == opus.number }.map { it.second }.filter { it.isNotEmpty() }
        if (packets.isEmpty()) return null
        // only a padding on the very last block is an end trim (blocks of other tracks reset it too)
        val lastIsOpus = blocks.lastOrNull()?.first == opus.number
        val endTrim = if (lastIsOpus && discardNs > 0) ((discardNs * 48000L + 500_000_000L) / 1_000_000_000L).toInt() else 0
        return OpusTrack(channels, preSkip, rate, packets, endTrim.coerceAtMost(opusPacketSamples(packets.last())))
    }

    /** Length in bytes of the EBML variable-size integer starting at [p] (1..8), null if invalid. */
    private fun vintLength(d: ByteArray, p: Int): Int? {
        if (p >= d.size) return null
        val b = d[p].toInt() and 0xFF
        if (b == 0) return null
        var len = 1
        var mask = 0x80
        while (b and mask == 0) { mask = mask shr 1; len++ }
        return len
    }

    private fun readUInt(d: ByteArray, p: Int, n: Int): Long {
        var v = 0L
        for (i in 0 until minOf(n, 8)) v = (v shl 8) or (d[p + i].toLong() and 0xFF)
        return v
    }

    /** Reads an EBML vint value at [p]: returns (value, length). */
    private fun readVint(d: ByteArray, p: Int): Pair<Long, Int> {
        val len = vintLength(d, p) ?: throw IllegalArgumentException("bad vint")
        var v = (d[p].toLong() and 0xFF) and (0xFF shr len).toLong()
        for (i in 1 until len) v = (v shl 8) or (d[p + i].toLong() and 0xFF)
        return v to len
    }

    /** A (Simple)Block: track vint, int16 timecode, flags, then one frame or a laced set of frames. */
    private fun readBlock(d: ByteArray, start: Int, size: Int, out: MutableList<Pair<Long, ByteArray>>) {
        val end = start + size
        val (track, tl) = readVint(d, start)
        var p = start + tl + 3
        if (p > end) return
        val flags = d[p - 1].toInt() and 0xFF
        when ((flags shr 1) and 3) {
            0 -> out += track to d.copyOfRange(p, end)
            else -> {
                val lacing = (flags shr 1) and 3
                val count = (d[p].toInt() and 0xFF) + 1
                p++
                val sizes = LongArray(count)
                when (lacing) {
                    1 -> for (i in 0 until count - 1) {        // Xiph lacing
                        var s = 0L
                        while (true) { val b = d[p++].toInt() and 0xFF; s += b; if (b != 255) break }
                        sizes[i] = s
                    }
                    3 -> {                                     // EBML lacing
                        val (first, l0) = readVint(d, p); p += l0
                        sizes[0] = first
                        for (i in 1 until count - 1) {
                            val (raw, l) = readVint(d, p); p += l
                            val bias = (1L shl (7 * l - 1)) - 1
                            sizes[i] = sizes[i - 1] + (raw - bias)
                        }
                    }
                    2 -> {}                                    // fixed lacing: filled below
                }
                if (lacing == 2) {
                    val each = (end - p) / count
                    for (i in 0 until count) sizes[i] = each.toLong()
                } else {
                    var used = 0L
                    for (i in 0 until count - 1) used += sizes[i]
                    sizes[count - 1] = (end - p) - used
                }
                for (i in 0 until count) {
                    val n = sizes[i].toInt()
                    if (n < 0 || p + n > end) return
                    out += track to d.copyOfRange(p, p + n)
                    p += n
                }
            }
        }
    }

    /** Samples at 48 kHz in one Opus packet (RFC 6716 section 3.1, the TOC byte). */
    fun opusPacketSamples(packet: ByteArray): Int {
        if (packet.isEmpty()) return 0
        val toc = packet[0].toInt() and 0xFF
        val config = toc shr 3
        val frame = when {
            config < 12 -> intArrayOf(480, 960, 1920, 2880)[config and 3]    // SILK 10/20/40/60 ms
            config < 16 -> intArrayOf(480, 960)[config and 1]                // Hybrid 10/20 ms
            else -> intArrayOf(120, 240, 480, 960)[config and 3]             // CELT 2.5/5/10/20 ms
        }
        val frames = when (toc and 3) {
            0 -> 1
            1, 2 -> 2
            else -> if (packet.size > 1) packet[1].toInt() and 0x3F else 0
        }
        return frame * frames
    }

    // ── containers ─────────────────────────────────────────────────────────────────────────────

    /** A .wav file around 16-bit little-endian interleaved PCM. */
    fun toWav(pcm16: ByteArray, sampleRate: Int, channels: Int): ByteArray {
        val out = ByteArray(44 + pcm16.size)
        fun s(o: Int, t: String) { for (i in t.indices) out[o + i] = t[i].code.toByte() }
        fun le32(o: Int, v: Int) { for (i in 0..3) out[o + i] = (v ushr (8 * i)).toByte() }
        fun le16(o: Int, v: Int) { out[o] = v.toByte(); out[o + 1] = (v ushr 8).toByte() }
        s(0, "RIFF"); le32(4, 36 + pcm16.size); s(8, "WAVE")
        s(12, "fmt "); le32(16, 16); le16(20, 1); le16(22, channels); le32(24, sampleRate)
        le32(28, sampleRate * channels * 2); le16(32, channels * 2); le16(34, 16)
        s(36, "data"); le32(40, pcm16.size)
        pcm16.copyInto(out, 44)
        return out
    }

    /**
     * Decoded 48 kHz PCM16 of [track] with the pre-skip dropped and the tail cut to the real length,
     * as a .wav. [decodedPcm16] is what the decoder gave for all packets, start to end.
     */
    fun wavFromDecoded(track: OpusTrack, decodedPcm16: ByteArray): ByteArray {
        val frameBytes = 2 * track.channels
        val skip = minOf(decodedPcm16.size, track.preSkip * frameBytes)
        val wanted = track.validSamples * frameBytes
        val stop = minOf(decodedPcm16.size.toLong(), skip + wanted).toInt()
        val body = if (stop > skip) decodedPcm16.copyOfRange(skip, stop) else ByteArray(0)
        return toWav(body, 48000, track.channels)
    }

    /** The Opus packets back to back, and their sizes as little-endian Int32s (what the Swift decoder takes). */
    fun packedPackets(track: OpusTrack): Pair<ByteArray, ByteArray> {
        val total = track.packets.sumOf { it.size }
        val all = ByteArray(total)
        val sizes = ByteArray(4 * track.packets.size)
        var o = 0
        track.packets.forEachIndexed { i, pk ->
            pk.copyInto(all, o); o += pk.size
            val n = pk.size
            for (k in 0..3) sizes[4 * i + k] = (n ushr (8 * k)).toByte()
        }
        return all to sizes
    }

    /**
     * The packets re-wrapped, not decoded, as a Core Audio Format file with format 'opus'
     * (desc + pakt with the pre-skip as priming frames + data).
     */
    fun toCaf(track: OpusTrack): ByteArray {
        val out = Bytes()
        val constant = track.isConstantPacketSize
        val fpp = if (constant) track.packetSamples.firstOrNull() ?: 960 else 0
        out.ascii("caff"); out.be16(1); out.be16(0)
        // desc
        out.ascii("desc"); out.be64(32)
        out.be64(48000.0.toBits()); out.ascii("opus"); out.be32(0); out.be32(0)
        out.be32(fpp); out.be32(track.channels); out.be32(0)
        // pakt
        val table = Bytes()
        track.packets.forEachIndexed { i, pk ->
            table.berVar(pk.size.toLong())
            if (!constant) table.berVar(track.packetSamples[i].toLong())
        }
        val total = track.totalSamples
        val priming = minOf(track.preSkip.toLong(), total)
        val remainder = minOf(track.endTrim.toLong(), total - priming)
        out.ascii("pakt"); out.be64(24L + table.size)
        out.be64(track.packets.size.toLong()); out.be64(total - priming - remainder)
        out.be32(priming.toInt()); out.be32(remainder.toInt())
        out.raw(table.toByteArray())
        // data
        val bytes = track.packets.sumOf { it.size }
        out.ascii("data"); out.be64(4L + bytes); out.be32(0)
        track.packets.forEach { out.raw(it) }
        return out.toByteArray()
    }

    private class Bytes {
        private var buf = ByteArray(4096)
        var size = 0; private set
        private fun room(n: Int) { if (size + n > buf.size) buf = buf.copyOf(maxOf(buf.size * 2, size + n)) }
        fun raw(b: ByteArray) { room(b.size); b.copyInto(buf, size); size += b.size }
        fun byte(v: Int) { room(1); buf[size++] = v.toByte() }
        fun ascii(t: String) = t.forEach { byte(it.code) }
        fun be16(v: Int) { byte(v ushr 8); byte(v) }
        fun be32(v: Int) { for (i in 3 downTo 0) byte(v ushr (8 * i)) }
        fun be64(v: Long) { for (i in 7 downTo 0) byte((v ushr (8 * i)).toInt()) }
        /** CAF packet-table integer: 7 bits per byte, most significant first, high bit = more follows. */
        fun berVar(v: Long) {
            var n = 1
            while (n < 10 && (v ushr (7 * n)) != 0L) n++
            for (i in n - 1 downTo 0) byte((((v ushr (7 * i)) and 0x7F) or (if (i > 0) 0x80 else 0)).toInt())
        }
        fun toByteArray(): ByteArray = buf.copyOf(size)
    }
}
