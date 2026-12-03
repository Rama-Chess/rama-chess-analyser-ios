// Look-alikes of the android.content.pm classes the app touches.
package android.content.pm

import android.content.Intent

class PackageInfo {
    var versionName: String? = "1.2.4"
    var versionCode: Int = 29
    var longVersionCode: Long = 29L
    var firstInstallTime: Long = 0L
    var lastUpdateTime: Long = 0L
}

class ResolveInfo

class ApplicationInfo private constructor() {
    /** No native library folder here; the engine is reached through NativeEngineProcess. */
    val nativeLibraryDir: String get() = ""
    val dataDir: String get() = ""
    val flags: Int get() = 0

    companion object {
        const val FLAG_DEBUGGABLE = 2
        internal val instance = ApplicationInfo()
    }
}

class ActivityInfo {
    companion object {
        const val SCREEN_ORIENTATION_UNSPECIFIED = -1
        const val SCREEN_ORIENTATION_LANDSCAPE = 0
        const val SCREEN_ORIENTATION_PORTRAIT = 1
        const val SCREEN_ORIENTATION_USER = 2
        const val SCREEN_ORIENTATION_SENSOR = 4
        const val SCREEN_ORIENTATION_SENSOR_LANDSCAPE = 6
        const val SCREEN_ORIENTATION_SENSOR_PORTRAIT = 7
        const val SCREEN_ORIENTATION_FULL_SENSOR = 10
        const val SCREEN_ORIENTATION_USER_LANDSCAPE = 11
        const val SCREEN_ORIENTATION_USER_PORTRAIT = 12
        const val SCREEN_ORIENTATION_FULL_USER = 13
        const val SCREEN_ORIENTATION_LOCKED = 14
    }
}

class PackageManager private constructor() {
    class NameNotFoundException(message: String = "") : Exception(message)

    fun getPackageInfo(packageName: String, flags: Int): PackageInfo {
        if (packageName != "com.ramachess.app") throw NameNotFoundException(packageName)
        return PackageInfo()
    }

    fun getInstallerPackageName(packageName: String): String? = null
    fun getLaunchIntentForPackage(packageName: String): Intent? = null
    fun hasSystemFeature(name: String): Boolean = false
    fun queryIntentActivities(intent: Intent, flags: Int): List<ResolveInfo> = emptyList()
    fun resolveActivity(intent: Intent, flags: Int): ResolveInfo? = null

    companion object {
        const val PERMISSION_GRANTED = 0
        const val PERMISSION_DENIED = -1
        const val FEATURE_CAMERA_ANY = "android.hardware.camera.any"
        internal val instance = PackageManager()
    }
}
