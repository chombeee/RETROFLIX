package com.chombb.retroflix.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.File

class BuiltinCoresTest {
    @Test fun coreStoreDownloadsOnceThenUsesInstalledCopy() {
        val internal = tempDir(); val usbRoot = tempDir()
        val sink = DirSink(usbRoot, inRomFolder = true)
        val store = CoreStore(File(internal, "cores"), listOf(File(usbRoot, CoreStore.PENDRIVE_DIR)), sink)
        val core = BuiltinCores.forSystem("snes")!!
        var downloads = 0
        val fetch: (String, File, (Int) -> Unit) -> Unit = { url, dest, pct ->
            assertEquals(core.url, url); downloads++; dest.writeBytes(ByteArray(100_000)); pct(100)
        }
        val f = store.ensure(core, fetch) {}
        assertTrue(f.isFile)
        assertTrue(File(usbRoot, ".retroflix/cores/${core.lib}").isFile) // backup kept on the pendrive
        store.ensure(core, fetch) {}
        assertEquals(1, downloads)

        // Fresh install on the same pendrive: copied from USB, no internet needed.
        val store2 = CoreStore(File(tempDir(), "cores"), listOf(File(usbRoot, CoreStore.PENDRIVE_DIR)), sink)
        store2.ensure(core, { _, _, _ -> error("should not download") }) {}
        assertEquals(1, downloads)
    }

    @Test fun zippedCoreFromBuildbotIsUnpacked() {
        val store = CoreStore(File(tempDir(), "cores"), emptyList(), null)
        val core = BuiltinCores.forSystem("n64")!!
        assertTrue(core.url.startsWith("https://buildbot.libretro.com/nightly/android/latest/armeabi-v7a/"))
        val payload = ByteArray(200_000) { (it % 251).toByte() }
        val f = store.ensure(core, { _, dest, _ ->
            java.util.zip.ZipOutputStream(dest.outputStream()).use { z ->
                z.putNextEntry(java.util.zip.ZipEntry(core.lib)); z.write(payload); z.closeEntry()
            }
        }) {}
        assertEquals(core.lib, f.name)
        assertTrue(payload.contentEquals(f.readBytes()))
    }

    @Test fun tooSmallDownloadIsRejected() {
        val store = CoreStore(tempDir(), emptyList(), null)
        val core = BuiltinCores.forSystem("nes")!!
        try {
            store.ensure(core, { _, d, _ -> d.writeText("404 page") }) {}
            fail("expected IOException")
        } catch (e: java.io.IOException) { /* ok */ }
        assertNull(store.installed(core))
    }

    @Test fun mapping() {
        assertEquals("libsnes9x_libretro_android.so", BuiltinCores.forSystem("snes")!!.lib)
        assertEquals("libpcsx_rearmed_libretro_android.so", BuiltinCores.forSystem("psx")!!.lib)
        assertEquals("mupen64plus_next_gles2_libretro_android.so", BuiltinCores.forSystem("n64")!!.lib) // GLES2 build
        assertTrue(BuiltinCores.forSystem("n64")!!.zipped)
        assertEquals("libppsspp_libretro_android.so", BuiltinCores.forSystem("psp")!!.lib)
        assertEquals("PPSSPP", BuiltinCores.forSystem("psp")!!.assets!!.dir)
        assertNull(BuiltinCores.forSystem("nes")!!.assets)
        assertTrue(BuiltinCores.loadsZipDirectly("fbneo"))
        assertFalse(BuiltinCores.loadsZipDirectly("snes"))
        assertEquals(BuiltinCores.EMULATOR_ID, BuiltinCores.emulatorFor("gba")!!.id)
    }

    @Test fun builtInCoversAllLightSystems() {
        val light = Systems.all.filter { !it.heavy }.map { it.id } - setOf("sega32x", "msx1", "c64", "virtualboy")
        val uncovered = light.filter { BuiltinCores.forSystem(it) == null }
        assertTrue("no built-in core for $uncovered", uncovered.isEmpty())
    }

    private fun assetsZip(dest: File) = java.util.zip.ZipOutputStream(dest.outputStream()).use { z ->
        z.putNextEntry(java.util.zip.ZipEntry("ppge_atlas.zim")); z.write(java.util.Random(1).let { r -> ByteArray(100_000).also(r::nextBytes) }); z.closeEntry()
        z.putNextEntry(java.util.zip.ZipEntry("flash0/font/ltn0.pgf")); z.write(ByteArray(10)); z.closeEntry()
        z.putNextEntry(java.util.zip.ZipEntry("../evil.txt")); z.write(ByteArray(1)); z.closeEntry()
    }

    @Test fun pspAssetsUnpackedOnceAndBackedUpToPendrive() {
        val usbRoot = tempDir(); val sys = tempDir()
        val sink = DirSink(usbRoot, inRomFolder = true)
        val store = CoreStore(File(tempDir(), "cores"), listOf(File(usbRoot, CoreStore.PENDRIVE_DIR)), sink)
        val core = BuiltinCores.forSystem("psp")!!
        assertFalse(store.assetsInstalled(core, sys))
        var downloads = 0
        val fetch: (String, File, (Int) -> Unit) -> Unit = { url, dest, _ ->
            assertEquals(core.assets!!.url, url); downloads++; assetsZip(dest)
        }
        store.ensureAssets(core, sys, fetch) {}
        assertTrue(File(sys, "PPSSPP/ppge_atlas.zim").isFile)
        assertTrue(File(sys, "PPSSPP/flash0/font/ltn0.pgf").isFile)
        assertFalse(File(sys, "evil.txt").exists())
        assertTrue(store.assetsInstalled(core, sys))
        assertTrue(File(usbRoot, ".retroflix/cores/ppsspp-assets.zip").isFile)
        store.ensureAssets(core, sys, fetch) {}
        assertEquals(1, downloads)

        // Another TV with the same pendrive: unpacked from USB, no internet.
        val sys2 = tempDir()
        CoreStore(File(tempDir(), "cores"), listOf(File(usbRoot, CoreStore.PENDRIVE_DIR)), sink)
            .ensureAssets(core, sys2, { _, _, _ -> error("should not download") }) {}
        assertTrue(File(sys2, "PPSSPP/ppge_atlas.zim").isFile)
    }

    @Test fun coresWithoutAssetsNeedNothing() {
        val store = CoreStore(tempDir(), emptyList(), null)
        val core = BuiltinCores.forSystem("snes")!!
        assertTrue(store.assetsInstalled(core, tempDir()))
        store.ensureAssets(core, tempDir(), { _, _, _ -> error("no download") }) {}
    }
}
