package com.chombb.retroflix.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EmulatorsTest {
    @Test fun retroarchExtrasCarryRomAndCore() {
        val spec = Emulators.retroarch("snes9x", arm64 = false).toLaunchSpec("/usb/snes/a.sfc")
        assertEquals("com.retroarch", spec.pkg)
        assertEquals("/usb/snes/a.sfc", spec.extras["ROM"])
        assertEquals("/data/data/com.retroarch/cores/snes9x_libretro_android.so", spec.extras["LIBRETRO"])
        assertFalse(spec.useContentUri)
    }

    @Test fun duckstationUsesBootPathExtra() {
        val spec = Emulators.duckstation.toLaunchSpec("/usb/psx/c.cue")
        assertEquals("/usb/psx/c.cue", spec.extras["bootPath"])
        assertFalse(spec.useContentUri)
    }

    @Test fun emuexUsesViewWithContentUri() {
        val spec = Emulators.snes9xEx.toLaunchSpec("/usb/snes/a.sfc")
        assertEquals(EmulatorDef.ACTION_VIEW, spec.action)
        assertTrue(spec.useContentUri)
        assertEquals("com.imagine.BaseActivity", spec.cls)
    }

    @Test fun everySystemHasAnEmulatorAndUniqueId() {
        assertTrue(Systems.all.all { it.emulators.isNotEmpty() })
        assertEquals(Systems.all.size, Systems.all.map { it.id }.toSet().size)
    }
}
