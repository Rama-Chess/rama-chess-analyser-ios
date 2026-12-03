package com.ramachess.app.i18n

import android.content.Context
import com.ramachess.app.BuildConfig
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONObject
import jcompat.lang.Thread
import kotlin.concurrent.Volatile

/**
 * The app's own translation layer.
 *
 * Not Android resources and not Google Translate: every screen reads its words through [t], the
 * catalogues are hand-written JSON in `assets/i18n/<code>.json`, and switching language is a
 * Compose state change — no activity recreate, no restart, the screen you are looking at is
 * already in the new language before your finger leaves the row.
 *
 * ## The key IS the English sentence
 *
 * `t("Blocked players")` looks the phrase up in the current catalogue and, finding nothing,
 * returns the phrase itself. That is the whole fallback story: a missing translation shows
 * English rather than a raw `settings_blocked_players` key, so a half-finished catalogue is
 * shipped-safe, and English needs no catalogue at all.
 *
 * ## Placeholders
 *
 * A sentence with a value in it uses `{0}`, `{1}` … rather than a Kotlin template, because a
 * template has already been flattened by the time we could look it up:
 *
 *     t("You solved {0} of {1}", solved, total)
 *
 * Word order differs between languages, so the numbering matters — Hindi routinely wants the
 * second value first, and `{1}`/`{0}` in the catalogue does that with no code change.
 *
 * ## What is deliberately NEVER translated
 *
 * See [neverTranslated] below — the owner's standing rule.
 */
object I18n {

    data class Language(
        /** ISO code, and the name of the catalogue file in `assets/i18n/`. */
        val code: String,
        /** English name, shown as the secondary line so the list is navigable from any language. */
        val english: String,
        /** The language's own name, in its own script — how the row reads to a native speaker. */
        val native: String,
        /**
         * A flag emoji, drawn at the head of the row so the list is scannable before it is
         * readable — someone hunting for their language spots the flag first and the script second.
         *
         * A flag is a country, not a language, so each one is the country a reader is most likely
         * to associate with the language rather than any claim about where it is spoken: Bengali
         * gets 🇧🇩, Spanish 🇪🇸.
         *
         * A row may carry MORE THAN ONE flag. English is 🇬🇧🇺🇸 because British and American English are the
         * same catalogue here — there is no separate en-US build, and showing only one flag had
         * American readers looking for a row that was already theirs.
         */
        val flag: String,
    )

    /**
     * Every language that HAS a finished catalogue. Adding one is this line plus
     * `app/i18n/assets/i18n/<code>.json`; nothing else in the app knows how many there are.
     */
    val allLanguages: List<Language> = listOf(
        Language("en", "English", "English", "🇬🇧🇺🇸"),
        Language("hi", "Hindi", "हिन्दी", "🇮🇳"),
        Language("bn", "Bengali", "বাংলা", "🇧🇩"),
        Language("es", "Spanish", "Español", "🇪🇸"),
        Language("ru", "Russian", "Русский", "🇷🇺"),
        Language("de", "German", "Deutsch", "🇩🇪"),
        Language("fr", "French", "Français", "🇫🇷"),
        Language("zh", "Chinese", "中文", "🇨🇳"),
        Language("id", "Indonesian", "Bahasa Indonesia", "🇮🇩"),
        // Added 2026-10-22: the most-downloaded markets for a chess app, plus India's big languages
        // (India is most of the installs) and the countries the ad campaigns run in.
        Language("pt", "Portuguese", "Português", "🇧🇷🇵🇹"),
        Language("ar", "Arabic", "العربية", "🇸🇦"),
        Language("tr", "Turkish", "Türkçe", "🇹🇷"),
        Language("it", "Italian", "Italiano", "🇮🇹"),
        Language("ta", "Tamil", "தமிழ்", "🇮🇳"),
        Language("te", "Telugu", "తెలుగు", "🇮🇳"),
        Language("mr", "Marathi", "मराठी", "🇮🇳"),
        Language("gu", "Gujarati", "ગુજરાતી", "🇮🇳"),
        Language("ur", "Urdu", "اردو", "🇵🇰"),
        Language("ja", "Japanese", "日本語", "🇯🇵"),
        Language("ko", "Korean", "한국어", "🇰🇷"),
        Language("vi", "Vietnamese", "Tiếng Việt", "🇻🇳"),
        Language("fil", "Filipino", "Filipino", "🇵🇭"),
        Language("pl", "Polish", "Polski", "🇵🇱"),
        Language("uk", "Ukrainian", "Українська", "🇺🇦"),
        Language("hu", "Hungarian", "Magyar", "🇭🇺"),
        Language("bg", "Bulgarian", "Български", "🇧🇬"),
        // Second batch, same day (owner: "Add more languages"), picked from Play install countries.
        Language("kn", "Kannada", "ಕನ್ನಡ", "🇮🇳"),
        Language("ml", "Malayalam", "മലയാളം", "🇮🇳"),
        Language("pa", "Punjabi", "ਪੰਜਾਬੀ", "🇮🇳"),
        Language("or", "Odia", "ଓଡ଼ିଆ", "🇮🇳"),
        Language("ne", "Nepali", "नेपाली", "🇳🇵"),
        Language("fa", "Persian", "فارسی", "🇮🇷"),
        Language("ms", "Malay", "Bahasa Melayu", "🇲🇾"),
        Language("sw", "Swahili", "Kiswahili", "🇰🇪🇹🇿"),
        Language("nl", "Dutch", "Nederlands", "🇳🇱"),
        Language("el", "Greek", "Ελληνικά", "🇬🇷"),
        Language("ro", "Romanian", "Română", "🇷🇴"),
        Language("he", "Hebrew", "עברית", "🇮🇱"),
        Language("az", "Azerbaijani", "Azərbaycanca", "🇦🇿"),
        Language("uz", "Uzbek", "Oʻzbekcha", "🇺🇿"),
        Language("sq", "Albanian", "Shqip", "🇦🇱"),
        Language("my", "Burmese", "မြန်မာ", "🇲🇲"),
        Language("kk", "Kazakh", "Қазақша", "🇰🇿"),
        Language("sr", "Serbian", "Српски", "🇷🇸"),
    )

    /**
     * The languages this build actually offers.
     *
     * A language appears here only when its catalogue is really in the APK. That is deliberate:
     * `allLanguages` is edited the moment a language is STARTED, and a picker row that switches to
     * a catalogue that is not there yet would look like a broken feature — you tap Русский and the
     * app stays in English, with nothing to tell you why. Listing what shipped instead means a
     * half-finished language simply is not offered.
     *
     * Filled by [init], which is the first point at which there are assets to look at.
     */
    var supported: List<Language> by mutableStateOf(allLanguages.take(1))
        private set

    /** The codes with a real `assets/i18n/<code>.json` in this build. English needs no file. */
    private fun installedLanguages(context: Context): List<Language> {
        if (!BuildConfig.SHIP_LANGUAGES) return allLanguages.take(1)
        val present = runCatching { context.assets.list("i18n")?.toSet() ?: emptySet() }
            .getOrDefault(emptySet())
        return allLanguages.filter { it.code == "en" || "${it.code}.json" in present }
    }

    private const val PREFS = "ramachess_prefs"
    private const val KEY_LANG = "appLanguage"

    private var appContext: Context? = null

    /**
     * The chosen language. English until the user picks otherwise — the app does NOT follow the
     * phone's system language, by the owner's decision, so a shared or second-hand phone set to
     * some other language still opens RamaChess in English.
     */
    var code by mutableStateOf("en")
        private set

    /**
     * The live catalogue. Compose state, so every `t(...)` read anywhere in the tree is a
     * subscription: assigning a new map is what repaints the whole app in one frame.
     */
    private var catalog by mutableStateOf<Map<String, String>>(emptyMap())

    /** Catalogues already parsed, so switching back to a language is free. */
    private val loaded = jcompat.util.concurrent.ConcurrentHashMap<String, Map<String, String>>()

    val current: Language get() = supported.firstOrNull { it.code == code } ?: supported[0]

    /**
     * False only while the saved language's catalogue is still being parsed at launch. MainActivity
     * keeps its splash up until this is true, so the first frame the user SEES is already in their
     * language — but the parse itself no longer runs on the main thread.
     */
    var ready by mutableStateOf(true)
        private set

    /** The language whose launch-time parse has not been applied yet; null once it has. */
    @Volatile private var pending: String? = null
    private val pendingDone = jcompat.util.concurrent.CountDownLatch(1)

    fun init(context: Context) {
        appContext = context.applicationContext
        supported = installedLanguages(context.applicationContext)
        val saved = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LANG, "en") ?: "en"
        // A language that was chosen on an earlier build and is no longer offered falls back to
        // English rather than leaving the app in a language with no catalogue behind it.
        val chosen = if (supported.any { it.code == saved }) saved else "en"
        if (chosen == "en") { apply("en"); pendingDone.countDown(); return }
        // Hindi and Bengali are ~3.4 MB of JSON each (16 000 sentences). Parsed right here, on the
        // main thread inside Application.onCreate, that held every Hindi/Bengali launch on a blank
        // window for up to a second or more on a cheap phone. Parse on a background thread instead,
        // while the rest of startup (Activity, Compose, the session) runs in parallel.
        code = chosen
        ready = false
        pending = chosen
        Thread {
            var map: Map<String, String> = emptyMap()
            try { map = load(chosen) } catch (_: Throwable) {}
            finally {
                pendingDone.countDown()
                android.os.Handler(android.os.Looper.getMainLooper()).post {
                    // A language picked in the meantime (not possible behind the splash, but cheap to
                    // guard) wins over the launch language.
                    if (code == chosen) catalog = map
                    pending = null
                    ready = true
                }
            }
        }.apply { name = "rc-i18n"; priority = Thread.NORM_PRIORITY }.start()
    }

    fun setLanguage(newCode: String) {
        if (newCode == code) return
        if (supported.none { it.code == newCode }) return
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            ?.edit()?.putString(KEY_LANG, newCode)?.apply()
        apply(newCode)
    }

    private fun apply(newCode: String) {
        code = newCode
        catalog = if (newCode == "en") emptyMap() else load(newCode)
    }

    /**
     * Reads `assets/i18n/<code>.json`. A missing or broken file is not fatal — the app simply
     * stays in English rather than dying on a bad ship.
     */
    private fun load(c: String): Map<String, String> = loaded.getOrPut(c) {
        val ctx = appContext ?: return@getOrPut emptyMap()
        try {
            // Streamed with JsonReader straight into the map: no 3.4 MB String, no intermediate
            // JSONObject tree to build and then copy — about half the time and memory of before.
            val out = HashMap<String, String>(32_768)
            android.util.JsonReader(ctx.assets.open("i18n/$c.json").bufferedReader()).use { r ->
                r.beginObject()
                while (r.hasNext()) {
                    val k = r.nextName()
                    val v = when (r.peek()) {
                        android.util.JsonToken.STRING, android.util.JsonToken.NUMBER -> r.nextString()
                        else -> { r.skipValue(); "" }
                    }
                    // An empty value means "not translated yet", which must fall through to English
                    // rather than blank the label out. The five anchors are dropped here rather than
                    // trusted to the tooling: a catalogue that ever carries one must not be able to
                    // hide the way back to English.
                    if (v.isNotEmpty() && k !in neverTranslated) out[k] = v
                }
                r.endObject()
            }
            out
        } catch (e: Exception) {
            emptyMap()
        }
    }

    /** The translation of [en], or [en] itself when there is none. */
    fun t(en: String): String {
        if (code == "en") return en
        if (pending != null) {
            // Launch parse still running. A background caller (notification, widget) can afford to
            // wait for it; the main thread never does — anything it draws now is behind the splash
            // and repaints in the right language the moment [ready] flips.
            if (android.os.Looper.myLooper() != android.os.Looper.getMainLooper()) {
                runCatching { pendingDone.await(5, jcompat.util.concurrent.TimeUnit.SECONDS) }
            }
            return loaded[code]?.get(en) ?: en
        }
        return catalog[en] ?: en
    }

    /** [t] with `{0}`, `{1}` … replaced by [args], in whatever order the translation puts them. */
    fun t(en: String, vararg args: Any?): String {
        var s = t(en)
        for (i in args.indices) s = s.replace("{$i}", args[i]?.toString() ?: "")
        return s
    }

    /**
     * Words that stay English in every language, by the owner's standing instruction (the rule
     * predates this file — see the comment on the Restore row in the profile screen).
     *
     * The reason is navigation, not laziness: someone who switches to a language they cannot read
     * has to be able to find their way back. These five anchors are always in English, so the
     * route Account → Settings → Language → English, and the escape hatch Restore default
     * settings, are readable no matter what the app is currently set to.
     *
     * Call sites use the plain literal for these, never [t]. The list is here so the intent is
     * written down in one place and the migration tooling can assert it.
     */
    val neverTranslated: List<String> = listOf(
        "Settings",
        "Account",
        "Language",
        "English",
        "Restore default settings",
    )
}

/**
 * Shorthand so a screen reads `t("Play")` rather than `I18n.t("Play")`.
 *
 * Not `@Composable`: it is called from composables, from view models and from the notification
 * builders alike. Inside composition the snapshot read of the catalogue is still recorded, which
 * is what makes a language change repaint without anyone subscribing by hand.
 */
// Owner nov06: the name is two words - Rama Chess Max / Pro / Lite. Here so about 60 messages and every language follow.
fun t(en: String): String = I18n.t(en).replace("RamaChess", "Rama Chess")

/** Only the sentence gets the two-word name: a player's handle, a link or a code in [args] stays exactly as it is. */
fun t(en: String, vararg args: Any?): String {
    var s = t(en)
    for (i in args.indices) s = s.replace("{$i}", args[i]?.toString() ?: "")
    return s
}
