package com.ramachess.platform

actual fun platformSpeechAvailable(): Boolean = false

actual fun platformSpeechStart(
    languageTag: String?,
    onText: (String) -> Unit,
    onLevel: (Float) -> Unit,
    onFinal: (String) -> Unit,
    onError: (String) -> Unit,
) = onError("Voice input is not available on this computer.")

actual fun platformSpeechStop() {}
actual fun platformSpeechCancel() {}
