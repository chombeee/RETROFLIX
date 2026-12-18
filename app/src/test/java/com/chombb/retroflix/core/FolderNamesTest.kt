package com.chombb.retroflix.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FolderNamesTest {
    /** Faiz's real ROM folders (screenshot, 27 Nov 2026). */
    @Test fun faizFolders() {
        val expected = mapOf(
            "3DS" to null,
            "ARCADE" to "arcade",
            "CAPCOM PLAY SYSTEM 123" to "cps",
            "DREAM CAST" to "dreamcast",
            "GAME BOY" to "gb",
            "GAME BOY COLOR" to "gbc",
            "GENESIS" to "genesis",
            "MAME" to "mame",
            "NEOGEO" to "neogeo",
            "NEOGEO POCKET COLOR" to "ngpc",
            "NES" to "nes",
            "NINTENDO 64" to "n64",
            "NINTENDO DS" to "nds",
            "NINTENDO ENTERTAINMENT SYSTEM" to "nes",
            "PCENGINE" to "pcengine",
            "PLAY STATION" to "psx",
            "SEGA MEGADRIVE" to "megadrive",
            "SNES" to "snes",
        )
        for ((folder, id) in expected) assertEquals(folder, id, FolderNames.systemIdFor(folder))
    }

    @Test fun dumpGroupAndRomWordsAreIgnored() {
        assertEquals("psp", FolderNames.systemIdFor("PSP REDUMP"))
        assertEquals("psp", FolderNames.systemIdFor("PSP (Redump)"))
        assertEquals("psp", FolderNames.systemIdFor("Redump - Sony PSP"))
        assertEquals("psp", FolderNames.systemIdFor("[Redump] PSP ISO"))
        assertEquals("gba", FolderNames.systemIdFor("GBA No-Intro"))
        assertEquals("psx", FolderNames.systemIdFor("PLAY STATION ROMS"))
        assertEquals("gb", FolderNames.systemIdFor("GAME BOY"))  // "game" is never stripped
        assertNull(FolderNames.systemIdFor("REDUMP"))
        assertNull(FolderNames.systemIdFor("3DS ROMS"))
    }

    @Test fun batoceraNamesStillWork() {
        for (s in Systems.all) assertEquals(s.id, FolderNames.systemIdFor(s.id))
        assertNull(FolderNames.systemIdFor("bios"))
        assertNull(FolderNames.systemIdFor(".retroflix"))
    }

    @Test fun twoFoldersForOneSystemAreMerged() {
        val root = tempDir()
        root.touch("NES/a.nes")
        root.touch("NINTENDO ENTERTAINMENT SYSTEM/b.nes")
        root.touch("PLAY STATION/c.cue")
        val systems = RomScanner.scan(root)
        assertEquals(listOf("nes", "psx"), systems.map { it.id })
        assertEquals(listOf("a", "b"), systems[0].games.map { it.name })
    }

    @Test fun signatureSeesRenamedFolders() {
        val root = tempDir()
        val gl = root.touch("SEGA MEGADRIVE/gamelist.xml", "<gameList/>")
        root.touch("SEGA MEGADRIVE/x.md")
        val before = LibraryCache.signature(root)
        gl.writeText("<gameList><game/></gameList>")
        assert(before != LibraryCache.signature(root))
    }
}
