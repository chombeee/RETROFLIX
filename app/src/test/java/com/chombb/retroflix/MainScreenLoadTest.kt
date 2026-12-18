package com.chombb.retroflix

import android.Manifest
import android.view.View
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import com.chombb.retroflix.settings.Prefs
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
class MainScreenLoadTest {
    @Test fun gameListAppearsAfterUpgradeWithOldCache() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        shadowOf(app).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        val root = Files.createTempDirectory("roms").toFile()
        File(root, "psp").mkdirs(); File(root, "psp/Tekken 6.iso").writeText("x")
        File(root, "snes").mkdirs(); File(root, "snes/Mario.sfc").writeText("x")
        // What v0.7.8 left behind: a library cache and settings, plus a game marked as running.
        com.chombb.retroflix.core.LibraryCache.write(File(app.filesDir, "library.txt"), "old-signature",
            com.chombb.retroflix.core.RomScanner.scan(root))
        app.getSharedPreferences("retroflix", 0).edit().putString("romRoot", root.absolutePath)
            .putBoolean("autoScrape", false).putString("gameRunning", "psp: x.iso").putInt("libVersion", 3).commit()
        val ctl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = ctl.get()
        val msg = a.findViewById<TextView>(R.id.message)
        repeat(30) { Thread.sleep(100); ShadowLooper.idleMainLooper() }
        println("upgrade: vis=${msg.visibility} text=${msg.text} crumb=" + a.findViewById<TextView>(R.id.crumb).text)
        ctl.pause().stop().restart().start().resume()
        repeat(30) { Thread.sleep(100); ShadowLooper.idleMainLooper() }
        println("upgrade2: vis=${msg.visibility} text=${msg.text} crumb=" + a.findViewById<TextView>(R.id.crumb).text)
        assertEquals(View.GONE, msg.visibility)
    }

    @Test fun gameListAppears() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        shadowOf(app).grantPermissions(Manifest.permission.READ_EXTERNAL_STORAGE, Manifest.permission.WRITE_EXTERNAL_STORAGE)
        val root = Files.createTempDirectory("roms").toFile()
        File(root, "psp").mkdirs(); File(root, "psp/Tekken 6.iso").writeText("x")
        File(root, "snes").mkdirs(); File(root, "snes/Mario.sfc").writeText("x")
        val prefs = Prefs(app)
        prefs.romRoot = root.absolutePath
        prefs.autoScrape = false
        val ctl = Robolectric.buildActivity(MainActivity::class.java).setup()
        val a = ctl.get()
        val msg = a.findViewById<TextView>(R.id.message)
        println("after setup: vis=${msg.visibility} text=${msg.text}")
        repeat(50) {
            Thread.sleep(100)
            ShadowLooper.idleMainLooper()
        }
        println("after wait: vis=${msg.visibility} text=${msg.text}")
        println("crumb=" + a.findViewById<TextView>(R.id.crumb).text)
        assertEquals(View.GONE, msg.visibility)
    }
}
