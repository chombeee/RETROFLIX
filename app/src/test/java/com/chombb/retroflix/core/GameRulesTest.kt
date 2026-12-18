package com.chombb.retroflix.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GameRulesTest {
    @Test fun gles2TvAlwaysDrawsPspInSoftware() {
        // Mi Box 3 reports OpenGL ES 2: even "gpu" must not be tried (it crashes there).
        for (r in listOf("auto", "gpu", "software")) assertTrue(PspMode.useSoftware(r, false, 2, false))
    }

    @Test fun gles3TvFollowsTheSetting() {
        assertFalse(PspMode.useSoftware("auto", false, 3, false))
        assertTrue(PspMode.useSoftware("auto", true, 3, false))   // GPU failed before
        assertTrue(PspMode.useSoftware("auto", false, 3, true))   // retry after a GPU error
        assertFalse(PspMode.useSoftware("gpu", true, 3, true))
        assertTrue(PspMode.useSoftware("software", false, 3, false))
    }

    @Test fun pspCrashesGoToSafeSettingsThenStop() {
        assertEquals(PspMode.SAFE, PspMode.levelAfterCrash(PspMode.NORMAL))
        assertEquals(PspMode.BLOCKED, PspMode.levelAfterCrash(PspMode.SAFE))
        assertEquals(PspMode.BLOCKED, PspMode.levelAfterCrash(PspMode.BLOCKED))
        assertTrue(PspMode.safeVariables(PspMode.NORMAL).isEmpty())
        assertTrue(("ppsspp_fast_memory" to "disabled") in PspMode.safeVariables(PspMode.SAFE))
    }

    @Test fun safeSettingsReplaceTheNormalOnesInsteadOfBeingPassedTwice() {
        val merged = PspMode.merge(Performance.coreVariables("libppsspp_libretro_android.so", true),
            PspMode.safeVariables(PspMode.SAFE))
        assertEquals(merged.size, merged.map { it.first }.distinct().size)
        assertEquals("disabled", merged.toMap()["ppsspp_fast_memory"])
        assertEquals("IR JIT", merged.toMap()["ppsspp_cpu_core"])
        assertEquals("480x272", merged.toMap()["ppsspp_internal_resolution"])
    }

    @Test fun unknownGlesVersionDoesNotForceSoftware() {
        assertFalse(PspMode.useSoftware("auto", false, 0, false))
    }

    @Test fun savesAreNamedAfterTheWholeRomFileName() {
        assertEquals("saves/snes/Mario.sfc.srm", SaveNames.rel(SaveNames.SRAM, "snes", "/r/snes/Mario.sfc"))
        assertEquals("states/snes/Mario.zip.state", SaveNames.rel(SaveNames.STATE, "snes", "/r/snes/Mario.zip"))
        assertEquals("states/psp/G.iso.auto.state", SaveNames.rel(SaveNames.AUTO, "psp", "/r/psp/G.iso"))
        // v0.7.8 and older: no extension, still read so nobody loses a save
        assertEquals("saves/snes/Mario.srm", SaveNames.oldRel(SaveNames.SRAM, "snes", "/r/snes/Mario.sfc"))
    }

    @Test fun errorMessagesExplainTheCode() {
        assertTrue(EmuErrors.message(EmuErrors.LOAD_GAME, "psp", true).contains("PSP"))
        assertTrue(EmuErrors.message(EmuErrors.GL_NOT_COMPATIBLE, "psp", false).contains("Software"))
        assertTrue(EmuErrors.message(-1, "nes", false).contains("-1"))
    }
}

class CpuTypeTest {
    @org.junit.Test fun coresFollowTheFolderAndroidInstalledTheAppFor() {
        org.junit.Assert.assertEquals("armeabi-v7a", BuiltinCores.abiForLibDir("/data/app/com.chombb.retroflix-1/lib/arm"))
        org.junit.Assert.assertEquals("arm64-v8a", BuiltinCores.abiForLibDir("/data/app/x/lib/arm64/"))
        org.junit.Assert.assertEquals("x86_64", BuiltinCores.abiForLibDir("/data/app/x/lib/x86_64"))
        org.junit.Assert.assertEquals("x86", BuiltinCores.abiForLibDir("/data/app/x/lib/x86"))
        org.junit.Assert.assertEquals("armeabi-v7a", BuiltinCores.abiForLibDir(""))
    }

    @org.junit.Test fun pspSpeedOptions() {
        org.junit.Assert.assertTrue(PspMode.speedVariables("normal").isEmpty())
        val fast = PspMode.speedVariables("fast").toMap()
        org.junit.Assert.assertEquals("1", fast["ppsspp_frameskip"])
        org.junit.Assert.assertEquals("enabled", fast["ppsspp_skip_buffer_effects"])
        org.junit.Assert.assertEquals("3", PspMode.speedVariables("fastest").toMap()["ppsspp_frameskip"])
        // Speed settings win over the base auto frameskip (each key passed once).
        val merged = PspMode.merge(listOf("ppsspp_auto_frameskip" to "enabled"), PspMode.speedVariables("fast")).toMap()
        org.junit.Assert.assertEquals("disabled", merged["ppsspp_auto_frameskip"])
    }
}
