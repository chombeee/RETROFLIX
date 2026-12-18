package com.chombb.retroflix.core

import java.io.File
import java.io.IOException
import java.net.URLEncoder
import java.util.zip.CRC32
import java.util.zip.ZipFile

/** Name normalisation shared with tools/build_gamedb.py (keep both in sync; see ScrapeCoreTest). */
object NameNorm {
    private val EXT = Regex("\\.[A-Za-z0-9]{1,4}$")
    private val TAGS = Regex("\\([^)]*\\)|\\[[^\\]]*\\]")
    private val NON_ALNUM = Regex("[^a-z0-9]+")
    private val SPACES = Regex("\\s+")

    fun normalize(s: String): String =
        NON_ALNUM.replace(TAGS.replace(EXT.replace(s, ""), " ").lowercase().replace("&", " and "), "")

    /** "Super Mario World (USA) [!]" -> "Super Mario World" */
    fun displayName(s: String): String = SPACES.replace(TAGS.replace(s, " "), " ").trim()
}

data class DbGame(val name: String, val developer: String?)

/** Lookup into the bundled libretro game database. [systems] are libretro-db system codes. */
interface GameDb {
    fun byCrc(systems: List<String>, crc: String): DbGame?
    fun byRom(systems: List<String>, fileName: String): DbGame?
    fun byNorm(systems: List<String>, norm: String): DbGame?
    /** Best game whose normalised name starts with [prefix] ("pokemonfirered" -> "...fireredversion"). */
    fun byNormPrefix(systems: List<String>, prefix: String): DbGame?
}

/** Maps our system ids to libretro-db codes and libretro thumbnail folders. */
object Thumbs {
    const val SNAP = "Named_Snaps"
    const val TITLE = "Named_Titles"
    const val BOXART = "Named_Boxarts"
    private const val BASE = "https://thumbnails.libretro.com/"
    /** The same pictures, kept on GitHub (thumbnails.libretro.com is often down or empty). */
    private const val GITHUB = "https://raw.githubusercontent.com/libretro-thumbnails/"
    private const val GITHUB_API = "https://api.github.com/repos/libretro-thumbnails/"
    private val UNSAFE = Regex("[&*/:`<>?\\\\|\"]")

    private val fbneo = "FBNeo - Arcade Games"
    private val folders = mapOf(
        "nes" to "Nintendo - Nintendo Entertainment System",
        "snes" to "Nintendo - Super Nintendo Entertainment System",
        "n64" to "Nintendo - Nintendo 64",
        "gb" to "Nintendo - Game Boy",
        "gbc" to "Nintendo - Game Boy Color",
        "gba" to "Nintendo - Game Boy Advance",
        "nds" to "Nintendo - Nintendo DS",
        "megadrive" to "Sega - Mega Drive - Genesis",
        "genesis" to "Sega - Mega Drive - Genesis",
        "mastersystem" to "Sega - Master System - Mark III",
        "gamegear" to "Sega - Game Gear",
        "segacd" to "Sega - Mega-CD - Sega CD",
        "psx" to "Sony - PlayStation",
        "psp" to "Sony - PlayStation Portable",
        "pcengine" to "NEC - PC Engine - TurboGrafx 16",
        "neogeo" to fbneo, "fbneo" to fbneo, "arcade" to fbneo,
        "cps" to fbneo, "cps1" to fbneo, "cps2" to fbneo, "cps3" to fbneo,
        "mame" to "MAME",
        "ngp" to "SNK - Neo Geo Pocket",
        "ngpc" to "SNK - Neo Geo Pocket Color",
        "wonderswan" to "Bandai - WonderSwan",
        "wonderswancolor" to "Bandai - WonderSwan Color",
        "atari2600" to "Atari - 2600",
        "atari7800" to "Atari - 7800",
        "lynx" to "Atari - Lynx",
        // No game database for these: pictures are found by the ROM's own (Redump / No-Intro) file name.
        "dreamcast" to "Sega - Dreamcast",
        "saturn" to "Sega - Saturn",
        "sega32x" to "Sega - 32X",
        "pcenginecd" to "NEC - PC Engine CD - TurboGrafx-CD",
        "sg1000" to "Sega - SG-1000",
        "msx1" to "Microsoft - MSX",
        "c64" to "Commodore - 64",
        "virtualboy" to "Nintendo - Virtual Boy",
    )

    private val dbCodes = mapOf(
        "nes" to listOf("nes"), "snes" to listOf("snes"), "n64" to listOf("n64"), "gb" to listOf("gb"),
        "gbc" to listOf("gbc"), "gba" to listOf("gba"), "nds" to listOf("nds"),
        "megadrive" to listOf("md"), "genesis" to listOf("md"), "mastersystem" to listOf("sms"),
        "gamegear" to listOf("gg"), "segacd" to listOf("scd"), "psx" to listOf("psx"), "psp" to listOf("psp"),
        "pcengine" to listOf("pce"), "neogeo" to listOf("fbneo"), "fbneo" to listOf("fbneo"),
        "arcade" to listOf("fbneo", "mame2003plus"), "mame" to listOf("mame2003plus"),
        "cps" to listOf("fbneo"), "cps1" to listOf("fbneo"), "cps2" to listOf("fbneo"), "cps3" to listOf("fbneo"),
        "ngp" to listOf("ngp"), "ngpc" to listOf("ngc"), "wonderswan" to listOf("ws"),
        "wonderswancolor" to listOf("wsc"), "atari2600" to listOf("atari2600"),
        "atari7800" to listOf("atari7800"), "lynx" to listOf("lynx"),
    )
    private val arcade = setOf("neogeo", "fbneo", "arcade", "mame", "cps", "cps1", "cps2", "cps3")

    fun dbSystems(systemId: String): List<String> = dbCodes[systemId].orEmpty()
    fun hasThumbnails(systemId: String) = systemId in folders

    private val TAG = Regex("\\s*\\([^)]*\\)")

    /**
     * Picture names to try, best first: the database name, the ROM's own file name (Redump and
     * No-Intro names are what libretro's pictures use), then the name with only its first tag
     * ("Tekken 6 (USA) (En,Fr,De)" -> "Tekken 6 (USA)") and with no tags at all.
     */
    fun candidateNames(dbName: String?, romStem: String): List<String> {
        val out = LinkedHashSet<String>()
        for (n in listOfNotNull(dbName, romStem)) {
            out += n
            val first = TAG.find(n)
            if (first != null) {
                out += n.substring(0, first.range.last + 1).trim()
                out += n.substring(0, first.range.first).trim()
            }
        }
        return out.filter { it.isNotBlank() }
    }
    fun isArcade(systemId: String) = systemId in arcade

    fun url(systemId: String, gameName: String, kind: String): String? {
        val folder = folders[systemId] ?: return null
        val file = UNSAFE.replace(gameName, "_") + ".png"
        return BASE + enc(folder) + "/" + kind + "/" + enc(file)
    }

    /** GitHub repo holding [systemId]'s pictures: "Sony - PlayStation" -> "Sony_-_PlayStation". */
    fun repo(systemId: String): String? = folders[systemId]?.replace(' ', '_')

    fun githubUrl(systemId: String, gameName: String, kind: String): String? {
        val repo = repo(systemId) ?: return null
        return GITHUB + enc(repo) + "/master/" + kind + "/" + enc(UNSAFE.replace(gameName, "_") + ".png")
    }

    /** Where to download a picture from, best first. */
    fun urls(systemId: String, gameName: String, kind: String): List<String> =
        listOfNotNull(githubUrl(systemId, gameName, kind), url(systemId, gameName, kind))

    /** GitHub's list of every picture of [systemId] (read into a [ThumbIndex]). */
    fun indexUrl(systemId: String): String? = repo(systemId)?.let { GITHUB_API + enc(it) + "/git/trees/master?recursive=1" }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8").replace("+", "%20")
}

object RomId {
    /** Files larger than this (CD images) are matched by name only, to keep the TV box fast. */
    private const val MAX_HASH_BYTES = 64L * 1024 * 1024

    /** CRC32 of the ROM (of the first entry for .zip), upper-case hex; null if unknown or too big. */
    fun crc32(file: File): String? = try {
        when {
            !file.isFile -> null
            file.extension.equals("zip", true) -> ZipFile(file).use { z ->
                z.entries().asSequence().firstOrNull { !it.isDirectory }?.crc?.takeIf { it >= 0 }?.let(::hex)
            }
            file.extension.equals("7z", true) || file.length() > MAX_HASH_BYTES -> null
            else -> {
                val crc = CRC32()
                file.inputStream().use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) { val n = input.read(buf); if (n < 0) break; crc.update(buf, 0, n) }
                }
                hex(crc.value)
            }
        }
    } catch (e: Exception) {
        null
    }

    private fun hex(v: Long) = String.format("%08X", v)
}

object Matcher {
    private const val MIN_PREFIX = 6

    /** Finds the game in the database: by CRC, then by exact ROM file name, then by normalised name. */
    fun match(systemId: String, rom: File, db: GameDb): DbGame? {
        val systems = Thumbs.dbSystems(systemId)
        if (systems.isEmpty()) return null
        if (!Thumbs.isArcade(systemId)) {
            RomId.crc32(rom)?.let { crc -> db.byCrc(systems, crc)?.let { return it } }
        }
        db.byRom(systems, rom.name.lowercase())?.let { return it }
        val norm = NameNorm.normalize(rom.nameWithoutExtension)
        if (norm.isEmpty()) return null
        db.byNorm(systems, norm)?.let { return it }
        return if (norm.length >= MIN_PREFIX) db.byNormPrefix(systems, norm) else null
    }
}

/** What we found for each ROM (by canonical path). Tab-separated text file; thread-safe. */
class ScrapeStore(private val file: File) {
    /** [found] = the game was identified; [image] may still be null if no picture exists. */
    data class Entry(
        val found: Boolean, val name: String?, val developer: String?, val image: String?,
        val title: String? = null,
        /** The title screen was looked for (found or not), so don't ask the server again. */
        val titleChecked: Boolean = false,
        /** Matching rules version this entry was made with; older misses are tried once more. */
        val pass: Int = 1,
    )

    private val map = LinkedHashMap<String, Entry>()

    @Synchronized fun load() {
        map.clear()
        runCatching {
            if (!file.isFile) return
            file.forEachLine { line ->
                val p = line.split('\t')
                // 5 fields = written by v0.5 (no title screen yet), 7 fields = v0.6+, 8 = v0.7.1+
                if (p.size == 5 || p.size == 7 || p.size == 8) map[p[0]] = Entry(p[1] == "1", p[2].ifEmpty { null }, p[3].ifEmpty { null },
                    p[4].ifEmpty { null }, p.getOrNull(5)?.ifEmpty { null }, p.getOrNull(6) == "1",
                    p.getOrNull(7)?.toIntOrNull() ?: 1)
            }
        }
    }

    @Synchronized fun save() {
        runCatching {
            file.parentFile?.mkdirs()
            val tmp = File(file.path + ".tmp")
            tmp.bufferedWriter().use { w ->
                for ((k, e) in map) {
                    w.write(listOf(k, if (e.found) "1" else "0", e.name ?: "", e.developer ?: "", e.image ?: "",
                        e.title ?: "", if (e.titleChecked) "1" else "0", e.pass.toString())
                        .joinToString("\t") { it.replace('\t', ' ').replace('\n', ' ') })
                    w.write("\n")
                }
            }
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
        }
    }

    @Synchronized fun has(path: String) = map.containsKey(path)
    @Synchronized fun get(path: String) = map[path]
    @Synchronized fun put(path: String, e: Entry) { map[path] = e }
    @Synchronized fun snapshot(): Map<String, Entry> = HashMap(map)

    /** Forget games that weren't identified or got no picture, so they are tried again. */
    @Synchronized fun removeMisses() { map.values.removeAll { !it.found || (it.image == null && it.title == null) } }
}

/** Merges scraped data into the scanned library. Data from gamelist.xml always wins. */
object Overlay {
    fun apply(systems: List<SystemEntry>, scraped: Map<String, ScrapeStore.Entry>): List<SystemEntry> {
        if (scraped.isEmpty()) return systems
        return systems.map { s ->
            s.copy(games = s.games.map { g ->
                val e = scraped[g.romPath]
                if (e == null || !e.found) g else g.copy(
                    name = if (e.name != null && g.name == File(g.romPath).nameWithoutExtension) e.name else g.name,
                    developer = g.developer.ifBlank { e.developer ?: "" },
                    image = if (g.fanart == null && g.image == null) e.image else g.image,
                    title = g.title ?: e.title,
                )
            }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }))
        }
    }
}

/** Games waiting for artwork. The game the user is looking at can jump to the front ([bump]). */
class ScrapeQueue(items: List<Pair<String, Game>>) {
    private val deque = ArrayDeque(items)
    val total = items.size

    @Synchronized fun next(): Pair<String, Game>? = deque.removeFirstOrNull()

    /** Moves the game with [romPath] to the front. @return false if it isn't waiting. */
    @Synchronized fun bump(romPath: String): Boolean {
        val i = deque.indexOfFirst { it.second.romPath == romPath }
        if (i < 0) return false
        if (i > 0) deque.addFirst(deque.removeAt(i))
        return true
    }
}

object ScrapeJob {
    /** Downloads failing one after another before the job decides the TV is offline. */
    const val OFFLINE_AFTER_FAILS = 5

    /** Bump when matching gets better, so games that got no picture before are tried once more. */
    const val PASS = 3 // v0.8: pictures from GitHub + names matched loosely

    /** Write gamelist.xml every this many identified games, so progress survives a power cut. */
    private const val GAMELIST_EVERY = 25

    /**
     * Identifies and downloads pictures for every game that has none and wasn't tried before.
     * Pictures go to `<system>/media/images|titles/<rom>.png` through [sink] (the pendrive when possible),
     * and, when the sink is the ROM folder itself, the system's gamelist.xml is updated too.
     * [threads] games are processed at once. [onQueue] hands out the queue so the focused game can be
     * bumped to the front; [onGameDone] reports each finished game.
     * [fetch] downloads url into the file and returns false for "not found"; an IOException means
     * "offline" and stops the job without recording anything, so it is retried next time; a
     * [TryLaterException] (server busy) skips just that game for now; a [SaveFailedException]
     * (picture can't be saved anywhere) stops the job like being offline.
     * [index] gives the list of pictures that exist for a system, when known: names then match
     * loosely (tags, "The", punctuation) and no request is wasted on pictures that don't exist.
     */
    fun run(
        systems: List<SystemEntry>,
        db: GameDb,
        store: ScrapeStore,
        romRoot: File,
        sink: MediaSink,
        tmpDir: File,
        fetch: (String, File) -> Boolean,
        onProgress: (done: Int, total: Int) -> Unit,
        cancelled: () -> Boolean,
        threads: Int = 1,
        onQueue: (ScrapeQueue) -> Unit = {},
        onGameDone: (romPath: String) -> Unit = {},
        index: (systemId: String) -> ThumbIndex? = { null },
    ) {
        // 1) games with no picture that were never tried; 2) games identified by an older version
        //    that still lack a title screen for the preview slideshow.
        val todo = systems.flatMap { s ->
            s.games.filter { g ->
                val e = store.get(g.romPath)
                val noPicture = g.fanart == null && g.image == null
                (e == null && noPicture) ||
                    (e != null && e.found && !e.titleChecked && g.title == null) ||
                    (e != null && e.pass < PASS && noPicture && e.image == null && g.title == null && e.title == null)
            }.map { s.id to it }
        }
        if (todo.isEmpty()) return
        val queue = ScrapeQueue(todo)
        onQueue(queue)
        val lock = Any()
        val pending = LinkedHashMap<String, MutableList<GamelistWriter.Entry>>() // system folder -> new entries
        var sinceWrite = 0
        val done = java.util.concurrent.atomic.AtomicInteger()
        val offline = java.util.concurrent.atomic.AtomicBoolean(false)
        tmpDir.mkdirs()

        fun process(sys: String, game: Game, part: File) {
            val old = store.get(game.romPath)
            val stem = File(game.romPath).nameWithoutExtension
            // Not in the database (or no database for this system): the file name itself may still
            // be a Redump / No-Intro name that libretro has pictures for. Arcade sets use short names.
            val dbHit = Matcher.match(sys, File(game.romPath), db)
            val hit = dbHit
                ?: if (!Thumbs.isArcade(sys) && Thumbs.hasThumbnails(sys)) DbGame(stem, null) else null
            val miss = { store.put(game.romPath, old?.copy(titleChecked = true, pass = PASS) ?: ScrapeStore.Entry(false, null, null, null, pass = PASS)) }
            if (hit == null) return miss()
            val folder = systemFolder(romRoot, game.romPath) ?: sys
            val name = NameNorm.displayName(hit.name)
            // Gameplay picture only if we don't have one yet; title screen always (for the slideshow).
            val idx = index(sys)?.takeIf { !it.isEmpty }
            val image = old?.image ?: if (game.image == null && game.fanart == null) {
                fetchFirst(sys, hit, stem, listOf(Thumbs.SNAP, Thumbs.BOXART), "$folder/media/images/$stem.png", sink, part, fetch, idx)
            } else null
            var title = fetchFirst(sys, hit, stem, listOf(Thumbs.TITLE), "$folder/media/titles/$stem.png", sink, part, fetch, idx)
            // A guess from the file name that found no picture at all is still a miss.
            if (dbHit == null && image == null && title == null) return miss()
            // No gameplay picture at all: use the title screen as the background instead.
            val bg = image ?: if (game.image == null && game.fanart == null) title.also { title = null } else null
            store.put(game.romPath, ScrapeStore.Entry(true, old?.name ?: name, old?.developer ?: hit.developer, bg, title, titleChecked = true, pass = PASS))
            synchronized(lock) {
                pending.getOrPut(folder) { ArrayList() } += GamelistWriter.Entry(game.romPath, name, hit.developer, bg, title)
                if (++sinceWrite >= GAMELIST_EVERY) { writeGamelists(romRoot, sink, pending); sinceWrite = 0 }
            }
        }

        // A slow TV connection drops a download now and then: only several failures in a row mean
        // "offline". Stopping on the first one restarted the whole job (and its counter) again and again.
        val failsInRow = java.util.concurrent.atomic.AtomicInteger()

        fun worker(id: Int) {
            val part = File(tmpDir, "download-$id.part")
            while (!cancelled() && !offline.get()) {
                val (sys, game) = queue.next() ?: break
                try {
                    process(sys, game, part)
                } catch (e: TryLaterException) {
                    continue // not recorded: tried again next time
                } catch (e: SaveFailedException) {
                    offline.set(true) // nowhere to save pictures: downloading more would waste them
                    break
                } catch (e: IOException) {
                    // not recorded: tried again next time
                    if (failsInRow.incrementAndGet() >= OFFLINE_AFTER_FAILS) { offline.set(true); break }
                    runCatching { Thread.sleep(2_000) }
                    continue
                } catch (e: Exception) {
                    continue // one odd file must not stop the others
                }
                failsInRow.set(0)
                val n = done.incrementAndGet()
                if (n % 10 == 0) store.save()
                onProgress(n, queue.total)
                onGameDone(game.romPath)
            }
            part.delete()
        }

        try {
            if (threads <= 1) {
                worker(0)
            } else {
                // Low priority so the UI (and any game) always comes first.
                val n = java.util.concurrent.atomic.AtomicInteger()
                val pool = java.util.concurrent.Executors.newFixedThreadPool(threads) { r ->
                    Thread(r, "retroflix-scrape-${n.incrementAndGet()}").apply { priority = Thread.MIN_PRIORITY; isDaemon = true }
                }
                try {
                    (0 until threads).map { id -> pool.submit { worker(id) } }.forEach { runCatching { it.get() } }
                } finally {
                    pool.shutdownNow()
                }
            }
        } finally {
            store.save()
            synchronized(lock) { writeGamelists(romRoot, sink, pending) }
        }
    }

    /** First path segment under the ROM root = the real system folder name (keeps its case, e.g. "SNES"). */
    fun systemFolder(romRoot: File, romPath: String): String? {
        val root = runCatching { romRoot.canonicalPath }.getOrDefault(romRoot.absolutePath)
        if (!romPath.startsWith("$root/")) return null
        return romPath.removePrefix("$root/").substringBefore('/')
    }

    private fun writeGamelists(romRoot: File, sink: MediaSink, pending: MutableMap<String, MutableList<GamelistWriter.Entry>>) {
        if (!sink.inRomFolder || pending.isEmpty()) { pending.clear(); return }
        for ((folder, entries) in pending) {
            if (entries.isEmpty()) continue
            val dir = File(romRoot, folder)
            val current = File(dir, "gamelist.xml")
            val backup = File(dir, "gamelist.xml.bak")
            val existing = if (current.isFile) runCatching { current.readText() }.getOrNull() ?: continue else null
            // Never replace a gamelist we can't read (pendrive hiccup, broken XML): the user's own
            // Skraper data matters more than our additions. Pictures are still found next to the ROMs.
            val merged = runCatching { GamelistWriter.merge(existing, dir, entries) }.getOrNull() ?: continue
            // Keep the user's original once, before RetroFlix first changes it.
            if (existing != null && !backup.exists()) sink.save("$folder/gamelist.xml.bak", current)
            sink.writeText("$folder/gamelist.xml", merged)
        }
        pending.clear()
    }

    /**
     * Tries each thumbnail kind and each candidate name in order; saves the first one found to [rel].
     * With an [idx], only the picture it names is downloaded (one request instead of many guesses).
     */
    private fun fetchFirst(sys: String, hit: DbGame, stem: String, kinds: List<String>, rel: String, sink: MediaSink, part: File,
                           fetch: (String, File) -> Boolean, idx: ThumbIndex?): String? {
        val names = if (Thumbs.isArcade(sys)) listOf(hit.name) else Thumbs.candidateNames(hit.name, stem)
        for (kind in kinds) {
            val tries = if (idx != null) {
                val best = idx.best(kind, names, stem) ?: continue
                listOfNotNull(Thumbs.githubUrl(sys, best, kind))
            } else {
                names.flatMap { Thumbs.urls(sys, it, kind) }
            }
            for (url in tries) {
                part.delete()
                if (fetch(url, part) && part.length() > 0) {
                    val saved = sink.save(rel, part)
                    part.delete()
                    // Found but not writable anywhere (pendrive read-only and TV full): not a miss,
                    // but stop the whole job now. Going on would download every picture only to
                    // throw it away, and start over each time the game list is opened.
                    return saved ?: throw SaveFailedException("cannot save $rel")
                }
            }
        }
        part.delete()
        return null
    }
}
