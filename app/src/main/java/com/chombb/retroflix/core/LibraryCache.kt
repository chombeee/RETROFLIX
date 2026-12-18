package com.chombb.retroflix.core

import java.io.File

/**
 * Plain-text library cache so startup doesn't re-scan slow USB drives.
 * Format: line 1 `RFC1\t<signature>`; `S\t<id>` starts a system; `G\t<11 escaped fields>` adds a game.
 */
object LibraryCache {
    private const val MAGIC = "RFC2" // v2: + title screen
    private const val NULL = "\\0"

    fun write(file: File, signature: String, systems: List<SystemEntry>) {
        val tmp = File(file.path + ".tmp")
        tmp.bufferedWriter().use { w ->
            w.write("$MAGIC\t${esc(signature)}\n")
            for (s in systems) {
                w.write("S\t${esc(s.id)}\n")
                for (g in s.games) {
                    val fields = listOf(g.romPath, g.name, g.desc, g.year, g.developer, g.genre,
                        g.marquee, g.fanart, g.image, g.video, g.title)
                    w.write("G\t" + fields.joinToString("\t") { it?.let(::esc) ?: NULL } + "\n")
                }
            }
        }
        if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
    }

    fun read(file: File): Pair<String, List<SystemEntry>>? = try {
        val lines = file.readLines()
        val head = lines.first().split('\t')
        require(head.size == 2 && head[0] == MAGIC)
        val systems = ArrayList<SystemEntry>()
        var id: String? = null
        var games = ArrayList<Game>()
        for (line in lines.drop(1)) {
            if (line.isEmpty()) continue
            val p = line.split('\t')
            when (p[0]) {
                "S" -> { id?.let { systems += SystemEntry(it, games) }; id = unesc(p[1]); games = ArrayList() }
                "G" -> {
                    require(p.size == 12 && id != null)
                    val f = p.drop(1).map { if (it == NULL) null else unesc(it) }
                    games += Game(f[0]!!, f[1]!!, f[2]!!, f[3]!!, f[4]!!, f[5]!!, f[6], f[7], f[8], f[9], f[10])
                }
                else -> error("bad line")
            }
        }
        id?.let { systems += SystemEntry(it, games) }
        unesc(head[1]) to systems
    } catch (e: Exception) {
        null
    }

    /** Cheap fingerprint of the ROM root: system folders' mtimes and their gamelist.xml size/mtime. */
    fun signature(root: File): String {
        val sb = StringBuilder(root.absolutePath)
        val dirs = root.listFiles()?.filter { it.isDirectory && FolderNames.systemIdFor(it.name) != null }
            ?.sortedBy { it.name } ?: emptyList()
        for (d in dirs) {
            val gl = File(d, "gamelist.xml")
            sb.append('|').append(d.name).append(':').append(d.lastModified())
                .append(':').append(gl.lastModified()).append(':').append(gl.length())
        }
        // Bumped when the scanner sorts games differently, so old lists are scanned again.
        sb.append("|scan3")
        return sb.toString()
    }

    private fun esc(s: String) = s.replace("\\", "\\\\").replace("\t", "\\t").replace("\n", "\\n").replace("\r", "")

    private fun unesc(s: String): String {
        val sb = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (s[i + 1]) { 't' -> sb.append('\t'); 'n' -> sb.append('\n'); else -> sb.append(s[i + 1]) }
                i += 2
            } else { sb.append(c); i++ }
        }
        return sb.toString()
    }
}
