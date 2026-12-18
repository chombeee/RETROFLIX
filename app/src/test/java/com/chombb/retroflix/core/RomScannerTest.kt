package com.chombb.retroflix.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RomScannerTest {
    @Test fun onlyKnownNonEmptySystemsInCatalogOrder() {
        val root = tempDir()
        root.touch("snes/b.sfc")
        root.touch("nes/a.nes")
        root.touch("psx/readme.txt")      // no matching ROM
        root.touch("unknownsys/x.bin")    // unknown folder
        val ids = RomScanner.scan(root).map { it.id }
        assertEquals(listOf("nes", "snes"), ids)
    }

    @Test fun extensionsCaseInsensitiveAndNamesFromFileSortedIgnoringCase() {
        val root = tempDir()
        root.touch("snes/zelda.SFC")
        root.touch("snes/Actraiser.smc")
        root.touch("snes/gamelist.xml", "<gameList/>")
        val games = RomScanner.scan(root).single().games
        assertEquals(listOf("Actraiser", "zelda"), games.map { it.name })
    }

    @Test fun mergesGamelistAndDropsEntriesWithoutRom() {
        val root = tempDir()
        root.touch("snes/smw.sfc")
        root.touch("snes/gamelist.xml",
            "<gameList><game><path>./smw.sfc</path><name>Super Mario World</name></game>" +
                "<game><path>./gone.sfc</path><name>Gone</name></game></gameList>")
        val games = RomScanner.scan(root).single().games
        assertEquals(listOf("Super Mario World"), games.map { it.name })
    }

    @Test fun romsInSubfoldersAreFound() {
        val root = tempDir()
        root.touch("psx/Crash/Crash.cue")
        root.touch("psx/media/images/x.png") // media folder is not scanned
        val games = RomScanner.scan(root).single().games
        assertEquals(listOf("Crash"), games.map { it.name })
    }

    @Test fun missingRootGivesEmpty() {
        assertTrue(RomScanner.scan(java.io.File("/no/such/dir")).isEmpty())
    }
}
