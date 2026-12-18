package com.chombb.retroflix.scrape

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.Process
import com.chombb.retroflix.core.ScrapeJob
import com.chombb.retroflix.core.ScrapeStore
import com.chombb.retroflix.core.SystemEntry
import com.chombb.retroflix.core.ThumbIndex
import com.chombb.retroflix.core.Thumbs
import com.chombb.retroflix.core.TryLaterException
import com.chombb.retroflix.storage.Sinks
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Runs the artwork download in the background: [THREADS] games at once, low priority, and the
 * game the user is looking at first ([prioritize]). Callbacks arrive on the main thread.
 */
object ScrapeRunner {
    interface Listener {
        fun onScrapeProgress(done: Int, total: Int)
        /** A game's pictures are ready (or it was not found). */
        fun onScrapeGameDone(romPath: String)
        fun onScrapeFinished()
    }

    private const val THREADS = 4
    @Volatile private var queue: com.chombb.retroflix.core.ScrapeQueue? = null

    /** Download this game's pictures next (called when it gets focus and has none). */
    fun prioritize(romPath: String) {
        queue?.bump(romPath)
    }

    var listener: Listener? = null
    @Volatile private var running = false
    @Volatile private var cancel = false
    private val main = Handler(Looper.getMainLooper())
    private var store: ScrapeStore? = null

    fun store(ctx: Context): ScrapeStore = store ?: synchronized(this) {
        store ?: ScrapeStore(File(ctx.applicationContext.filesDir, "scrape.txt")).also { it.load(); store = it }
    }

    val isRunning get() = running

    fun start(ctx: Context, systems: List<SystemEntry>, romRoot: String) {
        if (running) {
            cancel = false // resumed before the paused job had stopped: just let it carry on
            return
        }
        if (systems.isEmpty()) return
        val app = ctx.applicationContext
        val st = store(app)
        val tmp = File(app.cacheDir, "scrape")
        running = true
        cancel = false
        // Small-RAM TV (Mi Box 3): one download at a time and only small picture lists.
        val low = com.chombb.retroflix.RetroFlixApp.isLowRam(app)
        val threads = if (low) 1 else THREADS
        val maxIndex = if (low) LOW_RAM_INDEX_BYTES else INDEX_MAX_BYTES
        Thread({
            Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
            var sink: com.chombb.retroflix.core.MediaSink? = null
            try {
                // Where the user wants pictures (own folder / pendrive / TV); see Sinks.forMedia.
                sink = Sinks.forMedia(app, romRoot).sink
                val indexes = java.util.concurrent.ConcurrentHashMap<String, Any>()
                val locks = java.util.concurrent.ConcurrentHashMap<String, Any>()
                SqliteGameDb(app).use { db ->
                    ScrapeJob.run(systems, db, st, File(romRoot), sink, tmp, ::fetch,
                        onProgress = { done, total -> main.post { listener?.onScrapeProgress(done, total) } },
                        cancelled = { cancel },
                        threads = threads,
                        onQueue = { queue = it },
                        onGameDone = { path -> main.post { listener?.onScrapeGameDone(path) } },
                        // One lock per system: a big list being fetched for one system never holds up the others.
                        index = { sys ->
                            synchronized(locks.getOrPut(sys) { Any() }) {
                                indexes.getOrPut(sys) { loadIndex(app, sys, maxIndex) ?: NO_INDEX } as? ThumbIndex
                            }
                        })
                }
            } catch (e: Throwable) {
                // Never crash the app because of artwork (not even when memory runs out).
            } finally {
                // Tell the user once per job when pictures went to the TV, or couldn't be saved.
                sink?.let(Sinks::describe)?.takeIf { it != lastNote }?.let { note ->
                    lastNote = note
                    main.post { android.widget.Toast.makeText(app, note, android.widget.Toast.LENGTH_LONG).show() }
                }
                queue = null
                running = false
                main.post { listener?.onScrapeFinished() }
            }
        }, "retroflix-scraper").start()
    }

    /** Last storage message shown, so the same one doesn't pop up after every job. */
    @Volatile private var lastNote: String? = null

    /** Pauses (e.g. while a game is running); the next start() continues where it stopped. */
    fun stop() { cancel = true }

    /** Picture lists are cached this long: libretro adds pictures, but not every day. */
    private const val INDEX_MAX_AGE_MS = 14L * 24 * 60 * 60 * 1000
    /**
     * Bigger lists (arcade sets: tens of thousands of pictures) are not used: too slow and too much
     * memory for a small TV box. Their pictures are found by name, as before.
     */
    private const val INDEX_MAX_BYTES = 6L * 1024 * 1024
    private const val LOW_RAM_INDEX_BYTES = 1536L * 1024
    private val NO_INDEX = Any()

    /**
     * The list of every picture libretro has for [systemId], from GitHub (cached in the app).
     * null when it can't be had (no internet, GitHub's hourly limit): names are then guessed.
     */
    private fun loadIndex(ctx: Context, systemId: String, maxBytes: Long): ThumbIndex? {
        val url = Thumbs.indexUrl(systemId) ?: return null
        val file = File(ctx.filesDir, "thumbs/$systemId.txt")
        val cached = file.takeIf { it.isFile && it.length() <= maxBytes }?.let { f -> runCatching { ThumbIndex.decode(f.readText()) }.getOrNull() }
        if (cached != null && System.currentTimeMillis() - file.lastModified() < INDEX_MAX_AGE_MS) return ThumbIndex(cached)
        val tooBig = File(ctx.filesDir, "thumbs/$systemId.toobig")
        if (cached == null && tooBig.isFile && System.currentTimeMillis() - tooBig.lastModified() < INDEX_MAX_AGE_MS) return null
        val fresh = runCatching {
            val c = URL(url).openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 10_000
                c.readTimeout = 60_000
                c.setRequestProperty("User-Agent", "RetroFlix")
                c.setRequestProperty("Accept", "application/vnd.github+json")
                if (c.responseCode != 200) null
                else if (c.contentLength > maxBytes) { tooBig.parentFile?.mkdirs(); tooBig.writeText("1"); null }
                else readLimited(c.inputStream, maxBytes)?.let(ThumbIndex::parseGitTree)
                    ?: run { tooBig.parentFile?.mkdirs(); tooBig.writeText("1"); null }
            } finally {
                c.disconnect()
            }
        }.getOrNull()?.takeIf { m -> m.values.any { it.isNotEmpty() } }
        if (fresh != null) {
            runCatching {
                file.parentFile?.mkdirs()
                val tmp = File(file.path + ".tmp")
                tmp.writeText(ThumbIndex.encode(fresh))
                file.delete(); tmp.renameTo(file)
            }
            return ThumbIndex(fresh)
        }
        return cached?.let(::ThumbIndex) // old list is better than none
    }

    /** The whole text, or null when it is longer than [maxBytes]. */
    private fun readLimited(input: java.io.InputStream, maxBytes: Long): String? = input.use { s ->
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        while (true) {
            val n = s.read(buf)
            if (n < 0) break
            out.write(buf, 0, n)
            if (out.size() > maxBytes) return null
        }
        out.toString("UTF-8")
    }

    /**
     * Downloads [url] into [dest]. false = not found; IOException = offline (stops the job);
     * TryLaterException = the server is busy or refusing for now (only this game waits).
     */
    private fun fetch(url: String, dest: File): Boolean {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 20_000
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", "RetroFlix")
            val code = c.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND || code == 410) return false
            if (code !in 200..299) throw TryLaterException("HTTP $code")
            c.inputStream.use { input -> dest.outputStream().use { input.copyTo(it) } }
            return true
        } finally {
            c.disconnect()
        }
    }
}
