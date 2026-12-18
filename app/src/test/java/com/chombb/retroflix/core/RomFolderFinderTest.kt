package com.chombb.retroflix.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RomFolderFinderTest {
    @Test fun findsRomFoldersOnTheDriveBestFirst() {
        val drive = tempDir()
        drive.touch("GAMES/RETRO/snes/a.sfc")
        drive.touch("GAMES/RETRO/PLAY STATION/b.cue")
        drive.touch("GAMES/RETRO/psp/c.iso")
        drive.touch("Backup/gba/x.gba")
        drive.touch("Android/data/x/snes/a.sfc") // never searched
        drive.touch("Music/song.mp3")
        val hits = RomFolderFinder.find(listOf(drive))
        assertEquals(listOf("RETRO", "Backup"), hits.map { it.dir.name })
        assertEquals(listOf("psp", "psx", "snes"), hits[0].systems)
    }

    @Test fun emptySystemFoldersDontCount() {
        val drive = tempDir()
        java.io.File(drive, "ROMS/snes").mkdirs()
        assertTrue(RomFolderFinder.find(listOf(drive)).isEmpty())
    }

    @Test fun doesNotLookTooDeep() {
        val drive = tempDir()
        drive.touch("a/b/c/d/e/snes/x.sfc")
        assertTrue(RomFolderFinder.find(listOf(drive), maxDepth = 3).isEmpty())
    }
}
