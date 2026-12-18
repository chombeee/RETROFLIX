package com.chombb.retroflix.core

import org.w3c.dom.Element
import java.io.File
import java.io.StringReader
import javax.xml.parsers.DocumentBuilderFactory
import org.xml.sax.InputSource

/** Reads an EmulationStation/Batocera/Skraper `gamelist.xml`. Never throws. */
object GamelistParser {

    /** @return games keyed by canonical absolute ROM path. Media paths that don't exist become null. */
    fun parse(xml: File, systemDir: File): Map<String, Game> {
        val root = try {
            if (!xml.isFile) return emptyMap()
            val text = xml.readText().removePrefix("﻿")
            val factory = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = false
                isExpandEntityReferences = false
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
            }
            factory.newDocumentBuilder().apply { setErrorHandler(null) }
                .parse(InputSource(StringReader(text))).documentElement
        } catch (e: Exception) {
            return emptyMap()
        }

        val out = LinkedHashMap<String, Game>()
        val listings = HashMap<String, Set<String>>()
        fun media(path: String) = media(path, systemDir, listings)
        val nodes = root.getElementsByTagName("game")
        for (i in 0 until nodes.length) {
            val el = nodes.item(i) as? Element ?: continue
            if (el.child("hidden").equals("true", ignoreCase = true)) continue
            val romRel = el.child("path")
            if (romRel.isEmpty()) continue
            val rom = resolve(romRel, systemDir)
            val name = el.child("name").ifEmpty { rom.nameWithoutExtension }
            out[rom.path] = Game(
                romPath = rom.path,
                name = name,
                desc = el.child("desc"),
                year = el.child("releasedate").take(4).takeIf { it.length == 4 && it.all(Char::isDigit) } ?: "",
                developer = el.child("developer"),
                genre = el.child("genre"),
                marquee = media(el.child("marquee").ifEmpty { el.child("wheel") }),
                fanart = media(el.child("fanart")),
                image = media(el.child("image").ifEmpty { el.child("screenshot") }),
                video = media(el.child("video")),
                title = media(el.child("titleshot").ifEmpty { el.child("titlescreen") }),
            )
        }
        return out
    }

    private fun Element.child(tag: String): String {
        val list = getElementsByTagName(tag)
        return if (list.length > 0) list.item(0).textContent.trim() else ""
    }

    /** Real path of the last system folder, worked out once: doing it per game is very slow on USB drives. */
    private var baseFor: Pair<String, File>? = null

    @Synchronized private fun base(systemDir: File): File {
        baseFor?.takeIf { it.first == systemDir.path }?.let { return it.second }
        val b = runCatching { systemDir.canonicalFile }.getOrDefault(systemDir.absoluteFile)
        baseFor = systemDir.path to b
        return b
    }

    private fun resolve(path: String, systemDir: File): File {
        val f = File(path)
        // Only paths with ".." need the slow lookup; others are joined to the folder's real path.
        if (path.contains("..")) {
            val abs = if (f.isAbsolute) f else File(systemDir, path.removePrefix("./"))
            return runCatching { abs.canonicalFile }.getOrDefault(abs.absoluteFile)
        }
        return if (f.isAbsolute) f else File(base(systemDir), path.removePrefix("./").replace("/./", "/"))
    }

    /**
     * The picture's path if the file is there. Each picture folder is listed once ([listings]) and
     * looked up by name: asking the drive about every picture one by one (File.isFile) took
     * minutes for a big gamelist on an NTFS pendrive (Mi Box 3).
     */
    private fun media(path: String, systemDir: File, listings: MutableMap<String, Set<String>>): String? {
        if (path.isEmpty()) return null
        val f = resolve(path, systemDir)
        val dir = f.parent ?: return null
        val names = listings.getOrPut(dir) { File(dir).list()?.toHashSet() ?: emptySet() }
        return if (f.name in names) f.path else null
    }
}
