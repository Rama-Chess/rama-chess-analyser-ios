package com.ramachess.platform

/**
 * The iPhone shows only the best-looking 3D sets (owner nov05: "3D board, good-looking only").
 *
 * TODO(owner): pick the final list. Live catalog (https://ramachess.com/app/sets3d.json, 5 Nov 2026):
 *   s3d_126 Maple and Walnut (free, 34.6 MB)   s3d_002 Ruby and Glass (2.0 MB)      s3d_007 Walnut Tournament (4.6 MB)
 *   s3d_018 Tournament White (3.8 MB)          s3d_024 Glossy Black (115.7 MB)      s3d_026 Classic Black and White (8.4 MB)
 *   s3d_042 Walnut Board (2.0 MB)              s3d_043 Mountain Fortress (1.7 MB)   s3d_076 Studio Gloss (26.0 MB)
 *   s3d_128 Club Plastic (1.4 MB)              s3d_149 Wooden Deluxe (115.4 MB)     s3d_192 Ebony and Ivory (9.8 MB)
 *   s3d_273 Marble Frame (6.2 MB)              s3d_285 Dark Fantasy (40.8 MB)
 * Starter pick below (Claude, not yet seen by the owner): the classic Staunton shapes, which suit the iPhone board's
 * own wood / marble look; left out the fantasy / low-detail shapes (043, 285, 128, 002) and the two 115 MB sets
 * (024, 149: slow to download and heavy on an iPhone's memory). s3d_126 must stay: it is the free one.
 */
private val IOS_3D_SETS: Set<String> = setOf(
    "s3d_126",
    "s3d_007",
    "s3d_018",
    "s3d_026",
    "s3d_042",
    "s3d_076",
    "s3d_192",
    "s3d_273",
)

actual fun platformSets3dAllowed(): Set<String>? = IOS_3D_SETS
