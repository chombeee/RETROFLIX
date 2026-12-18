package com.chombb.retroflix.core

/**
 * Core options for speed on small TV boxes. Option keys and values were read from the bundled
 * core binaries (LemuroidCores 1.17.0). Cores not listed have no frameskip and are light anyway
 * (Snes9x, FCEUmm, Gambatte, Stella, ProSystem, Mednafen NGP).
 */
object Performance {
    private data class Skip(val key: String, val off: String, val auto: String)

    private val frameskip = mapOf(
        "libgenesis_plus_gx_libretro_android.so" to Skip("genesis_plus_gx_frameskip", "disabled", "auto"),
        "libpcsx_rearmed_libretro_android.so" to Skip("pcsx_rearmed_frameskip_type", "disabled", "auto"),
        "libmgba_libretro_android.so" to Skip("mgba_frameskip", "disabled", "auto"),
        "libfbneo_libretro_android.so" to Skip("fbneo-frameskip-type", "disabled", "Auto"),
        "libmame2003_plus_libretro_android.so" to Skip("mame2003-plus_frameskip", "0", "auto"),
        "libmednafen_pce_fast_libretro_android.so" to Skip("pce_fast_frameskip", "disabled", "auto"),
        "libhandy_libretro_android.so" to Skip("handy_frameskip", "disabled", "auto"),
        "libmednafen_wswan_libretro_android.so" to Skip("wswan_frameskip", "disabled", "auto"),
    )

    /**
     * N64 on a small TV box: low internal resolution and the dynamic recompiler, plus frame duping
     * when "Frameskip: Auto" is on. Keys follow mupen64plus_next's core options; a key the core
     * doesn't know is simply ignored by libretro.
     */
    private const val MUPEN = "mupen64plus_next_gles2_libretro_android.so"

    /**
     * PSP on a small TV box: native PSP resolution (no upscaling), JIT, fast memory and lazy texture
     * caching. Keys/values read from Lemuroid's PPSSPP 1.19 build.
     */
    private const val PPSSPP = "libppsspp_libretro_android.so"

    fun hasFrameskip(coreLib: String) = coreLib in frameskip || coreLib == MUPEN || coreLib == PPSSPP

    /** Core variables (key to value) to pass when starting [coreLib]. */
    fun coreVariables(coreLib: String, frameskipAuto: Boolean): List<Pair<String, String>> {
        if (coreLib == MUPEN) return listOf(
            "mupen64plus-cpucore" to "dynamic_recompiler",
            "mupen64plus-43screensize" to "320x240",
            "mupen64plus-FrameDuping" to if (frameskipAuto) "True" else "False",
        )
        if (coreLib == PPSSPP) return listOf(
            "ppsspp_cpu_core" to "JIT",
            "ppsspp_internal_resolution" to "480x272",
            "ppsspp_fast_memory" to "enabled",
            "ppsspp_lazy_texture_caching" to "enabled",
            "ppsspp_auto_frameskip" to if (frameskipAuto) "enabled" else "disabled",
        )
        val s = frameskip[coreLib] ?: return emptyList()
        return listOf(s.key to if (frameskipAuto) s.auto else s.off)
    }
}
