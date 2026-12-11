// NEVER COMPILED on the Windows laptop - written by hand, to be checked on the Mac runner.
@file:OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)

package com.ramachess.platform

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayback
import platform.AVFAudio.AVAudioSessionCategoryOptionMixWithOthers
import platform.AVFAudio.AVAudioSessionModeDefault
import platform.AVFAudio.AVAudioSessionInterruptionNotification
import platform.AVFAudio.AVAudioSessionRouteChangeNotification
import platform.AVFAudio.AVAudioSessionMediaServicesWereResetNotification
import platform.AVFAudio.AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation
import platform.AVFAudio.setActive
import platform.AVFAudio.AVAudioPlayerDelegateProtocol
// Star imports on purpose (see PlatformBase.ios.kt): members and category extensions both resolve.
import platform.Foundation.*
import platform.UIKit.*
import platform.darwin.NSObject

actual fun platformReadResource(path: String): ByteArray? {
    // Compose Multiplatform copies commonMain/composeResources into the app bundle as
    // <bundle>/compose-resources/composeResources/<package>/...
    val root = NSBundle.mainBundle.resourcePath ?: return null
    val full = "$root/compose-resources/composeResources/$RES_PACKAGE/$path"
    val data = NSData.dataWithContentsOfFile(full) ?: return null
    return data.toByteArray()
}

actual fun platformOpenUrl(url: String): Boolean {
    val nsUrl = NSURL.URLWithString(url) ?: return false
    UIApplication.sharedApplication.openURL(nsUrl, options = emptyMap<Any?, Any>(), completionHandler = null)
    return true
}

actual fun platformShareFile(path: String, text: String?, subject: String?): Boolean {
    val root = UIApplication.sharedApplication.keyWindow?.rootViewController ?: return false
    val items = listOfNotNull<Any>(NSURL.fileURLWithPath(path), text)
    val sheet = UIActivityViewController(activityItems = items, applicationActivities = null)
    sheet.popoverPresentationController?.sourceView = root.view   // the iPad needs an anchor
    root.presentViewController(sheet, animated = true, completion = null)
    return true
}

private var safariDelegate: Any? = null

actual fun platformOpenInAppBrowser(url: String, onClose: () -> Unit): Boolean {
    val nsUrl = NSURL.URLWithString(url) ?: return false
    var top = UIApplication.sharedApplication.keyWindow?.rootViewController ?: return false
    while (top.presentedViewController != null) top = top.presentedViewController!!
    val safari = platform.SafariServices.SFSafariViewController(uRL = nsUrl)
    val d = object : NSObject(), platform.SafariServices.SFSafariViewControllerDelegateProtocol {
        override fun safariViewControllerDidFinish(controller: platform.SafariServices.SFSafariViewController) {
            safariDelegate = null
            onClose()
        }
    }
    safariDelegate = d
    safari.delegate = d
    top.presentViewController(safari, animated = true, completion = null)
    return true
}

actual fun platformShareText(text: String, subject: String?): Boolean {
    val root = UIApplication.sharedApplication.keyWindow?.rootViewController ?: return false
    val sheet = UIActivityViewController(activityItems = listOf(text), applicationActivities = null)
    sheet.popoverPresentationController?.sourceView = root.view   // the iPad needs an anchor
    root.presentViewController(sheet, animated = true, completion = null)
    return true
}

actual fun platformSetClipboardText(text: String) {
    UIPasteboard.generalPasteboard.string = text
}

actual fun platformFont(identity: String, data: ByteArray, weight: FontWeight, style: FontStyle): Font =
    androidx.compose.ui.text.platform.Font(identity, data, weight, style)

actual fun platformTotalMemoryBytes(): Long = NSProcessInfo.processInfo.physicalMemory.toLong()

actual fun platformCpuCount(): Int = NSProcessInfo.processInfo.activeProcessorCount.toInt()

// ── Sound: AVAudioPlayer ──────────────────────────────────────────────────────────────────────
// AVAudioPlayer plays the mp3 effects. iOS port: the bot voices are .webm (Opus), which AVAudioPlayer
// cannot open - WebmVoice.ios.kt turns them into WAV (Apple's Opus decoder) or CAF first.

private class DoneDelegate(val onDone: () -> Unit) : NSObject(), AVAudioPlayerDelegateProtocol {
    override fun audioPlayerDidFinishPlaying(player: AVAudioPlayer, successfully: Boolean) {
        onDone()
    }
}

private class SoundSlot(val player: AVAudioPlayer) {
    var delegate: DoneDelegate? = null   // kept so the delegate is not collected while playing

    // Kept by hand rather than asking the player, so no Objective-C getter name has to be guessed.
    @kotlin.concurrent.Volatile
    var playing: Boolean = false
}

// owner dec11 "why sound is not coming": with no audio-session category iOS uses SoloAmbient, which the
// silent switch mutes, and voice input leaves PlayAndRecord/Measurement (quiet earpiece). Move sounds play
// as Playback (mixed with the user's music), every time before a sound if something else changed it.
// owner dec11 (2) "move sound is not coming in review": an interruption (screen recording start, a call, Siri,
// another app's audio) DEACTIVATES the session while its category stays Playback, so the check above never
// re-activated it and every later sound stayed silent. Now: re-activate after any interruption / return to the
// app, and if a player still refuses to start, activate + prepare + try once more.
@kotlin.concurrent.Volatile private var sessionReady = false
private var sessionObservers: List<Any>? = null

private fun watchSession() {
    if (sessionObservers != null) return
    val c = NSNotificationCenter.defaultCenter
    val q = NSOperationQueue.mainQueue
    sessionObservers = listOf(
        c.addObserverForName(AVAudioSessionInterruptionNotification, `object` = null, queue = q) { _ -> sessionReady = false },
        c.addObserverForName(AVAudioSessionRouteChangeNotification, `object` = null, queue = q) { _ -> sessionReady = false },
        c.addObserverForName(AVAudioSessionMediaServicesWereResetNotification, `object` = null, queue = q) { _ -> sessionReady = false },
        c.addObserverForName(UIApplicationDidBecomeActiveNotification, `object` = null, queue = q) { _ -> sessionReady = false },
    )
}

private fun ensurePlaybackSession(force: Boolean = false) {
    runCatching {
        watchSession()
        val s = AVAudioSession.sharedInstance()
        if (s.category != AVAudioSessionCategoryPlayback) {
            s.setCategory(AVAudioSessionCategoryPlayback, mode = AVAudioSessionModeDefault,
                options = AVAudioSessionCategoryOptionMixWithOthers, error = null)
            sessionReady = false
        }
        if (force || !sessionReady) {
            sessionReady = s.setActive(true, withOptions = 0uL, error = null)
        }
    }
}

private val sounds = HashMap<Int, SoundSlot>()
private var nextSound = 1
private val soundsLock = Any()

private fun slotOf(handle: Int): SoundSlot? = platformSynchronized(soundsLock) { sounds[handle] }

actual fun platformSoundLoad(data: ByteArray, extension: String): Int {
    if (data.isEmpty()) return 0
    // iOS port: a WebM voice becomes a WAV (decoded) or CAF (re-wrapped) first; the first that opens wins.
    val candidates = if (extension == "webm" || WebmOpus.isWebm(data)) webmPlayableCandidates(data) else listOf(data)
    var player: AVAudioPlayer? = null
    for (bytes in candidates) {
        val p: AVAudioPlayer? = try {
            AVAudioPlayer(data = bytes.toNSData(), error = null)
        } catch (e: Throwable) {
            null
        }
        if (p != null && p.prepareToPlay()) { player = p; break }
    }
    val ready: AVAudioPlayer = player ?: return 0
    return platformSynchronized(soundsLock) {
        val handle = nextSound++
        sounds[handle] = SoundSlot(ready)
        handle
    }
}

actual fun platformSoundPlay(handle: Int, volume: Float, onDone: (() -> Unit)?) {
    ensurePlaybackSession()
    val slot = slotOf(handle)
    if (slot == null) {
        onDone?.invoke()
        return
    }
    slot.player.volume = volume
    slot.player.currentTime = 0.0
    val d = DoneDelegate {
        slot.playing = false
        onDone?.invoke()
    }
    slot.delegate = d
    slot.player.delegate = d
    slot.playing = true
    if (!slot.player.play()) {
        // session was taken away under us: bring it back and try once more
        ensurePlaybackSession(force = true)
        slot.player.prepareToPlay()
        if (!slot.player.play()) slot.playing = false
    }
}

actual fun platformSoundStop(handle: Int) {
    val slot = slotOf(handle) ?: return
    slot.playing = false
    slot.player.stop()
}

actual fun platformSoundIsPlaying(handle: Int): Boolean = slotOf(handle)?.playing == true

actual fun platformSoundSeek(handle: Int, ms: Int) { slotOf(handle)?.player?.currentTime = ms / 1000.0 }
actual fun platformSoundPositionMs(handle: Int): Int = ((slotOf(handle)?.player?.currentTime ?: 0.0) * 1000).toInt()
actual fun platformSoundDurationMs(handle: Int): Int = ((slotOf(handle)?.player?.duration ?: 0.0) * 1000).toInt()
actual fun platformSoundSetLooping(handle: Int, loop: Boolean) { slotOf(handle)?.player?.numberOfLoops = if (loop) -1L else 0L }

actual fun platformSoundRelease(handle: Int) {
    val slot = platformSynchronized(soundsLock) { sounds.remove(handle) } ?: return
    slot.playing = false
    slot.player.stop()
}
