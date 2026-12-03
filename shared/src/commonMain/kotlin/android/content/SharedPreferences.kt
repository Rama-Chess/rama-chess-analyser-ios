// Look-alike of android.content.SharedPreferences. Values live in memory and are written through
// to the platform store (see com.ramachess.platform.PrefsStore) on apply() / commit().
package android.content

import com.ramachess.platform.platformLoadPrefs
import com.ramachess.platform.platformSavePrefs
import org.json.JSONArray
import org.json.JSONObject

interface SharedPreferences {
    val all: Map<String, *>
    fun getString(key: String, defValue: String?): String?
    fun getStringSet(key: String, defValues: Set<String>?): Set<String>?
    fun getInt(key: String, defValue: Int): Int
    fun getLong(key: String, defValue: Long): Long
    fun getFloat(key: String, defValue: Float): Float
    fun getBoolean(key: String, defValue: Boolean): Boolean
    fun contains(key: String): Boolean
    fun edit(): Editor
    fun registerOnSharedPreferenceChangeListener(listener: OnSharedPreferenceChangeListener)
    fun unregisterOnSharedPreferenceChangeListener(listener: OnSharedPreferenceChangeListener)

    fun interface OnSharedPreferenceChangeListener {
        fun onSharedPreferenceChanged(sharedPreferences: SharedPreferences, key: String?)
    }

    interface Editor {
        fun putString(key: String, value: String?): Editor
        fun putStringSet(key: String, values: Set<String>?): Editor
        fun putInt(key: String, value: Int): Editor
        fun putLong(key: String, value: Long): Editor
        fun putFloat(key: String, value: Float): Editor
        fun putBoolean(key: String, value: Boolean): Editor
        fun remove(key: String): Editor
        fun clear(): Editor
        fun commit(): Boolean
        fun apply()
    }
}

internal class StoredPreferences(private val name: String) : SharedPreferences {
    private val values = LinkedHashMap<String, Any>()
    private val listeners = ArrayList<SharedPreferences.OnSharedPreferenceChangeListener>()

    init {
        try {
            platformLoadPrefs(name)?.let { text ->
                val root = JSONObject(text)
                for (key in root.keys()) {
                    val entry = root.optJSONObject(key) ?: continue
                    val v: Any? = when (entry.optString("t")) {
                        "s" -> entry.optString("v")
                        "i" -> entry.optInt("v")
                        "l" -> entry.optLong("v")
                        "f" -> entry.optDouble("v").toFloat()
                        "b" -> entry.optBoolean("v")
                        "ss" -> entry.optJSONArray("v")?.let { a ->
                            (0 until a.length()).map { a.optString(it) }.toSet()
                        }
                        else -> null
                    }
                    if (v != null) values[key] = v
                }
            }
        } catch (e: Exception) {
            // A damaged file must never stop the app from starting; begin empty.
        }
    }

    private fun save() {
        val root = JSONObject()
        for ((key, v) in values) {
            val entry = JSONObject()
            when (v) {
                is String -> entry.put("t", "s").put("v", v)
                is Int -> entry.put("t", "i").put("v", v)
                is Long -> entry.put("t", "l").put("v", v)
                is Float -> entry.put("t", "f").put("v", v.toDouble())
                is Boolean -> entry.put("t", "b").put("v", v)
                is Set<*> -> entry.put("t", "ss").put("v", JSONArray(v.toList()))
                else -> continue
            }
            root.put(key, entry)
        }
        platformSavePrefs(name, root.toString())
    }

    override val all: Map<String, *> get() = LinkedHashMap(values)

    override fun getString(key: String, defValue: String?): String? = values[key] as? String ?: defValue

    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String, defValues: Set<String>?): Set<String>? =
        values[key] as? Set<String> ?: defValues

    override fun getInt(key: String, defValue: Int): Int = values[key] as? Int ?: defValue
    override fun getLong(key: String, defValue: Long): Long = values[key] as? Long ?: defValue
    override fun getFloat(key: String, defValue: Float): Float = values[key] as? Float ?: defValue
    override fun getBoolean(key: String, defValue: Boolean): Boolean = values[key] as? Boolean ?: defValue
    override fun contains(key: String): Boolean = values.containsKey(key)
    override fun edit(): SharedPreferences.Editor = EditorImpl()

    override fun registerOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener
    ) {
        if (listener !in listeners) listeners.add(listener)
    }

    override fun unregisterOnSharedPreferenceChangeListener(
        listener: SharedPreferences.OnSharedPreferenceChangeListener
    ) {
        listeners.remove(listener)
    }

    private inner class EditorImpl : SharedPreferences.Editor {
        private val pending = LinkedHashMap<String, Any?>()
        private var clearFirst = false

        private fun set(key: String, value: Any?): SharedPreferences.Editor {
            pending[key] = value
            return this
        }

        override fun putString(key: String, value: String?) = set(key, value)
        override fun putStringSet(key: String, values: Set<String>?) = set(key, values?.toSet())
        override fun putInt(key: String, value: Int) = set(key, value)
        override fun putLong(key: String, value: Long) = set(key, value)
        override fun putFloat(key: String, value: Float) = set(key, value)
        override fun putBoolean(key: String, value: Boolean) = set(key, value)
        override fun remove(key: String) = set(key, null)

        override fun clear(): SharedPreferences.Editor {
            clearFirst = true
            return this
        }

        override fun commit(): Boolean {
            val changed = ArrayList<String>()
            if (clearFirst) {
                changed.addAll(values.keys)
                values.clear()
            }
            for ((key, v) in pending) {
                if (v == null) values.remove(key) else values[key] = v
                changed.add(key)
            }
            pending.clear()
            clearFirst = false
            save()
            for (key in changed) {
                for (l in listeners.toList()) l.onSharedPreferenceChanged(this@StoredPreferences, key)
            }
            return true
        }

        override fun apply() {
            commit()
        }
    }
}
