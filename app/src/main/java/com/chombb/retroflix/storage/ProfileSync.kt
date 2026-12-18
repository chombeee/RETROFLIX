package com.chombb.retroflix.storage

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import com.chombb.retroflix.core.Profile
import com.chombb.retroflix.settings.Prefs
import java.io.File

/** Keeps `ROMS/.retroflix/profile.txt` on the pendrive in step with the settings, and restores it. */
object ProfileSync {
    private val main = Handler(Looper.getMainLooper())
    private var pending: Runnable? = null

    /** Called on every setting change; writes once things settle (1 s). */
    fun saveSoon(app: Context) {
        pending?.let(main::removeCallbacks)
        val r = Runnable { Thread { saveNow(app) }.start() }
        pending = r
        main.postDelayed(r, 1000)
    }

    /**
     * Writes the profile to the ROM folder (`.retroflix/profile.txt`) and to the folder chosen in
     * Settings, if any. @return where it was written (empty = nowhere).
     */
    fun saveNow(ctx: Context): List<String> {
        val prefs = Prefs(ctx)
        val text = Profile.encode(prefs.exportProfile())
        val out = ArrayList<String>()
        val tmp = File(ctx.cacheDir, "profile-${Thread.currentThread().id}.tmp")
        try {
            tmp.writeText(text)
            prefs.romRoot?.let { root ->
                val choice = Sinks.choose(ctx, root)
                if (choice.kind != Sinks.Kind.TV) choice.sink.save(Profile.REL_PATH, tmp)?.let(out::add) // TV: nothing to carry
            }
            prefs.profileDir?.let { dir -> saveTo(File(dir), tmp)?.let(out::add) }
        } catch (e: Exception) {
            // best effort
        } finally {
            tmp.delete()
        }
        return out
    }

    /** Copies [src] to `<dir>/profile.txt` (safely: written to .part first). */
    private fun saveTo(dir: File, src: File): String? = runCatching {
        dir.mkdirs()
        val dest = File(dir, PROFILE_FILE)
        val part = File(dir, "$PROFILE_FILE.part")
        src.copyTo(part, overwrite = true)
        dest.delete()
        if (part.renameTo(dest)) dest.absolutePath else null
    }.getOrNull()

    /** Name of the settings file when saved to a folder of the user's choice. */
    const val PROFILE_FILE = "profile.txt"

    /** Drives that might hold a RetroFlix profile. */
    fun drives(ctx: Context): List<File> {
        val out = LinkedHashMap<String, File>()
        fun add(f: File?) { if (f != null && f.isDirectory && f.canRead()) out.getOrPut(f.absolutePath) { f } }
        File("/storage").listFiles()?.filter { it.name != "self" && it.name != "emulated" }?.forEach(::add)
        @Suppress("DEPRECATION") add(Environment.getExternalStorageDirectory())
        ctx.getExternalFilesDirs(null).filterNotNull().forEach { d ->
            val cut = d.absolutePath.indexOf("/Android/")
            if (cut > 0) add(File(d.absolutePath.substring(0, cut)))
        }
        return out.values.toList()
    }

    /**
     * Looks for a profile on the connected drives (off the main thread) and asks to restore it.
     * [onDone] runs on the main thread with true if a profile was restored.
     */
    fun offerRestore(activity: Activity, quietIfNone: Boolean, onDone: (Boolean) -> Unit) {
        Thread {
            val found = Profile.find(drives(activity)).firstOrNull()
            main.post {
                if (activity.isFinishing) return@post
                if (found == null) {
                    if (!quietIfNone) Toast.makeText(activity, "Tiada fail setting RetroFlix dalam pendrive. Guna \"Ambil setting dari fail…\"", Toast.LENGTH_LONG).show()
                    onDone(false)
                    return@post
                }
                val root = Profile.romRootOf(found)
                AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
                    .setTitle("Pulihkan setting RetroFlix?")
                    .setMessage("Dijumpai dalam pendrive:\n${root?.absolutePath}\n\nSetting, pilihan emulator, save dan gambar akan digunakan semula.")
                    .setPositiveButton("Pulihkan") { _, _ -> onDone(restore(activity, found)) }
                    .setNegativeButton("Bukan sekarang") { _, _ -> onDone(false) }
                    .show()
            }
        }.start()
    }

    /**
     * Applies the profile in [file]. @return false if it isn't a RetroFlix settings file.
     * The ROM folder is the one holding the profile's `.retroflix` folder (the drive may have a
     * new mount name on this TV), else the one written in the profile if it exists here.
     */
    fun restore(ctx: Context, file: File): Boolean {
        val values = runCatching { Profile.decode(file.readText()) }.getOrNull() ?: return false
        val prefs = Prefs(ctx)
        prefs.importProfile(values)
        val beside = Profile.romRootOf(file)?.takeIf { file.parentFile?.name == ".retroflix" }
        val written = values["romRoot"]?.let(::File)?.takeIf { it.isDirectory }
        (beside ?: written)?.let { prefs.romRoot = it.absolutePath }
        prefs.libraryVersion = prefs.libraryVersion + 1
        return true
    }
}
