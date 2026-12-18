package com.chombb.retroflix.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class LibraryCacheTest {
    @Test fun roundTripKeepsEverythingIncludingNullsTabsAndNewlines() {
        val systems = listOf(
            SystemEntry("snes", listOf(
                Game("/r/snes/a.sfc", "A\tB", "line1\nline2\\x", "1991", "Dev", "Genre", "/m.png", null, "/i.png", null, "/t.png"),
                Game("/r/snes/b.sfc", "B"),
            )),
            SystemEntry("nes", listOf(Game("/r/nes/c.nes", "C"))),
        )
        val f = File(tempDir(), "cache.txt")
        LibraryCache.write(f, "sig-1", systems)
        val (sig, back) = LibraryCache.read(f)!!
        assertEquals("sig-1", sig)
        assertEquals(systems, back)
    }

    @Test fun corruptOrMissingFileGivesNull() {
        val dir = tempDir()
        assertNull(LibraryCache.read(File(dir, "none")))
        assertNull(LibraryCache.read(dir.touch("bad.txt", "garbage\nS\tx")))
    }

    @Test fun signatureChangesWhenGamelistChanges() {
        val root = tempDir()
        val gl = root.touch("snes/gamelist.xml", "<gameList/>")
        root.touch("snes/a.sfc")
        val before = LibraryCache.signature(root)
        gl.writeText("<gameList><game/></gameList>")
        assertNotEquals(before, LibraryCache.signature(root))
    }
}
