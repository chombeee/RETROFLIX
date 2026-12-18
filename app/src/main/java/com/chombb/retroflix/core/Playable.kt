package com.chombb.retroflix.core

/**
 * Whether a system can start a game on this TV. A system that can't is still listed, but drawn
 * grey with the reason, instead of crashing when a game is opened.
 */
object Playable {
    /**
     * Built-in cores that draw with the GPU: LibretroDroid needs OpenGL ES 3 for them, and on a
     * GLES 2 TV (Mi Box 3) the app closes ("Cannot create framebuffer"). PSP is not here: it has
     * a software mode.
     */
    val builtinNeedsGles3 = setOf("n64")

    fun builtinUsable(systemId: String, hasBuiltin: Boolean, glesMajor: Int, pspBlocked: Boolean): Boolean =
        hasBuiltin &&
            !(systemId in builtinNeedsGles3 && glesMajor in 1..2) &&
            !(systemId == "psp" && pspBlocked)

    /**
     * @param externalApp the first emulator app this system can use (to name in the message), or null.
     * @return null when the system can be played, else a short reason to show (in Malay).
     */
    fun reason(
        systemId: String, hasBuiltin: Boolean, glesMajor: Int, pspBlocked: Boolean,
        externalInstalled: Boolean, externalApp: String?,
    ): String? {
        if (externalInstalled || builtinUsable(systemId, hasBuiltin, glesMajor, pspBlocked)) return null
        val install = externalApp?.let { "Pasang $it, kemudian Setting → Emulator." } ?: ""
        return when {
            hasBuiltin && systemId in builtinNeedsGles3 && glesMajor in 1..2 ->
                "Tak boleh main di TV ini (grafik TV terlalu lama). $install".trim()
            hasBuiltin && systemId == "psp" && pspBlocked ->
                "PSP tertutup sendiri berulang kali di TV ini. Setting → PSP untuk cuba lagi."
            else -> "Tiada emulator untuk konsol ini. $install".trim()
        }
    }
}
