package com.ramachess.platform

import platform.Foundation.NSUserDefaults

actual fun platformLoadPrefs(name: String): String? =
    NSUserDefaults.standardUserDefaults.stringForKey("prefs_$name")

actual fun platformSavePrefs(name: String, json: String) {
    NSUserDefaults.standardUserDefaults.setObject(json, forKey = "prefs_$name")
}
