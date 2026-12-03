// Rama Chess Analyser - GPL-3.0. No server-driven config: the built-in tables are always used.
package com.ramachess.app.data.content

import org.json.JSONArray
import org.json.JSONObject

object AppConfig {
    fun section(name: String): JSONObject? = null
    fun opt(section: String, path: String): Any? = null
    fun arr(section: String, path: String): JSONArray? = null
    class Cached<T>(private val build: () -> T) {
        private var v: T? = null
        fun get(): T = v ?: build().also { v = it }
    }
}
