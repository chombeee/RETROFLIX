package com.chombb.retroflix.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OtaTest {
    @Test fun parsesVersionJson() {
        val info = Ota.parse("""
            {
              "versionCode": 3,
              "versionName": "0.3.0",
              "apkUrl": "https://github.com/chombeee/RETROFLIX/releases/download/v0.3.0/v0.3.0.apk",
              "notes": "OTA update \"pertama\"\nBaris dua"
            }
        """.trimIndent())!!
        assertEquals(3, info.versionCode)
        assertEquals("0.3.0", info.versionName)
        assertEquals("https://github.com/chombeee/RETROFLIX/releases/download/v0.3.0/v0.3.0.apk", info.apkUrl)
        assertEquals("OTA update \"pertama\"\nBaris dua", info.notes)
    }

    @Test fun notesOptionalAndBadJsonGivesNull() {
        assertEquals("", Ota.parse("""{"versionCode":4,"versionName":"0.4.0","apkUrl":"https://x/y.apk"}""")!!.notes)
        assertNull(Ota.parse("""{"versionName":"0.4.0"}"""))
        assertNull(Ota.parse("<html>404</html>"))
        assertNull(Ota.parse("""{"versionCode":4,"versionName":"0.4.0","apkUrl":"http://insecure/y.apk"}"""))
    }

    @Test fun newerOnlyWhenCodeIsHigher() {
        val info = Ota.UpdateInfo(3, "0.3.0", "https://x/y.apk", "")
        assertTrue(Ota.isNewer(info, installedCode = 2))
        assertFalse(Ota.isNewer(info, installedCode = 3))
        assertFalse(Ota.isNewer(info, installedCode = 5))
    }
}
