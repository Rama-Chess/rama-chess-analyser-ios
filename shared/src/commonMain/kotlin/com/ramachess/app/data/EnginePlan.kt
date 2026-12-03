package com.ramachess.app.data

import com.ramachess.app.engine.EngineStore
import com.ramachess.app.i18n.t

/**
 * Which engines each plan opens (oct22, owner: "Free 5-10%, Pro 35-40%, Max 100%").
 *
 * Free keeps exactly the [Entitlements] rules it always had (and Share & Earn unlocks). Pro and Max
 * both answer yes to `SessionManager.isPremium`, so the Pro-vs-Max difference is asked HERE, from the
 * plan values in [PlanCaps] (server: tools/plans/areas/engines-analyser.php -> /api/quota.php).
 *   Free  every Stockfish, Rodent, Weiss, Laser, Obsidian, Stormphrax
 *   Pro   + Berserk, Ethereal, Koivisto, Clover
 *   Max   all 20
 */
object EnginePlan {

    private val LEGACY_PREMIUM = setOf("Alfa", "Chess Queen")

    /** A catalogue engine (EngineStore id) this user may not download, add or play. */
    fun engineLocked(id: String): Boolean =
        // Lite (nov05): the free engines + its own few (Berserk, Ethereal) - plans.php valuesByTier.lite.premiumEngines
        if (!SessionManager.isPremium) Entitlements.engineLocked(id) && !(SessionManager.isLite && PlanCaps.premiumEngineOpen(id))
        else id !in Entitlements.FREE_ENGINES && !PlanCaps.premiumEngineOpen(id) && !Referral.engineUnlocked(id)   // Share & Earn rewards stay theirs on Pro too

    /** Engine-vs-Engine picker names. */
    fun eveLocked(name: String): Boolean {
        if (!SessionManager.isPremium) return Entitlements.eveEngineLocked(name) &&
            !(SessionManager.isLite && (PlanCaps.eveOpen(name) || EngineStore.ALL.firstOrNull { it.name == name }?.let { PlanCaps.premiumEngineOpen(it.id) } == true))
        if (PlanCaps.eveOpen(name)) return false
        val spec = EngineStore.ALL.firstOrNull { it.name == name } ?: return true
        return engineLocked(spec.id)
    }
    fun proOpensEve(name: String): Boolean =
        PlanCaps.proOpensEve(name) || EngineStore.ALL.firstOrNull { it.name == name }?.let { proOpens(it.id) } == true

    /** The old analyser engine picker (Alfa / Chess Queen). */
    fun legacyLocked(name: String): Boolean =
        if (!SessionManager.isPremium) Entitlements.analyserEngineLocked(name)
        else name in LEGACY_PREMIUM && !PlanCaps.legacyOpen(name) && !Referral.analyserUnlocked(name)

    /** Pro opens this catalogue engine (free ones count as opened). */
    fun proOpens(id: String): Boolean = id in Entitlements.FREE_ENGINES || PlanCaps.proOpensEngine(id)

    /** The word on a locked engine: "Pro" or "Max". */
    fun lockWord(id: String): String = t(PlanCaps.lockWord(proOpens(id)))

    /** The plan an upgrade prompt for this engine offers. */
    fun suggest(id: String): String = PlanCaps.suggest(proOpens(id))

    /** "... a RamaChess Pro engine." / "... a RamaChess Max engine." */
    fun lockedMessage(name: String, id: String): String = when (PlanCaps.lockWord(proOpens(id))) {
        "Pro" -> t("{0} is a RamaChess Pro engine.", name)
        else -> t("{0} is a RamaChess Max engine.", name)
    }

    /** The "engines at once" line: the old sentence while Pro is hidden. */
    fun atOnceMessage(): String {
        val free = PlanCaps.FREE_VALUES.enginesAtOnce ?: 2
        val pro = PlanCaps.PRO_VALUES.enginesAtOnce ?: 8
        return when {
            !PlanCaps.proVisible -> t("Free: {0} engines at once. Max: no limit.", "$free")
            SessionManager.tier == "pro" -> t("Pro: {0} engines at once. Max: no limit.", "$pro")
            SessionManager.tier == "lite" -> t("Lite: {0} engines at once. Pro: {1}. Max: no limit.", "${PlanCaps.LITE_VALUES.enginesAtOnce ?: free}", "$pro")
            else -> t("Free: {0} engines at once. Pro: {1}. Max: no limit.", "$free", "$pro")
        }
    }
}
