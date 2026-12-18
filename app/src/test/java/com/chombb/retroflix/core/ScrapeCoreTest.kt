package com.chombb.retroflix.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ScrapeCoreTest {
    // Expected values produced by tools/build_gamedb.py normalize(); both sides must agree.
    @Test fun normalizeMatchesDatabaseBuilder() {
        assertEquals("supermarioworld", NameNorm.normalize("Super Mario World (USA)"))
        assertEquals("sonicandknuckles", NameNorm.normalize("Sonic & Knuckles (World) [!]"))
        assertEquals("streetfighteriiturbohyperfighting", NameNorm.normalize("Street Fighter II' Turbo - Hyper Fighting (USA)"))
        assertEquals("drmario", NameNorm.normalize("Dr. Mario (Japan, USA) (Rev 1)"))
        assertEquals("pokemonedicionroja", NameNorm.normalize("Pokemon - Edicion Roja (Spain)"))
    }

    @Test fun displayNameDropsTags() {
        assertEquals("Super Mario World", NameNorm.displayName("Super Mario World (USA)"))
        assertEquals("Sonic & Knuckles", NameNorm.displayName("Sonic & Knuckles (World) [!]"))
    }

    @Test fun thumbnailUrlSanitisesAndEncodes() {
        assertEquals(
            "https://thumbnails.libretro.com/Nintendo%20-%20Super%20Nintendo%20Entertainment%20System/Named_Snaps/Super%20Mario%20World%20%28USA%29.png",
            Thumbs.url("snes", "Super Mario World (USA)", Thumbs.SNAP),
        )
        // '&' and ':' become '_' per libretro naming rules
        assertEquals(
            "https://thumbnails.libretro.com/Sega%20-%20Mega%20Drive%20-%20Genesis/Named_Titles/Sonic%20_%20Knuckles%20%28World%29.png",
            Thumbs.url("megadrive", "Sonic & Knuckles (World)", Thumbs.TITLE),
        )
        assertNull(Thumbs.url("nosuchsystem", "x", Thumbs.SNAP)) // no thumbnail set mapped
    }

    @Test fun crcOfPlainFileAndOfFirstZipEntry() {
        val dir = tempDir()
        val plain = File(dir, "a.sfc").apply { writeText("hello") }
        assertEquals("3610A686", RomId.crc32(plain))
        val zip = File(dir, "a.zip")
        ZipOutputStream(zip.outputStream()).use { z -> z.putNextEntry(ZipEntry("a.sfc")); z.write("hello".toByteArray()); z.closeEntry() }
        assertEquals("3610A686", RomId.crc32(zip))
        assertNull(RomId.crc32(File(dir, "missing.sfc")))
    }

    private class FakeDb(val crc: Map<String, DbGame> = emptyMap(), val rom: Map<String, DbGame> = emptyMap(),
                         val norm: Map<String, DbGame> = emptyMap()) : GameDb {
        override fun byNormPrefix(systems: List<String>, prefix: String) =
            norm.entries.firstOrNull { it.key.startsWith(prefix) }?.value
        override fun byCrc(systems: List<String>, crc: String) = this.crc[crc]
        override fun byRom(systems: List<String>, fileName: String) = rom[fileName]
        override fun byNorm(systems: List<String>, norm: String) = this.norm[norm]
    }

    @Test fun matcherPrefersCrcThenRomNameThenNormalisedName() {
        val dir = tempDir()
        val f = File(dir, "smw (weird name).sfc").apply { writeText("hello") }
        val byCrc = DbGame("Super Mario World (USA)", "Nintendo")
        assertEquals(byCrc, Matcher.match("snes", f, FakeDb(crc = mapOf("3610A686" to byCrc))))

        val arcade = File(dir, "mslug.zip").apply { writeText("not really a zip") }
        val ms = DbGame("Metal Slug - Super Vehicle-001", null)
        assertEquals(ms, Matcher.match("fbneo", arcade, FakeDb(rom = mapOf("mslug.zip" to ms))))

        val g = File(dir, "Super Mario World (U) [!].sfc").apply { writeText("zzz") }
        assertEquals(byCrc, Matcher.match("snes", g, FakeDb(norm = mapOf("supermarioworld" to byCrc))))

        val fr = DbGame("Pokemon - FireRed Version (USA)", "Game Freak")
        val frFile = File(dir, "Pokemon FireRed (U).gba").apply { writeText("q") }
        assertEquals(fr, Matcher.match("gba", frFile, FakeDb(norm = mapOf("pokemonfireredversion" to fr))))
        val short = File(dir, "Pong.a26").apply { writeText("q") }
        assertNull(Matcher.match("atari2600", short, FakeDb(norm = mapOf("pongsports" to fr)))) // too short for prefix

        assertNull(Matcher.match("c64", g, FakeDb(norm = mapOf("supermarioworld" to byCrc)))) // system not in DB
    }

    @Test fun storeRoundTripAndOverlay() {
        val f = File(tempDir(), "scrape.txt")
        val store = ScrapeStore(f)
        store.put("/r/snes/smw.sfc", ScrapeStore.Entry(true, "Super Mario World", "Nintendo", "/m/smw.png"))
        store.put("/r/snes/zz.sfc", ScrapeStore.Entry(false, null, null, null))
        store.save()

        val back = ScrapeStore(f).also { it.load() }
        assertTrue(back.has("/r/snes/zz.sfc"))
        assertEquals("/m/smw.png", back.get("/r/snes/smw.sfc")?.image)

        val raw = listOf(SystemEntry("snes", listOf(
            Game("/r/snes/smw.sfc", "smw"),                                  // name from filename -> replaced
            Game("/r/snes/zz.sfc", "zz"),
        )))
        val shown = Overlay.apply(raw, back.snapshot())
        val smw = shown[0].games.first { it.romPath.endsWith("smw.sfc") }
        assertEquals("Super Mario World", smw.name)
        assertEquals("Nintendo", smw.developer)
        assertEquals("/m/smw.png", smw.image)
        assertEquals("zz", shown[0].games.first { it.romPath.endsWith("zz.sfc") }.name)
        // Sorted by display name after overlay
        assertEquals(listOf("Super Mario World", "zz"), shown[0].games.map { it.name })
    }

    @Test fun overlayNeverOverridesGamelistData() {
        val raw = listOf(SystemEntry("snes", listOf(Game("/r/snes/smw.sfc", "My SMW", developer = "X", fanart = "/f.png"))))
        val snap = mapOf("/r/snes/smw.sfc" to ScrapeStore.Entry(true, "Super Mario World", "Nintendo", "/m/smw.png"))
        val g = Overlay.apply(raw, snap)[0].games[0]
        assertEquals("My SMW", g.name)
        assertEquals("X", g.developer)
        assertNull(g.image) // has fanart already: scraped image not needed
    }

    @Test fun jobDownloadsGameplayAndTitleScreenAndRecordsMisses() {
        val root = tempDir()
        val smw = root.touch("snes/smw.sfc", "hello")
        val other = root.touch("snes/unknown.sfc", "nope")
        val db = FakeDb(crc = mapOf("3610A686" to DbGame("Super Mario World (USA)", "Nintendo")))
        val store = ScrapeStore(File(tempDir(), "s.txt"))
        val fetched = ArrayList<String>()
        val progress = ArrayList<Pair<Int, Int>>()
        val sink = DirSink(root, inRomFolder = true)

        ScrapeJob.run(RomScanner.scan(root), db, store, root, sink, tempDir(),
            // libretro only has pictures for Super Mario World: "unknown" stays a miss.
            fetch = { url, dest -> fetched += url; url.contains("Super%20Mario").also { if (it) dest.writeText("png") } },
            onProgress = { done, total -> progress += done to total },
            cancelled = { false })

        val hit = store.get(smw.canonicalPath)!!
        assertTrue(hit.found)
        // Saved in the system's own folder on the "pendrive", named after the ROM.
        assertEquals(File(root, "snes/media/images/smw.png").canonicalPath, File(hit.image!!).canonicalPath)
        assertEquals(File(root, "snes/media/titles/smw.png").canonicalPath, File(hit.title!!).canonicalPath)
        assertTrue(fetched.first { "Mario" in it }.contains("Named_Snaps"))
        assertTrue(fetched.last { "Mario" in it }.contains("Named_Titles"))
        assertEquals(false, store.get(other.canonicalPath)!!.found)
        assertEquals(2 to 2, progress.last())

        // gamelist.xml written next to the ROMs, so the next scan has both pictures without downloading.
        val rescanned = RomScanner.scan(root).single().games.first { it.romPath == smw.canonicalPath }
        assertEquals("Super Mario World", rescanned.name)
        assertEquals("Nintendo", rescanned.developer)
        assertEquals(File(root, "snes/media/images/smw.png").canonicalPath, rescanned.image)
        assertEquals(File(root, "snes/media/titles/smw.png").canonicalPath, rescanned.title)

        // Second run: nothing left to do, no network calls.
        fetched.clear()
        ScrapeJob.run(RomScanner.scan(root), db, store, root, sink, tempDir(), { u, _ -> fetched += u; false }, { _, _ -> }, { false })
        assertTrue(fetched.isEmpty())
    }

    @Test fun onlyTitleScreenAvailableBecomesTheBackground() {
        val root = tempDir()
        val smw = root.touch("snes/smw.sfc", "hello")
        val db = FakeDb(crc = mapOf("3610A686" to DbGame("Super Mario World (USA)", "Nintendo")))
        val store = ScrapeStore(File(tempDir(), "s.txt"))
        ScrapeJob.run(RomScanner.scan(root), db, store, root, DirSink(root, true), tempDir(),
            { url, dest -> if (url.contains("Named_Titles")) { dest.writeText("png"); true } else false }, { _, _ -> }, { false })
        val e = store.get(smw.canonicalPath)!!
        assertEquals(File(root, "snes/media/titles/smw.png").canonicalPath, File(e.image!!).canonicalPath)
        assertNull(e.title) // not shown twice
    }

    @Test fun gamesScrapedByV05GetOnlyTheirTitleScreen() {
        val root = tempDir()
        val smw = root.touch("snes/smw.sfc", "hello")
        val storeFile = File(tempDir(), "s.txt")
        // v0.5 format: 5 fields, no title screen
        storeFile.writeText("${smw.canonicalPath}\t1\tSuper Mario World\tNintendo\t/old/smw.png\n")
        val store = ScrapeStore(storeFile).also { it.load() }
        val db = FakeDb(crc = mapOf("3610A686" to DbGame("Super Mario World (USA)", "Nintendo")))
        val fetched = ArrayList<String>()
        val systems = Overlay.apply(RomScanner.scan(root), store.snapshot())
        ScrapeJob.run(systems, db, store, root, DirSink(root, true), tempDir(),
            { url, dest -> fetched += url; dest.writeText("png"); true }, { _, _ -> }, { false })
        assertEquals(1, fetched.size)
        assertTrue(fetched[0].contains("Named_Titles"))
        val e = store.get(smw.canonicalPath)!!
        assertEquals("/old/smw.png", e.image)
        assertTrue(e.titleChecked)
    }

    @Test fun fallbackSinkKeepsGamelistUntouched() {
        val root = tempDir()
        root.touch("snes/smw.sfc", "hello")
        val appDir = tempDir()
        val db = FakeDb(crc = mapOf("3610A686" to DbGame("Super Mario World (USA)", "Nintendo")))
        val store = ScrapeStore(File(tempDir(), "s.txt"))
        ScrapeJob.run(RomScanner.scan(root), db, store, root, DirSink(appDir, inRomFolder = false), tempDir(),
            { _, dest -> dest.writeText("png"); true }, { _, _ -> }, { false })
        assertTrue(File(appDir, "snes/media/images/smw.png").isFile)
        assertFalse(File(root, "snes/gamelist.xml").exists())
    }

    @Test fun pictureNamesTriedInOrder() {
        assertEquals(listOf("Tekken 6 (USA) (En,Fr,De,Es,It,Ru)", "Tekken 6 (USA)", "Tekken 6", "Tekken 6 (U)"),
            Thumbs.candidateNames("Tekken 6 (USA) (En,Fr,De,Es,It,Ru)", "Tekken 6 (U)"))
        assertEquals(listOf("Crazy Taxi"), Thumbs.candidateNames(null, "Crazy Taxi"))
    }

    @Test fun redumpFileNameFindsPictureWithoutDatabase() {
        val root = tempDir()
        val dc = root.touch("DREAM CAST/Crazy Taxi (USA).chd", "x")
        val store = ScrapeStore(File(tempDir(), "s.txt"))
        ScrapeJob.run(RomScanner.scan(root), FakeDb(), store, root, DirSink(root, true), tempDir(),
            { url, dest -> (url.contains("Sega%20-%20Dreamcast") && url.contains("Crazy%20Taxi%20%28USA%29")).also { if (it) dest.writeText("png") } },
            { _, _ -> }, { false })
        val e = store.get(dc.canonicalPath)!!
        assertTrue(e.found)
        assertEquals(File(root, "DREAM CAST/media/images/Crazy Taxi (USA).png").canonicalPath, File(e.image!!).canonicalPath)
    }

    @Test fun oldMissesAreTriedOnceMore() {
        val root = tempDir()
        val rom = root.touch("snes/Chrono Trigger (USA).sfc", "x")
        val store = ScrapeStore(File(tempDir(), "s.txt"))
        store.put(rom.canonicalPath, ScrapeStore.Entry(false, null, null, null)) // miss from v0.7.0 (pass 1)
        store.save(); store.load()
        var calls = 0
        val fetch: (String, File) -> Boolean = { _, _ -> calls++; false }
        ScrapeJob.run(RomScanner.scan(root), FakeDb(), store, root, DirSink(root, true), tempDir(), fetch, { _, _ -> }, { false })
        assertTrue(calls > 0)
        assertEquals(ScrapeJob.PASS, store.get(rom.canonicalPath)!!.pass)
        calls = 0
        ScrapeJob.run(RomScanner.scan(root), FakeDb(), store, root, DirSink(root, true), tempDir(), fetch, { _, _ -> }, { false })
        assertEquals(0, calls) // tried once with the new rules, not on every start
    }
}
