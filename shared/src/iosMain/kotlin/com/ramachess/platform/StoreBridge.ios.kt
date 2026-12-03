// Rama Chess Analyser Pro on iPhone: StoreKit 2 lives in Swift (iosApp/iosApp/AppStore.swift), this connects it.
package com.ramachess.platform

import com.ramachess.app.data.Subscription

/** What the Swift side implements. It reports back through Subscription.update(isActive, price, error). */
interface IosStore {
    /** Buy Pro (com.ramachess.analyser.pro.monthly). */
    fun purchase()
    /** "Restore Purchases": AppStore.sync(), then the current entitlements. */
    fun restore()
    /** Apple's own Manage Subscription sheet (cancel, change). */
    fun manage()
}

object IosStoreBridge {
    /** Called once by the Swift app at start-up. */
    fun install(store: IosStore) {
        Subscription.purchaseHook = { store.purchase() }
        Subscription.restoreHook = { store.restore() }
        Subscription.manageHook = { store.manage() }
    }

    /** For Swift: Kotlin default arguments are not visible there. */
    fun report(isActive: Boolean, price: String?, error: String?) = Subscription.update(isActive, price, error)
}
