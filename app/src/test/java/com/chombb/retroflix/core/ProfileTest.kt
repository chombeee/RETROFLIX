package com.chombb.retroflix.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

class ProfileTest {
    @Test fun roundTripIncludingSpecialCharacters() {
        val values = mapOf("picture" to "crt", "frameskipAuto" to "true", "emu_snes" to "builtin",
            "odd=key" to "line1\nline2\\x=y")
        assertEquals(values, Profile.decode(Profile.encode(values)))
    }

    @Test fun notAProfile() {
        assertNull(Profile.decode("hello"))
        assertNull(Profile.decode(""))
    }

    @Test fun findsProfileOnDriveRootOrOneFolderDown() {
        val usb = tempDir()
        val p = usb.touch("ROMS/.retroflix/profile.txt", Profile.encode(mapOf("a" to "b")))
        val other = tempDir() // drive without a profile
        val found = Profile.find(listOf(other, usb))
        assertEquals(listOf(p.absolutePath), found.map { it.absolutePath })
        assertEquals(File(usb, "ROMS").absolutePath, Profile.romRootOf(found[0])!!.absolutePath)
    }
}
