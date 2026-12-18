package com.chombb.retroflix.play

import android.content.Context
import android.os.Build
import android.os.Environment
import com.chombb.retroflix.BuildConfig
import com.chombb.retroflix.settings.Prefs
import com.chombb.retroflix.storage.Sinks
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Saves the app's own log as `retroflix_log.txt`, so a failing game can be looked at on a PC
 * without ADB (on the Mi Box, USB debugging takes over the only USB port). Android lets an app
 * read its own log lines, including those of its previous run after a crash.
 */
object DebugLog {
    const val FILE_NAME = "retroflix_log.txt"
    /** Logs of crashes get their own file, so saving a log from Settings never overwrites one. */
    const val CRASH_FILE_NAME = "retroflix_crash.txt"

    /** Places tried, in order, when the chosen folder can't be written. */
    private val AUTO = listOf("game", "usb", "tv")

    private fun autoFolder(ctx: Context, prefs: Prefs, place: String): File? = when (place) {
        "usb" -> ctx.getExternalFilesDirs(null).drop(1).filterNotNull().firstOrNull { it.isDirectory || it.mkdirs() }
        "tv" -> @Suppress("DEPRECATION") File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "RetroFlix")
        else -> null
    }

    /**
     * Writes [src] as the log into [dir]: directly, or through the pendrive folder permission when
     * [dir] is inside the ROM folder (Android 9 keeps USB drives read-only otherwise).
     */
    private fun writeInto(ctx: Context, prefs: Prefs, dir: File, src: File, name: String = FILE_NAME): String? {
        runCatching {
            dir.mkdirs()
            val out = File(dir, name)
            src.copyTo(out, overwrite = true)
            if (out.length() == src.length()) return out.absolutePath
        }
        val root = prefs.romRoot ?: return null
        val path = dir.absolutePath
        if (path != root && !path.startsWith(root.trimEnd('/') + "/")) return null
        val rel = path.removePrefix(root).trim('/')
        val c = Sinks.choose(ctx, root)
        if (c.kind != Sinks.Kind.ROM_FOLDER && c.kind != Sinks.Kind.ROM_FOLDER_PERMISSION) return null
        return c.sink.save(if (rel.isEmpty()) name else "$rel/$name", src)?.let { File(dir, name).absolutePath }
    }

    /** True if a log can be saved in [dir] (checked when the user picks it). */
    fun canWrite(ctx: Context, prefs: Prefs, dir: File): Boolean = runCatching {
        val probe = File(ctx.cacheDir, "probe.txt").apply { writeText("RetroFlix") }
        writeInto(ctx, prefs, dir, probe) != null
    }.getOrDefault(false)

    /** Saves in the background, then shows where the log went. */
    fun saveAndShow(ctx: Context, prefs: Prefs, reason: String, name: String = FILE_NAME) {
        val app = ctx.applicationContext
        Thread {
            val path = save(app, prefs, reason, name)
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                android.widget.Toast.makeText(app, if (path != null) "Log disimpan:\n$path" else "Log tak dapat disimpan",
                    android.widget.Toast.LENGTH_LONG).show()
            }
        }.start()
    }

    /** Blocking: call off the UI thread. Returns the full path the log was saved to, or null. */
    fun save(ctx: Context, prefs: Prefs, reason: String, name: String = FILE_NAME): String? = try {
        val tmp = File(ctx.cacheDir, name).apply { writeText(build(ctx, prefs, reason)) }
        val chosen = prefs.logDir?.let { writeInto(ctx, prefs, File(it), tmp, name) }
        val saved = chosen ?: AUTO.firstNotNullOfOrNull { place ->
            if (place == "game") prefs.romRoot?.let { writeInto(ctx, prefs, File(it), tmp, name) }
            else autoFolder(ctx, prefs, place)?.let { writeInto(ctx, prefs, it, tmp, name) }
        } ?: File(ctx.filesDir, name).also { tmp.copyTo(it, overwrite = true) }.absolutePath
        prefs.lastLogPath = saved
        saved
    } catch (e: Exception) {
        null
    }

    private fun build(ctx: Context, prefs: Prefs, reason: String): String {
        fun logcat(vararg extra: String) = runCatching {
            val p = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-v", "time", "-t", "4000", *extra))
            p.inputStream.bufferedReader().use { it.readText() }.also { p.waitFor() }
        }
        // Ask for the crash buffer too (some TVs leave it out by default); older ones refuse "-b crash".
        val log = logcat("-b", "main", "-b", "system", "-b", "crash").getOrNull()?.takeIf { it.isNotBlank() }
            ?: logcat().getOrElse { "(could not read log: ${it.message})" }
        return buildString {
            appendLine("RetroFlix ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("Time: ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}, ${Build.SUPPORTED_ABIS.joinToString()}")
            appendLine("Reason: $reason")
            val gles = runCatching {
                (ctx.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).deviceConfigurationInfo.reqGlEsVersion
            }.getOrDefault(0)
            appendLine("OpenGL ES: ${gles shr 16}.${gles and 0xFFFF}")
            appendLine("PSP graphics: ${prefs.pspRenderer}, GPU failed before: ${prefs.pspGpuFailed}")
            appendLine("Free space: TV ${ctx.cacheDir.usableSpace / (1024 * 1024)} MB" +
                ctx.getExternalFilesDirs(null).filterNotNull().joinToString("") { ", ${it.absolutePath} ${it.usableSpace / (1024 * 1024)} MB" })
            val ppsspp = File(ctx.filesDir, "system/PPSSPP")
            appendLine("PPSSPP files: ${if (ppsspp.isDirectory) "${ppsspp.walkTopDown().count { it.isFile }} files" else "missing"}")
            com.chombb.retroflix.core.BuiltinCores.init(ctx)
            appendLine("CPU: ${com.chombb.retroflix.core.BuiltinCores.ABI}  (lib dir ${ctx.applicationInfo.nativeLibraryDir})")
            appendLine("Cores: ${File(ctx.filesDir, com.chombb.retroflix.core.BuiltinCores.internalDirName).listFiles()?.joinToString { "${it.name} ${it.length()}" }}")
            appendLine("ROM folder: ${prefs.romRoot}")
            appendLine(com.chombb.retroflix.RetroFlixApp.memoryLine(ctx))
            appendLine("------------------------------------------------------------")
            append(log)
        }
    }
}
