package com.chombb.retroflix.settings

import android.content.Context
import android.content.SharedPreferences
import com.chombb.retroflix.storage.ProfileSync

/**
 * App settings. Every user-facing setting is also copied to the pendrive profile
 * (`ROMS/.retroflix/profile.txt`) a moment after it changes — see [ProfileSync].
 * Not in the profile: Android permissions and the cache counter, which belong to one TV.
 */
class Prefs(ctx: Context) {
    private val app = ctx.applicationContext
    /**
     * Plain app settings, written only by the main process. The game runs in its own process
     * (":game") and only reads them (it starts fresh for every game, so it always reads the
     * latest file). What the game process must report back goes through small files instead
     * ([gameRunning], [pspGpuFailed]): sharing a settings file between processes is unreliable
     * on some Android versions.
     */
    private val sp: SharedPreferences = app.getSharedPreferences("retroflix", Context.MODE_PRIVATE)

    /**
     * Safe reads: a value saved with another type by an older version (or a damaged settings file)
     * gives the default instead of crashing the app on every start.
     */
    private fun str(key: String, def: String?): String? =
        try { sp.getString(key, def) } catch (e: ClassCastException) { sp.edit().remove(key).apply(); def }
    private fun bool(key: String, def: Boolean): Boolean =
        try { sp.getBoolean(key, def) } catch (e: ClassCastException) { sp.edit().remove(key).apply(); def }
    private fun int(key: String, def: Int): Int =
        try { sp.getInt(key, def) } catch (e: ClassCastException) { sp.edit().remove(key).apply(); def }

    private fun flagFile(name: String) = java.io.File(app.filesDir, "flags/$name")

    private fun readFlag(name: String): String? = runCatching { flagFile(name).takeIf { it.isFile }?.readText() }.getOrNull()

    /** Written whole (temp file, then renamed), so the other process never reads half of it. */
    private fun writeFlag(name: String, value: String?) {
        runCatching {
            val f = flagFile(name)
            if (value == null) { f.delete(); return }
            f.parentFile?.mkdirs()
            val tmp = java.io.File(f.path + ".tmp")
            tmp.writeText(value)
            if (!tmp.renameTo(f)) { f.delete(); tmp.renameTo(f) }
        }
    }

    private fun edit(block: SharedPreferences.Editor.() -> Unit) {
        sp.edit().apply(block).apply()
        ProfileSync.saveSoon(app)
    }

    var romRoot: String?
        get() = str("romRoot", null)
        set(v) = edit { putString("romRoot", v) }

    var videoEnabled: Boolean
        get() = bool("video", false)
        set(v) = edit { putBoolean("video", v) }

    var autoScrape: Boolean
        get() = bool("autoScrape", true)
        set(v) = edit { putBoolean("autoScrape", v) }

    /** Auto frameskip in cores that support it: keeps speed steady on slow TV boxes. */
    var frameskipAuto: Boolean
        get() = bool("frameskipAuto", true)
        set(v) = edit { putBoolean("frameskipAuto", v) }

    /** In-game picture: sharp (lightest), smooth, crt, lcd. */
    var picture: String
        get() = str("picture", "sharp") ?: "sharp"
        set(v) = edit { putString("picture", v) }

    /** In-game screen size: "original" keeps the console's shape, "full" stretches it to fill the TV. */
    var screenSize: String
        get() = str("screenSize", "original") ?: "original"
        set(v) = edit { putString("screenSize", v) }

    /**
     * PSP graphics: "auto" tries the TV's GPU and falls back to software drawing if the game can't
     * start; "gpu" or "software" forces one.
     */
    /** PSP speed: "normal", "fast" (default) or "fastest" — see PspMode.speedVariables. */
    var pspSpeed: String
        get() = str("pspSpeed", "fast") ?: "fast"
        set(v) = edit { putString("pspSpeed", v) }

    var pspRenderer: String
        get() = str("pspRenderer", "auto") ?: "auto"
        set(v) = edit { putString("pspRenderer", v) }

    /**
     * PSP after crashes in software drawing (this TV only): 0 normal, 1 safe settings, 2 not
     * started any more. See PspMode.levelAfterCrash.
     */
    /** v0.8.7 fixed PPSSPP's first-frame crash: earlier crash counts no longer mean anything. */
    var pspBootFixSeen: Boolean
        get() = sp.getBoolean("pspBootFixSeen", false)
        set(v) { sp.edit().putBoolean("pspBootFixSeen", v).apply() }

    var pspCrashLevel: Int
        get() = readFlag("pspCrashLevel")?.trim()?.toIntOrNull() ?: 0
        set(v) = writeFlag("pspCrashLevel", if (v <= 0) null else v.toString())

    /** Set when "auto" found this TV's GPU can't run PSP games (this TV only). */
    var pspGpuFailed: Boolean
        get() = readFlag("pspGpuFailed") != null || bool("pspGpuFailed", false)
        set(v) {
            writeFlag("pspGpuFailed", if (v) "1" else null)
            if (!v && sp.contains("pspGpuFailed")) sp.edit().remove("pspGpuFailed").apply() // left by v0.8.0
        }

    /** Set while a game is open; still set on the next start means the app crashed in a game (this TV only). */
    var gameRunning: String?
        get() = readFlag("gameRunning") ?: str("gameRunning", null) // the latter: left by v0.7/v0.8.0
        set(v) {
            writeFlag("gameRunning", v)
            if (v == null && sp.contains("gameRunning")) sp.edit().remove("gameRunning").commit()
        }

    /** Folder the user picked for retroflix_log.txt (any storage); null = automatic. This TV only. */
    var logDir: String?
        get() = str("logDir", null)
        set(v) { sp.edit().putString("logDir", v).apply() }

    /** Full path of the last saved log, shown in Settings (this TV only). */
    var lastLogPath: String?
        get() = str("lastLogPath", null)
        set(v) { sp.edit().putString("lastLogPath", v).apply() }

    /**
     * Where downloaded pictures go: "custom" = [mediaDir] (the user's own folder; until one is
     * chosen, same as "rom"), "rom" = the ROM folder on the pendrive (or the closest place that
     * can be written), "tv" = the TV's own storage.
     */
    var mediaMode: String
        get() = str("mediaMode", "custom") ?: "custom"
        set(v) = edit { putString("mediaMode", v) }

    /** Folder chosen for pictures when [mediaMode] is "custom". */
    var mediaDir: String?
        get() = str("mediaDir", null)
        set(v) = edit { putString("mediaDir", v) }

    /** Folder chosen for the settings backup (profile.txt); null = ".retroflix" in the ROM folder. */
    var profileDir: String?
        get() = str("profileDir", null)
        set(v) = edit { putString("profileDir", v) }

    /** Save the game automatically on exit and continue from there next time. */
    var autoResume: Boolean
        get() = bool("autoResume", true)
        set(v) = edit { putBoolean("autoResume", v) }

    /** Folder permission (tree URI) granted for writing into the ROM folder on a USB drive (this TV only). */
    fun usbTreeFor(romRoot: String): android.net.Uri? =
        if (str("usbTreeRoot", null) == romRoot) str("usbTree", null)?.let(android.net.Uri::parse) else null

    fun setUsbTree(romRoot: String, tree: android.net.Uri) {
        sp.edit().putString("usbTreeRoot", romRoot).putString("usbTree", tree.toString()).apply()
    }

    /** Games played lately, newest first ("Baru dimain" on the main screen; this TV only). */
    var recentGames: List<String>
        get() = com.chombb.retroflix.core.RecentGames.parse(str("recentGames", null))
        set(v) { sp.edit().putString("recentGames", com.chombb.retroflix.core.RecentGames.encode(v)).apply() }

    /** Games (system/file name) whose left stick is analog only, not also the D-pad. */
    fun stickAnalogOnly(game: String) = game in (sp.getStringSet("stickAnalogOnly", null) ?: emptySet())

    fun setStickAnalogOnly(game: String, on: Boolean) {
        val all = HashSet(sp.getStringSet("stickAnalogOnly", null) ?: emptySet())
        if (on) all += game else all -= game
        sp.edit().putStringSet("stickAnalogOnly", all).apply()
    }

    /** Bumped to force a library rescan (this TV only). */
    var libraryVersion: Int
        get() = int("libVersion", 0)
        set(v) { sp.edit().putInt("libVersion", v).apply() }

    fun emulatorId(systemId: String): String? = str("emu_$systemId", null)
    fun setEmulatorId(systemId: String, id: String) = edit { putString("emu_$systemId", id) }

    // ---------------------------------------------------------------- controllers

    /** Buttons the user recorded for a controller model (Setting → Controller), or null. */
    fun padMapping(modelKey: String): com.chombb.retroflix.core.PadMapping? =
        com.chombb.retroflix.core.PadMapping.parse(str(PAD_PREFIX + modelKey, null))

    /** Saves (or with null removes) the buttons for a controller model. */
    fun setPadMapping(modelKey: String, m: com.chombb.retroflix.core.PadMapping?) {
        if (m == null) sp.edit().remove(PAD_PREFIX + modelKey).apply()
        else sp.edit().putString(PAD_PREFIX + modelKey, m.encode()).apply()
    }

    fun clearPadMappings() {
        val e = sp.edit()
        sp.all.keys.filter { it.startsWith(PAD_PREFIX) }.forEach { e.remove(it) }
        e.apply()
    }

    fun padMappedModels(): Set<String> =
        sp.all.keys.filter { it.startsWith(PAD_PREFIX) }.map { it.removePrefix(PAD_PREFIX) }.toSet()

    // ---------------------------------------------------------------- profile

    /** Settings that travel with the pendrive. */
    fun exportProfile(): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        for ((k, v) in sp.all) {
            if (v != null && (k in PROFILE_KEYS || k.startsWith("emu_") || k.startsWith(PAD_PREFIX))) out[k] = v.toString()
        }
        return out
    }

    /** Applies a profile from the pendrive. The ROM folder is set by the caller (where the profile was found). */
    fun importProfile(values: Map<String, String>) {
        val e = sp.edit()
        for ((k, v) in values) when {
            k in BOOLEAN_KEYS -> e.putBoolean(k, v == "true")
            k in STRING_KEYS -> e.putString(k, v)
            k.startsWith("emu_") -> e.putString(k, v)
            k.startsWith(PAD_PREFIX) -> e.putString(k, v)
        }
        e.apply()
    }

    companion object {
        private const val PAD_PREFIX = "pad_"
        private val BOOLEAN_KEYS = setOf("video", "autoScrape", "frameskipAuto", "autoResume")
        private val STRING_KEYS = setOf("picture", "screenSize", "pspRenderer", "pspSpeed", "mediaMode", "mediaDir")
        private val PROFILE_KEYS = BOOLEAN_KEYS + STRING_KEYS + "romRoot"
    }
}
