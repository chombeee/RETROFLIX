package com.chombb.retroflix.core

import org.junit.Assert.assertEquals
import org.junit.Test

class RecentGamesTest {
    @Test fun newestFirstWithoutDuplicates() {
        val l = RecentGames.add(RecentGames.add(RecentGames.add(emptyList(), "a"), "b"), "a")
        assertEquals(listOf("a", "b"), l)
    }

    @Test fun keepsAtMostMax() {
        var l = emptyList<String>()
        for (i in 1..30) l = RecentGames.add(l, "g$i")
        assertEquals(RecentGames.MAX, l.size)
        assertEquals("g30", l.first())
    }

    @Test fun encodeParseRoundTrip() {
        val l = listOf("/x/a b.zip", "/y/c.iso")
        assertEquals(l, RecentGames.parse(RecentGames.encode(l)))
    }

    @Test fun parseSkipsBlanksAndNull() {
        assertEquals(emptyList<String>(), RecentGames.parse(null))
        assertEquals(listOf("a"), RecentGames.parse("\n a \n\na"))
    }
}
