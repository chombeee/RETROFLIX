package com.chombb.retroflix.core

/**
 * Every picture name libretro has for one system (from the libretro-thumbnails repo on GitHub),
 * so a ROM whose name doesn't match exactly still finds its picture:
 * "Tekken 6.iso" -> "Tekken 6 (USA) (En,Fr,De,Es,It,Ru)", "The Legend of Zelda (U)" ->
 * "Legend of Zelda, The (USA)", "Pokemon Fire Red" -> "Pokemon - FireRed Version (USA, Europe)".
 */
class ThumbIndex(private val byKind: Map<String, List<String>>) {
    private val keyed: Map<String, Map<String, List<String>>> = byKind.mapValues { (_, names) -> names.groupBy(::key) }
    private val exact: Map<String, Set<String>> = byKind.mapValues { (_, names) -> names.toSet() }

    val isEmpty get() = byKind.values.all { it.isEmpty() }

    fun has(kind: String, name: String) = exact[kind]?.contains(name) == true

    /**
     * The best picture name of [kind] for a game known as [names] (database name, ROM file name…,
     * best first), or null. [romStem] gives the region to prefer ("(Europe)" -> a European picture).
     */
    fun best(kind: String, names: List<String>, romStem: String): String? {
        val all = exact[kind] ?: return null
        names.firstOrNull { it in all }?.let { return it }
        val groups = keyed[kind] ?: return null
        val regions = regionsOf(romStem) + names.flatMap(::regionsOf)
        for (n in names) {
            val k = key(n)
            if (k.isEmpty()) continue
            groups[k]?.let { return pick(it, regions) }
        }
        // "pokemonfirered" -> "pokemonfireredversion": only for names long enough to be specific.
        for (n in names) {
            val k = key(n)
            if (k.length < MIN_PREFIX) continue
            val hits = groups.entries.filter { it.key.startsWith(k) }
            if (hits.isNotEmpty()) return pick(hits.minBy { it.key.length }.value, regions)
        }
        return null
    }

    private fun pick(found: List<String>, regions: List<String>): String =
        found.minWith(compareBy<String>({ regionRank(it, regions) }, { it.count { c -> c == '(' } }, { it.length }))

    private fun regionRank(name: String, wanted: List<String>): Int {
        val have = regionsOf(name)
        wanted.forEachIndexed { i, r -> if (r in have) return i }
        PREFERRED.forEachIndexed { i, r -> if (r in have) return 100 + i }
        return 200
    }

    companion object {
        private const val MIN_PREFIX = 6
        private val TAGS = Regex("\\([^)]*\\)|\\[[^\\]]*\\]")
        private val THE = Regex("(^|[\\s,])the(?=[\\s,-]|$)", RegexOption.IGNORE_CASE)
        private val NON_ALNUM = Regex("[^a-z0-9]+")
        private val PREFERRED = listOf("usa", "world", "europe", "japan")
        private val REGION_WORDS = mapOf(
            "usa" to "usa", "us" to "usa", "u" to "usa", "america" to "usa",
            "europe" to "europe", "eu" to "europe", "e" to "europe", "uk" to "europe",
            "japan" to "japan", "jp" to "japan", "j" to "japan", "world" to "world", "w" to "world",
        )

        /** Name without tags, "the", punctuation or case: "Legend of Zelda, The (USA)" -> "legendofzelda". */
        fun key(name: String): String =
            NON_ALNUM.replace(THE.replace(TAGS.replace(name, " "), " ").lowercase().replace("&", " and "), "")

        /** Regions in a name's tags, in order: "(USA, Europe)" -> [usa, europe]. */
        fun regionsOf(name: String): List<String> =
            TAGS.findAll(name).flatMap { m -> m.value.trim('(', ')', '[', ']').split(',', '/').map { it.trim().lowercase() } }
                .mapNotNull { REGION_WORDS[it] }.distinct().toList()

        /** Picture kinds we read: libretro folder names. */
        val KINDS = listOf(Thumbs.SNAP, Thumbs.TITLE, Thumbs.BOXART)

        /**
         * Reads GitHub's tree listing (`/git/trees/master?recursive=1`) into names per kind.
         * Only `"path"` values are needed, so a small scanner does instead of a JSON library.
         */
        fun parseGitTree(json: String): Map<String, List<String>> {
            val out = KINDS.associateWith { ArrayList<String>() }
            for (m in PATH.findAll(json)) {
                val path = unescape(m.groupValues[1])
                val slash = path.indexOf('/')
                if (slash < 0 || !path.endsWith(".png", true)) continue
                out[path.substring(0, slash)]?.add(path.substring(slash + 1, path.length - 4))
            }
            return out
        }

        /** Cache file format: one "<kind>\t<name>" per line. */
        fun encode(byKind: Map<String, List<String>>): String = buildString {
            for ((k, names) in byKind) for (n in names) append(k).append('\t').append(n).append('\n')
        }

        fun decode(text: String): Map<String, List<String>> {
            val out = KINDS.associateWith { ArrayList<String>() }
            for (line in text.lineSequence()) {
                val tab = line.indexOf('\t')
                if (tab > 0) out[line.substring(0, tab)]?.add(line.substring(tab + 1))
            }
            return out
        }

        private val PATH = Regex("\"path\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"")

        private fun unescape(s: String): String {
            if ('\\' !in s) return s
            val sb = StringBuilder()
            var i = 0
            while (i < s.length) {
                val c = s[i]
                if (c == '\\' && i + 1 < s.length) {
                    when (val n = s[i + 1]) {
                        'u' -> if (i + 5 < s.length) { sb.append(s.substring(i + 2, i + 6).toInt(16).toChar()); i += 4 }
                        'n' -> sb.append('\n'); 't' -> sb.append('\t')
                        else -> sb.append(n)
                    }
                    i += 2
                } else { sb.append(c); i++ }
            }
            return sb.toString()
        }
    }
}

/** A download that failed for a passing reason (server busy, pendrive full): try the game again later. */
class TryLaterException(message: String) : Exception(message)
