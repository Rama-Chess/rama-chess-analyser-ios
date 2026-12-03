package com.ramachess.platform

import java.io.File

private fun prefsFile(name: String): File {
    val dir = File(System.getProperty("user.home"), ".ramachess-desktop/prefs")
    dir.mkdirs()
    return File(dir, "$name.json")
}

actual fun platformLoadPrefs(name: String): String? =
    prefsFile(name).takeIf { it.exists() }?.readText()

actual fun platformSavePrefs(name: String, json: String) {
    prefsFile(name).writeText(json)
}
