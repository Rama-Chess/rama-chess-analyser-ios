// Look-alikes of the Android notification classes. No-ops: nothing is ever posted to the system
// tray in this version (the in-app popups do not go through here).
// TODO(iOS): route NotificationManagerCompat.notify to UNUserNotificationCenter.
package android.app

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.net.Uri

class NotificationChannel(val id: String, val name: CharSequence, val importance: Int) {
    var description: String? = null
    var lockscreenVisibility: Int = 0

    fun setSound(sound: Uri?, audioAttributes: AudioAttributes?) {}
    fun enableVibration(vibration: Boolean) {}
    fun enableLights(lights: Boolean) {}
    fun setShowBadge(showBadge: Boolean) {}
}

class Notification internal constructor()

class NotificationManager private constructor() {
    private val channels = HashMap<String, NotificationChannel>()

    fun getNotificationChannel(channelId: String): NotificationChannel? = channels[channelId]
    fun createNotificationChannel(channel: NotificationChannel) { channels[channel.id] = channel }
    fun deleteNotificationChannel(channelId: String) { channels.remove(channelId) }
    fun notify(id: Int, notification: Notification) {}
    fun notify(tag: String?, id: Int, notification: Notification) {}
    fun cancel(id: Int) {}
    fun cancel(tag: String?, id: Int) {}
    fun cancelAll() {}
    fun areNotificationsEnabled(): Boolean = false

    companion object {
        const val IMPORTANCE_NONE = 0
        const val IMPORTANCE_MIN = 1
        const val IMPORTANCE_LOW = 2
        const val IMPORTANCE_DEFAULT = 3
        const val IMPORTANCE_HIGH = 4
        internal val instance = NotificationManager()
    }
}

class PendingIntent private constructor(val intent: Intent) {
    companion object {
        const val FLAG_ONE_SHOT = 1 shl 30
        const val FLAG_NO_CREATE = 1 shl 29
        const val FLAG_CANCEL_CURRENT = 1 shl 28
        const val FLAG_UPDATE_CURRENT = 1 shl 27
        const val FLAG_IMMUTABLE = 1 shl 26
        const val FLAG_MUTABLE = 1 shl 25

        fun getActivity(context: Context, requestCode: Int, intent: Intent, flags: Int): PendingIntent = PendingIntent(intent)
        fun getBroadcast(context: Context, requestCode: Int, intent: Intent, flags: Int): PendingIntent = PendingIntent(intent)
    }
}
