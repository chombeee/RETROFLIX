package com.chombb.retroflix.core

/**
 * How the ROM is handed to the emulator.
 * NONE: only through extras. CONTENT_URI: as the Intent data, via our FileProvider.
 */
enum class DataMode { NONE, CONTENT_URI }

/**
 * A way to start one emulator. Extras may use placeholders:
 * `{rom}` absolute ROM path, `{romuri}` content URI (filled by the Android layer).
 *
 * Package/activity names follow ES-DE's Android find rules; verify on the device.
 */
data class EmulatorDef(
    val id: String,
    val label: String,
    val pkg: String,
    val cls: String?,
    val action: String? = ACTION_VIEW,
    val dataMode: DataMode = DataMode.CONTENT_URI,
    val extras: Map<String, String> = emptyMap(),
) {
    companion object {
        const val ACTION_VIEW = "android.intent.action.VIEW"
    }
}

data class LaunchSpec(
    val pkg: String,
    val cls: String?,
    val action: String?,
    val useContentUri: Boolean,
    val extras: Map<String, String>,
)

fun EmulatorDef.toLaunchSpec(romPath: String): LaunchSpec = LaunchSpec(
    pkg = pkg,
    cls = cls,
    action = action,
    useContentUri = dataMode == DataMode.CONTENT_URI,
    extras = extras.mapValues { it.value.replace("{rom}", romPath) },
)

object Emulators {
    private const val EMUEX_ACTIVITY = "com.imagine.BaseActivity"

    private fun emuex(id: String, label: String, pkg: String) =
        EmulatorDef(id, label, pkg, EMUEX_ACTIVITY)

    val snes9xEx = emuex("snes9xex", "Snes9x EX+", "com.explusalpha.Snes9xPlus")
    val nesEmu = emuex("nesemu", "NES.emu", "com.explusalpha.NesEmu")
    val gbaEmu = emuex("gbaemu", "GBA.emu", "com.explusalpha.GbaEmu")
    val gbcEmu = emuex("gbcemu", "GBC.emu", "com.explusalpha.GbcEmu")
    val mdEmu = emuex("mdemu", "MD.emu", "com.explusalpha.MdEmu")
    val pceEmu = emuex("pceemu", "PCE.emu", "com.explusalpha.PceEmu")
    val neoEmu = emuex("neoemu", "NEO.emu", "com.explusalpha.NeoEmu")
    val ngpEmu = emuex("ngpemu", "NGP.emu", "com.explusalpha.NgpEmu")
    val swanEmu = emuex("swanemu", "Swan.emu", "com.explusalpha.SwanEmu")
    val lynxEmu = emuex("lynxemu", "Lynx.emu", "com.explusalpha.LynxEmu")
    val msxEmu = emuex("msxemu", "MSX.emu", "com.explusalpha.MsxEmu")
    val c64Emu = emuex("c64emu", "C64.emu", "com.explusalpha.C64Emu")
    val a2600Emu = emuex("a2600emu", "2600.emu", "com.explusalpha.A2600Emu")
    val saturnEmu = emuex("saturnemu", "Saturn.emu", "com.explusalpha.SaturnEmu")

    val duckstation = EmulatorDef(
        "duckstation", "DuckStation", "com.github.stenzek.duckstation",
        "com.github.stenzek.duckstation.EmulationActivity",
        action = null, dataMode = DataMode.NONE,
        extras = mapOf("bootPath" to "{rom}"),
    )
    val ppsspp = EmulatorDef("ppsspp", "PPSSPP", "org.ppsspp.ppsspp", "org.ppsspp.ppsspp.PpssppActivity",
        extras = mapOf("org.ppsspp.ppsspp.Shortcuts" to "{rom}"))
    val ppssppGold = ppsspp.copy(id = "ppssppgold", label = "PPSSPP Gold", pkg = "org.ppsspp.ppssppgold")
    val mupenFz = EmulatorDef("mupenfz", "Mupen64Plus FZ", "org.mupen64plusae.v3.fzurita",
        "paulscode.android.mupen64plusae.SplashActivity")
    val drastic = EmulatorDef("drastic", "DraStic", "com.dsemu.drastic", "com.dsemu.drastic.DraSticActivity",
        action = null, dataMode = DataMode.NONE, extras = mapOf("GAMEPATH" to "{rom}"))
    val melonds = EmulatorDef("melonds", "melonDS", "me.magnum.melonds",
        "me.magnum.melonds.ui.emulator.EmulatorActivity",
        action = null, dataMode = DataMode.NONE, extras = mapOf("PATH" to "{rom}"))
    val flycast = EmulatorDef("flycast", "Flycast", "com.flycast.emulator", "com.flycast.emulator.MainActivity")
    val redream = EmulatorDef("redream", "Redream", "io.recompiled.redream", "io.recompiled.redream.MainActivity")

    /** RetroArch with a given libretro core. Both the 32-bit and 64-bit packages are offered. */
    fun retroarch(core: String, arm64: Boolean): EmulatorDef {
        val pkg = if (arm64) "com.retroarch.aarch64" else "com.retroarch"
        return EmulatorDef(
            id = "retroarch${if (arm64) "64" else ""}:$core",
            label = "RetroArch${if (arm64) " 64" else ""} ($core)",
            pkg = pkg,
            cls = "com.retroarch.browser.retroactivity.RetroActivityFuture",
            action = "android.intent.action.MAIN",
            dataMode = DataMode.NONE,
            extras = mapOf(
                "ROM" to "{rom}",
                "LIBRETRO" to "/data/data/$pkg/cores/${core}_libretro_android.so",
                "CONFIGFILE" to "/storage/emulated/0/Android/data/$pkg/files/retroarch.cfg",
                "QUITFOCUS" to "",
            ),
        )
    }

    fun retroarchBoth(core: String) = listOf(retroarch(core, false), retroarch(core, true))
}
