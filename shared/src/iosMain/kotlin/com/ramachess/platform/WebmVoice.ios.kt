// NEVER COMPILED on the Windows laptop - written by hand, to be checked on the Mac runner.
//
// iOS port: bot voices are WebM/Opus, which AVAudioPlayer cannot open. platformSoundLoad turns them
// into something it can play:
//  1. WAV  - the Opus packets (WebmOpus.demux, pure Kotlin) decoded by Apple's own Opus decoder
//            (AVAudioConverter, iOS 11+) in Swift: iosApp/iosApp/OpusDecoder.swift, handed to
//            [IosOpusBridge] at start-up by iOSApp.swift (same pattern as IosEngineBridge);
//  2. CAF  - the same packets re-wrapped undecoded in Apple's Core Audio Format (format 'opus'),
//            tried when no decoder is registered or the WAV will not open.
// A few recent results are kept so a voice line asked for again is not decoded again.
@file:OptIn(ExperimentalForeignApi::class)

package com.ramachess.platform

import kotlinx.cinterop.ExperimentalForeignApi
import platform.Foundation.NSData
import kotlin.concurrent.Volatile

/** What the Swift side implements (OpusDecoder.swift). */
interface IosOpusDecoder {
    /**
     * [packets] = every Opus packet back to back; [sizes] = each packet's byte length as a little-endian
     * Int32. Returns 48 kHz 16-bit little-endian interleaved PCM of all packets (pre-skip NOT removed),
     * or null when it cannot decode.
     */
    fun decode(packets: NSData, sizes: NSData, channels: Int, framesPerPacket: Int): NSData?
}

object IosOpusBridge {
    /** Set once by the Swift app. Null = only the CAF re-wrap is tried. */
    @Volatile
    var decoder: IosOpusDecoder? = null
}

private const val CACHE_MAX = 8
private val voiceCacheLock = Any()
private val voiceCache = LinkedHashMap<Long, List<ByteArray>>()

/** Files AVAudioPlayer may open for this WebM, best first (WAV, then CAF); empty when it is not Opus. */
internal fun webmPlayableCandidates(data: ByteArray): List<ByteArray> {
    val key = (data.size.toLong() shl 32) xor (data.contentHashCode().toLong() and 0xFFFFFFFFL)
    val hit = platformSynchronized(voiceCacheLock) { voiceCache[key] }
    if (hit != null) return hit

    val track = WebmOpus.demux(data) ?: return emptyList()
    val out = ArrayList<ByteArray>(2)
    val decoder = IosOpusBridge.decoder
    if (decoder != null && track.channels in 1..2) {
        try {
            val (packets, sizes) = WebmOpus.packedPackets(track)
            val pcm = decoder.decode(packets.toNSData(), sizes.toNSData(), track.channels, track.typicalPacketSamples)
            if (pcm != null) {
                val bytes = pcm.toByteArray()
                if (bytes.isNotEmpty()) out += WebmOpus.wavFromDecoded(track, bytes)
            }
        } catch (e: Throwable) {
            // fall through to the CAF re-wrap
        }
    }
    out += WebmOpus.toCaf(track)

    platformSynchronized(voiceCacheLock) {
        voiceCache[key] = out
        while (voiceCache.size > CACHE_MAX) {
            val first = voiceCache.keys.iterator().next()
            voiceCache.remove(first)
        }
    }
    return out
}
