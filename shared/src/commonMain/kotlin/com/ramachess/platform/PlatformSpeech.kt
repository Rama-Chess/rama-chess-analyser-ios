package com.ramachess.platform

/** True when the phone has a speech recognizer for its language. */
expect fun platformSpeechAvailable(): Boolean

/**
 * Starts listening (asks for the microphone and speech permissions the first time). [onText] gets the words so far,
 * [onLevel] the loudness 0..1, then exactly one of [onFinal] / [onError]. Calls arrive on the main thread.
 */
expect fun platformSpeechStart(
    languageTag: String?,
    onText: (String) -> Unit,
    onLevel: (Float) -> Unit,
    onFinal: (String) -> Unit,
    onError: (String) -> Unit,
)

/** Stop listening and give the final text. */
expect fun platformSpeechStop()

/** Stop listening, no result. */
expect fun platformSpeechCancel()
