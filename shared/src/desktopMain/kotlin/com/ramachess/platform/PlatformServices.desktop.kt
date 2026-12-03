package com.ramachess.platform

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import java.awt.Desktop
import java.awt.Toolkit
import java.awt.datatransfer.StringSelection
import java.net.URI

actual fun platformReadResource(path: String): ByteArray? {
    val full = "composeResources/$RES_PACKAGE/$path"
    val loader = Thread.currentThread().contextClassLoader ?: object {}.javaClass.classLoader
    return try {
        loader.getResourceAsStream(full)?.use { it.readBytes() }
    } catch (e: Exception) {
        null
    }
}

actual fun platformOpenUrl(url: String): Boolean = try {
    if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
        Desktop.getDesktop().browse(URI(url))
        true
    } else false
} catch (e: Exception) {
    false
}

actual fun platformShareFile(path: String, text: String?, subject: String?): Boolean { println("[share] file=$path text=$text"); return true }

actual fun platformOpenInAppBrowser(url: String, onClose: () -> Unit): Boolean = false

actual fun platformShareText(text: String, subject: String?): Boolean {
    platformSetClipboardText(text)
    return true
}

actual fun platformSetClipboardText(text: String) {
    try {
        Toolkit.getDefaultToolkit().systemClipboard.setContents(StringSelection(text), null)
    } catch (e: Exception) {
        // headless: nothing to copy to
    }
}

actual fun platformFont(identity: String, data: ByteArray, weight: FontWeight, style: FontStyle): Font =
    androidx.compose.ui.text.platform.Font(identity, data, weight, style)

actual fun platformTotalMemoryBytes(): Long = try {
    val os = java.lang.management.ManagementFactory.getOperatingSystemMXBean()
    (os as? com.sun.management.OperatingSystemMXBean)?.totalMemorySize ?: 0L
} catch (e: Throwable) {
    0L
}

actual fun platformCpuCount(): Int = Runtime.getRuntime().availableProcessors()

// Desktop exists only to compile and look at the screens: it plays no sound (javax.sound cannot
// decode the app's mp3 / webm files without extra libraries).
actual fun platformSoundLoad(data: ByteArray, extension: String): Int = 0

actual fun platformSoundPlay(handle: Int, volume: Float, onDone: (() -> Unit)?) {
    onDone?.invoke()
}

actual fun platformSoundStop(handle: Int) {}

actual fun platformSoundIsPlaying(handle: Int): Boolean = false

actual fun platformSoundRelease(handle: Int) {}
actual fun platformSoundSeek(handle: Int, ms: Int) {}
actual fun platformSoundPositionMs(handle: Int): Int = 0
actual fun platformSoundDurationMs(handle: Int): Int = 0
actual fun platformSoundSetLooping(handle: Int, loop: Boolean) {}
