package com.chombb.retroflix.core

import java.io.File
import java.io.RandomAccessFile

/**
 * PSP and PlayStation games use the same file types (.iso, .pbp, .chd), so a PSP game put in the
 * PS1 folder (or the other way round) would show up in the wrong list. This reads the disc's own
 * label (a few bytes, never the whole file) to tell them apart.
 */
object DiscType {
    /** @return the system [file] really belongs to, when it is a PSP/PS1 disc in the other one's folder; else null. */
    fun systemFor(folderSystem: String, file: File): String? {
        if (folderSystem != "psx" && folderSystem != "psp") return null
        val ext = file.extension.lowercase()
        if (ext == "cso") return "psp" // compressed PSP ISO only
        val label = when (ext) {
            "iso" -> isoLabel(file)
            "zip" -> zipLabel(file)
            else -> null
        }
        return when (label) {
            "PSP GAME" -> "psp"
            "PLAYSTATION" -> "psx"
            else -> null
        }
    }

    /** Same, for a zipped game: looks at the biggest file inside (only its first 40 KB is unpacked). */
    fun zipLabel(file: File): String? = runCatching {
        java.util.zip.ZipFile(file).use { zip ->
            val e = zip.entries().asSequence().filter { !it.isDirectory }.maxByOrNull { it.size } ?: return@use null
            when (e.name.substringAfterLast('.').lowercase()) {
                "cso" -> "PSP GAME"
                "bin", "cue", "img", "ccd", "mdf", "ecm" -> "PLAYSTATION"
                "iso" -> zip.getInputStream(e).use { input ->
                    val head = ByteArray(17 * 2352)
                    var n = 0
                    while (n < head.size) { val r = input.read(head, n, head.size - n); if (r < 0) break; n += r }
                    labelIn(head, n)
                }
                else -> null
            }
        }
    }.getOrNull()

    private val OFFSETS: List<Long> = listOf(16L * 2048 + 8, 16L * 2352 + 24 + 8)

    private fun labelOf(bytes: ByteArray): String? {
        val text = String(bytes, Charsets.US_ASCII).trim()
        return when {
            text.startsWith("PSP GAME") -> "PSP GAME"
            text.startsWith("PLAYSTATION") -> "PLAYSTATION"
            else -> null
        }
    }

    private fun labelIn(head: ByteArray, size: Int): String? = OFFSETS.firstNotNullOfOrNull { off ->
        if (off + 32 > size) null else labelOf(head.copyOfRange(off.toInt(), off.toInt() + 32))
    }

    /**
     * System name in the ISO 9660 header (sector 16, byte 8): "PSP GAME" on PSP UMDs, "PLAYSTATION"
     * on PS1 discs. Handles plain 2048-byte images and raw 2352-byte ones.
     */
    fun isoLabel(file: File): String? = runCatching {
        RandomAccessFile(file, "r").use { f ->
            OFFSETS.firstNotNullOfOrNull { offset ->
                if (f.length() < offset + 32) null
                else ByteArray(32).also { f.seek(offset); f.readFully(it) }.let(::labelOf)
            }
        }
    }.getOrNull()
}
