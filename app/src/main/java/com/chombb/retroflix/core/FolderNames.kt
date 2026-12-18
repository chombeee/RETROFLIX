package com.chombb.retroflix.core

/**
 * Recognises system folders by the names people actually use ("PLAY STATION", "Sega Mega Drive",
 * "GAME BOY COLOR"…), not only Batocera's short ids. Case, spaces and punctuation are ignored.
 */
object FolderNames {
    private val NON_ALNUM = Regex("[^a-z0-9]")

    fun normalize(name: String) = NON_ALNUM.replace(name.lowercase(), "")

    private val aliases: Map<String, String> = buildMap {
        fun a(id: String, vararg names: String) = names.forEach { put(normalize(it), id) }
        a("nes", "nes", "famicom", "nintendo entertainment system", "nintendo nes", "nintendo famicom")
        a("snes", "snes", "super nintendo", "super nes", "super famicom", "super nintendo entertainment system", "sfc")
        a("n64", "n64", "nintendo 64", "nintendo64")
        a("gb", "gb", "game boy", "gameboy", "nintendo game boy")
        a("gbc", "gbc", "game boy color", "gameboy color", "game boy colour", "nintendo game boy color")
        a("gba", "gba", "game boy advance", "gameboy advance", "nintendo game boy advance")
        a("nds", "nds", "nintendo ds", "ds")
        a("megadrive", "megadrive", "mega drive", "sega mega drive", "sega megadrive", "md")
        a("genesis", "genesis", "sega genesis")
        a("mastersystem", "mastersystem", "master system", "sega master system", "sms")
        a("gamegear", "gamegear", "game gear", "sega game gear", "gg")
        a("sg1000", "sg1000", "sg-1000", "sega sg-1000")
        a("segacd", "segacd", "sega cd", "mega cd", "megacd", "sega mega cd")
        a("sega32x", "sega32x", "32x", "sega 32x")
        a("saturn", "saturn", "sega saturn")
        a("dreamcast", "dreamcast", "dream cast", "sega dreamcast")
        a("psx", "psx", "ps1", "psone", "playstation", "play station", "sony playstation", "playstation 1")
        a("psp", "psp", "playstation portable", "sony psp")
        a("pcengine", "pcengine", "pc engine", "turbografx 16", "turbografx", "tg16")
        a("pcenginecd", "pcenginecd", "pc engine cd", "turbografx cd")
        a("neogeo", "neogeo", "neo geo", "snk neo geo")
        a("ngp", "ngp", "neo geo pocket", "neogeo pocket")
        a("ngpc", "ngpc", "neo geo pocket color", "neogeo pocket color")
        a("wonderswan", "wonderswan", "wonder swan")
        a("wonderswancolor", "wonderswancolor", "wonderswan color", "wonder swan color")
        a("atari2600", "atari2600", "atari 2600")
        a("atari7800", "atari7800", "atari 7800")
        a("lynx", "lynx", "atari lynx", "atarilynx")
        a("msx1", "msx1", "msx", "microsoft msx")
        a("c64", "c64", "commodore 64", "commodore64")
        a("virtualboy", "virtualboy", "virtual boy")
        a("fbneo", "fbneo", "finalburn neo", "final burn neo", "finalburn")
        a("arcade", "arcade")
        a("mame", "mame", "mame2003", "mame 2003 plus")
        a("cps1", "cps1", "cps 1", "capcom play system", "capcom play system 1", "cp system")
        a("cps2", "cps2", "cps 2", "capcom play system 2", "cp system 2")
        a("cps3", "cps3", "cps 3", "capcom play system 3", "cp system 3")
        a("cps", "cps", "capcom play system 123", "capcom play system 1 2 3", "capcom", "cps123")
    }

    /**
     * Words people add to a folder name that say nothing about the system ("PSP REDUMP",
     * "GBA No-Intro", "PLAY STATION ROMS"). Only trimmed from the start or end of the name, so
     * names like "GAME BOY" are never cut in the middle.
     */
    private val NOISE = setOf(
        "redump", "nointro", "rom", "roms", "iso", "isos", "cso", "chd", "zip", "zipped", "7z", "games", "all", "collection",
        "full", "fullset", "set", "pack", "usa", "eur", "europe", "jpn", "japan", "asia", "eng", "english",
    )
    private val BRACKETS = Regex("[(\\[{][^)\\]}]*[)\\]}]")

    private fun lookup(name: String): String? = aliases[normalize(name)]?.takeIf { Systems.byId(it) != null }

    private fun withoutNoise(name: String): String {
        val words = name.lowercase().replace(Regex("no[^a-z0-9]*intro"), "nointro")
            .split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }.toMutableList()
        while (words.isNotEmpty() && words.first() in NOISE) words.removeAt(0)
        while (words.isNotEmpty() && words.last() in NOISE) words.removeAt(words.lastIndex)
        return words.joinToString(" ")
    }

    /** System id for a folder name, or null if it isn't a system we know (e.g. "3DS", "bios"). */
    fun systemIdFor(folderName: String): String? {
        lookup(folderName)?.let { return it }
        if (folderName.startsWith(".")) return null
        val outside = BRACKETS.replace(folderName, " ")
        val inside = BRACKETS.findAll(folderName).map { it.value.drop(1).dropLast(1) }
        return (sequenceOf(outside) + inside).map(::withoutNoise).filter { it.isNotEmpty() }
            .firstNotNullOfOrNull(::lookup)
    }
}
