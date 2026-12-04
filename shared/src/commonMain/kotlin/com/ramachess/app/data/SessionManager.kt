// Rama Chess Analyser - GPL-3.0. No accounts in this app: the only "plan" is the monthly subscription.
package com.ramachess.app.data

object SessionManager {
    val userId: String? get() = null
    val displayName: String? get() = null
    val isGuest: Boolean get() = true
    val isSignedIn: Boolean get() = false
    val isPremium: Boolean get() = Subscription.active
    val isMax: Boolean get() = Subscription.active
    val isPro: Boolean get() = false
    val isLite: Boolean get() = false
    /** "max" = subscribed (every engine, every core), "free" = any 2 engines at once, 2 threads and 256 MB. */
    val tier: String get() = if (Subscription.active) "max" else "free"
}
