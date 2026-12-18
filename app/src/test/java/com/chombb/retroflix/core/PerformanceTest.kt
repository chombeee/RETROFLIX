package com.chombb.retroflix.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PerformanceTest {
    @Test fun frameskipVariablesPerCore() {
        val psx = BuiltinCores.forSystem("psx")!!.lib
        assertEquals(listOf("pcsx_rearmed_frameskip_type" to "auto"), Performance.coreVariables(psx, true))
        assertEquals(listOf("pcsx_rearmed_frameskip_type" to "disabled"), Performance.coreVariables(psx, false))
        val arcade = BuiltinCores.forSystem("cps2")!!.lib
        assertEquals(listOf("fbneo-frameskip-type" to "Auto"), Performance.coreVariables(arcade, true))
        assertTrue(Performance.coreVariables(BuiltinCores.forSystem("snes")!!.lib, true).isEmpty())
    }

    @Test fun memoryLoadingOnlyForCartridgeCoresThatSupportIt() {
        for (id in listOf("snes", "nes", "gb", "gbc", "gba")) assertTrue(id, BuiltinCores.loadsFromMemory(id))
        for (id in listOf("psx", "segacd", "megadrive", "fbneo", "cps1")) assertFalse(id, BuiltinCores.loadsFromMemory(id))
    }

    @Test fun cpsFoldersUseFbneoAndKeepZips() {
        for (id in listOf("cps1", "cps2", "cps3")) {
            assertEquals("libfbneo_libretro_android.so", BuiltinCores.forSystem(id)!!.lib)
            assertTrue(BuiltinCores.loadsZipDirectly(id))
            assertTrue(Systems.byId(id) != null)
        }
    }
}
