package com.ramachess.app

/**
 * Look-alike of the Android generated BuildConfig. Keep VERSION_CODE / VERSION_NAME in step with
 * ramachess-android/app/build.gradle.kts.
 */
object BuildConfig {
    const val APPLICATION_ID = "com.ramachess.app"
    const val BUILD_TYPE = "release"
    // DEBUG is a C macro in Xcode debug builds; give the exported Objective-C property another name.
    @OptIn(kotlin.experimental.ExperimentalObjCName::class)
    @kotlin.native.ObjCName("isDebugBuild")
    val DEBUG: Boolean = false
    const val VERSION_CODE = 29
    const val VERSION_NAME = "1.2.4"

    /** The obfuscated Groq key. Empty = no key in this build, so the direct AI route stays off (offline first). */
    const val GROQ_K = ""

    /** The language catalogues are bundled (composeResources/files/i18n). */
    val SHIP_LANGUAGES: Boolean = true
}
