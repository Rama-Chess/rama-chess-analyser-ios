// Look-alike of the Android generated R class: the same R.drawable.x / R.font.x / R.raw.x /
// R.mipmap.x names, as Int ids (the app stores some of them in Int fields). ResTable maps an
// id back to the bundled Compose resource. GENERATED from the files in composeResources/ -
// when a resource is added there, add its line here too.
package com.ramachess.app

import com.ramachess.app.res.Res
import com.ramachess.app.res.*
import org.jetbrains.compose.resources.DrawableResource

object R {
    object drawable {
        const val badge_crown = 0x7f080001
        const val badge_diamond = 0x7f080002
        const val badge_emerald = 0x7f080003
        const val badge_king = 0x7f080004
        const val badge_laurel = 0x7f080005
        const val badge_ruby = 0x7f080006
        const val badge_seal = 0x7f080007
        const val badge_shield = 0x7f080008
        const val badge_star = 0x7f080009
        const val conquer_world = 0x7f08000a
        const val default_avatar = 0x7f08000b
        const val home_banner = 0x7f08000c
        const val ic_notif_chess = 0x7f08000d
        const val iq_brain_bronze = 0x7f08000e
        const val iq_brain_crystal = 0x7f08000f
        const val iq_brain_gold = 0x7f080010
        const val iq_brain_red = 0x7f080011
        const val iq_brain_silver = 0x7f080012
        const val puzzle_coach = 0x7f080013
        const val qe_alpha = 0x7f080014
        const val qe_angry = 0x7f080015
        const val qe_cry = 0x7f080016
        const val qe_haha = 0x7f080017
        const val qe_happy = 0x7f080018
        const val qe_king = 0x7f080019
        const val qe_knight = 0x7f08001a
        const val qe_ninja = 0x7f08001b
        const val qe_sad = 0x7f08001c
        const val qe_sf = 0x7f08001d
        const val qe_shock = 0x7f08001e
        const val trial_queen = 0x7f080021
    }

    object mipmap {
        const val ic_launcher = 0x7f08001f
        const val ic_launcher_logo = 0x7f080020
    }

    object font {
        const val poppins_bold = 0x7f090001
        const val poppins_extrabold = 0x7f090002
        const val poppins_medium = 0x7f090003
        const val poppins_regular = 0x7f090004
        const val poppins_semibold = 0x7f090005
    }

    object raw {
        const val capture = 0x7f0a0001
        const val check = 0x7f0a0002
        const val confirmation = 0x7f0a0003
        const val defeat = 0x7f0a0004
        const val error = 0x7f0a0005
        const val lowtime = 0x7f0a0006
        const val move = 0x7f0a0007
        const val newgame = 0x7f0a0008
        const val notify = 0x7f0a0009
        const val promotion = 0x7f0a000a
        const val victory = 0x7f0a000b
        const val gift = 0x7f0a000c
        const val castle = 0x7f0a000d
        const val draw = 0x7f0a000e
        const val mycheck = 0x7f0a000f
    }
}

/** From an R id to the bundled resource. */
object ResTable {
    /** The Compose resource handle of an R.drawable / R.mipmap id (null for an unknown id). */
    fun drawable(id: Int): DrawableResource? = when (id) {
        0x7f080001 -> Res.drawable.badge_crown
        0x7f080002 -> Res.drawable.badge_diamond
        0x7f080003 -> Res.drawable.badge_emerald
        0x7f080004 -> Res.drawable.badge_king
        0x7f080005 -> Res.drawable.badge_laurel
        0x7f080006 -> Res.drawable.badge_ruby
        0x7f080007 -> Res.drawable.badge_seal
        0x7f080008 -> Res.drawable.badge_shield
        0x7f080009 -> Res.drawable.badge_star
        0x7f08000a -> Res.drawable.conquer_world
        0x7f08000b -> Res.drawable.default_avatar
        0x7f08000c -> Res.drawable.home_banner
        0x7f08000d -> Res.drawable.ic_notif_chess
        0x7f08000e -> Res.drawable.iq_brain_bronze
        0x7f08000f -> Res.drawable.iq_brain_crystal
        0x7f080010 -> Res.drawable.iq_brain_gold
        0x7f080011 -> Res.drawable.iq_brain_red
        0x7f080012 -> Res.drawable.iq_brain_silver
        0x7f080013 -> Res.drawable.puzzle_coach
        0x7f080014 -> Res.drawable.qe_alpha
        0x7f080015 -> Res.drawable.qe_angry
        0x7f080016 -> Res.drawable.qe_cry
        0x7f080017 -> Res.drawable.qe_haha
        0x7f080018 -> Res.drawable.qe_happy
        0x7f080019 -> Res.drawable.qe_king
        0x7f08001a -> Res.drawable.qe_knight
        0x7f08001b -> Res.drawable.qe_ninja
        0x7f08001c -> Res.drawable.qe_sad
        0x7f08001d -> Res.drawable.qe_sf
        0x7f08001e -> Res.drawable.qe_shock
        0x7f08001f -> Res.drawable.ic_launcher
        0x7f080020 -> Res.drawable.ic_launcher_logo
        0x7f080021 -> Res.drawable.trial_queen
        else -> null
    }

    /** The path under composeResources/ of an R.drawable / R.mipmap id. */
    fun drawablePath(id: Int): String? = when (id) {
        0x7f080001 -> "drawable/badge_crown.webp"
        0x7f080002 -> "drawable/badge_diamond.webp"
        0x7f080003 -> "drawable/badge_emerald.webp"
        0x7f080004 -> "drawable/badge_king.webp"
        0x7f080005 -> "drawable/badge_laurel.webp"
        0x7f080006 -> "drawable/badge_ruby.webp"
        0x7f080007 -> "drawable/badge_seal.webp"
        0x7f080008 -> "drawable/badge_shield.webp"
        0x7f080009 -> "drawable/badge_star.webp"
        0x7f08000a -> "drawable/conquer_world.webp"
        0x7f08000b -> "drawable/default_avatar.png"
        0x7f08000c -> "drawable/home_banner.jpg"
        0x7f08000d -> "drawable/ic_notif_chess.xml"
        0x7f08000e -> "drawable/iq_brain_bronze.webp"
        0x7f08000f -> "drawable/iq_brain_crystal.webp"
        0x7f080010 -> "drawable/iq_brain_gold.webp"
        0x7f080011 -> "drawable/iq_brain_red.webp"
        0x7f080012 -> "drawable/iq_brain_silver.webp"
        0x7f080013 -> "drawable/puzzle_coach.webp"
        0x7f080014 -> "drawable/qe_alpha.webp"
        0x7f080015 -> "drawable/qe_angry.webp"
        0x7f080016 -> "drawable/qe_cry.webp"
        0x7f080017 -> "drawable/qe_haha.webp"
        0x7f080018 -> "drawable/qe_happy.webp"
        0x7f080019 -> "drawable/qe_king.webp"
        0x7f08001a -> "drawable/qe_knight.webp"
        0x7f08001b -> "drawable/qe_ninja.webp"
        0x7f08001c -> "drawable/qe_sad.webp"
        0x7f08001d -> "drawable/qe_sf.webp"
        0x7f08001e -> "drawable/qe_shock.webp"
        0x7f08001f -> "drawable/ic_launcher.png"
        0x7f080020 -> "drawable/ic_launcher_logo.png"
        0x7f080021 -> "drawable/trial_queen.webp"
        else -> null
    }

    fun fontPath(id: Int): String? = when (id) {
        0x7f090001 -> "font/poppins_bold.ttf"
        0x7f090002 -> "font/poppins_extrabold.ttf"
        0x7f090003 -> "font/poppins_medium.ttf"
        0x7f090004 -> "font/poppins_regular.ttf"
        0x7f090005 -> "font/poppins_semibold.ttf"
        else -> null
    }

    fun rawPath(id: Int): String? = when (id) {
        0x7f0a0001 -> "files/raw/capture.mp3"
        0x7f0a0002 -> "files/raw/check.mp3"
        0x7f0a0003 -> "files/raw/confirmation.mp3"
        0x7f0a0004 -> "files/raw/defeat.mp3"
        0x7f0a0005 -> "files/raw/error.mp3"
        0x7f0a0006 -> "files/raw/lowtime.mp3"
        0x7f0a0007 -> "files/raw/move.mp3"
        0x7f0a0008 -> "files/raw/newgame.mp3"
        0x7f0a0009 -> "files/raw/notify.mp3"
        0x7f0a000a -> "files/raw/promotion.mp3"
        0x7f0a000b -> "files/raw/victory.mp3"
        0x7f0a000c -> "files/raw/gift.mp3"
        0x7f0a000d -> "files/raw/castle.mp3"
        0x7f0a000e -> "files/raw/draw.mp3"
        0x7f0a000f -> "files/raw/mycheck.mp3"
        else -> null
    }
}
