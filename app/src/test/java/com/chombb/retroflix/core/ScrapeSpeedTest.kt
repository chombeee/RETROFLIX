package com.chombb.retroflix.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.Collections

class ScrapeSpeedTest {
    private val anyGame = object : GameDb {
        override fun byCrc(systems: List<String>, crc: String) = null
        override fun byRom(systems: List<String>, fileName: String) = null
        override fun byNorm(systems: List<String>, norm: String) = DbGame("Game $norm (USA)", "Dev")
        override fun byNormPrefix(systems: List<String>, prefix: String) = null
    }

    @Test fun queueBumpsFocusedGameToFront() {
        val games = (1..5).map { "snes" to Game("/r/snes/g$it.sfc", "g$it") }
        val q = ScrapeQueue(games)
        assertTrue(q.bump("/r/snes/g4.sfc"))
        assertFalse(q.bump("/r/snes/missing.sfc"))
        assertEquals(listOf("g4", "g1", "g2", "g3", "g5"), generateSequence { q.next() }.map { it.second.name }.toList())
    }

    @Test fun fourWorkersFinishEveryGameAndWriteOneGamelist() {
        val root = tempDir()
        repeat(40) { root.touch("SNES/game$it.sfc", "rom$it") }
        val store = ScrapeStore(File(tempDir(), "s"))
        val doneGames = Collections.synchronizedList(ArrayList<String>())
        val threadsSeen = Collections.synchronizedSet(HashSet<String>())
        ScrapeJob.run(RomScanner.scan(root), anyGame, store, root, DirSink(root, true), tempDir(),
            fetch = { _, dest -> threadsSeen += Thread.currentThread().name; Thread.sleep(5); dest.writeText("png"); true },
            onProgress = { _, _ -> }, cancelled = { false }, threads = 4,
            onGameDone = { doneGames += it })
        assertEquals(40, doneGames.toSet().size)
        assertTrue("ran in parallel", threadsSeen.size > 1)
        val listed = GamelistParser.parse(File(root, "SNES/gamelist.xml"), File(root, "SNES"))
        assertEquals(40, listed.size)
        assertTrue(listed.values.all { it.image != null && it.title != null })
    }

    @Test fun bumpedGameIsDoneFirst() {
        val root = tempDir()
        repeat(10) { root.touch("snes/g$it.sfc", "r$it") }
        val target = File(root, "snes/g7.sfc").canonicalPath
        val order = ArrayList<String>()
        ScrapeJob.run(RomScanner.scan(root), anyGame, ScrapeStore(File(tempDir(), "s")), root, DirSink(root, true), tempDir(),
            fetch = { _, d -> d.writeText("png"); true }, onProgress = { _, _ -> }, cancelled = { false },
            onQueue = { it.bump(target) }, onGameDone = { order += it })
        assertEquals(target, order.first())
    }

    @Test fun offlineStopsAllWorkersWithoutRecordingGames() {
        val root = tempDir()
        repeat(12) { root.touch("snes/g$it.sfc", "r$it") }
        val store = ScrapeStore(File(tempDir(), "s"))
        ScrapeJob.run(RomScanner.scan(root), anyGame, store, root, DirSink(root, true), tempDir(),
            fetch = { _, _ -> throw java.io.IOException("offline") }, onProgress = { _, _ -> }, cancelled = { false }, threads = 4)
        assertTrue(store.snapshot().isEmpty())
    }

    @Test fun oneDroppedDownloadDoesNotStopTheJob() {
        val root = tempDir()
        repeat(6) { root.touch("snes/g$it.sfc", "r$it") }
        val store = ScrapeStore(File(tempDir(), "s"))
        var calls = 0
        ScrapeJob.run(RomScanner.scan(root), anyGame, store, root, DirSink(root, true), tempDir(),
            fetch = { _, d -> if (++calls == 1) throw java.io.IOException("timeout"); d.writeText("png"); true },
            onProgress = { _, _ -> }, cancelled = { false }, threads = 1)
        // The game whose download dropped is tried next time; all the others still got done.
        assertEquals(5, store.snapshot().size)
    }
}
