package com.chombb.retroflix.core

import java.io.File

/** Small decisions made when a game starts, kept here (pure Kotlin) so they can be unit tested. */
object PspMode {
    /**
     * True when PSP must be drawn in software. LibretroDroid only runs GPU-drawn cores on
     * OpenGL ES 3, so a GLES 2 TV (Mi Box 3, Mali-450) always uses software: trying the GPU there
     * fails or crashes the app.
     */
    fun useSoftware(renderer: String, gpuFailedBefore: Boolean, glesMajor: Int, retryInSoftware: Boolean): Boolean =
        glesMajor in 1..2 || renderer == "software" ||
            (renderer == "auto" && (gpuFailedBefore || retryInSoftware))

    /**
     * What to do after PPSSPP crashed while drawing in software (the GPU can't be blamed there,
     * e.g. Mi Box 3, GLES 2): 0 = normal, 1 = safe settings, 2 = PSP is not started on this TV
     * any more (a clear message instead of crashing again; Settings can try again).
     */
    const val NORMAL = 0
    const val SAFE = 1
    const val BLOCKED = 2

    fun levelAfterCrash(level: Int): Int = (level + 1).coerceAtMost(BLOCKED)

    /**
     * Safe settings: no "fast memory" (PPSSPP itself calls it unstable: a bad memory access then
     * crashes the whole app instead of being caught), the slower but safer IR JIT, and no lazy
     * texture caching.
     */
    fun safeVariables(level: Int): List<Pair<String, String>> = if (level >= SAFE) listOf(
        "ppsspp_fast_memory" to "disabled",
        "ppsspp_cpu_core" to "IR JIT",
        "ppsspp_lazy_texture_caching" to "disabled",
    ) else emptyList()

    /** PSP speed choices in Settings (software drawing on a small TV box is slow). */
    val SPEEDS = listOf("normal", "fast", "fastest")

    /**
     * Speed settings for PPSSPP: "fast" skips every other frame and the costly picture effects,
     * "fastest" skips more frames. Game speed stays the same; only fewer pictures are drawn.
     */
    fun speedVariables(speed: String): List<Pair<String, String>> {
        if (speed !in SPEEDS || speed == "normal") return emptyList()
        return listOf(
            "ppsspp_frameskip" to if (speed == "fastest") "3" else "1",
            "ppsspp_frameskiptype" to "Number of frames",
            "ppsspp_auto_frameskip" to "disabled",
            "ppsspp_skip_buffer_effects" to "enabled",
            "ppsspp_skip_gpu_readbacks" to "enabled",
            "ppsspp_lower_resolution_for_effects" to "Aggressive",
            "ppsspp_spline_quality" to "Low",
            "ppsspp_io_timing_method" to "Fast",
        )
    }

    /** [base] with [overrides] replacing the same keys (each key passed to the core once). */
    fun merge(base: List<Pair<String, String>>, overrides: List<Pair<String, String>>): List<Pair<String, String>> =
        LinkedHashMap<String, String>().apply { (base + overrides).forEach { (k, v) -> put(k, v) } }.toList()
}

/**
 * Where save files live, relative to the save folder (".retroflix" on the pendrive).
 * Named after the whole ROM file name, so "Mario.zip" and "Mario.sfc" don't share one save.
 * Versions up to 0.7.8 used the name without extension: [oldRel] is still read.
 */
object SaveNames {
    const val SRAM = "srm"
    const val STATE = "state"
    const val AUTO = "auto.state"

    private fun folder(kind: String) = if (kind == SRAM) "saves" else "states"

    fun rel(kind: String, systemId: String, romPath: String) =
        "${folder(kind)}/$systemId/${File(romPath).name}.$kind"

    fun oldRel(kind: String, systemId: String, romPath: String) =
        "${folder(kind)}/$systemId/${File(romPath).nameWithoutExtension}.$kind"
}

/** What LibretroDroid's error codes mean, in words the user understands (GLRetroView.ERROR_*). */
object EmuErrors {
    const val LOAD_LIBRARY = 0
    const val LOAD_GAME = 1
    const val GL_NOT_COMPATIBLE = 2
    const val SERIALIZATION = 3

    fun message(code: Int, systemId: String, software: Boolean): String = when (code) {
        LOAD_LIBRARY -> "Emulator tak dapat dimulakan. Fail emulator mungkin rosak, ia akan dimuat turun semula lain kali."
        LOAD_GAME -> if (systemId == "psp")
            "Game PSP ni tak dapat dibuka. Pastikan fail .iso / .cso tak rosak (cuba buka di PC), atau unzip dulu."
            else "Game ni tak dapat dibuka. Fail ROM mungkin rosak atau bukan untuk sistem ni."
        GL_NOT_COMPATIBLE -> "GPU TV ni tak sokong emulator ni" + if (systemId == "psp" && !software) ". Cuba Setting → Grafik PSP → Software." else "."
        SERIALIZATION -> "Save state tak serasi dengan versi emulator ni."
        else -> "Emulator berhenti (kod $code)."
    }
}

/**
 * Controller type each core is told to use (retro_set_controller_port_device), or null for the
 * core's own default. PCSX ReARMed (PS1) starts with a digital "standard" pad, which ignores the
 * analog sticks: use a DualShock instead, like a real PS1 with a DualShock (games that support
 * analog turn it on themselves; digital-only games keep working with the D-pad).
 */
object PadTypes {
    private const val RETRO_DEVICE_ANALOG = 5
    private fun subclass(base: Int, id: Int) = ((id + 1) shl 8) or base

    /** PCSX ReARMed's RETRO_DEVICE_PSE_DUALSHOCK. */
    val PSX_DUALSHOCK = subclass(RETRO_DEVICE_ANALOG, 1)

    fun forSystem(systemId: String): Int? = when (systemId) {
        "psx" -> PSX_DUALSHOCK
        else -> null
    }
}
