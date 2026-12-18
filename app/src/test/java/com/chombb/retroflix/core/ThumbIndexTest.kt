package com.chombb.retroflix.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ThumbIndexTest {
    private val psp = ThumbIndex(mapOf(
        Thumbs.SNAP to listOf(
            "Tekken 6 (Europe) (En,Ja,Fr,De,Es,It,Ko,Ru)", "Tekken 6 (Japan) (En,Ja,Fr,De,Es,It,Ko,Ru)",
            "Tekken 6 (USA) (En,Fr,De,Es,It,Ru)", "God of War - Chains of Olympus (Europe) (En,Fr,De,Es,It)",
            "Legend of Heroes, The - Trails in the Sky (USA)",
        ),
        Thumbs.TITLE to listOf("Tekken 6 (USA) (En,Fr,De,Es,It,Ru)"),
        Thumbs.BOXART to emptyList(),
    ))

    @Test fun exactNameWins() {
        assertEquals("Tekken 6 (USA) (En,Fr,De,Es,It,Ru)",
            psp.best(Thumbs.SNAP, listOf("Tekken 6 (USA) (En,Fr,De,Es,It,Ru)"), "x"))
    }

    @Test fun nameWithoutTagsFindsThePictureAndPrefersTheRomsRegion() {
        assertEquals("Tekken 6 (Europe) (En,Ja,Fr,De,Es,It,Ko,Ru)", psp.best(Thumbs.SNAP, listOf("Tekken 6 (E)"), "Tekken 6 (E)"))
        assertEquals("Tekken 6 (Japan) (En,Ja,Fr,De,Es,It,Ko,Ru)", psp.best(Thumbs.SNAP, listOf("Tekken 6 [J]"), "Tekken 6 [J]"))
        // No region in the ROM name: USA first.
        assertEquals("Tekken 6 (USA) (En,Fr,De,Es,It,Ru)", psp.best(Thumbs.SNAP, listOf("tekken_6"), "tekken_6"))
    }

    @Test fun theAndPunctuationDontMatter() {
        assertEquals("Legend of Heroes, The - Trails in the Sky (USA)",
            psp.best(Thumbs.SNAP, listOf("The Legend of Heroes Trails in the Sky"), "x"))
        assertEquals("God of War - Chains of Olympus (Europe) (En,Fr,De,Es,It)",
            psp.best(Thumbs.SNAP, listOf("God of War: Chains of Olympus"), "x"))
    }

    @Test fun longEnoughPrefixMatches() {
        val gba = ThumbIndex(mapOf(Thumbs.SNAP to listOf("Pokemon - FireRed Version (USA, Europe)")))
        assertEquals("Pokemon - FireRed Version (USA, Europe)", gba.best(Thumbs.SNAP, listOf("Pokemon Fire Red"), "x"))
        assertNull(gba.best(Thumbs.SNAP, listOf("Poke"), "x")) // too short to guess
    }

    @Test fun nothingSimilarGivesNull() {
        assertNull(psp.best(Thumbs.SNAP, listOf("Crazy Taxi"), "Crazy Taxi"))
        assertNull(psp.best(Thumbs.BOXART, listOf("Tekken 6"), "Tekken 6"))
    }

    @Test fun regionsAreReadFromTags() {
        assertEquals(listOf("usa", "europe"), ThumbIndex.regionsOf("Pokemon (USA, Europe) (Rev 1)"))
        assertEquals(listOf("japan"), ThumbIndex.regionsOf("Game [J]"))
        assertTrue(ThumbIndex.regionsOf("Game (En,Fr)").isEmpty())
    }

    @Test fun parsesGithubTreeListing() {
        val json = """{"sha":"a","tree":[{"path":"Named_Snaps","type":"tree"},
            {"path":"Named_Snaps/Tekken 6 (USA).png","mode":"100644","type":"blob"},
            {"path":"Named_Titles/Café \"Q\" (Japan).png","type":"blob"},
            {"path":"Named_Boxarts/x.jpg","type":"blob"},{"path":".gitignore","type":"blob"}],"truncated":false}"""
        val m = ThumbIndex.parseGitTree(json)
        assertEquals(listOf("Tekken 6 (USA)"), m[Thumbs.SNAP])
        assertEquals(listOf("Caf\u00e9 \"Q\" (Japan)"), m[Thumbs.TITLE]) // JSON escapes decoded
        assertTrue(m[Thumbs.BOXART]!!.isEmpty())
        // cache file round trip
        assertEquals(m, ThumbIndex.decode(ThumbIndex.encode(m)))
    }

    @Test fun githubUrlUsesTheRepoName() {
        assertEquals(
            "https://raw.githubusercontent.com/libretro-thumbnails/Sony_-_PlayStation_Portable/master/Named_Snaps/Tekken%206%20%28USA%29.png",
            Thumbs.githubUrl("psp", "Tekken 6 (USA)", Thumbs.SNAP))
        assertEquals("https://api.github.com/repos/libretro-thumbnails/Sega_-_Mega_Drive_-_Genesis/git/trees/master?recursive=1",
            Thumbs.indexUrl("megadrive"))
    }

    @Test fun indexMeansOneRequestPerPicture() {
        val root = tempDir()
        val rom = root.touch("psp/Tekken 6.iso", "x")
        val fetched = ArrayList<String>()
        val store = ScrapeStore(File(tempDir(), "s"))
        ScrapeJob.run(RomScanner.scan(root), NoDb, store, root, DirSink(root, true), tempDir(),
            { url, d -> fetched += url; d.writeText("png"); true }, { _, _ -> }, { false }, index = { psp })
        assertEquals(2, fetched.size) // snap + title, straight to the right names
        assertTrue(fetched.all { it.startsWith("https://raw.githubusercontent.com/") })
        assertTrue(fetched[0].contains("Tekken%206%20%28USA%29%20%28En"))
        assertTrue(store.get(rom.canonicalPath)!!.found)
    }

    @Test fun pictureThatCantBeSavedIsNotRecordedAsMissing() {
        val root = tempDir()
        val rom = root.touch("psp/Tekken 6.iso", "x")
        val store = ScrapeStore(File(tempDir(), "s"))
        val readOnly = object : MediaSink {
            override val inRomFolder = false
            override fun save(relPath: String, src: File): String? = null
            override fun writeText(relPath: String, text: String) = false
        }
        ScrapeJob.run(RomScanner.scan(root), NoDb, store, root, readOnly, tempDir(),
            { _, d -> d.writeText("png"); true }, { _, _ -> }, { false }, index = { psp })
        assertFalse(store.has(rom.canonicalPath)) // tried again next time
    }

    private class ReadOnlySink : MediaSink {
        var tries = 0
        override val inRomFolder = true
        override fun save(relPath: String, src: File): String? { tries++; return null }
        override fun writeText(relPath: String, text: String) = false
    }

    @Test fun pictureThatCantBeSavedStopsTheJobInsteadOfDownloadingEverything() {
        val root = tempDir()
        val games = (1..50).map { root.touch("psp/Tekken 6 ($it).iso", "x") }
        val store = ScrapeStore(File(tempDir(), "s"))
        var downloads = 0
        ScrapeJob.run(RomScanner.scan(root), NoDb, store, root, ReadOnlySink(), tempDir(),
            { _, d -> downloads++; d.writeText("png"); true }, { _, _ -> }, { false }, index = { psp })
        assertEquals(1, downloads) // not 50 downloads thrown away
        assertTrue(games.none { store.has(it.canonicalPath) }) // tried again next time
    }

    @Test fun unwritablePendriveFallsBackToTheTv() {
        val root = tempDir()
        val rom = root.touch("psp/Tekken 6.iso", "x")
        val tv = tempDir()
        val store = ScrapeStore(File(tempDir(), "s"))
        val usb = ReadOnlySink()
        val sink = FallbackSink(usb, DirSink(tv, inRomFolder = false))
        ScrapeJob.run(RomScanner.scan(root), NoDb, store, root, sink, tempDir(),
            { _, d -> d.writeText("png"); true }, { _, _ -> }, { false }, index = { psp })
        assertTrue(sink.switched)
        assertFalse(sink.failed)
        assertFalse(sink.inRomFolder) // no gamelist.xml writes to the pendrive any more
        assertEquals(1, usb.tries) // the pendrive is tried once, not for every picture
        val e = store.get(rom.canonicalPath)!!
        assertTrue(e.found)
        assertTrue(File(e.image!!).isFile)
        assertTrue(e.image!!.startsWith(tv.path))
    }

    @Test fun fallbackSinkReportsWhenNothingCanBeSaved() {
        val sink = FallbackSink(ReadOnlySink(), ReadOnlySink())
        val src = File(tempDir(), "a.png").apply { writeText("png") }
        assertNull(sink.save("psp/media/images/a.png", src))
        assertTrue(sink.failed)
    }

    private object NoDb : GameDb {
        override fun byCrc(systems: List<String>, crc: String): DbGame? = null
        override fun byRom(systems: List<String>, fileName: String): DbGame? = null
        override fun byNorm(systems: List<String>, norm: String): DbGame? = null
        override fun byNormPrefix(systems: List<String>, prefix: String): DbGame? = null
    }
}
