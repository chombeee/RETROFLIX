package com.chombb.retroflix.core

/**
 * Libretro cores, downloaded the first time a system is played (see CoreStore). Most come from
 * LemuroidCores 1.17.0; N64 uses the libretro buildbot's GLES2 build, which runs on Mi Box 3's GPU.
 * Systems listed here play inside RetroFlix with no other app installed.
 */
object BuiltinCores {
    const val EMULATOR_ID = "builtin"

    /** Same core builds Lemuroid 1.17 downloads, for the CPU type the app runs as (see [init]). */
    private const val CORES_URL = "https://github.com/Swordfish90/LemuroidCores/raw/1.17.0"
    const val DEFAULT_ABI = "armeabi-v7a"

    /**
     * CPU type of the app's own process: a core must match it exactly. 32-bit ARM on Mi Box 3,
     * 64-bit ARM on newer TVs (some only run 64-bit apps), x86 on a few boxes and emulators.
     */
    @Volatile var ABI: String = DEFAULT_ABI
        private set

    /** Reads the ABI Android picked for this install (from the folder its native libraries are in). */
    fun init(ctx: android.content.Context) {
        ABI = abiForLibDir(ctx.applicationInfo.nativeLibraryDir ?: "")
    }

    fun abiForLibDir(dir: String): String = when (dir.trimEnd('/').substringAfterLast('/')) {
        "arm64", "arm64-v8a" -> "arm64-v8a"
        "x86_64" -> "x86_64"
        "x86" -> "x86"
        else -> DEFAULT_ABI
    }

    /** Internal folder of the running cores; 32-bit ARM keeps the old name so earlier downloads stay. */
    val internalDirName: String get() = if (ABI == DEFAULT_ABI) "cores-1.17.0" else "cores-1.17.0-$ABI"

    /** Pendrive backup folder (relative to the ROM folder); one per CPU type, so TVs never mix them. */
    val pendriveDir: String get() = if (ABI == DEFAULT_ABI) CoreStore.PENDRIVE_DIR else "${CoreStore.PENDRIVE_DIR}-$ABI"

    /**
     * Support files a core reads from the libretro system folder (fonts, compat.ini…), shipped as a
     * zip that is unpacked into `<system>/[dir]` the first time the core is played.
     */
    data class Assets(val url: String, val dir: String) {
        /** Name of the pendrive backup copy, next to the core backups. */
        val backupName: String get() = "${dir.lowercase()}-assets.zip"
    }

    /** [sourceUrl] overrides the LemuroidCores location; a URL ending in .zip is unpacked after download. */
    data class Core(val lib: String, val label: String, val sourceUrl: String? = null, val assets: Assets? = null) {
        val name: String get() = lib.removePrefix("lib").removeSuffix("_libretro_android.so")
        val url: String get() = sourceUrl?.replace("{ABI}", ABI) ?: "$CORES_URL/lemuroid_core_$name/src/main/jniLibs/$ABI/$lib"
        val zipped: Boolean get() = url.endsWith(".zip")
    }

    private fun core(name: String, label: String) = Core("lib${name}_libretro_android.so", label)

    private val fceumm = core("fceumm", "FCEUmm")
    private val snes9x = core("snes9x", "Snes9x")
    private val gambatte = core("gambatte", "Gambatte")
    private val mgba = core("mgba", "mGBA")
    private val gpgx = core("genesis_plus_gx", "Genesis Plus GX")
    private val pcsx = core("pcsx_rearmed", "PCSX ReARMed")
    private val pce = core("mednafen_pce_fast", "PCE Fast")
    private val ngp = core("mednafen_ngp", "Mednafen NGP")
    private val wswan = core("mednafen_wswan", "Beetle Cygne")
    private val handy = core("handy", "Handy")
    private val stella = core("stella", "Stella")
    private val prosystem = core("prosystem", "ProSystem")
    private val fbneo = core("fbneo", "FBNeo")
    private val mame = core("mame2003_plus", "MAME 2003-Plus")
    /** GLES2 build: Mi Box 3 (Mali-450) has no OpenGL ES 3, which Lemuroid's N64 core needs. */
    private val mupen64 = Core("mupen64plus_next_gles2_libretro_android.so", "Mupen64Plus-Next",
        "https://buildbot.libretro.com/nightly/android/latest/{ABI}/mupen64plus_next_gles2_libretro_android.so.zip")

    /** PSP: PPSSPP 1.19 (Lemuroid's build) plus its fonts/compat files, which Lemuroid also downloads. */
    private val ppsspp = Core("libppsspp_libretro_android.so", "PPSSPP",
        assets = Assets("$CORES_URL/assets/ppsspp.zip", "PPSSPP"))

    private val bySystem = mapOf(
        "nes" to fceumm, "snes" to snes9x, "gb" to gambatte, "gbc" to gambatte, "gba" to mgba,
        "megadrive" to gpgx, "genesis" to gpgx, "mastersystem" to gpgx, "gamegear" to gpgx,
        "sg1000" to gpgx, "segacd" to gpgx, "psx" to pcsx, "pcengine" to pce, "pcenginecd" to pce,
        "ngp" to ngp, "ngpc" to ngp, "wonderswan" to wswan, "wonderswancolor" to wswan,
        "lynx" to handy, "atari2600" to stella, "atari7800" to prosystem,
        "neogeo" to fbneo, "fbneo" to fbneo, "arcade" to fbneo, "mame" to mame,
        "cps" to fbneo, "cps1" to fbneo, "cps2" to fbneo, "cps3" to fbneo,
        "n64" to mupen64, "psp" to ppsspp,
    )

    /** Every core RetroFlix may download. */
    val allLibs: Set<String> get() = bySystem.values.map { it.lib }.toSet()

    fun forSystem(systemId: String): Core? = bySystem[systemId]

    /** Arcade cores load the .zip set itself; every other core gets the ROM extracted from a .zip. */
    fun loadsZipDirectly(systemId: String) = systemId in setOf("neogeo", "fbneo", "arcade", "mame", "cps", "cps1", "cps2", "cps3")

    /**
     * Cartridge cores that accept the ROM as bytes in memory: a zipped ROM is read straight
     * into RAM, nothing is written to storage. Others get the ROM extracted to a temp file.
     */
    fun loadsFromMemory(systemId: String) = systemId in setOf("snes", "nes", "gb", "gbc", "gba")

    /** Pseudo-emulator shown first in Settings and chosen by default. */
    fun emulatorFor(systemId: String): EmulatorDef? = forSystem(systemId)?.let {
        EmulatorDef(EMULATOR_ID, "Built-in (${it.label})", pkg = "", cls = null, action = null, dataMode = DataMode.NONE)
    }
}
