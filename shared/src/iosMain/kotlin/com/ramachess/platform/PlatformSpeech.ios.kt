@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.ramachess.platform

import kotlinx.cinterop.get
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryOptionDuckOthers
import platform.AVFAudio.AVAudioSessionCategoryPlayAndRecord
import platform.AVFAudio.AVAudioSessionModeMeasurement
import platform.AVFAudio.AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation
import platform.AVFAudio.setActive
import platform.Foundation.NSLocale
import platform.Speech.SFSpeechAudioBufferRecognitionRequest
import platform.Speech.SFSpeechRecognitionTask
import platform.Speech.SFSpeechRecognizer
import platform.Speech.SFSpeechRecognizerAuthorizationStatus
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import kotlin.math.sqrt

private var engine: AVAudioEngine? = null
private var request: SFSpeechAudioBufferRecognitionRequest? = null
private var task: SFSpeechRecognitionTask? = null
private var finished = true
private var lastText = ""
private var finalCb: ((String) -> Unit)? = null

private fun main(block: () -> Unit) = dispatch_async(dispatch_get_main_queue()) { block() }

actual fun platformSpeechAvailable(): Boolean = SFSpeechRecognizer().available

private fun teardown() {
    engine?.let { e ->
        e.inputNode.removeTapOnBus(0uL)
        e.stop()
    }
    engine = null
    request?.endAudio()
    request = null
    task = null
    runCatching { AVAudioSession.sharedInstance().setActive(false, withOptions = AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation, error = null) }
}

private fun finish(text: String?, error: String?, onError: (String) -> Unit) {
    if (finished) return
    finished = true
    val cb = finalCb
    finalCb = null
    teardown()
    main { if (text != null) cb?.invoke(text) else onError(error ?: "Voice input stopped.") }
}

actual fun platformSpeechStart(
    languageTag: String?,
    onText: (String) -> Unit,
    onLevel: (Float) -> Unit,
    onFinal: (String) -> Unit,
    onError: (String) -> Unit,
) {
    platformSpeechCancel()
    SFSpeechRecognizer.requestAuthorization { status ->
        main {
            if (status != SFSpeechRecognizerAuthorizationStatus.SFSpeechRecognizerAuthorizationStatusAuthorized) {
                onError("Allow Speech Recognition for Rama Chess in Settings to talk to the coach.")
                return@main
            }
            AVAudioSession.sharedInstance().requestRecordPermission { micOk ->
                main {
                    if (!micOk) onError("Allow the microphone for Rama Chess in Settings to talk to the coach.")
                    else begin(languageTag, onText, onLevel, onFinal, onError)
                }
            }
        }
    }
}

private fun begin(
    languageTag: String?,
    onText: (String) -> Unit,
    onLevel: (Float) -> Unit,
    onFinal: (String) -> Unit,
    onError: (String) -> Unit,
) {
    val recognizer = (languageTag?.let { SFSpeechRecognizer(locale = NSLocale(localeIdentifier = it)) } ?: SFSpeechRecognizer())
    if (recognizer == null || !recognizer.available) { onError("Voice input is not available for this language."); return }
    val session = AVAudioSession.sharedInstance()
    session.setCategory(AVAudioSessionCategoryPlayAndRecord, mode = AVAudioSessionModeMeasurement,
        options = AVAudioSessionCategoryOptionDuckOthers, error = null)
    session.setActive(true, withOptions = AVAudioSessionSetActiveOptionNotifyOthersOnDeactivation, error = null)

    val req = SFSpeechAudioBufferRecognitionRequest()
    req.shouldReportPartialResults = true
    val eng = AVAudioEngine()
    val input = eng.inputNode
    val format = input.outputFormatForBus(0uL)
    input.installTapOnBus(0uL, bufferSize = 1024u, format = format) { buffer, _ ->
        if (buffer == null) return@installTapOnBus
        req.appendAudioPCMBuffer(buffer)
        // loudness for the mic animation: RMS of the first channel
        val data = buffer.floatChannelData?.get(0)
        val n = buffer.frameLength.toInt()
        if (data != null && n > 0) {
            var sum = 0.0
            for (i in 0 until n) { val v = data[i].toDouble(); sum += v * v }
            val level = (sqrt(sum / n) * 8).coerceIn(0.0, 1.0).toFloat()
            main { onLevel(level) }
        }
    }
    eng.prepare()
    if (!eng.startAndReturnError(null)) { input.removeTapOnBus(0uL); onError("The microphone could not start."); return }
    engine = eng
    request = req
    finished = false
    lastText = ""
    finalCb = onFinal
    task = recognizer.recognitionTaskWithRequest(req) { result, error ->
        if (result != null) {
            val text = result.bestTranscription.formattedString
            lastText = text
            main { onText(text) }
            if (result.final) finish(text, null, onError)
        } else if (error != null) {
            // a pause with words already heard ends like a normal stop
            if (lastText.isNotBlank()) finish(lastText, null, onError) else finish(null, "I didn't catch that. Try again.", onError)
        }
    }
}

actual fun platformSpeechStop() {
    if (finished) return
    request?.endAudio()   // the recognizer then sends its final result
    engine?.let { it.inputNode.removeTapOnBus(0uL); it.stop() }
}

actual fun platformSpeechCancel() {
    finalCb = null
    finished = true
    task?.cancel()
    teardown()
}
