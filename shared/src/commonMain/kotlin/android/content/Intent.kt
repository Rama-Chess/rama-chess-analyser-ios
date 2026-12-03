// Look-alike of android.content.Intent: a plain bag of action / data / extras. What happens with
// it is decided in Context.startActivity.
package android.content

import android.content.pm.PackageManager
import android.net.Uri

class ComponentName(val packageName: String, val className: String)

class Intent() {
    var action: String? = null
    var data: Uri? = null
    var type: String? = null
    var `package`: String? = null
    var flags: Int = 0
    private val extras = LinkedHashMap<String, Any?>()

    /** Set by [createChooser]: the Intent the chooser wraps. */
    internal var chooserTarget: Intent? = null

    constructor(action: String?) : this() {
        this.action = action
    }

    constructor(action: String?, uri: Uri?) : this() {
        this.action = action
        this.data = uri
    }

    constructor(other: Intent) : this() {
        action = other.action
        data = other.data
        type = other.type
        `package` = other.`package`
        flags = other.flags
        extras.putAll(other.extras)
    }

    /** `Intent(context, SomeActivity::class.java)`: there is only one screen host here. */
    constructor(context: Context?, cls: Any?) : this()

    fun setAction(action: String?): Intent = apply { this.action = action }
    fun setData(data: Uri?): Intent = apply { this.data = data }
    fun setType(type: String?): Intent = apply { this.type = type }
    fun setDataAndType(data: Uri?, type: String?): Intent = apply { this.data = data; this.type = type }
    fun setPackage(packageName: String?): Intent = apply { this.`package` = packageName }
    fun addFlags(flags: Int): Intent = apply { this.flags = this.flags or flags }
    fun setFlags(flags: Int): Intent = apply { this.flags = flags }
    fun addCategory(category: String): Intent = this

    fun putExtra(name: String, value: String?): Intent = apply { extras[name] = value }
    fun putExtra(name: String, value: CharSequence?): Intent = apply { extras[name] = value?.toString() }
    fun putExtra(name: String, value: Int): Intent = apply { extras[name] = value }
    fun putExtra(name: String, value: Long): Intent = apply { extras[name] = value }
    fun putExtra(name: String, value: Boolean): Intent = apply { extras[name] = value }
    fun putExtra(name: String, value: Uri?): Intent = apply { extras[name] = value }
    fun putExtra(name: String, value: Array<String>?): Intent = apply { extras[name] = value }

    fun getStringExtra(name: String): String? = extras[name] as? String
    fun getUriExtra(name: String): Uri? = extras[name] as? Uri
    var clipData: ClipData? = null
    fun getIntExtra(name: String, defaultValue: Int): Int = extras[name] as? Int ?: defaultValue
    fun getLongExtra(name: String, defaultValue: Long): Long = extras[name] as? Long ?: defaultValue
    fun getBooleanExtra(name: String, defaultValue: Boolean): Boolean = extras[name] as? Boolean ?: defaultValue
    fun hasExtra(name: String): Boolean = extras.containsKey(name)
    fun removeExtra(name: String) { extras.remove(name) }

    /** Non-null only for what [Context.startActivity] can really open: a plain web link. */
    fun resolveActivity(pm: PackageManager): ComponentName? {
        val url = data?.toString() ?: return null
        val web = url.startsWith("http://") || url.startsWith("https://")
        return if (action == ACTION_VIEW && web && `package` == null) ComponentName("browser", "browser") else null
    }

    override fun toString(): String = "Intent { act=$action dat=$data pkg=$`package` }"

    companion object {
        const val ACTION_VIEW = "android.intent.action.VIEW"
        const val ACTION_SEND = "android.intent.action.SEND"
        const val ACTION_SENDTO = "android.intent.action.SENDTO"
        const val ACTION_MAIN = "android.intent.action.MAIN"
        const val ACTION_GET_CONTENT = "android.intent.action.GET_CONTENT"
        const val ACTION_OPEN_DOCUMENT = "android.intent.action.OPEN_DOCUMENT"
        const val ACTION_CREATE_DOCUMENT = "android.intent.action.CREATE_DOCUMENT"
        const val EXTRA_TEXT = "android.intent.extra.TEXT"
        const val EXTRA_SUBJECT = "android.intent.extra.SUBJECT"
        const val EXTRA_TITLE = "android.intent.extra.TITLE"
        const val EXTRA_STREAM = "android.intent.extra.STREAM"
        const val EXTRA_EMAIL = "android.intent.extra.EMAIL"
        const val CATEGORY_OPENABLE = "android.intent.category.OPENABLE"
        const val CATEGORY_BROWSABLE = "android.intent.category.BROWSABLE"
        const val FLAG_ACTIVITY_NEW_TASK = 0x10000000
        const val FLAG_ACTIVITY_CLEAR_TOP = 0x04000000
        const val FLAG_ACTIVITY_CLEAR_TASK = 0x00008000
        const val FLAG_ACTIVITY_SINGLE_TOP = 0x20000000
        const val FLAG_GRANT_READ_URI_PERMISSION = 0x00000001
        const val FLAG_GRANT_WRITE_URI_PERMISSION = 0x00000002

        fun createChooser(target: Intent, title: CharSequence?): Intent =
            Intent(target).also { it.chooserTarget = target }
    }
}
