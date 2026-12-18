package com.chombb.retroflix.core

/** A supported system: Batocera folder name, ROM extensions (lowercase, no dot), emulators in priority order. */
data class SystemDef(
    val id: String,
    val extensions: Set<String>,
    val emulators: List<EmulatorDef>,
    /** Shown with a "may be slow on weak TV boxes" hint. */
    val heavy: Boolean = false,
)

object Systems {
    private fun ext(vararg e: String) = e.toSet() + setOf("zip", "7z")
    private val ra = Emulators::retroarchBoth

    val all: List<SystemDef> = listOf(
        SystemDef("nes", ext("nes", "fds", "unf", "unif"), listOf(Emulators.nesEmu) + ra("fceumm")),
        SystemDef("snes", ext("sfc", "smc", "fig", "swc", "bs"), listOf(Emulators.snes9xEx) + ra("snes9x")),
        SystemDef("n64", ext("n64", "z64", "v64"), listOf(Emulators.mupenFz) + ra("mupen64plus_next"), heavy = true),
        SystemDef("gb", ext("gb"), listOf(Emulators.gbcEmu) + ra("gambatte")),
        SystemDef("gbc", ext("gbc"), listOf(Emulators.gbcEmu) + ra("gambatte")),
        SystemDef("gba", ext("gba"), listOf(Emulators.gbaEmu) + ra("mgba")),
        SystemDef("nds", ext("nds"), listOf(Emulators.drastic, Emulators.melonds) + ra("melonds"), heavy = true),
        SystemDef("megadrive", ext("md", "gen", "smd", "bin"), listOf(Emulators.mdEmu) + ra("genesis_plus_gx")),
        SystemDef("genesis", ext("md", "gen", "smd", "bin"), listOf(Emulators.mdEmu) + ra("genesis_plus_gx")),
        SystemDef("mastersystem", ext("sms"), listOf(Emulators.mdEmu) + ra("genesis_plus_gx")),
        SystemDef("gamegear", ext("gg"), listOf(Emulators.mdEmu) + ra("genesis_plus_gx")),
        SystemDef("sg1000", ext("sg"), listOf(Emulators.mdEmu) + ra("genesis_plus_gx")),
        SystemDef("segacd", ext("cue", "chd", "iso", "m3u"), listOf(Emulators.mdEmu) + ra("genesis_plus_gx")),
        SystemDef("sega32x", ext("32x"), ra("picodrive")),
        SystemDef("saturn", ext("cue", "chd", "iso", "m3u"), listOf(Emulators.saturnEmu) + ra("yabasanshiro"), heavy = true),
        SystemDef("dreamcast", ext("cdi", "gdi", "chd", "m3u"), listOf(Emulators.flycast, Emulators.redream) + ra("flycast"), heavy = true),
        SystemDef("psx", ext("cue", "chd", "pbp", "m3u", "iso", "ecm"),
            listOf(Emulators.duckstation) + ra("swanstation") + ra("pcsx_rearmed")),
        SystemDef("psp", ext("iso", "cso", "pbp", "chd"), listOf(Emulators.ppsspp, Emulators.ppssppGold), heavy = true),
        SystemDef("pcengine", ext("pce"), listOf(Emulators.pceEmu) + ra("mednafen_pce_fast")),
        SystemDef("pcenginecd", ext("cue", "chd", "m3u"), listOf(Emulators.pceEmu) + ra("mednafen_pce_fast")),
        SystemDef("neogeo", ext(), listOf(Emulators.neoEmu) + ra("fbneo")),
        SystemDef("fbneo", ext(), ra("fbneo")),
        SystemDef("mame", ext(), ra("mame2003_plus")),
        SystemDef("cps", ext(), ra("fbneo")), // one folder with CPS1+2+3 games
        SystemDef("cps1", ext(), ra("fbneo")),
        SystemDef("cps2", ext(), ra("fbneo")),
        SystemDef("cps3", ext(), ra("fbneo"), heavy = true),
        SystemDef("arcade", ext(), ra("fbneo") + ra("mame2003_plus")),
        SystemDef("ngp", ext("ngp"), listOf(Emulators.ngpEmu) + ra("mednafen_ngp")),
        SystemDef("ngpc", ext("ngc", "ngpc"), listOf(Emulators.ngpEmu) + ra("mednafen_ngp")),
        SystemDef("wonderswan", ext("ws"), listOf(Emulators.swanEmu) + ra("mednafen_wswan")),
        SystemDef("wonderswancolor", ext("wsc"), listOf(Emulators.swanEmu) + ra("mednafen_wswan")),
        SystemDef("atari2600", ext("a26", "bin"), listOf(Emulators.a2600Emu) + ra("stella")),
        SystemDef("atari7800", ext("a78", "bin"), ra("prosystem")),
        SystemDef("lynx", ext("lnx"), listOf(Emulators.lynxEmu) + ra("handy")),
        SystemDef("msx1", ext("rom", "mx1", "dsk"), listOf(Emulators.msxEmu) + ra("bluemsx")),
        SystemDef("c64", ext("d64", "t64", "prg", "crt", "tap"), listOf(Emulators.c64Emu) + ra("vice_x64")),
        SystemDef("virtualboy", ext("vb"), ra("mednafen_vb")),
    )

    private val byId = all.associateBy { it.id }
    fun byId(id: String): SystemDef? = byId[id]
}
