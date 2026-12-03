package com.ramachess.platform

/** Where one named preferences file is kept: a file on desktop, NSUserDefaults on iOS. */
expect fun platformLoadPrefs(name: String): String?

expect fun platformSavePrefs(name: String, json: String)
