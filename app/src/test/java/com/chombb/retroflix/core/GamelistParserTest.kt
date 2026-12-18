package com.chombb.retroflix.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class GamelistParserTest {
    private fun setup(xml: String): Pair<File, File> {
        val dir = tempDir()
        val gl = dir.touch("gamelist.xml", xml)
        return gl to dir
    }

    @Test fun resolvesRelativeMediaAndReadsFields() {
        val (gl, dir) = setup(
            """<?xml version="1.0"?><gameList><game>
              <path>./Super Mario World.sfc</path><name>Super Mario World</name>
              <desc>Mario &amp; Luigi</desc><releasedate>19901121T000000</releasedate>
              <developer>Nintendo</developer><genre>Platform</genre>
              <marquee>./media/marquees/smw.png</marquee><fanart>./media/fanart/smw.jpg</fanart>
              <image>./media/images/missing.png</image></game></gameList>"""
        )
        dir.touch("Super Mario World.sfc")
        val marquee = dir.touch("media/marquees/smw.png")
        val fanart = dir.touch("media/fanart/smw.jpg")

        val games = GamelistParser.parse(gl, dir)
        val g = games.getValue(File(dir, "Super Mario World.sfc").canonicalPath)
        assertEquals("Super Mario World", g.name)
        assertEquals("Mario & Luigi", g.desc)
        assertEquals("1990", g.year)
        assertEquals("Nintendo", g.developer)
        assertEquals("Platform", g.genre)
        assertEquals(marquee.canonicalPath, g.marquee)
        assertEquals(fanart.canonicalPath, g.fanart)
        assertNull(g.image) // file does not exist
    }

    @Test fun absoluteMediaPathKept() {
        val dir = tempDir()
        val other = tempDir().touch("logo.png")
        val gl = dir.touch("gamelist.xml",
            "<gameList><game><path>./a.nes</path><marquee>${other.absolutePath}</marquee></game></gameList>")
        val g = GamelistParser.parse(gl, dir).values.single()
        assertEquals(other.canonicalPath, g.marquee)
        assertEquals("a", g.name) // no <name>: fall back to filename
    }

    @Test fun hiddenGamesSkipped() {
        val (gl, dir) = setup(
            "<gameList><game><path>./a.nes</path><hidden>true</hidden></game>" +
                "<game><path>./b.nes</path><name>B</name></game></gameList>"
        )
        val games = GamelistParser.parse(gl, dir)
        assertEquals(listOf("B"), games.values.map { it.name })
    }

    @Test fun malformedXmlReturnsEmpty() {
        val (gl, dir) = setup("<gameList><game><path>./a.nes</path>")
        assertTrue(GamelistParser.parse(gl, dir).isEmpty())
    }

    @Test fun missingFileReturnsEmpty() {
        val dir = tempDir()
        assertTrue(GamelistParser.parse(File(dir, "gamelist.xml"), dir).isEmpty())
    }

    @Test fun bomIsTolerated() {
        val (gl, dir) = setup("﻿<?xml version=\"1.0\"?><gameList><game><path>./a.nes</path><name>A</name></game></gameList>")
        assertEquals("A", GamelistParser.parse(gl, dir).values.single().name)
    }
}
