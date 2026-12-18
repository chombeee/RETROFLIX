package com.chombb.retroflix.core

import java.io.File

/**
 * The user's RetroFlix settings as a small text file on the pendrive (`ROMS/.retroflix/profile.txt`),
 * so a new TV or a reinstall gets everything back. Format: first line `RETROFLIX-PROFILE 1`, then `key=value`.
 */
object Profile {
    private const val HEADER = "RETROFLIX-PROFILE 1"
    const val REL_PATH = ".retroflix/profile.txt"

    fun encode(values: Map<String, String>): String = buildString {
        append(HEADER).append('\n')
        for ((k, v) in values.toSortedMap()) append(esc(k)).append('=').append(esc(v)).append('\n')
    }

    /** @return null if [text] is not a RetroFlix profile. */
    fun decode(text: String): Map<String, String>? {
        val lines = text.removePrefix("﻿").lines()
        if (lines.firstOrNull()?.trim() != HEADER) return null
        val out = LinkedHashMap<String, String>()
        for (line in lines.drop(1)) {
            val i = line.indexOf('=')
            if (i > 0) out[unesc(line.substring(0, i))] = unesc(line.substring(i + 1))
        }
        return out
    }

    /**
     * Profiles to offer on a fresh install: `<drive>/.retroflix/profile.txt` or one folder down
     * (`<drive>/ROMS/.retroflix/profile.txt`). Returns the profile files, newest first.
     */
    fun find(drives: List<File>): List<File> {
        val found = ArrayList<File>()
        for (d in drives) {
            File(d, REL_PATH).takeIf { it.isFile }?.let { found += it }
            d.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }?.forEach { sub ->
                File(sub, REL_PATH).takeIf { it.isFile }?.let { found += it }
            }
        }
        return found.distinctBy { it.absolutePath }.sortedByDescending { it.lastModified() }
    }

    /** The ROM folder a profile file belongs to: the folder holding `.retroflix`. */
    fun romRootOf(profileFile: File): File? = profileFile.parentFile?.parentFile

    private fun esc(s: String) = s.replace("\\", "\\\\").replace("\n", "\\n").replace("=", "\\e")

    private fun unesc(s: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            if (s[i] == '\\' && i + 1 < s.length) {
                sb.append(when (s[i + 1]) { 'n' -> '\n'; 'e' -> '='; else -> s[i + 1] })
                i += 2
            } else sb.append(s[i++])
        }
        return sb.toString()
    }
}
