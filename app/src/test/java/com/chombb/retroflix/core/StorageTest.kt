package com.chombb.retroflix.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class StorageTest {
    @Test fun scannerUsesArtworkAlreadyNextToRoms() {
        val root = tempDir()
        root.touch("snes/Super Mario World (USA).sfc")
        root.touch("snes/zelda.smc")
        root.touch("snes/other.sfc")
        val shot = root.touch("snes/media/images/Super Mario World (USA).png")
        val logo = root.touch("snes/media/marquees/Super Mario World (USA).png")
        val fan = root.touch("snes/fanart/zelda.jpg")
        val esStyle = root.touch("snes/downloaded_images/other-image.jpg") // EmulationStation naming
        val title = root.touch("snes/media/titles/zelda.png")
        val games = RomScanner.scan(root).single().games.associateBy { File(it.romPath).nameWithoutExtension }
        assertEquals(shot.absolutePath, games.getValue("Super Mario World (USA)").image)
        assertEquals(logo.absolutePath, games.getValue("Super Mario World (USA)").marquee)
        assertEquals(fan.absolutePath, games.getValue("zelda").fanart)
        assertEquals(esStyle.absolutePath, games.getValue("other").image)
        assertEquals(title.absolutePath, games.getValue("zelda").title)
    }

    @Test fun gamelistEntriesWinOverLooseFiles() {
        val root = tempDir()
        root.touch("snes/a.sfc")
        val listed = root.touch("snes/media/screenshots/a.png")
        root.touch("snes/media/images/a.png")
        root.touch("snes/gamelist.xml", "<gameList><game><path>./a.sfc</path><image>./media/screenshots/a.png</image></game></gameList>")
        assertEquals(listed.canonicalPath, RomScanner.scan(root).single().games.single().image)
    }

    @Test fun mergeKeepsExistingDataAndAddsOnlyWhatIsMissing() {
        val dir = tempDir()
        val a = dir.touch("a.sfc"); val b = dir.touch("b.sfc"); val c = dir.touch("c.sfc")
        val img = dir.touch("media/images/b.png")
        val existing = """<?xml version="1.0"?>
            <gameList>
              <game><path>./a.sfc</path><name>My A</name><desc>keep me &amp; this</desc><image>./media/images/old.png</image></game>
              <game><path>./b.sfc</path><name>B from Skraper</name></game>
            </gameList>"""
        val out = GamelistWriter.merge(existing, dir, listOf(
            GamelistWriter.Entry(a.path, "Scraped A", "Dev", null),
            GamelistWriter.Entry(b.path, "Scraped B", null, img.path),
            GamelistWriter.Entry(c.path, "Scraped C", "Capcom", null),
        ))
        val f = dir.touch("gamelist.xml", out)
        val g = GamelistParser.parse(f, dir)
        val ga = g.getValue(a.canonicalPath)
        assertEquals("My A", ga.name)                 // never overwritten
        assertEquals("keep me & this", ga.desc)
        assertEquals("Dev", ga.developer)             // was missing -> added
        val gb = g.getValue(b.canonicalPath)
        assertEquals("B from Skraper", gb.name)
        assertEquals(img.canonicalPath, gb.image)     // was missing -> added
        assertEquals("Scraped C", g.getValue(c.canonicalPath).name) // new entry
        assertTrue(out.contains("<image>./media/images/b.png</image>"))
    }

    @Test fun mergeCreatesFileWhenNone() {
        val dir = tempDir()
        val a = dir.touch("a.nes")
        for (existing in listOf(null, "", "  ")) {
            val out = GamelistWriter.merge(existing, dir, listOf(GamelistWriter.Entry(a.path, "A", null, null)))
            assertEquals("A", GamelistParser.parse(dir.touch("gamelist.xml", out), dir).values.single().name)
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun mergeRefusesToReplaceAnUnreadableGamelist() {
        val dir = tempDir()
        GamelistWriter.merge("<html>not a gamelist", dir, listOf(GamelistWriter.Entry(dir.touch("a.nes").path, "A", null, null)))
    }

    @Test fun brokenGamelistIsNeverOverwrittenByScraping() {
        val root = tempDir()
        root.touch("snes/smw.sfc", "hello")
        val broken = "<gameList><game><path>./other.sfc</path><name>Other</nam" // cut short
        root.touch("snes/gamelist.xml", broken)
        val db = object : GameDb {
            override fun byCrc(systems: List<String>, crc: String) = DbGame("Super Mario World (USA)", "Nintendo")
            override fun byRom(systems: List<String>, fileName: String) = null
            override fun byNorm(systems: List<String>, norm: String) = null
            override fun byNormPrefix(systems: List<String>, prefix: String) = null
        }
        ScrapeJob.run(RomScanner.scan(root), db, ScrapeStore(File(tempDir(), "s")), root, DirSink(root, true), tempDir(),
            { _, d -> d.writeText("png"); true }, { _, _ -> }, { false })
        assertEquals(broken, File(root, "snes/gamelist.xml").readText())
        assertTrue(File(root, "snes/media/images/smw.png").isFile) // the picture itself is still saved
    }

    @Test fun backupOfOriginalGamelistIsKeptOnce() {
        val root = tempDir()
        root.touch("snes/smw.sfc", "hello")
        val original = "<gameList><game><path>./other.sfc</path><name>Other</name></game></gameList>"
        root.touch("snes/gamelist.xml", original)
        val db = object : GameDb {
            override fun byCrc(systems: List<String>, crc: String) = DbGame("Super Mario World (USA)", "Nintendo")
            override fun byRom(systems: List<String>, fileName: String) = null
            override fun byNorm(systems: List<String>, norm: String) = null
            override fun byNormPrefix(systems: List<String>, prefix: String) = null
        }
        ScrapeJob.run(RomScanner.scan(root), db, ScrapeStore(File(tempDir(), "s")), root, DirSink(root, true), tempDir(),
            { _, d -> d.writeText("png"); true }, { _, _ -> }, { false })
        assertEquals(original, File(root, "snes/gamelist.xml.bak").readText())
        assertTrue(File(root, "snes/gamelist.xml").readText().contains("Other"))
    }

    @Test fun systemFolderKeepsRealCase() {
        val root = tempDir()
        val rom = root.touch("SNES/Sub/x.sfc")
        assertEquals("SNES", ScrapeJob.systemFolder(root, rom.canonicalPath))
        assertNull(ScrapeJob.systemFolder(root, "/elsewhere/x.sfc"))
    }

    @Test fun coreDownloadUrlMatchesLemuroid() {
        assertEquals(
            "https://github.com/Swordfish90/LemuroidCores/raw/1.17.0/lemuroid_core_snes9x/src/main/jniLibs/armeabi-v7a/libsnes9x_libretro_android.so",
            BuiltinCores.forSystem("snes")!!.url)
        assertEquals("mame2003_plus", BuiltinCores.forSystem("mame")!!.name)
    }

    @Test fun picturesInTheChosenFolderAreFoundAtScan() {
        val root = tempDir()
        root.touch("PSP/Tekken 6.iso")
        root.touch("PSP/Other.iso")
        val local = root.touch("PSP/media/images/Other.png")
        val own = tempDir() // Settings → Gambar → folder sendiri
        val shot = own.touch("PSP/media/images/Tekken 6.png")
        val title = own.touch("PSP/media/titles/Other.png")
        own.touch("PSP/media/images/Other.png") // the one next to the ROMs wins
        val games = RomScanner.scan(root, listOf(own)).single().games.associateBy { it.name }
        assertEquals(shot.absolutePath, games.getValue("Tekken 6").image)
        assertEquals(local.absolutePath, games.getValue("Other").image)
        assertEquals(title.absolutePath, games.getValue("Other").title)
    }
}
