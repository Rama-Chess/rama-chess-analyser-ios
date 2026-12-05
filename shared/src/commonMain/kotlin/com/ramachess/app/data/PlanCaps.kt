// Rama Chess Analyser - GPL-3.0. Two plans: free and Pro (Rs 199 a month). Same API as the Rama Chess app's PlanCaps.
package com.ramachess.app.data

object PlanCaps {
    data class Engine(
        val depth: Int, val hashMb: Int, val threads: Int, val arrows: Int,
        val maxMode: Boolean, val feedback: Boolean,
        val reviewDepth: Int, val reviewLines: Int, val deepReview: Boolean,
    )

    /** Owner dec02: free = Stockfish, 2 threads, 256 MB. Owner dec05: free = 2 arrow lines (not 3). */
    val FREE = Engine(depth = 99, hashMb = 256, threads = 2, arrows = 2, maxMode = false, feedback = true,
        reviewDepth = 14, reviewLines = 2, deepReview = false)
    /** Pro: every core and as much hash as the device can hold (the platform lowers it to what the phone allows). */
    val MAX: Engine get() = Engine(depth = 99, hashMb = com.ramachess.platform.platformMaxHashMb(), threads = com.ramachess.platform.platformCpuCount(),
        arrows = 5, maxMode = true, feedback = true, reviewDepth = 20, reviewLines = 3, deepReview = true)
    val PRO: Engine get() = MAX
    val LITE: Engine get() = FREE

    fun forTier(tier: String): Engine = if (tier == "max" || tier == "pro") MAX else FREE
    val engine: Engine get() = forTier(SessionManager.tier)

    data class Values(val enginesAtOnce: Int?, val thinkPerDay: Int?, val premiumEngines: Set<String>,
                      val eveEngines: Set<String>, val legacyEngines: Set<String>)
    const val ALL = "*"
    // owner dec04: free = 2 engines at once; owner dec05: and only Stockfish 19 + SF19 Lite (Entitlements.FREE_ENGINES)
    val FREE_VALUES = Values(2, null, emptySet(), emptySet(), emptySet())
    // owner dec05 (after the crash with every engine on): paid = up to 5 engines at once
    val MAX_VALUES = Values(5, null, setOf(ALL), setOf(ALL), setOf(ALL))
    val PRO_VALUES: Values get() = MAX_VALUES
    val LITE_VALUES: Values get() = FREE_VALUES
    fun valuesFor(tier: String): Values = if (tier == "max" || tier == "pro") MAX_VALUES else FREE_VALUES
    val values: Values get() = valuesFor(SessionManager.tier)

    val proVisible: Boolean get() = false
    fun suggest(proUnlocks: Boolean): String = "max"
    fun lockWord(proUnlocks: Boolean): String = "Pro"

    private fun Set<String>.has(id: String) = ALL in this || id in this
    fun premiumEngineOpen(id: String): Boolean = values.premiumEngines.has(id)
    fun proOpensEngine(id: String): Boolean = true
    fun eveOpen(name: String): Boolean = values.eveEngines.has(name)
    fun proOpensEve(name: String): Boolean = true
    fun legacyOpen(name: String): Boolean = values.legacyEngines.has(name)
    fun proOpensLegacy(name: String): Boolean = true
    fun enginesAtOnce(): Int? = values.enginesAtOnce

    fun hashLabel(mb: Int): String = if (mb >= 1024) "${mb / 1024} GB" else "$mb MB"
    fun hashLock(): String? = engine.let { if (it.hashMb >= MAX.hashMb) null else "> ${hashLabel(it.hashMb)}" }
    fun cpuLock(): String? = engine.let { if (it.threads >= MAX.threads) null else "> ${it.threads}" }
    fun depthLock(): String? = null
    fun arrowLock(): String? = engine.let { if (it.arrows >= MAX.arrows) null else "> ${it.arrows}" }
    fun proLifts(depth: Int? = null, hashMb: Int? = null, threads: Int? = null, arrows: Int? = null): Boolean = false
}
