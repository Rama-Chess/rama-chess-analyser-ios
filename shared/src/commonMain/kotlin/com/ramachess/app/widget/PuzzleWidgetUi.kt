package com.ramachess.app.widget

import android.content.Context

/**
 * iOS port: there is no home-screen widget yet (the Android one is in
 * parked-android/.../widget/PuzzleWidget.kt). These are the two calls the rest of the app makes.
 */
object PuzzleWidgetUi {
    fun onAccountChanged(context: Context) {}

    fun draw(context: Context) {}
}
