// Look-alike of android.provider.Settings.Secure. There is no ANDROID_ID here: null, which the
// app already handles as "no device id".
package android.provider

import android.content.ContentResolver

class Settings private constructor() {
    object Secure {
        const val ANDROID_ID = "android_id"
        fun getString(resolver: ContentResolver?, name: String): String? = null
    }

    object Global {
        fun getFloat(resolver: ContentResolver?, name: String, def: Float): Float = def
        fun getInt(resolver: ContentResolver?, name: String, def: Int): Int = def
    }

    companion object {
        const val ACTION_APP_NOTIFICATION_SETTINGS = "android.settings.APP_NOTIFICATION_SETTINGS"
        const val ACTION_APPLICATION_DETAILS_SETTINGS = "android.settings.APPLICATION_DETAILS_SETTINGS"
        const val EXTRA_APP_PACKAGE = "android.provider.extra.APP_PACKAGE"
    }
}
