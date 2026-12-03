package com.ramachess.platform

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight

/** The package of the generated Compose resources class (see compose.resources {} in build.gradle.kts). */
const val RES_PACKAGE = "com.ramachess.app.res"

/**
 * Reads one bundled Compose resource, synchronously. [path] is relative to composeResources/,
 * e.g. "files/openings.json", "font/poppins_bold.ttf". Null when it is not there.
 *   desktop: from the classpath (works under ./gradlew :shared:run and in the packaged app)
 *   iOS:     from the app bundle, under compose-resources/
 */
expect fun platformReadResource(path: String): ByteArray?

/** One of the Android app's assets ("pieces/cburnett/wK.svg", "openings.json", "i18n/hi.json"...). */
fun platformReadAsset(path: String): ByteArray? = platformReadResource("files/" + path.trimStart('/'))

/** Opens a web link outside the app. Returns false when nothing could open it. */
expect fun platformOpenUrl(url: String): Boolean

/** Hands text to the system share sheet (iOS) / copies it to the clipboard (desktop). */
expect fun platformShareText(text: String, subject: String?): Boolean

/** Opens [url] in the in-app browser (iOS: Safari view); [onClose] runs when the user closes it. False = not possible. */
expect fun platformOpenInAppBrowser(url: String, onClose: () -> Unit): Boolean

/** The share sheet with a picture file and (optional) text together. */
expect fun platformShareFile(path: String, text: String?, subject: String?): Boolean

expect fun platformSetClipboardText(text: String)

/** A font made from the bytes of a bundled .ttf, without needing a @Composable. */
expect fun platformFont(identity: String, data: ByteArray, weight: FontWeight, style: FontStyle): Font

/** Total RAM of the device in bytes (0 when unknown). */
expect fun platformTotalMemoryBytes(): Long

/** Number of processor cores. */
expect fun platformCpuCount(): Int

// ── Sound ─────────────────────────────────────────────────────────────────────────────────────
// A tiny handle-based audio player; android.media.SoundPool / MediaPlayer stand-ins sit on top.

/**
 * Prepares a sound from bytes ([extension] is "mp3", "webm"...). Returns a handle > 0, or 0 when
 * this platform cannot play it.
 */
expect fun platformSoundLoad(data: ByteArray, extension: String): Int

/** Starts the sound. [onDone] is called once when it has finished (or at once if it cannot play). */
expect fun platformSoundPlay(handle: Int, volume: Float, onDone: (() -> Unit)?)

expect fun platformSoundStop(handle: Int)

expect fun platformSoundIsPlaying(handle: Int): Boolean

expect fun platformSoundRelease(handle: Int)

expect fun platformSoundSeek(handle: Int, ms: Int)
expect fun platformSoundPositionMs(handle: Int): Int
expect fun platformSoundDurationMs(handle: Int): Int
expect fun platformSoundSetLooping(handle: Int, loop: Boolean)

/**
 * Rama Chess Analyser Pro: the biggest hash the device can hold safely. iOS kills an app that takes too much memory
 * (about half the RAM on most iPhones), so the engines get a quarter of the RAM, at most 2 GB on a phone.
 * A computer with 16 GB or more (the desktop test build) gets a quarter of its RAM with no cap.
 */
fun platformMaxHashMb(): Int {
    val totalMb = (platformTotalMemoryBytes() / (1024L * 1024L)).coerceAtLeast(1024L)
    val quarter = (totalMb / 4).toInt()
    val pow2 = quarter.coerceAtLeast(256).takeHighestOneBit()
    return if (totalMb >= 16384) pow2 else pow2.coerceAtMost(2048)   // phones have at most 12 GB
}
