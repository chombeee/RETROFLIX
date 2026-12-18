package com.chombb.retroflix.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PadTypesTest {
    @Test fun ps1UsesDualShock() = assertEquals(517, PadTypes.forSystem("psx")) // RETRO_DEVICE_SUBCLASS(ANALOG, 1)

    @Test fun othersKeepCoreDefault() {
        assertNull(PadTypes.forSystem("psp"))
        assertNull(PadTypes.forSystem("snes"))
    }
}
