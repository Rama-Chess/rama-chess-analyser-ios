package com.ramachess.app.engine

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import jcompat.io.File
import jcompat.security.MessageDigest
import jcompat.util.concurrent.TimeUnit
import jcompat.coroutines.IO
import jcompat.lang.format
import kotlin.concurrent.Volatile
import jcompat.lang.Thread
import jcompat.lang.javaClass

/**
 * The chess engines of the app (owner, oct22: "Engines: full page in Analyser with Download and Delete").
 *
 * Every engine's PROGRAM is inside the APK as a native library (Google Play does not allow downloading
 * programs). What is downloaded is only the engine's NNUE "brain" - a data file - from ramachess.com.
 *  - Stockfish 19 Lite: built in (program + small brain inside, ~3 MB), always there, can't be deleted.
 *  - Stockfish 19: the program is inside; its 98.5 MB brain is downloaded once and then it is the
 *    default engine for good - it can't be deleted (owner's rule).
 *  - the other engines: download their brain to use them, delete it to free the space.
 */
data class EngineSpec(
    val id: String,
    val name: String,
    val lib: String,               // native library file name in the APK
    val netFile: String?,          // brain file name on the phone (null = nothing to download)
    val netUrl: String?,
    val netBytes: Long,
    val netSha256: String?,        // checked after download
    val author: String,
    val licence: String,
    val source: String,
    val female: Boolean,
    val about: String,
    val default: Boolean = false,  // can never be deleted
    val canLimitElo: Boolean = false,
    val netOption: String = "EvalFile",  // the UCI option that takes the brain's path
    val elo: Int = 3000,                 // estimated strength (rating lists, 1 CPU)
    val net2File: String? = null,        // a second brain file, if the engine has two
    val net2Url: String? = null,
    val net2Bytes: Long = 0,
    val net2Sha256: String? = null,
    val net2Option: String = "EvalFileSmall",
    // set from the server (api/content 'engines', [EngineCatalog]); null = the usual address
    val imageOverride: String? = null,
    val profileOverride: String? = null,
    val gamesOverride: String? = null,
) {
    /** What the download costs in all. */
    val downloadBytes: Long get() = netBytes + net2Bytes
    private val webId: String get() = if (id == "sf19" || id == "sf19lite") "stockfish" else id
    /** Its profile page on ramachess.com (null = no page yet). */
    val profileUrl: String? get() = profileOverride ?: "https://ramachess.com/chess-engines/" + when (id) {   // every engine has one (oct22)
        "sf19", "sf19lite" -> "stockfish"; "sf18" -> "stockfish-18"; "sf171" -> "stockfish-17-1"; else -> id } + "/"
    /** Its computer games page on ramachess.com (null = no page yet). */
    val gamesUrl: String? get() = gamesOverride ?: if (webId in WEB_GAMES) "https://ramachess.com/topchessengines/e/$webId-games.html" else null

    /** The engine's character picture (the same pictures as the website's bots). */
    val image: String get() = imageOverride ?: "https://ramachess.com/bots/img/" + (if (id == "sf19" || id == "sf19lite") "stockfish" else id) + ".webp?v=12"
}

private val WEB_PROFILES = setOf("stockfish", "plentychess", "berserk", "obsidian", "clover", "caissa", "stormphrax", "koivisto",
    "rubichess", "seer", "laser", "ethereal", "reckless", "viridithas")
private val WEB_GAMES = setOf("stockfish", "berserk", "clover", "caissa", "koivisto", "rubichess", "seer", "laser", "ethereal", "reckless")

object EngineStore {
    private const val BASE = "https://ramachess.com/engines/"
    private const val DIR = "engines"

    /** Every engine: the APK's list below with the server's names, texts, brains and order on top ([EngineCatalog]). */
    val ALL: List<EngineSpec> get() = if (only != null || links) BUILTIN else all.get()
    private val all = com.ramachess.app.data.content.AppConfig.Cached { EngineCatalog.apply(BUILTIN) }
    // iOS Analyser: one engine for now (Stockfish 19 inside the app, dec03), standing in for the main engine "sf19"; the server's
    // engine catalog is not applied there (it would rename it or add engines this app does not have).
    private val only = com.ramachess.platform.platformOnlyEngine()
    // iOS Analyser (dec03): engines linked into the app; the list = the engines this build has
    private val links = com.ramachess.platform.platformLinksEngines
    /** iOS port: the main engine's name on screen ("Stockfish 19" on iOS too since dec03). */
    val MAIN_ENGINE_NAME: String get() = only?.name ?: "Stockfish 19"
    /** iOS port: true when the app has one built-in engine only (no Lite, no extra engines). */
    val onlyEngine: Boolean get() = only != null
    /** The engines this APK was built with (each one's program is inside it). */
    val BUILTIN: List<EngineSpec> = only?.let { o -> listOf(
        EngineSpec("sf19", o.name, o.lib, null, null, 0, null, o.author, o.licence, o.source, female = false,
            about = "Built in. Works offline from the first start.", default = true, canLimitElo = true, netOption = o.netOption,
            elo = o.elo, imageOverride = "https://ramachess.com/bots/img/stockfish.webp?v=12"))
    } ?: if (links) FULL_LIST.filter { com.ramachess.platform.platformInAppEngine(it.lib) != null } else FULL_LIST
    private val FULL_LIST: List<EngineSpec> get() = listOf(
        EngineSpec("sf19lite", "Stockfish 19 Lite", "libsflite.so", null, null, 0, null,
            "The Stockfish developers (small net by sscg13)", "GPL-3.0", "https://github.com/nmrugg/stockfish.js",
            female = false, about = "Built in. Works offline from the first start.", default = true, canLimitElo = true, elo = 3300),
        EngineSpec("sf19", "Stockfish 19", "libstockfish.so", "nn-1a298aa575a0.nnue", BASE + "sf19-nn-1a298aa575a0.bin", 98_511_183,
            null, "The Stockfish developers", "GPL-3.0", "https://github.com/official-stockfish/Stockfish/tree/sf_19",
            female = false, about = "The strongest chess engine in the world. Full strength.", default = true, canLimitElo = true, elo = 3650),
        // Leela Chess Zero (owner nov04: "add Leela Zero in the phone just like the website, for Analyse and Play Bots"):
        // lc0 0.32.1 rebuilt from the official source with 16 KB page alignment only (nov06; recipe D:/engines-src/lc0-16k/BUILD.md), first the official build (lc0-v0.32.1-android.apk ->
        // lib/arm64-v8a/liblc0.so) with its network built into the program - nothing to download. CPU (OpenBLAS, 2
        // threads), ~110 positions a second on the Moto; StockfishEngine turns depth requests into node budgets for it.
        EngineSpec("leela", "Leela Chess Zero", "liblc0.so", null, null, 0, null, "The LCZero Authors", "GPL-3.0",
            "https://github.com/LeelaChessZero/lc0/tree/v0.32.1", female = true,
            about = "Built in. A neural network that taught itself chess, like AlphaZero. Plays like a human genius.", elo = 2900,
            imageOverride = "https://ramachess.com/bots/img/leela-zero.webp",
            profileOverride = "https://ramachess.com/chess-engines/leela-chess-zero/"),
        EngineSpec("koivisto", "Koivisto 9", "libkoivisto.so", "koivisto-default.net", BASE + "koivisto9-default.bin", 12_585_988,
            "cbca457c7e0f1cb9b2ff9a84c2e733479aafed3349cc44eac4fa0dd6af17dab7", "Kim Kåhre, Finn Eggers", "GPL-3.0 (net MIT)",
            "https://github.com/Luecx/Koivisto/tree/v9.0", female = false, about = "Sharp and fast. A top-20 engine.", elo = 3500),
        EngineSpec("clover", "Clover 9.1", "libclover.so", "clover-quantised.nnue", BASE + "clover91-quantised.bin", 13_806_144,
            "605aa6d9cc676f299a81e048e3c4c4cca8c9899c977b2d49a7bb0c0de202b114", "Luca Metehau", "GPL-3.0",
            "https://github.com/lucametehau/CloverEngine/tree/v9.1", female = true, about = "Calm, deep and very strong.", elo = 3550),
        EngineSpec("igel", "Igel 3.8", "libigel.so", "igel-6b953e78.standard", BASE + "igel38-6b953e78.bin", 110_513_572,
            "6b953e786f925e9df8a641b170087aae1b40071bd3495ba3b91737756b9f06d3", "Volodymyr Shcherbyna", "GPL-3.0",
            "https://github.com/vshcherbyna/igel/tree/3.8.0", female = false, about = "A patient positional player with a big brain.", elo = 3450),
        EngineSpec("berserk", "Berserk 14", "libberserk.so", "berserk-9b84c340af7e.nn", BASE + "berserk14-9b84c340af7e.bin", 25_201_924,
            "9b84c340af7e45f6e07f0046235ccb327f4ae0840c8ee2c4b97b99121e5c5084", "Jay Honnold", "GPL-3.0",
            "https://github.com/jhonnold/berserk/tree/14", female = false, about = "Wild attacker. One of the strongest engines in the world.", elo = 3600),
        EngineSpec("ethereal", "Ethereal 14", "libethereal.so", null, null, 0, null, "Andrew Grant", "GPL-3.0",
            "https://github.com/AndyGrant/Ethereal/tree/v14.00", female = false, about = "Built in. Clean, classical and quick to answer.", elo = 3200),
        EngineSpec("caissa", "Caissa 2.0", "libcaissa.so", "caissa-eval-ml-8-152B-spsa.pnn", BASE + "caissa20-ee9f6bbb.bin", 75_703_872,
            "ee9f6bbb0ef6cd1f38a13cf095340968c2ad18d0fa1359d493043e61acc829fa", "Michal Witanowski", "MIT",
            "https://github.com/Witek902/Caissa/tree/2.0", female = true, about = "Named after the goddess of chess. Elegant and very strong.", elo = 3550),
        EngineSpec("rubichess", "RubiChess", "librubichess.so", "rubichess-nn-bc638d5ec9-20240730.nnue", BASE + "rubichess-bc638d5ec9.bin", 21_233_797,
            "bc638d5ec9f15e5de7a4d1c32f7208e4e7cf889e566d225309915ae38a6542b5", "Andreas Matthies", "GPL-3.0",
            "https://github.com/Matthies/RubiChess/tree/20240817", female = true, about = "Bright and tactical. Loves open positions.",
            netOption = "NNUENetpath", elo = 3450),
        EngineSpec("sf18", "Stockfish 18", "libsf18.so", "sf18-nn-c288c895ea92.nnue", BASE + "sf18-nn-c288c895ea92.bin", 108_919_594,
            "c288c895ea924429ea9092e3f36b2b3c1f00f2a3a4c759ff7e57e79e3b43e4a7", "The Stockfish developers", "GPL-3.0",
            "https://github.com/official-stockfish/Stockfish/tree/sf_18", female = false, about = "The champion before 19.", canLimitElo = true, elo = 3640,
            net2File = "sf18-nn-37f18f62d772.nnue", net2Url = BASE + "sf-nn-37f18f62d772.bin", net2Bytes = 3_519_630,
            net2Sha256 = "37f18f62d772f3107e1d6aaca3898c130c3c86f2ab63e6555fbbca20635a899d"),
        EngineSpec("sf171", "Stockfish 17.1", "libsf171.so", "sf171-nn-1c0000000000.nnue", BASE + "sf171-nn-1c0000000000.bin", 74_874_478,
            "1c0000000000a67d629999d932d0c373f7450ce43cd12d0562868f4eaf9ae2ad", "The Stockfish developers", "GPL-3.0",
            "https://github.com/official-stockfish/Stockfish/tree/sf_17.1", female = false, about = "A classic Stockfish.", canLimitElo = true, elo = 3630,
            net2File = "sf171-nn-37f18f62d772.nnue", net2Url = BASE + "sf-nn-37f18f62d772.bin", net2Bytes = 3_519_630,
            net2Sha256 = "37f18f62d772f3107e1d6aaca3898c130c3c86f2ab63e6555fbbca20635a899d"),
        EngineSpec("stormphrax", "Stormphrax 8", "libstormphrax.so", "stormphrax-undertown.nnue", BASE + "stormphrax8-undertown.bin", 55_914_848,
            "04d651e078b7c7334709dbd772d40a23c0a5480e93e19521a03020c7d633f2cf", "Ciekce", "GPL-3.0",
            "https://github.com/Ciekce/Stormphrax/tree/v8.0.0", female = false, about = "A storm of tactics.", elo = 3550),
        EngineSpec("seer", "Seer 2.8", "libseer.so", "seer-q0x35ddef41.bin", BASE + "seer28-q0x35ddef41.bin", 75_524_552,
            "f2a63c40d58bc74e630fc40be9385fb5789d129f30aa2b98b024a0f8f78ec185", "Connor McMonigle", "GPL-3.0",
            "https://github.com/connormcmonigle/seer-nnue/tree/v2.8.0", female = true, about = "She sees far ahead.", elo = 3450,
            netOption = "QuantizedWeights"),
        EngineSpec("arasan", "Arasan 26", "libarasan.so", "arasan-arasanv8-20261005.nnue", BASE + "arasan26-arasanv8.bin", 25_024_576,
            "1f98bc6c1ac615646d66d409e138225c56765ad0c1065f1ce20a22a56c631927", "Jon Dart", "MIT",
            "https://github.com/jdart1/arasan-chess/tree/v26.1", female = false, about = "A veteran engine, solid and wise.", canLimitElo = true, elo = 3450,
            netOption = "NNUE file"),
        EngineSpec("laser", "Laser 1.7", "liblaser.so", null, null, 0, null, "Jeffrey An, Michael An", "GPL-3.0",
            "https://github.com/jeffreyan11/laser-chess-engine/tree/v1.7", female = true, about = "Built in. Sharp and precise, a classical engine.", elo = 3250),
        EngineSpec("rodent", "Rodent IV 0.33", "librodent.so", null, null, 0, null,
            "Pawel Koziol, Bernhard C. Maerz (based on Sungorus by Pablo Vazquez)", "GPL-3.0-or-later",
            "https://github.com/nescitus/rodent-iv/tree/e8d84c8c8c189a1cf4eb27c578fc573af3b916d2", female = false,
            about = "Built in. Old-school rodent that gnaws through positions.", elo = 3030),
        EngineSpec("obsidian", "Obsidian 16", "libobsidian.so", "obsidian-net87perm.bin", BASE + "obsidian16-net87perm.bin", 30_905_920,
            "26cc34cc2f8df06d2c0c0cc0c2fade6cd354326c5c73e363fa6284d3e3362b16", "Gabriele Lombardo", "GPL-3.0",
            "https://github.com/gab8192/Obsidian/tree/v16.0", female = false, about = "Dark, hard and razor sharp.", elo = 3600),
        EngineSpec("plentychess", "PlentyChess 8", "libplentychess.so", "plentychess-0178r.bin", BASE + "plentychess8-0178r.bin", 47_804_242,
            "663e0531ac71c6c7c6d3bc4f1fac923bf69136f9786fa1da5c4ac25382aee54b", "Yoshie2000", "GPL-3.0",
            "https://github.com/Yoshie2000/PlentyChess/tree/b-v8.0.0", female = false, about = "Plenty of power. One of the very best.", elo = 3620),
        EngineSpec("alexandria", "Alexandria 9", "libalexandria.so", "alexandria-nn.net", BASE + "alexandria91-nn.bin", 37_983_776,
            "c7a2b6ca795818ee563a9d5b99ce194fbbdfabbe601eaeefe03a4f5fb4571486", "PGG106", "GPL-3.0",
            "https://github.com/PGG106/Alexandria/tree/v9.1.0", female = true, about = "Queen of the library: deep and wise.", elo = 3580),
        EngineSpec("reckless", "Reckless", "libreckless.so", "reckless-v54-5478683c.nnue", BASE + "reckless09-v54.bin", 63_266_880,
            "5478683cb1bababde29ae8f29468a99846726548fc6a0ed54cac40ab6d38efbf", "codedeliveryservice", "AGPL-3.0",
            "https://github.com/codedeliveryservice/Reckless", female = false, about = "Fearless and razor sharp. A top engine of the world.", elo = 3650),
        EngineSpec("viridithas", "Viridithas", "libviridithas.so", "viridithas-sandhi-s2-b200.nnue.zst", BASE + "viridithas20-sandhi.bin", 52_442_657,
            "066c172e22c25ee3d3b4084ad44ff761426f906a9c536cabd0127d17413d0585", "Cosmo Bobak", "MIT",
            "https://github.com/cosmobobak/viridithas", female = false, about = "Venom-green and relentless. Very strong.", elo = 3600),
        EngineSpec("weiss", "Weiss 2.0", "libweiss.so", null, null, 0, null, "Terje Kirstihagen", "GPL-3.0",
            "https://github.com/TerjeKir/weiss/tree/v2.0", female = true, about = "Built in, tiny and quick. A classical engine with no brain file.", elo = 3150),
        // dec04: 11 more engines (iOS ports), strongest first. Net-less / embedded-net ones are built in;
        // Halogen, Renegade and Minic download their net from ramachess.com.
        EngineSpec("halogen", "Halogen 16", "libhalogen.so", "halogen-150521a9.nn", BASE + "halogen16-150521a9.bin", 19_305_792,
            "150521a9957beb7fe90395dd5b134f75cde4e6dfc95e5d5fdee80031e7c7c9cb", "Kieren Pearson", "GPL-3.0-only",
            "https://github.com/KierenP/Halogen/tree/v16", female = false, about = "Sharp NNUE engine from New Zealand.", elo = 3590,
            imageOverride = "https://ramachess.com/bots/img/halogen.webp?v=14"),
        EngineSpec("renegade", "Renegade 1.3.1", "librenegade.so", "renegade-net-36.bin", BASE + "renegade131-87cefa667e1c.bin", 34_460_864,
            "87cefa667e1cc99f181a8f7987e97de48c697fb51d13a9b80883275c38ec0a5c", "Krisztián Peőcz", "MIT",
            "https://github.com/pkrisz99/Renegade/tree/v1.3.1", female = false, about = "Lighthearted name, ruthless attacking play.", elo = 3540,
            imageOverride = "https://ramachess.com/bots/img/renegade.webp?v=14"),
        EngineSpec("patricia", "Patricia 5.1", "libpatricia.so", null, null, 0, null, "Adam Kulju", "MIT",
            "https://github.com/Adam-Kulju/Patricia/tree/5.1", female = true, about = "Built in. Built to play the most aggressive chess.", elo = 3490,
            imageOverride = "https://ramachess.com/bots/img/patricia.webp?v=14"),
        EngineSpec("texel", "Texel 1.12", "libtexel.so", null, null, 0, null, "Peter Österlund", "GPL-3.0-or-later",
            "https://github.com/peterosterlund2/texel/tree/1.12", female = false, about = "Built in. Swedish veteran engine, refined for over a decade.", elo = 3480,
            imageOverride = "https://ramachess.com/bots/img/texel.webp?v=14"),
        EngineSpec("winter", "Winter 5.0", "libwinter.so", null, null, 0, null, "Jonathan Rosenthal", "GPL-3.0-or-later",
            "https://github.com/rosenthj/Winter/tree/v5.0", female = true, about = "Built in. Quiet strategist that weighs win, draw and loss.", elo = 3470,
            imageOverride = "https://ramachess.com/bots/img/winter.webp?v=14"),
        EngineSpec("minic", "Minic 3.46", "libminic.so", "minic-nihilist-nugget.bin", BASE + "minic346-cd9c69d0ad85.bin", 151_049_100,
            "cd9c69d0ad8598f495cd7ca1ba7040a06dd6a1f27bec614e115ef9c5e997e996", "Vivien Clauzon", "GPL-3.0-only",
            "https://github.com/tryingsomestuff/Minic/tree/3.46", female = true, about = "French minimalist grown into a tactical beast.", elo = 3440,
            netOption = "NNUEFile", imageOverride = "https://ramachess.com/bots/img/minic.webp?v=14"),
        EngineSpec("altair", "Altair 7.0.0", "libaltair.so", null, null, 0, null, "Alexander Tian", "MIT",
            "https://github.com/Alex2262/AltairChessEngine/tree/v7.0.0", female = true, about = "Built in. Young star with a sharp NNUE.", elo = 3420,
            imageOverride = "https://ramachess.com/bots/img/altair.webp?v=14"),
        EngineSpec("marvin", "Marvin 6.3.0", "libmarvin.so", null, null, 0, null, "Martin Danielsson", "GPL-3.0-or-later",
            "https://github.com/bmdanielsson/marvin-chess/tree/v6.3.0", female = false, about = "Built in. Lean, fast C engine with a compact NNUE.", elo = 3400,
            imageOverride = "https://ramachess.com/bots/img/marvin.webp?v=14"),
        EngineSpec("smallbrain", "Smallbrain 7.0", "libsmallbrain.so", null, null, 0, null, "Max (Disservin)", "GPL-3.0",
            "https://github.com/Disservin/Smallbrain/tree/7.0.0", female = true, about = "Built in. Small brain, surprisingly big punch.", elo = 3380,
            imageOverride = "https://ramachess.com/bots/img/smallbrain.webp?v=14"),
        EngineSpec("xiphos", "Xiphos 0.6", "libxiphos.so", null, null, 0, null, "Milos Tatarevic", "GPL-3.0-or-later",
            "https://github.com/milostatarevic/xiphos/tree/v0.6", female = false, about = "Built in. Serbian speed demon with a sharp blade.", elo = 3300,
            imageOverride = "https://ramachess.com/bots/img/xiphos.webp?v=14"),
        EngineSpec("demolito", "Demolito 2021-10-04", "libdemolito.so", null, null, 0, null, "Lucas Braesch", "GPL-3.0-or-later",
            "https://github.com/lucasart/Demolito/tree/20211004", female = false, about = "Built in. Lean, mean, wrecking-ball tactician.", elo = 3150,
            imageOverride = "https://ramachess.com/bots/img/demolito.webp?v=14"),
    )

    fun spec(id: String): EngineSpec? = ALL.firstOrNull { it.id == id }
    /** Inside the app itself (no brain file to fetch). */
    fun builtIn(s: EngineSpec): Boolean = s.netFile == null
    /** What a download of this engine costs. */
    fun sizeOf(s: EngineSpec): Long = s.downloadBytes

    /** The engine's program is in this APK for this phone's CPU (lc0 ships for arm64 only, nov04). */
    fun programInApk(lib: String): Boolean = only?.let { lib == it.lib }
        ?: if (links) com.ramachess.platform.platformInAppEngine(lib) != null else runCatching {
        val dir = appContext?.applicationInfo?.nativeLibraryDir ?: return true
        File(dir, lib).exists()
    }.getOrDefault(true)
    @Volatile var appContext: Context? = null

    // dec05: an uncaught exception ends the whole app on iOS - log it instead
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob() + kotlinx.coroutines.CoroutineExceptionHandler { _, e -> android.util.Log.e("EngineStore", "download job failed", e) })
    // ramachess.com sits behind Cloudflare, which can 403 OkHttp's own "okhttp/4.x" User-Agent (the same
    // reason TrainingApi / ContentStore send a browser UA). Owner nov06: "some engines, Igel too, failed to download".
    private const val UA = "Mozilla/5.0 (Linux; Android 13) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"
    private val http by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true).followSslRedirects(true)
            .addInterceptor { c ->
                c.proceed(c.request().newBuilder().header("User-Agent", UA).header("Accept", "*/*")
                    .header("Accept-Encoding", "identity").build())   // raw bytes: size, Range and sha stay exact
            }
            .build()
    }

    /** Download progress per engine id: 0..1, or -1 = failed. Missing = not downloading. */
    private val _progress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val progress: StateFlow<Map<String, Float>> = _progress.asStateFlow()
    /** Why the last download of an engine failed (short English, shown under "Download failed"). */
    private val _errors = MutableStateFlow<Map<String, String>>(emptyMap())
    val errors: StateFlow<Map<String, String>> = _errors.asStateFlow()
    /** Bumped when something is installed or deleted, so screens re-read the disk. */
    private val _version = MutableStateFlow(0)
    val version: StateFlow<Int> = _version.asStateFlow()

    private fun dir(ctx: Context) = File(ctx.filesDir, DIR).apply { mkdirs() }
    fun netPath(ctx: Context, s: EngineSpec): File? = s.netFile?.let { File(dir(ctx), it) }
    fun net2Path(ctx: Context, s: EngineSpec): File? = s.net2File?.let { File(dir(ctx), it) }

    private data class Part(val file: File, val url: String, val bytes: Long, val sha: String?)
    private fun parts(ctx: Context, s: EngineSpec): List<Part> = listOfNotNull(
        s.netUrl?.let { u -> netPath(ctx, s)?.let { Part(it, u, s.netBytes, s.netSha256 ?: shaFromName(s.netFile)) } },
        s.net2Url?.let { u -> net2Path(ctx, s)?.let { Part(it, u, s.net2Bytes, s.net2Sha256 ?: shaFromName(s.net2File)) } },
    )
    /** Stockfish names its brains after their own sha256 (first 12 letters). */
    private fun shaFromName(n: String?) = n?.substringAfterLast("nn-", "")?.removeSuffix(".nnue")?.takeIf { it.length == 12 }

    /** True when the engine can run: its program is in the APK and its brain files (if any) are on the phone. */
    fun isInstalled(ctx: Context, s: EngineSpec): Boolean = only?.let { s.lib == it.lib } ?:
        (if (links) programInApk(s.lib) else programFile(ctx, s).exists()) &&
            parts(ctx, s).all { it.file.exists() && it.file.length() == it.bytes }

    fun isInstalled(ctx: Context, id: String): Boolean = spec(id)?.let { isInstalled(ctx, it) } == true

    fun programFile(ctx: Context, s: EngineSpec) = File(ctx.applicationInfo.nativeLibraryDir, s.lib)

    /** Space the engine takes on the phone now (program + downloaded brains). */
    fun usedBytes(ctx: Context, s: EngineSpec): Long =
        programFile(ctx, s).let { if (it.exists()) it.length() else 0L } + parts(ctx, s).sumOf { if (it.file.exists()) it.file.length() else 0L }

    fun totalUsed(ctx: Context): Long = ALL.sumOf { usedBytes(ctx, it) }
    fun freeBytes(ctx: Context): Long = ctx.filesDir.usableSpace

    /** Engines the user can pick right now (installed), the defaults first. */
    fun installed(ctx: Context): List<EngineSpec> = ALL.filter { isInstalled(ctx, it) }

    /** Every downloaded brain can be deleted (owner, oct22: Stockfish 19 too); only the built-in Lite stays. */
    fun canDelete(s: EngineSpec) = s.netFile != null

    fun delete(ctx: Context, s: EngineSpec): Boolean {
        if (!canDelete(s)) return false
        var ok = true
        parts(ctx, s).forEach {
            if (it.file.exists() && !it.file.delete()) ok = false
            File(it.file.parentFile, it.file.name + ".part").delete()   // a half download too
        }
        _version.value++
        // Stockfish 19's brain gone: every bot and the Analyser fall back to the built-in Lite.
        if (s.id == "sf19") StockfishEngine.getInstance(ctx.applicationContext).reloadBinary()
        return ok
    }

    /** Starts (or keeps going) the brain download. [onDone] gets true when it is installed. */
    fun download(ctx: Context, s: EngineSpec, onDone: ((Boolean) -> Unit)? = null) {
        // owner dec05: free users cannot download any engine but Stockfish 19 (+ Lite); the buttons show the Pro lock, this is the guard
        if (com.ramachess.app.data.EnginePlan.engineLocked(s.id)) { onDone?.invoke(false); return }
        val todo = parts(ctx, s)
        if (todo.isEmpty()) return
        val now = _progress.value[s.id]
        if (now != null && now >= 0f) return                  // already running
        _errors.update { it - s.id }
        // what is still missing (a half-downloaded .part is resumed, so it does not count)
        val need = todo.sumOf { p ->
            if (p.file.exists() && p.file.length() == p.bytes) 0L
            else p.bytes - File(p.file.parentFile, p.file.name + ".part").let { if (it.exists()) it.length().coerceAtMost(p.bytes) else 0L }
        }
        if (freeBytes(ctx) < need + 30_000_000L) {
            _errors.update { it + (s.id to "Not enough free space: ${formatBytes(need + 30_000_000L)} needed, ${formatBytes(freeBytes(ctx))} free.") }
            set(s.id, -1f); onDone?.invoke(false); return
        }
        set(s.id, 0f)
        val app = ctx.applicationContext
        scope.launch {
            val total = todo.sumOf { it.bytes }.toFloat()
            var before = 0L
            var ok = true
            for (part in todo) {
                if (part.file.exists() && part.file.length() == part.bytes) { before += part.bytes; continue }
                val why = fetch(s.id, part, before, total)
                if (why != null) {
                    ok = false
                    android.util.Log.w("EngineStore", "download ${s.id} ${part.url} failed: $why")
                    _errors.update { it + (s.id to why) }
                    break
                }
                before += part.bytes
            }
            set(s.id, if (ok) 1f else -1f)
            if (ok) {
                _version.value++
                clear(s.id)
                // Stockfish's own brain arrived: the main engine switches from Lite to full strength.
                if (s.id == "sf19") StockfishEngine.getInstance(app).reloadBinary()
            }
            onDone?.invoke(ok)
        }
    }

    /**
     * One brain file: download to .part, check size + sha256, then put it in place. Returns null when done,
     * else the reason it failed. A dropped connection is retried (5 tries, 2-16 s apart) and RESUMED from the
     * bytes already in the .part file (Range), so a 110 MB brain (Igel) survives a Wi-Fi blip; the .part is
     * kept after a failure too, so the next tap on Download goes on from there.
     */
    private fun fetch(id: String, p: Part, before: Long, total: Float): String? {
        val tmp = File(p.file.parentFile, p.file.name + ".part")
        var why = "No internet connection."
        for (attempt in 0 until 5) {
            if (attempt > 0) try { Thread.sleep(2000L shl (attempt - 1)) } catch (_: jcompat.lang.InterruptedException) { return why }
            if (tmp.exists() && tmp.length() > p.bytes) tmp.delete()
            why = try {
                fetchOnce(id, p, tmp, before, total) ?: return null
            } catch (_: jcompat.net.UnknownHostException) { "No internet connection."
            } catch (_: jcompat.net.SocketTimeoutException) { "The connection is too slow (timed out)."
            } catch (_: jcompat.net.ssl.SSLException) { "Secure connection failed (check the phone's date and time)."
            } catch (_: jcompat.io.IOException) { "The connection was lost."
            } catch (t: Throwable) { "Error: " + (t.message ?: t.javaClass.simpleName) }
            // 403 (blocked), 404 (file missing): another try gives the same answer
            if (why.startsWith("Server answered 4") && !why.startsWith("Server answered 408") && !why.startsWith("Server answered 429")) break
        }
        return why
    }

    private fun fetchOnce(id: String, p: Part, tmp: File, before: Long, total: Float): String? {
        var have = if (tmp.exists()) tmp.length() else 0L
        val hs = mutableListOf("User-Agent" to UA, "Accept" to "*/*", "Accept-Encoding" to "identity")   // raw bytes: size, Range and sha stay exact
        if (have in 1 until p.bytes) hs += "Range" to "bytes=$have-"
        val md = MessageDigest.getInstance("SHA-256")
        var refused: String? = null
        var wrongSize = false
        var out: jcompat.io.FileOutputStream? = null
        var got = 0L
        var lastShown = -1f
        try {
            // owner dec05: streamed to the .part file as it arrives (the progress moves, a cut line keeps what came)
            com.ramachess.platform.NetCore.downloadBlocking(p.url, hs, 60_000, onHead = { code, h ->
                when {
                    code == 416 -> { tmp.delete(); refused = "The download did not match (416), starting again."; false }
                    code !in 200..299 -> { refused = "Server answered $code" + if (code == 403) " (blocked)." else "."; false }
                    h("Content-Type").orEmpty().startsWith("text/html") -> { refused = "Server answered $code with a web page, not the file."; false }
                    else -> {
                        val resume = have > 0 && code == 206 && h("Content-Range").orEmpty().startsWith("bytes $have-")
                        if (!resume) have = 0L
                        if (resume) tmp.inputStream().use { inp ->              // hash the bytes we already have
                            val b = ByteArray(1 shl 16)
                            var left = have
                            while (left > 0) { val n = inp.read(b, 0, minOf(b.size.toLong(), left).toInt()); if (n < 0) break; md.update(b, 0, n); left -= n }
                        }
                        got = have
                        out = jcompat.io.FileOutputStream(tmp, resume)
                        set(id, ((before + got) / total).coerceIn(0f, 0.99f))
                        true
                    }
                }
            }, onBytes = { b, n ->
                if (got + n > p.bytes) { wrongSize = true; false }
                else {
                    out!!.write(b, 0, n); md.update(b, 0, n); got += n
                    val pr = ((before + got) / total).coerceIn(0f, 0.99f)
                    if (pr - lastShown >= 0.01f) { lastShown = pr; set(id, pr) }
                    true
                }
            })
        } finally {
            try { out?.close() } catch (_: Throwable) {}
        }
        refused?.let { return it }
        if (out == null) return "Empty answer from the server."
        if (wrongSize) { tmp.delete(); return "The file on the server has the wrong size." }
        if (got != p.bytes) return "The connection was lost."      // .part stays: the next try resumes
        val hex = md.digest().joinToString("") { "%02x".format(it) }
        if (p.sha != null && !hex.startsWith(p.sha)) { tmp.delete(); return "The file check (sha256) failed." }
        p.file.delete()
        if (!tmp.renameTo(p.file)) return "Could not save the file on the phone."
        return null
    }

    private fun set(id: String, p: Float) { _progress.update { it + (id to p) } }
    private fun clear(id: String) { _progress.update { it - id } }
    fun dismissError(id: String) { if ((_progress.value[id] ?: 0f) < 0f) clear(id); _errors.update { it - id } }

    fun formatBytes(b: Long): String = when {
        b >= 1_000_000_000L -> String.format(jcompat.util.Locale.US, "%.1f GB", b / 1e9)
        b >= 1_000_000L -> String.format(jcompat.util.Locale.US, "%.1f MB", b / 1e6)
        b >= 1_000L -> String.format(jcompat.util.Locale.US, "%.0f KB", b / 1e3)
        else -> "$b B"
    }
}
