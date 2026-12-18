package com.chombb.retroflix.core

import org.w3c.dom.Document
import org.w3c.dom.Element
import org.w3c.dom.Node
import org.xml.sax.InputSource
import java.io.File
import java.io.StringReader
import java.io.StringWriter
import javax.xml.parsers.DocumentBuilderFactory
import javax.xml.transform.OutputKeys
import javax.xml.transform.TransformerFactory
import javax.xml.transform.dom.DOMSource
import javax.xml.transform.stream.StreamResult

/**
 * Where downloaded files go. Paths are relative to the ROM root folder, e.g. "snes/media/images/x.png".
 * Implementations: the ROM folder itself (pendrive), the USB via Android's folder permission, or the
 * app's own folder (same pendrive if possible, else the TV) as a last resort.
 */
interface MediaSink {
    /** True when files land inside the ROM folder, so gamelist.xml there can be updated. */
    val inRomFolder: Boolean

    /** Copies [src] to [relPath]. @return absolute path to read the file back, or null on failure. */
    fun save(relPath: String, src: File): String?

    fun writeText(relPath: String, text: String): Boolean
}

/** A downloaded picture could not be saved anywhere: the scrape job stops instead of looping. */
class SaveFailedException(message: String) : java.io.IOException(message)

/**
 * Saves into [primary] (pendrive) until a save there fails, then into [fallback] (the TV) for the
 * rest of the job. Without this, a pendrive Android won't let us write to made every picture
 * download, fail to save, and download again on the next start, forever (Mi Box 3, NTFS).
 */
class FallbackSink(private val primary: MediaSink, private val fallback: MediaSink?) : MediaSink {
    @Volatile var switched = false
        private set
    /** A picture could be saved neither on the pendrive nor on the TV (TV storage full?). */
    @Volatile var failed = false
        private set

    override val inRomFolder: Boolean
        get() = if (switched) fallback?.inRomFolder ?: false else primary.inRomFolder

    override fun save(relPath: String, src: File): String? {
        if (!switched) {
            primary.save(relPath, src)?.let { return it }
            if (fallback == null) { failed = true; return null }
            switched = true
        }
        return fallback?.save(relPath, src).also { if (it == null) failed = true }
    }

    override fun writeText(relPath: String, text: String): Boolean =
        if (switched) fallback?.writeText(relPath, text) ?: false else primary.writeText(relPath, text)
}

/** A plain writable directory (ROM folder on Android 11+, or an app folder). */
class DirSink(private val base: File, override val inRomFolder: Boolean) : MediaSink {
    override fun save(relPath: String, src: File): String? = try {
        val dest = File(base, relPath)
        dest.parentFile?.mkdirs()
        val tmp = File(dest.path + ".part")
        src.inputStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
        if (dest.exists()) dest.delete()
        if (tmp.renameTo(dest)) dest.absolutePath else { tmp.delete(); null }
    } catch (e: Exception) {
        null
    }

    override fun writeText(relPath: String, text: String): Boolean = try {
        val dest = File(base, relPath)
        dest.parentFile?.mkdirs()
        val tmp = File(dest.path + ".part")
        tmp.writeText(text)
        if (dest.exists()) dest.delete()
        tmp.renameTo(dest)
    } catch (e: Exception) {
        false
    }

    companion object {
        /** True if we can really create files in [dir] (permissions differ per Android version). */
        fun canWrite(dir: File): Boolean = try {
            val probe = File(dir, ".retroflix-write-test")
            probe.writeText("ok")
            probe.delete()
        } catch (e: Exception) {
            false
        }
    }
}

/**
 * Finds artwork that already sits next to the ROMs without a gamelist entry
 * (Skraper / EmulationStation / Batocera folder conventions), matched by ROM file name.
 */
object MediaFinder {
    data class Found(val image: String? = null, val fanart: String? = null, val marquee: String? = null,
                     val video: String? = null, val title: String? = null)

    private val imageDirs = listOf("media/images", "media/screenshots", "media/snaps", "media/snap",
        "media/box2dfront", "media/covers", "images", "downloaded_images", "screenshots", "snaps", "snap")
    private val fanartDirs = listOf("media/fanart", "media/fanarts", "fanart")
    private val marqueeDirs = listOf("media/marquees", "media/wheel", "media/wheels", "media/logos", "marquees", "wheel", "logos")
    private val videoDirs = listOf("media/videos", "videos", "downloaded_videos")
    private val titleDirs = listOf("media/titles", "media/titlescreens", "media/titleshots", "titles", "titlescreens")
    private val imageExt = setOf("png", "jpg", "jpeg", "webp")
    private val videoExt = setOf("mp4", "mkv", "avi", "webm")
    private val suffix = Regex("-(image|thumb|thumbnail|marquee|fanart|video|screenshot|wheel|logo)$")

    fun key(name: String) = suffix.replace(name.lowercase(), "")

    /** One directory listing per media folder; lookups are then free. */
    fun index(systemDir: File): Map<String, Found> {
        val out = HashMap<String, Found>()
        fun scan(dirs: List<String>, exts: Set<String>, put: (Found, String) -> Found) {
            for (d in dirs) {
                File(systemDir, d).listFiles()?.forEach { f ->
                    // Name check only: a stat per picture (isFile) is very slow on USB drives.
                    if (f.extension.lowercase() in exts) {
                        val k = key(f.nameWithoutExtension)
                        out[k] = put(out[k] ?: Found(), f.absolutePath)
                    }
                }
            }
        }
        // First folder in each list wins: only fill when still empty.
        scan(imageDirs, imageExt) { f, p -> if (f.image == null) f.copy(image = p) else f }
        scan(fanartDirs, imageExt) { f, p -> if (f.fanart == null) f.copy(fanart = p) else f }
        scan(marqueeDirs, imageExt) { f, p -> if (f.marquee == null) f.copy(marquee = p) else f }
        scan(videoDirs, videoExt) { f, p -> if (f.video == null) f.copy(video = p) else f }
        scan(titleDirs, imageExt) { f, p -> if (f.title == null) f.copy(title = p) else f }
        return out
    }

    /** Combines several indexes; for each picture the first index that has one wins. */
    fun merge(indexes: List<Map<String, Found>>): Map<String, Found> {
        val nonEmpty = indexes.filter { it.isNotEmpty() }
        if (nonEmpty.size <= 1) return nonEmpty.firstOrNull() ?: emptyMap()
        val out = HashMap<String, Found>()
        for (idx in nonEmpty) for ((k, f) in idx) {
            val cur = out[k]
            out[k] = if (cur == null) f else Found(cur.image ?: f.image, cur.fanart ?: f.fanart, cur.marquee ?: f.marquee,
                cur.video ?: f.video, cur.title ?: f.title)
        }
        return out
    }

    /** Fills only the media fields the game doesn't have yet. */
    fun fill(game: Game, index: Map<String, Found>): Game {
        if (index.isEmpty()) return game
        val f = index[key(File(game.romPath).nameWithoutExtension)] ?: return game
        return game.copy(
            image = game.image ?: f.image,
            fanart = game.fanart ?: f.fanart,
            marquee = game.marquee ?: f.marquee,
            video = game.video ?: f.video,
            title = game.title ?: f.title,
        )
    }
}

/** Adds RetroFlix's downloads to a gamelist.xml without touching what Skraper or the user wrote. */
object GamelistWriter {
    data class Entry(val romPath: String, val name: String?, val developer: String?, val image: String?, val title: String? = null)

    /**
     * @throws IllegalArgumentException when [existing] is not a readable gamelist: it is then left
     * alone rather than replaced by one that only holds RetroFlix's entries.
     */
    fun merge(existing: String?, systemDir: File, entries: List<Entry>): String {
        val doc = if (existing == null || existing.isBlank()) newDoc()
            else parse(existing) ?: throw IllegalArgumentException("gamelist.xml is not readable")
        val root = doc.documentElement
        val byPath = HashMap<String, Element>()
        val games = root.getElementsByTagName("game")
        for (i in 0 until games.length) {
            val el = games.item(i) as? Element ?: continue
            val p = text(el, "path")
            if (p.isNotEmpty()) byPath[canonical(p, systemDir)] = el
        }
        for (e in entries) {
            val key = runCatching { File(e.romPath).canonicalPath }.getOrDefault(e.romPath)
            val el = byPath[key] ?: doc.createElement("game").also { g ->
                root.appendChild(g)
                setChild(doc, g, "path", rel(systemDir, File(e.romPath)))
                byPath[key] = g
            }
            e.name?.let { addIfMissing(doc, el, "name", it) }
            e.developer?.let { addIfMissing(doc, el, "developer", it) }
            e.image?.let { addIfMissing(doc, el, "image", rel(systemDir, File(it))) }
            e.title?.let { addIfMissing(doc, el, "titleshot", rel(systemDir, File(it))) }
        }
        stripWhitespace(root)
        val out = StringWriter()
        val t = TransformerFactory.newInstance().newTransformer()
        t.setOutputProperty(OutputKeys.ENCODING, "UTF-8")
        t.setOutputProperty(OutputKeys.INDENT, "yes")
        runCatching { t.setOutputProperty("{http://xml.apache.org/xslt}indent-amount", "2") }
        t.transform(DOMSource(doc), StreamResult(out))
        return out.toString()
    }

    /** "./media/images/x.png" when inside [systemDir], else the absolute path. */
    fun rel(systemDir: File, file: File): String {
        val base = runCatching { systemDir.canonicalPath }.getOrDefault(systemDir.absolutePath)
        val p = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
        return if (p.startsWith("$base/")) "./" + p.removePrefix("$base/") else p
    }

    private fun parse(text: String): Document? = try {
        DocumentBuilderFactory.newInstance().newDocumentBuilder().apply { setErrorHandler(null) }
            .parse(InputSource(StringReader(text.removePrefix("﻿"))))
            .takeIf { it.documentElement?.tagName == "gameList" }
    } catch (e: Exception) {
        null
    }

    private fun newDoc(): Document = DocumentBuilderFactory.newInstance().newDocumentBuilder().newDocument().also {
        it.appendChild(it.createElement("gameList"))
    }

    private fun canonical(path: String, systemDir: File): String {
        val f = File(path).let { if (it.isAbsolute) it else File(systemDir, path.removePrefix("./")) }
        return runCatching { f.canonicalPath }.getOrDefault(f.absolutePath)
    }

    private fun text(el: Element, tag: String): String {
        val l = el.getElementsByTagName(tag)
        return if (l.length > 0) l.item(0).textContent.trim() else ""
    }

    private fun setChild(doc: Document, el: Element, tag: String, value: String) {
        el.appendChild(doc.createElement(tag).also { it.textContent = value })
    }

    private fun addIfMissing(doc: Document, el: Element, tag: String, value: String) {
        val l = el.getElementsByTagName(tag)
        if (l.length == 0) setChild(doc, el, tag, value)
        else if (l.item(0).textContent.isBlank()) l.item(0).textContent = value
    }

    private fun stripWhitespace(node: Node) {
        var c = node.firstChild
        while (c != null) {
            val next = c.nextSibling
            if (c.nodeType == Node.TEXT_NODE && c.textContent.isBlank()) node.removeChild(c) else stripWhitespace(c)
            c = next
        }
    }
}
