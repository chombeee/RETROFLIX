package com.chombb.retroflix.core

import java.io.File

/**
 * Scans `<root>/<system>/` folders and merges each folder's gamelist.xml. Folder names may be
 * Batocera ids ("psx") or everyday names ("PLAY STATION"); several folders for one system are merged.
 */
object RomScanner {
    private val skipDirs = setOf("media", "images", "videos", "manuals", "downloaded_images", "downloaded_videos")
    private const val MAX_DEPTH = 2
    /** Files that are never ROMs nor folders worth opening: no need to ask the drive what they are. */
    private val plainFiles = setOf("xml", "txt", "nfo", "pdf", "png", "jpg", "jpeg", "webp", "gif", "bmp", "mp4", "mkv",
        "avi", "webm", "mp3", "ogg", "srm", "sav", "state", "bak", "part", "db", "ini", "cfg", "json", "html", "md", "log", "dat")

    /** [mediaRoots]: other folders holding `<system folder>/media/…` pictures (see Settings → Gambar). */
    /** [onSystem] (system id, number, total) is called before each system folder is read: for a progress line. */
    fun scan(root: File, mediaRoots: List<File> = emptyList(),
             onSystem: (String, Int, Int) -> Unit = { _, _, _ -> }): List<SystemEntry> {
        if (!root.isDirectory) return emptyList()
        val top = root.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") } ?: return emptyList()
        // A folder inside a system folder that is named after ANOTHER system ("PLAY STATION/PSP")
        // is that other system, not part of its parent.
        val folders = HashMap<String, MutableList<File>>()
        for (d in top) {
            val id = FolderNames.systemIdFor(d.name) ?: continue
            folders.getOrPut(id) { ArrayList() } += d
            d.listFiles()?.forEach { sub ->
                // Name first, then ask the drive: isDirectory on every ROM file is slow on USB drives.
                val subId = if (!sub.name.startsWith(".")) FolderNames.systemIdFor(sub.name)?.takeIf { sub.isDirectory } else null
                if (subId != null && subId != id) folders.getOrPut(subId) { ArrayList() } += sub
            }
        }
        val total = Systems.all.count { folders[it.id] != null }
        var n = 0
        val bySystem = LinkedHashMap<String, MutableList<Game>>()
        for (sys in Systems.all) {
            val dirs = folders[sys.id] ?: continue
            onSystem(sys.id, ++n, total)
            for (game in dirs.sortedBy { it.name }.flatMap { scanSystem(it, sys, mediaRoots) }) {
                // PSP and PS1 share .iso/.pbp/.chd: a disc in the wrong folder goes to its real system.
                val real = DiscType.systemFor(sys.id, File(game.romPath)) ?: sys.id
                bySystem.getOrPut(real) { ArrayList() } += game
            }
        }
        return Systems.all.mapNotNull { sys ->
            val games = bySystem[sys.id]?.distinctBy { it.romPath }
                ?.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
            if (games.isNullOrEmpty()) null else SystemEntry(sys.id, games)
        }
    }

    fun scanSystem(dir: File, sys: SystemDef, mediaRoots: List<File> = emptyList()): List<Game> {
        val meta = GamelistParser.parse(File(dir, "gamelist.xml"), dir)
        // Artwork already next to the ROMs (no download needed), then in the picture folders.
        val found = MediaFinder.merge(listOf(MediaFinder.index(dir)) + mediaRoots.map { MediaFinder.index(File(it, dir.name)) })
        val roms = ArrayList<File>()
        collect(dir, sys.extensions, 0, roms, FolderNames.systemIdFor(dir.name) ?: sys.id)
        // Resolve the folder's real path once, not once per ROM: that call is very slow on USB
        // drives (NTFS on Mi Box 3 took over 20 s for one system).
        val base = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
        return roms.map { f ->
            val key = File(base, f.path.removePrefix(dir.path).trimStart('/')).path
            MediaFinder.fill(meta[key] ?: Game(romPath = key, name = f.nameWithoutExtension), found)
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name })
    }

    private fun collect(dir: File, exts: Set<String>, depth: Int, out: MutableList<File>, sysId: String? = null) {
        val children = dir.listFiles() ?: return
        for (f in children) {
            if (f.name.startsWith(".")) continue
            // A ROM is recognised by its name alone; only other names cost a call to the drive
            // (isDirectory), which is slow on USB drives (NTFS on Mi Box 3).
            val ext = f.extension.lowercase()
            if (ext in exts) {
                out += f
            } else if (ext !in plainFiles && f.isDirectory) {
                // A sub folder named after another system is scanned as that system (see scan).
                val other = if (depth == 0) FolderNames.systemIdFor(f.name)?.takeIf { it != sysId } else null
                if (other == null && depth < MAX_DEPTH && f.name.lowercase() !in skipDirs) collect(f, exts, depth + 1, out, sysId)
            }
        }
    }
}
