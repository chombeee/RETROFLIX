package com.chombb.retroflix.core

/** Games played lately (ROM paths, newest first), shown as "Baru dimain". */
object RecentGames {
    const val MAX = 20

    fun add(list: List<String>, romPath: String): List<String> =
        (listOf(romPath) + list.filter { it != romPath }).take(MAX)

    fun encode(list: List<String>): String = list.joinToString("\n")

    fun parse(text: String?): List<String> =
        text.orEmpty().split('\n').map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(MAX)
}
