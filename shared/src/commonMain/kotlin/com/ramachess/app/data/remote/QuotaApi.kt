// Rama Chess Analyser - GPL-3.0. Game Review is unlimited and runs on the phone: no server quota.
package com.ramachess.app.data.remote

object QuotaApi {
    sealed class ReviewToken {
        data class Granted(val left: Int?) : ReviewToken()
        data class NoneLeft(val tier: String, val suggest: String?) : ReviewToken()
        object Offline : ReviewToken()
    }
    suspend fun read(feature: String? = null): Any? = null
    suspend fun reviewToken(rid: String): ReviewToken = ReviewToken.Granted(null)
    suspend fun reviewsLeft(): Pair<Int?, Boolean>? = null to true
    fun cachedReviewsLeft(): Pair<Int?, Boolean>? = null to true
    fun putReviews(v: Pair<Int?, Boolean>) {}
}
