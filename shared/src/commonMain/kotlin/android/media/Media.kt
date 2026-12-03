// Look-alikes of android.media.SoundPool / MediaPlayer / AudioAttributes. They are thin shells
// over the platform sound functions in com.ramachess.platform (AVAudioPlayer on iOS; desktop is
// silent).
package android.media

import android.content.Context
import android.content.res.AssetFileDescriptor
import com.google.android.gms.tasks.MainPoster
import com.ramachess.app.ResTable
import jcompat.io.IOException
import com.ramachess.platform.platformReadFile
import com.ramachess.platform.platformReadResource
import com.ramachess.platform.platformSoundIsPlaying
import com.ramachess.platform.platformSoundLoad
import com.ramachess.platform.platformSoundPlay
import com.ramachess.platform.platformSoundRelease
import com.ramachess.platform.platformSoundStop

class AudioAttributes private constructor() {
    class Builder {
        fun setUsage(usage: Int): Builder = this
        fun setContentType(contentType: Int): Builder = this
        fun build(): AudioAttributes = AudioAttributes()
    }

    companion object {
        const val USAGE_MEDIA = 1
        const val USAGE_NOTIFICATION = 5
        const val USAGE_ASSISTANCE_SONIFICATION = 13
        const val USAGE_GAME = 14
        const val CONTENT_TYPE_SPEECH = 1
        const val CONTENT_TYPE_MUSIC = 2
        const val CONTENT_TYPE_SONIFICATION = 4
    }
}

object RingtoneManager {
    const val TYPE_RINGTONE = 1
    const val TYPE_NOTIFICATION = 2
    const val TYPE_ALARM = 4

    /** There is no system ringtone to point at here. */
    fun getDefaultUri(type: Int): android.net.Uri? = null
}

class SoundPool private constructor() {
    /** Loads the res/raw sound with that R.raw id. Returns the sound id, 0 when it cannot play. */
    fun load(context: Context, resId: Int, priority: Int): Int {
        val path = ResTable.rawPath(resId) ?: return 0
        val bytes = platformReadResource(path) ?: return 0
        return platformSoundLoad(bytes, path.substringAfterLast('.', ""))
    }

    /** Returns a non-zero stream id when the sound was started. */
    fun play(soundID: Int, leftVolume: Float, rightVolume: Float, priority: Int, loop: Int, rate: Float): Int {
        if (soundID == 0) return 0
        platformSoundPlay(soundID, maxOf(leftVolume, rightVolume), null)
        return soundID
    }

    fun stop(streamID: Int) = platformSoundStop(streamID)
    fun unload(soundID: Int): Boolean { platformSoundRelease(soundID); return true }
    fun release() {}
    fun autoPause() {}
    fun autoResume() {}

    class Builder {
        fun setMaxStreams(maxStreams: Int): Builder = this
        fun setAudioAttributes(attributes: AudioAttributes?): Builder = this
        fun build(): SoundPool = SoundPool()
    }
}

class MediaPlayer {
    private var data: ByteArray? = null
    private var extension: String = ""
    private var handle = 0
    private var onCompletion: ((MediaPlayer) -> Unit)? = null
    private var onError: ((MediaPlayer, Int, Int) -> Boolean)? = null
    private var volume = 1f

    /** A file on disk. */
    fun setDataSource(path: String) {
        data = platformReadFile(path) ?: throw IOException("cannot read $path")
        extension = path.substringAfterLast('.', "")
    }

    /** An asset opened with AssetManager.openFd: `setDataSource(fd.fileDescriptor, fd.startOffset, fd.length)`. */
    fun setDataSource(fd: AssetFileDescriptor, offset: Long, length: Long) {
        data = fd.bytes
        extension = fd.path.substringAfterLast('.', "")
    }

    fun setAudioAttributes(attributes: AudioAttributes?) {}
    fun setOnCompletionListener(listener: ((MediaPlayer) -> Unit)?) { onCompletion = listener }
    fun setOnErrorListener(listener: ((MediaPlayer, Int, Int) -> Boolean)?) { onError = listener }
    private var onPrepared: ((MediaPlayer) -> Unit)? = null
    fun setOnPreparedListener(listener: ((MediaPlayer) -> Unit)?) { onPrepared = listener }

    /** A clip held in memory (Android: a MediaDataSource); [ext] says what it is ("webm", "mp3"). */
    fun setDataSource(bytes: ByteArray, ext: String) { data = bytes; extension = ext }
    fun setVolume(leftVolume: Float, rightVolume: Float) { volume = maxOf(leftVolume, rightVolume) }

    /** Throws when the clip cannot be played here, as Android's prepare() does for a bad file. */
    fun prepare() {
        val bytes = data ?: throw IllegalStateException("no data source")
        handle = platformSoundLoad(bytes, extension)
        if (handle == 0) throw IOException("cannot play this sound on this platform")
    }

    /** Android prepares in the background, then calls the prepared listener; here it is quick, so: now, then the listener. */
    fun prepareAsync() {
        try { prepare() } catch (e: Exception) { if (onError?.invoke(this, 1, 0) != true) release(); return }
        onPrepared?.invoke(this)
    }

    private var seekMs = 0
    var isLooping: Boolean = false
        set(v) { field = v; if (handle != 0) com.ramachess.platform.platformSoundSetLooping(handle, v) }

    fun start() {
        if (handle == 0) return
        val done = onCompletion
        platformSoundPlay(handle, volume) { MainPoster.post { done?.invoke(this) } }
        com.ramachess.platform.platformSoundSetLooping(handle, isLooping)
        if (seekMs > 0) com.ramachess.platform.platformSoundSeek(handle, seekMs)
    }

    fun seekTo(ms: Int) { seekMs = ms.coerceAtLeast(0); if (handle != 0 && isPlaying) com.ramachess.platform.platformSoundSeek(handle, seekMs) }
    val currentPosition: Int get() = if (handle != 0 && isPlaying) com.ramachess.platform.platformSoundPositionMs(handle) else seekMs
    val duration: Int get() = if (handle != 0) com.ramachess.platform.platformSoundDurationMs(handle) else -1

    val isPlaying: Boolean get() = handle != 0 && platformSoundIsPlaying(handle)

    fun stop() { if (handle != 0) platformSoundStop(handle) }
    fun pause() { if (handle != 0) { seekMs = currentPosition; platformSoundStop(handle) } }
    fun reset() { release() }

    fun release() {
        if (handle != 0) platformSoundRelease(handle)
        handle = 0
        data = null
    }
}

/** Look-alike: photos are not decoded on iOS yet (see android.graphics.Bitmap), so no turn is ever reported. */
class ExifInterface(stream: jcompat.io.InputStream?) {
    constructor(path: String) : this(null)
    fun getAttributeInt(tag: String, defaultValue: Int): Int = defaultValue

    companion object {
        const val TAG_ORIENTATION = "Orientation"
        const val ORIENTATION_NORMAL = 1
        const val ORIENTATION_ROTATE_180 = 3
        const val ORIENTATION_ROTATE_90 = 6
        const val ORIENTATION_ROTATE_270 = 8
    }
}
