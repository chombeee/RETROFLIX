package com.chombb.retroflix.core

import java.io.File

/**
 * Finds ROM folders on the drives: folders holding system folders ("snes", "PLAY STATION"…)
 * that have something in them. Used by the file browser's "Cari folder ROM automatik".
 */
object RomFolderFinder {
    data class Hit(val dir: File, val systems: List<String>)

    private val SKIP = setOf("android", "lost.dir", "dcim", "music", "movies", "pictures", "alarms", "ringtones",
        "notifications", "podcasts", "audiobooks", "recordings", "media", "images", "videos")

    /** System ids of the non-empty system folders directly inside [dir]. */
    fun systemsIn(dir: File): List<String> =
        dir.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") && (it.list()?.isNotEmpty() == true) }
            ?.mapNotNull { FolderNames.systemIdFor(it.name) }?.distinct()?.sorted().orEmpty()

    /** Searches [roots] up to [maxDepth] folders down; best (most systems) first. */
    fun find(roots: List<File>, maxDepth: Int = 3, cancelled: () -> Boolean = { false }): List<Hit> {
        val hits = ArrayList<Hit>()
        val seen = HashSet<String>()
        var level = roots.filter { it.isDirectory }
        for (depth in 0..maxDepth) {
            val next = ArrayList<File>()
            for (d in level) {
                if (cancelled()) return hits.sortedByDescending { it.systems.size }
                if (!seen.add(runCatching { d.canonicalPath }.getOrDefault(d.absolutePath))) continue
                val systems = systemsIn(d)
                // A folder with system folders is a ROM folder: don't look inside it any further.
                if (systems.isNotEmpty()) { hits += Hit(d, systems); continue }
                if (depth < maxDepth) d.listFiles()?.filter {
                    it.isDirectory && !it.name.startsWith(".") && it.name.lowercase() !in SKIP
                }?.let(next::addAll)
            }
            level = next
        }
        return hits.sortedByDescending { it.systems.size }
    }
}
