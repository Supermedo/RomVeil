package com.glyph.launcher.domain.model

/**
 * Every console RomVeil knows about.
 *
 * Each platform carries everything the rest of the app needs, so the scraper,
 * scanner and launcher never keep their own `when (platform)` tables:
 *  - file extensions and folder-name aliases (used to auto-detect the console)
 *  - metadata-provider ids (ScreenScraper, TheGamesDB, RAWG, MobyGames, LibRetro)
 *  - the emulators that can run it, best first
 *  - RetroArch core file names, best first
 */
enum class Platform(
    val tag: String,
    val displayName: String,
    val shortLabel: String,
    val extensions: Set<String>,
    val folderAliases: Set<String>,
    val screenScraperId: Int,
    val theGamesDbId: Int?,
    val rawgId: Int?,
    val mobyGamesId: Int?,
    val libRetroName: String?,
    val retroArchCores: List<String>,
    val defaultEmulators: List<EmulatorInfo>
) {
    NES(
        tag = "nes",
        displayName = "Nintendo Entertainment System",
        shortLabel = "NES",
        extensions = setOf(".nes", ".fds", ".unf", ".zip", ".7z"),
        folderAliases = setOf("nes", "famicom", "fc", "nintendoentertainmentsystem"),
        screenScraperId = 3,
        theGamesDbId = 7,
        rawgId = 49,
        mobyGamesId = 22,
        libRetroName = "Nintendo - Nintendo Entertainment System",
        retroArchCores = listOf("fceumm", "nestopia", "mesen"),
        defaultEmulators = listOf(
            EmulatorInfo("com.explusalpha.NesEmu", "NES.emu"),
            EmulatorInfo("com.nostalgiaemulators.nesfull", "Nostalgia.NES Pro"),
            EmulatorInfo("com.nostalgiaemulators.neslite", "Nostalgia.NES"),
        ) + RETROARCH
    ),

    SNES(
        tag = "snes",
        displayName = "Super Nintendo",
        shortLabel = "SNES",
        extensions = setOf(".sfc", ".smc", ".zip", ".7z"),
        folderAliases = setOf("snes", "sfc", "superfamicom", "supernintendo", "supernes"),
        screenScraperId = 4,
        theGamesDbId = 6,
        rawgId = 79,
        mobyGamesId = 15,
        libRetroName = "Nintendo - Super Nintendo Entertainment System",
        retroArchCores = listOf("snes9x", "snes9x2010", "bsnes"),
        defaultEmulators = listOf(
            EmulatorInfo("com.explusalpha.Snes9xPlus", "Snes9x EX+"),
            EmulatorInfo("com.neutronemulation.super_retro_16", "SuperRetro16"),
        ) + RETROARCH
    ),

    N64(
        tag = "n64",
        displayName = "Nintendo 64",
        shortLabel = "N64",
        extensions = setOf(".n64", ".z64", ".v64", ".zip", ".7z"),
        folderAliases = setOf("n64", "nintendo64"),
        screenScraperId = 14,
        theGamesDbId = 3,
        rawgId = 83,
        mobyGamesId = 9,
        libRetroName = "Nintendo - Nintendo 64",
        retroArchCores = listOf("mupen64plus_next_gles3", "mupen64plus_next", "parallel_n64"),
        defaultEmulators = listOf(
            EmulatorInfo("org.mupen64plusae.v3.fzurita", "Mupen64Plus FZ (M64+)"),
        ) + RETROARCH
    ),

    GB(
        tag = "gb",
        displayName = "Game Boy",
        shortLabel = "GB",
        extensions = setOf(".gb", ".zip", ".7z"),
        folderAliases = setOf("gb", "gameboy"),
        screenScraperId = 9,
        theGamesDbId = 4,
        rawgId = 26,
        mobyGamesId = 10,
        libRetroName = "Nintendo - Game Boy",
        retroArchCores = listOf("gambatte", "sameboy", "mgba"),
        defaultEmulators = GAMEBOY_EMULATORS + RETROARCH
    ),

    GBC(
        tag = "gbc",
        displayName = "Game Boy Color",
        shortLabel = "GBC",
        extensions = setOf(".gbc", ".zip", ".7z"),
        folderAliases = setOf("gbc", "gameboycolor", "gameboycolour"),
        screenScraperId = 10,
        theGamesDbId = 41,
        rawgId = 43,
        mobyGamesId = 11,
        libRetroName = "Nintendo - Game Boy Color",
        retroArchCores = listOf("gambatte", "sameboy", "mgba"),
        defaultEmulators = GAMEBOY_EMULATORS + RETROARCH
    ),

    GBA(
        tag = "gba",
        displayName = "Game Boy Advance",
        shortLabel = "GBA",
        extensions = setOf(".gba", ".zip", ".7z"),
        folderAliases = setOf("gba", "gameboyadvance"),
        screenScraperId = 12,
        theGamesDbId = 5,
        rawgId = 24,
        mobyGamesId = 12,
        libRetroName = "Nintendo - Game Boy Advance",
        retroArchCores = listOf("mgba", "gpsp", "vba_next"),
        defaultEmulators = listOf(
            EmulatorInfo("com.explusalpha.GbaEmu", "GBA.emu"),
            EmulatorInfo("com.fastemulator.gba", "My Boy!"),
            EmulatorInfo("com.fastemulator.gbafree", "My Boy! Lite"),
            EmulatorInfo("it.dbtecno.pizzaboygbapro", "Pizza Boy GBA Pro"),
        ) + RETROARCH
    ),

    NDS(
        tag = "nds",
        displayName = "Nintendo DS",
        shortLabel = "NDS",
        extensions = setOf(".nds", ".zip", ".7z"),
        folderAliases = setOf("nds", "ds", "nintendods"),
        screenScraperId = 15,
        theGamesDbId = 8,
        rawgId = 9,
        mobyGamesId = 44,
        libRetroName = "Nintendo - Nintendo DS",
        retroArchCores = listOf("melondsds", "melonds", "desmume2015", "desmume"),
        defaultEmulators = listOf(
            EmulatorInfo("com.dsemu.drastic", "DraStic"),
            EmulatorInfo("me.magnum.melonds", "melonDS"),
        ) + RETROARCH
    ),

    N3DS(
        tag = "3ds",
        displayName = "Nintendo 3DS",
        shortLabel = "3DS",
        extensions = setOf(".3ds", ".cci", ".cxi", ".app", ".cia", ".zip", ".7z"),
        folderAliases = setOf("3ds", "n3ds", "nintendo3ds"),
        screenScraperId = 17,
        theGamesDbId = 4912,
        rawgId = 8,
        mobyGamesId = 101,
        libRetroName = "Nintendo - Nintendo 3DS",
        retroArchCores = listOf("citra"),
        defaultEmulators = listOf(
            EmulatorInfo("org.citra.citra_emu", "Citra"),
            EmulatorInfo("org.citra.citra_emu.canary", "Citra Canary"),
            EmulatorInfo("io.github.lime3ds.android", "Lime3DS", "https://github.com/Lime3DS/Lime3DS/releases"),
            EmulatorInfo("org.panda3ds.pandroid", "Panda3DS", "https://github.com/wheremyfoodat/Panda3DS/releases"),
        ) + RETROARCH
    ),

    SWITCH(
        tag = "switch",
        displayName = "Nintendo Switch",
        shortLabel = "SWITCH",
        extensions = setOf(".nsp", ".xci", ".nca", ".nsz", ".xcz"),
        folderAliases = setOf("switch", "nswitch", "nintendoswitch", "ns"),
        screenScraperId = 225,
        theGamesDbId = 4971,
        rawgId = 7,
        mobyGamesId = 203,
        libRetroName = null,
        retroArchCores = emptyList(),
        defaultEmulators = listOf(
            EmulatorInfo("dev.eden.eden_emulator", "Eden", "https://eden-emu.dev/"),
            EmulatorInfo("dev.legacy.eden_emulator", "Eden (Legacy)", "https://eden-emu.dev/"),
            EmulatorInfo("org.yuzu.yuzu_emu", "Yuzu", "https://github.com/yuzu-mirror/yuzu-android/releases"),
            EmulatorInfo("dev.suyu.suyu_emu", "Suyu", "https://github.com/suyu-emu/suyu/releases"),
            EmulatorInfo("dev.uzuy.edge", "Uzuy Edge", "https://github.com/uzuy-emu/uzuy/releases"),
            EmulatorInfo("skyline.emu", "Skyline", "https://github.com/skyline-emu/skyline/releases"),
        )
    ),

    MASTER_SYSTEM(
        tag = "mastersystem",
        displayName = "Sega Master System",
        shortLabel = "SMS",
        extensions = setOf(".sms", ".zip", ".7z"),
        folderAliases = setOf("mastersystem", "sms", "segamastersystem", "markiii"),
        screenScraperId = 2,
        theGamesDbId = 35,
        rawgId = 74,
        mobyGamesId = 26,
        libRetroName = "Sega - Master System - Mark III",
        retroArchCores = listOf("genesis_plus_gx", "picodrive", "smsplus"),
        defaultEmulators = listOf(EmulatorInfo("com.explusalpha.MdEmu", "MD.emu")) + RETROARCH
    ),

    GAME_GEAR(
        tag = "gamegear",
        displayName = "Sega Game Gear",
        shortLabel = "GG",
        extensions = setOf(".gg", ".zip", ".7z"),
        folderAliases = setOf("gamegear", "gg", "segagamegear"),
        screenScraperId = 21,
        theGamesDbId = 20,
        rawgId = 77,
        mobyGamesId = 25,
        libRetroName = "Sega - Game Gear",
        retroArchCores = listOf("genesis_plus_gx", "picodrive"),
        defaultEmulators = listOf(EmulatorInfo("com.explusalpha.MdEmu", "MD.emu")) + RETROARCH
    ),

    GENESIS(
        tag = "genesis",
        displayName = "Sega Genesis / Mega Drive",
        shortLabel = "GENESIS",
        extensions = setOf(".md", ".gen", ".smd", ".bin", ".zip", ".7z"),
        folderAliases = setOf("genesis", "megadrive", "md", "segagenesis", "segamegadrive"),
        screenScraperId = 1,
        theGamesDbId = 18,
        rawgId = 167,
        mobyGamesId = 16,
        libRetroName = "Sega - Mega Drive - Genesis",
        retroArchCores = listOf("genesis_plus_gx", "picodrive"),
        defaultEmulators = listOf(EmulatorInfo("com.explusalpha.MdEmu", "MD.emu")) + RETROARCH
    ),

    SEGA_CD(
        tag = "segacd",
        displayName = "Sega CD / Mega-CD",
        shortLabel = "SEGA CD",
        extensions = setOf(".cue", ".chd", ".iso", ".m3u"),
        folderAliases = setOf("segacd", "megacd", "scd"),
        screenScraperId = 20,
        theGamesDbId = 21,
        rawgId = 119,
        mobyGamesId = 20,
        libRetroName = "Sega - Mega-CD - Sega CD",
        retroArchCores = listOf("genesis_plus_gx", "picodrive"),
        defaultEmulators = listOf(EmulatorInfo("com.explusalpha.MdEmu", "MD.emu")) + RETROARCH
    ),

    SEGA32X(
        tag = "32x",
        displayName = "Sega 32X",
        shortLabel = "32X",
        extensions = setOf(".32x", ".zip", ".7z"),
        folderAliases = setOf("32x", "sega32x"),
        screenScraperId = 19,
        theGamesDbId = 33,
        rawgId = 117,
        mobyGamesId = 21,
        libRetroName = "Sega - 32X",
        retroArchCores = listOf("picodrive"),
        defaultEmulators = listOf(EmulatorInfo("com.explusalpha.MdEmu", "MD.emu")) + RETROARCH
    ),

    SATURN(
        tag = "saturn",
        displayName = "Sega Saturn",
        shortLabel = "SATURN",
        extensions = setOf(".cue", ".chd", ".iso", ".m3u", ".zip", ".7z"),
        folderAliases = setOf("saturn", "segasaturn", "ss"),
        screenScraperId = 22,
        theGamesDbId = 17,
        rawgId = 107,
        mobyGamesId = 23,
        libRetroName = "Sega - Saturn",
        retroArchCores = listOf("yabasanshiro", "yabause", "mednafen_saturn"),
        defaultEmulators = listOf(
            EmulatorInfo("org.devmiyax.yabasern.pro", "Yaba Sanshiro 2 Pro"),
            EmulatorInfo("org.devmiyax.yabasern", "Yaba Sanshiro 2"),
        ) + RETROARCH
    ),

    DREAMCAST(
        tag = "dreamcast",
        displayName = "Sega Dreamcast",
        shortLabel = "DC",
        extensions = setOf(".gdi", ".cdi", ".chd", ".m3u", ".zip", ".7z"),
        folderAliases = setOf("dreamcast", "dc", "segadreamcast"),
        screenScraperId = 23,
        theGamesDbId = 16,
        rawgId = 106,
        mobyGamesId = 8,
        libRetroName = "Sega - Dreamcast",
        retroArchCores = listOf("flycast", "flycast_gles2"),
        defaultEmulators = listOf(
            EmulatorInfo("io.recompiled.redream", "Redream"),
            EmulatorInfo("com.flycast.emulator", "Flycast"),
            EmulatorInfo("com.reicast.emulator", "Reicast"),
        ) + RETROARCH
    ),

    PSX(
        tag = "psx",
        displayName = "PlayStation",
        shortLabel = "PS1",
        extensions = setOf(".cue", ".pbp", ".chd", ".m3u", ".ecm", ".zip", ".7z"),
        folderAliases = setOf("psx", "ps1", "playstation", "playstation1", "sonyplaystation"),
        screenScraperId = 57,
        theGamesDbId = 10,
        rawgId = 27,
        mobyGamesId = 6,
        libRetroName = "Sony - PlayStation",
        retroArchCores = listOf("swanstation", "pcsx_rearmed", "mednafen_psx", "beetle_psx"),
        defaultEmulators = listOf(
            EmulatorInfo("com.github.stenzek.duckstation", "DuckStation"),
            EmulatorInfo("com.duckstation.shared", "DuckStation (legacy)"),
            EmulatorInfo("com.epsxe.ePSXe", "ePSXe"),
            EmulatorInfo("com.emulator.fpse", "FPse"),
            EmulatorInfo("com.emulator.fpse64", "FPse 64-bit"),
        ) + RETROARCH
    ),

    PS2(
        tag = "ps2",
        displayName = "PlayStation 2",
        shortLabel = "PS2",
        extensions = setOf(".iso", ".chd", ".gz", ".cso", ".7z"),
        folderAliases = setOf("ps2", "playstation2"),
        screenScraperId = 58,
        theGamesDbId = 11,
        rawgId = 15,
        mobyGamesId = 7,
        libRetroName = "Sony - PlayStation 2",
        retroArchCores = emptyList(),
        defaultEmulators = listOf(
            EmulatorInfo(
                "xyz.aethersx2.android",
                "NetherSX2",
                "https://github.com/Trixarian/NetherSX2-patch/releases"
            ),
            EmulatorInfo("net.pcsx2.android", "PCSX2"),
        )
    ),

    PSP(
        tag = "psp",
        displayName = "PlayStation Portable",
        shortLabel = "PSP",
        extensions = setOf(".iso", ".cso", ".chd", ".pbp", ".7z", ".zip"),
        folderAliases = setOf("psp", "playstationportable"),
        screenScraperId = 61,
        theGamesDbId = 13,
        rawgId = 17,
        mobyGamesId = 46,
        libRetroName = "Sony - PlayStation Portable",
        retroArchCores = listOf("ppsspp"),
        defaultEmulators = listOf(
            EmulatorInfo("org.ppsspp.ppsspp", "PPSSPP"),
            EmulatorInfo("org.ppsspp.ppssppgold", "PPSSPP Gold"),
            EmulatorInfo("org.ppsspp.ppsspplegacy", "PPSSPP Legacy"),
        ) + RETROARCH
    ),

    GAMECUBE(
        tag = "gamecube",
        displayName = "Nintendo GameCube",
        shortLabel = "GCN",
        extensions = setOf(".iso", ".gcm", ".gcz", ".ciso", ".rvz", ".7z"),
        folderAliases = setOf("gamecube", "gc", "gcn", "ngc"),
        screenScraperId = 13,
        theGamesDbId = 2,
        rawgId = 105,
        mobyGamesId = 14,
        libRetroName = "Nintendo - GameCube",
        retroArchCores = emptyList(),
        defaultEmulators = DOLPHIN
    ),

    WII(
        tag = "wii",
        displayName = "Nintendo Wii",
        shortLabel = "WII",
        extensions = setOf(".iso", ".wbfs", ".wad", ".gcz", ".ciso", ".rvz", ".7z"),
        folderAliases = setOf("wii", "nintendowii"),
        screenScraperId = 16,
        theGamesDbId = 9,
        rawgId = 11,
        mobyGamesId = 82,
        libRetroName = "Nintendo - Wii",
        retroArchCores = emptyList(),
        defaultEmulators = DOLPHIN
    ),

    PC_ENGINE(
        tag = "pcengine",
        displayName = "PC Engine / TurboGrafx-16",
        shortLabel = "PCE",
        extensions = setOf(".pce", ".sgx", ".zip", ".7z"),
        folderAliases = setOf("pcengine", "pce", "tg16", "turbografx", "turbografx16"),
        screenScraperId = 31,
        theGamesDbId = 34,
        rawgId = null,
        mobyGamesId = 40,
        libRetroName = "NEC - PC Engine - TurboGrafx 16",
        retroArchCores = listOf("mednafen_pce_fast", "mednafen_pce"),
        defaultEmulators = listOf(EmulatorInfo("com.explusalpha.PceEmu", "PCE.emu")) + RETROARCH
    ),

    ATARI_2600(
        tag = "atari2600",
        displayName = "Atari 2600",
        shortLabel = "2600",
        extensions = setOf(".a26", ".zip", ".7z"),
        folderAliases = setOf("atari2600", "2600", "atari", "vcs"),
        screenScraperId = 26,
        theGamesDbId = 22,
        rawgId = 23,
        mobyGamesId = 28,
        libRetroName = "Atari - 2600",
        retroArchCores = listOf("stella", "stella2014"),
        defaultEmulators = listOf(EmulatorInfo("com.explusalpha.A2600Emu", "2600.emu")) + RETROARCH
    ),

    NEOGEO_POCKET(
        tag = "ngp",
        displayName = "Neo Geo Pocket / Color",
        shortLabel = "NGP",
        extensions = setOf(".ngp", ".ngc", ".zip", ".7z"),
        folderAliases = setOf("ngp", "ngpc", "neogeopocket", "neogeopocketcolor"),
        screenScraperId = 82,
        theGamesDbId = null,
        rawgId = null,
        mobyGamesId = 53,
        libRetroName = "SNK - Neo Geo Pocket Color",
        retroArchCores = listOf("mednafen_ngp"),
        defaultEmulators = listOf(EmulatorInfo("com.explusalpha.NgpEmu", "NGP.emu")) + RETROARCH
    ),

    NEOGEO(
        tag = "neogeo",
        displayName = "Neo Geo (AES/MVS)",
        shortLabel = "NEO",
        extensions = setOf(".zip", ".neo", ".7z"),
        folderAliases = setOf("neogeo", "neo", "aes", "mvs"),
        screenScraperId = 142,
        theGamesDbId = 24,
        rawgId = 12,
        mobyGamesId = 36,
        libRetroName = "SNK - Neo Geo",
        retroArchCores = listOf("fbneo", "mame2003_plus"),
        defaultEmulators = listOf(
            EmulatorInfo("com.explusalpha.NeoEmu", "NEO.emu"),
            EmulatorInfo("com.seleuco.mame4d2024", "MAME4droid 2024"),
        ) + RETROARCH
    ),

    ARCADE(
        tag = "arcade",
        displayName = "Arcade",
        shortLabel = "ARCADE",
        extensions = setOf(".zip", ".7z"),
        folderAliases = setOf("arcade", "mame", "fbneo", "fba", "cps1", "cps2", "cps3"),
        screenScraperId = 75,
        theGamesDbId = 23,
        rawgId = null,
        mobyGamesId = 143,
        libRetroName = "MAME",
        retroArchCores = listOf("mame2003_plus", "fbneo", "mame"),
        defaultEmulators = listOf(
            EmulatorInfo("com.seleuco.mame4d2024", "MAME4droid 2024"),
        ) + RETROARCH
    );

    /** RetroArch core file names (e.g. `snes9x_libretro_android.so`), best first. */
    val retroArchCoreFiles: List<String>
        get() = retroArchCores.map { "${it}_libretro_android.so" }

    companion object {
        private val byTag: Map<String, Platform> = entries.associateBy { it.tag }

        private val byExtension: Map<String, List<Platform>> =
            entries.flatMap { p -> p.extensions.map { it to p } }
                .groupBy({ it.first }, { it.second })

        /** All package names of every known emulator (for package-visibility checks). */
        val allEmulatorPackages: Set<String> by lazy {
            entries.flatMap { p -> p.defaultEmulators.map { it.packageName } }.toSet()
        }

        fun fromTag(tag: String): Platform? = byTag[tag]

        fun fromExtension(extension: String): List<Platform> =
            byExtension[extension.lowercase()] ?: emptyList()

        /**
         * Guess a platform from a folder name like "Super Nintendo", "PS1" or "megadrive".
         * Compares a normalized folder name (lowercase, letters and digits only) against
         * each platform's aliases. Exact matches win over partial ones, and longer
         * aliases win over shorter ones (so "gbc" beats "gb").
         */
        fun fromFolderName(folderName: String, candidates: Collection<Platform> = entries): Platform? {
            val normalized = normalize(folderName)
            if (normalized.isEmpty()) return null
            candidates.firstOrNull { p -> p.folderAliases.any { it == normalized } || normalize(p.displayName) == normalized }
                ?.let { return it }
            return candidates
                .flatMap { p -> p.folderAliases.filter { it.length >= 3 && normalized.contains(it) }.map { p to it.length } }
                .maxByOrNull { it.second }
                ?.first
        }

        private fun normalize(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
    }
}

/**
 * @param downloadUrl If non-null, a direct URL (e.g. GitHub releases) to download
 *                    the emulator when it's not on the Play Store.
 */
data class EmulatorInfo(
    val packageName: String,
    val displayName: String,
    val downloadUrl: String? = null
)

private val RETROARCH = listOf(
    EmulatorInfo("com.retroarch", "RetroArch"),
    EmulatorInfo("com.retroarch.aarch64", "RetroArch (64-bit)"),
)

private val GAMEBOY_EMULATORS = listOf(
    EmulatorInfo("com.explusalpha.GbcEmu", "GBC.emu"),
    EmulatorInfo("com.fastemulator.gbc", "My OldBoy!"),
    EmulatorInfo("it.dbtecno.pizzaboypro", "Pizza Boy GBC Pro"),
    EmulatorInfo("it.dbtecno.pizzaboy", "Pizza Boy GBC"),
)

private val DOLPHIN = listOf(
    EmulatorInfo("org.dolphinemu.dolphinemu", "Dolphin"),
    EmulatorInfo("org.dolphinemu.mmjr", "Dolphin MMJR"),
)
