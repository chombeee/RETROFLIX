package com.chombb.retroflix.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayableTest {
    @Test fun n64BuiltinIsNotUsableOnGles2() {
        assertEquals(false, Playable.builtinUsable("n64", true, 2, false))
        assertEquals(true, Playable.builtinUsable("n64", true, 3, false))
    }

    @Test fun n64OnGles2WithoutAppIsGreyAndNamesTheApp() {
        val r = Playable.reason("n64", true, 2, false, externalInstalled = false, externalApp = "Mupen64Plus FZ")
        assertNotNull(r)
        assertTrue(r!!.contains("Mupen64Plus FZ"))
    }

    @Test fun n64OnGles2WithAppInstalledIsPlayable() {
        assertNull(Playable.reason("n64", true, 2, false, externalInstalled = true, externalApp = "Mupen64Plus FZ"))
    }

    @Test fun otherBuiltinSystemsArePlayableOnGles2() {
        assertNull(Playable.reason("snes", true, 2, false, false, null))
        assertNull(Playable.reason("psx", true, 2, false, false, null))
        assertNull(Playable.reason("psp", true, 2, false, false, null))
    }

    @Test fun unknownGlesVersionDoesNotBlock() {
        assertNull(Playable.reason("n64", true, 0, false, false, null))
    }

    @Test fun blockedPspIsGrey() {
        assertNotNull(Playable.reason("psp", true, 2, true, false, null))
    }

    @Test fun systemWithoutBuiltinNeedsAnApp() {
        val r = Playable.reason("nds", false, 3, false, false, "DraStic")
        assertTrue(r!!.startsWith("Tiada emulator"))
        assertNull(Playable.reason("nds", false, 3, false, true, "DraStic"))
    }
}
