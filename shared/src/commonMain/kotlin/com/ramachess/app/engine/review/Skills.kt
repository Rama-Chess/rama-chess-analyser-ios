package com.ramachess.app.engine.review

/*
 * Game Review v2 (owner, nov03: "Chess.com made 2 extra pages for review: check all"): the Skills page.
 * A lifetime skill tree in five tabs. Every reviewed game adds points to the skills the player showed in
 * it (SkillDetector finds them on the board), up to each skill's target; a full skill is "Mastered".
 * Labels are plain chess terms; icons are our own (ui/review/SkillIcons).
 */

enum class SkillTab(val label: String) {
    FUNDAMENTALS("Fundamentals"), OPENINGS("Openings"), TACTICS("Tactics"), STRATEGY("Strategy"), ENDGAMES("Endgames")
}

data class Skill(val id: String, val tab: SkillTab, val label: String, val max: Int)

object Skills {
    private fun f(id: String, label: String, max: Int) = Skill(id, SkillTab.FUNDAMENTALS, label, max)
    private fun o(id: String, label: String, max: Int) = Skill(id, SkillTab.OPENINGS, label, max)
    private fun t(id: String, label: String, max: Int) = Skill(id, SkillTab.TACTICS, label, max)
    private fun s(id: String, label: String, max: Int) = Skill(id, SkillTab.STRATEGY, label, max)
    private fun e(id: String, label: String, max: Int) = Skill(id, SkillTab.ENDGAMES, label, max)

    val ALL: List<Skill> = listOf(
        // Fundamentals
        f("captures", "Captures", 10), f("checks", "Checks", 10), f("castles", "Castles", 10),
        f("checkmates", "Checkmates", 5), f("free_pieces", "Free Pieces", 10), f("defends", "Defends Pieces", 10),
        f("retreats", "Retreats", 10),
        // Openings
        o("develops", "Develops Pieces", 10), o("pawns_center", "Pawns in Center", 10), o("strikes_center", "Strikes at Center", 5),
        o("connects_rooks", "Connects Rooks", 5), o("completes_development", "Completes Development", 10),
        o("book1", "1 Book Move", 10), o("book2", "2 Book Moves", 10), o("book3", "3 Book Moves", 5), o("book4", "4 Book Moves", 5),
        o("fianchetto", "Fianchettos", 3),
        // Tactics
        t("recaptures", "Recaptures", 10), t("winning_captures", "Winning Captures", 10), t("blocks", "Blocks Attacks", 10),
        t("forks", "Forks", 10), t("pins", "Pins", 10), t("defends_mate", "Defends Checkmates", 5),
        t("absolute_pins", "Absolute Pins", 5), t("discovered_attacks", "Discovered Attacks", 5), t("knight_forks", "Knight Forks", 10),
        t("skewers", "Skewers", 10), t("attacks_pinned", "Attacks Pinned Pieces", 10), t("traps", "Traps Pieces", 5),
        t("removes_defender", "Removes Defenders", 5), t("royal_forks", "Royal Forks", 5), t("discovered_checks", "Discovered Checks", 5),
        t("counter_threats", "Counter Threats", 5), t("defends_tactics", "Defends Tactics", 5), t("exploits_pins", "Exploits Pins", 5),
        t("double_checks", "Double Checks", 5), t("brilliant_sacs", "Brilliant Sacrifices", 2), t("queen_sacs", "Queen Sacrifices", 1),
        // Strategy
        s("equal_trades", "Equal Trades", 10), s("powerful_bishops", "Powerful Bishops", 10), s("rook_open_file", "Rooks to Open Files", 10),
        s("kicks", "Kicks", 10), s("outposts", "Outposts", 10), s("simplifies", "Trading to Simplify", 10),
        s("doubles_rooks", "Doubles Rooks", 10), s("batteries", "Creates Batteries", 10), s("prevents_castling", "Prevents Castling", 5),
        s("wins_tempo", "Wins Tempo", 10), s("avoids_trades", "Avoids Trades", 10), s("develops_tempo", "Develops with Tempo", 10),
        s("damages_pawns", "Damages Pawn Structures", 5), s("en_passant", "En Passant", 2), s("improves_pawns", "Improves Pawn Structure", 5),
        s("pawn_storms", "Pawn Storms", 5),
        // Endgames
        e("promotions", "Promotions", 3), e("ladder_mates", "Ladder Mates", 3), e("backrank_mates", "Backrank Mates", 3),
        e("pushes_passer", "Pushes Passed Pawns", 10), e("queen_mates", "Queen Checkmates", 5), e("rook_mates", "Rook Checkmates", 5),
        e("makes_passer", "Makes Passed Pawns", 10), e("activates_king", "Activates King", 10), e("rook_seventh", "Rooks on Seventh Rank", 5),
        e("rook_supports_passer", "Rook Supports Passed Pawn", 10), e("opposition", "Opposition", 5),
        e("rooks_seventh_connected", "Connects Rooks on Seventh", 5), e("rook_blocks_passer", "Rook Blocks Passed Pawn", 3),
        e("protected_passer", "Makes Protected Passed Pawn", 3), e("kp_endgame", "King-Pawn Endgames", 3),
        e("queen_endgame", "Queen Endgames", 5), e("rook_endgame", "Rook Endgames", 5), e("minor_endgame", "Knight-Bishop Endgames", 3),
    )

    val BY_ID: Map<String, Skill> = ALL.associateBy { it.id }

    fun of(tab: SkillTab) = ALL.filter { it.tab == tab }

    /**
     * Adds one game's [gains] to the lifetime [old] progress. Each skill stops at its target.
     * Returns the new progress and the points that really counted (the "Skills +N" of the game).
     */
    fun merge(old: Map<String, Int>, gains: Map<String, Int>): Pair<Map<String, Int>, Int> {
        val out = HashMap(old)
        var points = 0
        for ((id, g) in gains) {
            val sk = BY_ID[id] ?: continue
            if (g <= 0) continue
            val cur = old[id] ?: 0
            val next = (cur + g).coerceAtMost(sk.max)
            points += (next - cur).coerceAtLeast(0)
            out[id] = maxOf(cur, next)
        }
        return out to points
    }
}
