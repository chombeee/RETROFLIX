package com.chombb.retroflix

import android.app.Application
import android.content.Context
import android.os.Build
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Catches any crash (main screen, Settings or a game) and writes its full error into a small file
 * before Android closes the app. On the next start, MainActivity turns it into retroflix_log.txt on
 * the pendrive and says where it is, so a crash can be checked without ADB.
 * Runs in both processes (the main one and ":game").
 */
class RetroFlixApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Main process only, before this run writes its own note: what the previous run left
        // behind. Reading it later (on every resume) found this run's own fresh note and reported
        // a "silent death" that never happened.
        if (!isGameProcess()) {
            val mine = File(filesDir, "flags/alive_main.txt")
            startupDeath = mine.takeIf { it.isFile }?.let { f -> runCatching { f.readText() }.getOrNull().also { f.delete() } }
        }
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching { write(this, thread, error) }
            if (previous != null) previous.uncaughtException(thread, error)
            else { android.os.Process.killProcess(android.os.Process.myPid()); System.exit(10) }
        }
        // While a screen is open, note which one and how much RAM is left (every few seconds).
        // If Android kills the app with no error (RAM full), the next start can say so.
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityResumed(a: android.app.Activity) { foreground = a.javaClass.simpleName; beat() }
            override fun onActivityPaused(a: android.app.Activity) {
                foreground = null
                handler.removeCallbacks(heartbeat)
                writer.execute { runCatching { stepFile(this@RetroFlixApp).delete() } }
            }
            override fun onActivityCreated(a: android.app.Activity, b: android.os.Bundle?) {}
            override fun onActivityStarted(a: android.app.Activity) {}
            override fun onActivityStopped(a: android.app.Activity) {}
            override fun onActivitySaveInstanceState(a: android.app.Activity, b: android.os.Bundle) {}
            override fun onActivityDestroyed(a: android.app.Activity) {}
        })
    }

    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    @Volatile private var foreground: String? = null
    private val heartbeat = Runnable { beat() }
    /** One background thread for the note, so a late write can never land after the screen closed. */
    private val writer = java.util.concurrent.Executors.newSingleThreadExecutor()

    private fun beat() {
        val screen = foreground ?: return
        val line = "${SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())} $screen · ${memoryLine(this)}" +
            (lastTrim?.let { " · Android minta kurangkan memori (tahap $it)" } ?: "")
        writer.execute { if (foreground != null) runCatching { stepFile(this).apply { parentFile?.mkdirs() }.writeText(line) } }
        handler.removeCallbacks(heartbeat)
        handler.postDelayed(heartbeat, BEAT_MS)
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level < android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) { lastTrim = level; beat() }
    }

    companion object {
        private const val BEAT_MS = 3000L
        @Volatile private var lastTrim: Int? = null
        private fun file(ctx: Context) = File(ctx.filesDir, "flags/last_crash.txt")

        /** One file per process (main / game), so the two never overwrite each other. */
        private fun stepFile(ctx: Context): File {
            val proc = runCatching { File("/proc/self/cmdline").readText().trim('\u0000', ' ') }.getOrDefault("")
            return File(ctx.filesDir, "flags/alive_${if (proc.endsWith(":game")) "game" else "main"}.txt")
        }

        @Volatile private var startupDeath: String? = null

        private fun isGameProcess(): Boolean =
            runCatching { File("/proc/self/cmdline").readText().trim('\u0000', ' ').endsWith(":game") }.getOrDefault(false)

        /**
         * A note left by a screen that vanished without any error: Android killed it (almost always
         * because the TV ran out of RAM). The main screen's note is only taken from the previous run
         * (read at start-up); the game's note is only there if the game process died while playing,
         * because a game that closes normally removes it (see [gameClosed]).
         */
        fun takeSilentDeath(ctx: Context): String? {
            val game = File(ctx.filesDir, "flags/alive_game.txt")
            val gameText = game.takeIf { it.isFile }?.let { f -> runCatching { f.readText() }.getOrNull().also { f.delete() } }
            val text = listOfNotNull(startupDeath, gameText)
            startupDeath = null
            return text.takeIf { it.isNotEmpty() }?.joinToString("\n")
        }

        /** Called by the game right before it ends its own process: it closed normally. */
        fun gameClosed(ctx: Context) {
            runCatching { File(ctx.filesDir, "flags/alive_game.txt").delete() }
        }

        /** Free RAM and what this process uses, for logs. */
        fun memoryLine(ctx: Context): String = runCatching {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
            val mi = android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
            val rt = Runtime.getRuntime()
            "RAM bebas ${mi.availMem shr 20}/${mi.totalMem shr 20} MB${if (mi.lowMemory) " (RENDAH)" else ""}, " +
                "app Java ${(rt.totalMemory() - rt.freeMemory()) shr 20} MB, native ${android.os.Debug.getNativeHeapAllocatedSize() shr 20} MB"
        }.getOrDefault("RAM: ?")

        /** TVs with little RAM (Mi Box 3: 2 GB): download and keep less in memory at once. */
        fun isLowRam(ctx: Context): Boolean = lowRam ?: runCatching {
            val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
            val mi = android.app.ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
            am.isLowRamDevice || mi.totalMem in 1 until 3L * 1024 * 1024 * 1024 || am.memoryClass <= 192
        }.getOrDefault(true).also { lowRam = it }
        @Volatile private var lowRam: Boolean? = null

        private fun write(ctx: Context, thread: Thread, error: Throwable) {
            val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
            val text = buildString {
                appendLine("CRASH ${SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())}")
                appendLine("RetroFlix ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}), " +
                    "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
                appendLine("Thread: ${thread.name}")
                append(trace.take(MAX_CHARS))
            }
            val f = file(ctx)
            f.parentFile?.mkdirs()
            val tmp = File(f.path + ".tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }

        /** The error of the last crash (and forgets it), or null if the app did not crash. */
        fun takeLastCrash(ctx: Context): String? {
            val f = file(ctx)
            if (!f.isFile) return null
            val text = runCatching { f.readText() }.getOrNull()
            f.delete()
            return text?.takeIf { it.isNotBlank() }
        }

        private const val MAX_CHARS = 12_000
    }
}
