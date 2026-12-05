// Rama Chess Analyser - GPL-3.0. The one paid thing in this app: "Rama Chess Analyser Pro", Rs 199 a month (App Store).
package com.ramachess.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Free: any 2 engines at once (owner dec04), 2 threads, 256 MB hash. Pro (monthly subscription): every engine, every core, the most memory the
 * phone allows. The platform (StoreKit 2 on iPhone) sets [active]; nothing here talks to a server.
 */
object Subscription {
    const val PRODUCT_ID = "com.ramachess.analyser.pro.monthly"
    const val PRICE_TEXT = "₹199 / month"

    var active by mutableStateOf(false)
    /** CI simulator check only (MainViewController.ciEngines): Pro stays on there whatever the store says. */
    var ciPro = false
    /** Set by the platform once the store has answered (the button shows the store's own price then). */
    var storePrice by mutableStateOf<String?>(null)
    var busy by mutableStateOf(false)
    var lastError by mutableStateOf<String?>(null)

    /** Hooks the platform fills in (iOS: StoreKit 2 via Swift). Desktop builds leave them as no-ops. */
    var purchaseHook: (() -> Unit)? = null
    var restoreHook: (() -> Unit)? = null
    var manageHook: (() -> Unit)? = null

    fun purchase() { lastError = null; purchaseHook?.invoke() ?: run { lastError = "The App Store is not available here." } }
    fun restore() { lastError = null; restoreHook?.invoke() }
    fun manage() { manageHook?.invoke() }

    /** Called by the platform with the store's answer. */
    fun update(isActive: Boolean, price: String? = null, error: String? = null) {
        active = isActive || ciPro; if (price != null) storePrice = price; lastError = error; busy = false
    }
}
