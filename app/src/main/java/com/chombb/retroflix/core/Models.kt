package com.chombb.retroflix.core

/** One playable game. Media fields are absolute file paths that existed at scan time, or null. */
data class Game(
    val romPath: String,
    val name: String,
    val desc: String = "",
    val year: String = "",
    val developer: String = "",
    val genre: String = "",
    val marquee: String? = null,
    val fanart: String? = null,
    val image: String? = null,
    val video: String? = null,
    /** Title screen: shown alternately with [image] as a preview while the game is focused. */
    val title: String? = null,
)

/** A system folder that contains at least one game. */
data class SystemEntry(val id: String, val games: List<Game>)
