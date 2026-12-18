package com.chombb.retroflix.settings

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.storage.StorageManager
import android.view.KeyEvent
import android.widget.EditText
import com.chombb.retroflix.core.DirSink
import com.chombb.retroflix.core.FolderNames
import com.chombb.retroflix.core.RomFolderFinder
import com.chombb.retroflix.core.SystemInfo
import java.io.File

/**
 * RetroFlix's own file browser (Android TV boxes often have none), used for everything:
 * the ROM folder (with an automatic search), and folders for pictures, logs and the settings
 * backup, or a settings file to restore. Works with the remote only.
 */
class FileBrowserActivity : RowListActivity() {
    enum class Mode(val title: String, val pickFolder: Boolean, val needsWrite: Boolean, val useLabel: String) {
        ROM("Pilih folder game (ROM)", true, false, "Guna folder ini untuk game"),
        MEDIA("Pilih folder gambar", true, true, "Simpan gambar di sini"),
        LOG("Pilih folder log", true, true, "Simpan log di sini"),
        PROFILE_SAVE("Simpan setting ke…", true, true, "Simpan setting di sini"),
        PROFILE_LOAD("Pilih fail setting (profile.txt)", false, false, ""),
    }

    private lateinit var mode: Mode
    private var current: File? = null // null = list of drives
    @Volatile private var searching = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        mode = runCatching { Mode.valueOf(intent.getStringExtra(EXTRA_MODE) ?: "") }.getOrDefault(Mode.ROM)
        setTitleText(mode.title, "OK = buka     BACK = naik satu folder")
        // Without "read files" permission every folder looks empty: ask first.
        if (!StoragePermission.has(this)) StoragePermission.request(this)
        val start = intent.getStringExtra(EXTRA_START)?.let(::File)?.takeIf { it.isDirectory }
        show(start)
    }

    override fun onResume() {
        super.onResume()
        if (StoragePermission.has(this) && !searching) show(current, keep = true) // permission may have just been granted
    }

    // ---------------------------------------------------------------- drives

    private data class Drive(val dir: File, val label: String, val usb: Boolean)

    private fun drives(): List<Drive> {
        val found = LinkedHashMap<String, Drive>()
        val sm = runCatching { getSystemService(Context.STORAGE_SERVICE) as StorageManager }.getOrNull()
        fun add(f: File?) {
            if (f == null || !f.isDirectory || !f.canRead()) return
            val tv = f.absolutePath.startsWith("/storage/emulated")
            val label = if (tv) "Memori TV" else {
                val desc = if (sm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N)
                    runCatching { sm.getStorageVolume(f)?.getDescription(this) }.getOrNull() else null
                desc?.takeIf { it.isNotBlank() } ?: "Pendrive / USB"
            }
            found.getOrPut(f.absolutePath) { Drive(f, label, !tv) }
        }
        @Suppress("DEPRECATION")
        add(Environment.getExternalStorageDirectory())
        // USB drives and SD cards appear as /storage/XXXX-XXXX.
        File("/storage").listFiles()?.filter { it.name != "self" && it.name != "emulated" }?.forEach { add(it) }
        // Fallback: derive drive roots from app-specific dirs (works even when /storage isn't listable).
        getExternalFilesDirs(null).filterNotNull().forEach { d ->
            val cut = d.absolutePath.indexOf("/Android/")
            if (cut > 0) add(File(d.absolutePath.substring(0, cut)))
        }
        listOf("/mnt/usb", "/mnt/usbdrive", "/mnt/media_rw").forEach { p -> File(p).listFiles()?.forEach { add(it) } }
        return found.values.toList()
    }

    /** RetroFlix's own folder on a drive: always writable, even on Android 9 USB drives. */
    private fun appFolderOn(drive: File): File? = getExternalFilesDirs(null).filterNotNull().firstOrNull {
        it.absolutePath.startsWith(drive.absolutePath.trimEnd('/') + "/")
    }

    // ---------------------------------------------------------------- screens

    private fun show(dir: File?, keep: Boolean = false) {
        current = dir
        val rows = ArrayList<Row>()
        if (dir == null) showDrives(rows) else showFolder(dir, rows)
        setRows(rows, keepSelection = keep)
    }

    private fun showDrives(rows: ArrayList<Row>) {
        hint.text = when (mode) {
            Mode.ROM -> "Pilih storan, atau tekan \"Cari folder ROM automatik\"."
            Mode.PROFILE_LOAD -> "Pilih storan yang ada fail profile.txt."
            else -> "Pilih storan: memori TV atau pendrive."
        }
        if (!StoragePermission.has(this)) rows += permissionRow()
        if (mode == Mode.ROM) rows += Row("Cari folder ROM automatik", icon = "🔍",
            desc = "Cari dalam semua pendrive dan memori TV") { search() }
        val list = drives()
        if (list.isEmpty()) rows += Row("Tiada storan dijumpai", desc = "Cucuk pendrive, atau bagi kebenaran baca fail.", icon = "⚠", dim = true)
        rows += Row.header("Storan")
        list.forEach { d ->
            rows += Row(d.label, freeSpace(d.dir), d.dir.absolutePath, if (d.usb) "💾" else "📺") { show(d.dir) }
        }
        if (mode.needsWrite) {
            // Shortcuts that can always be written to.
            val own = list.mapNotNull { d -> appFolderOn(d.dir)?.let { d to it } }
            if (own.isNotEmpty()) rows += Row.header("Folder RetroFlix (sentiasa boleh tulis)")
            own.forEach { (d, f) -> rows += Row("RetroFlix · ${d.label}", null, f.absolutePath, "⭐") { choose(f) } }
        }
    }

    private fun showFolder(dir: File, rows: ArrayList<Row>) {
        val listed = dir.listFiles()
        val subs = listed?.filter { it.isDirectory && !it.name.startsWith(".") }?.sortedBy { it.name.lowercase() }.orEmpty()
        val files = listed?.filter { it.isFile && !it.name.startsWith(".") }?.sortedBy { it.name.lowercase() }.orEmpty()
        val systems = if (mode == Mode.ROM) RomFolderFinder.systemsIn(dir) else emptyList()
        val writable = mode.needsWrite && DirSink.canWrite(dir)

        hint.text = when {
            mode == Mode.ROM && systems.isNotEmpty() -> "✔ Folder ROM: ${systems.size} sistem dijumpai (${systems.joinToString(", ") { SystemInfo.of(it).name }})"
            mode == Mode.ROM -> "Buka folder yang ada folder sistem (snes, psx, PSP, GBA…)."
            mode.needsWrite && writable -> "✔ RetroFlix boleh tulis dalam folder ini."
            mode.needsWrite -> "🔒 Android tak bagi tulis di sini. Pilih folder lain, atau \"Folder RetroFlix\" di senarai storan."
            else -> "Pilih fail profile.txt (biasanya dalam folder .retroflix)."
        }
        if (mode.pickFolder) {
            val ok = !mode.needsWrite || writable
            rows += Row(mode.useLabel, dir.name.ifEmpty { "/" }, dir.absolutePath, if (ok) "✔" else "🔒", dim = !ok) {
                if (ok) choose(dir) else hint.text = "🔒 Folder ini tak boleh ditulis. Pilih folder lain."
            }
        }
        rows += Row("Naik satu folder", icon = "⬆", desc = dir.parentFile?.absolutePath) { up() }
        if (mode.needsWrite && writable) rows += Row("Buat folder baru di sini", icon = "➕") { newFolder(dir) }

        if (listed == null) {
            rows += if (!StoragePermission.has(this)) permissionRow()
            else Row("Android tak bagi buka folder ini", desc = "Cuba folder lain.", icon = "⚠", dim = true)
            return
        }
        // .retroflix holds the settings backup: show it when looking for one.
        val hidden = if (mode == Mode.PROFILE_LOAD) listed.filter { it.isDirectory && it.name == ".retroflix" } else emptyList()
        if (subs.isNotEmpty() || hidden.isNotEmpty()) rows += Row.header("Folder (${subs.size + hidden.size})")
        (hidden + subs).forEach { sub ->
            val sys = if (mode == Mode.ROM) FolderNames.systemIdFor(sub.name) else null
            rows += Row(sub.name, sys?.let { SystemInfo.of(it).name }, null, if (sys != null) "🎮" else "📁") { show(sub) }
        }
        if (mode == Mode.PROFILE_LOAD) {
            val profiles = files.filter { it.name.endsWith(".txt", true) }
            if (profiles.isNotEmpty()) rows += Row.header("Fail setting")
            profiles.forEach { f -> rows += Row(f.name, size(f.length()), f.absolutePath, "📄") { chooseFile(f) } }
        } else if (files.isNotEmpty()) {
            rows += Row.header("Fail (${files.size})")
            files.take(MAX_FILES).forEach { f -> rows += Row(f.name, size(f.length()), icon = "📄", dim = true) }
            if (files.size > MAX_FILES) rows += Row("… dan ${files.size - MAX_FILES} fail lagi", icon = "·", dim = true)
        }
        if (subs.isEmpty() && files.isEmpty() && hidden.isEmpty()) rows += Row("(Folder kosong)", icon = "·", dim = true)
    }

    private fun permissionRow() = Row("Bagi kebenaran baca fail", "Tekan OK",
        "Tanpa kebenaran ini, semua folder nampak kosong.", "🔓") {
        if (!StoragePermission.request(this)) {
            hint.text = "TV ini takde skrin kebenaran. Dari PC run:\n${StoragePermission.ADB_COMMAND}"
        }
    }

    // ---------------------------------------------------------------- actions

    /** Looks for ROM folders on every drive, in the background. */
    private fun search() {
        if (searching) return
        searching = true
        current = null
        hint.text = "Mencari folder ROM… (boleh ambil masa sikit untuk pendrive besar)"
        setRows(listOf(Row("Mencari…", icon = "⏳", dim = true)), keepSelection = false)
        val roots = drives().map { it.dir }
        Thread {
            val hits = RomFolderFinder.find(roots, cancelled = { isFinishing })
            runOnUiThread {
                searching = false
                if (isFinishing) return@runOnUiThread
                val rows = ArrayList<Row>()
                if (hits.isEmpty()) {
                    hint.text = "Tiada folder ROM dijumpai. Pastikan game dalam folder sistem (contoh: ROMS/psp/game.iso)."
                    rows += Row("Kembali ke senarai storan", icon = "⬆") { show(null) }
                } else {
                    hint.text = "Jumpa ${hits.size} folder ROM. Pilih satu:"
                    hits.forEach { h ->
                        rows += Row(h.dir.name, "${h.systems.size} sistem", h.dir.absolutePath + "\n" +
                            h.systems.joinToString(", ") { SystemInfo.of(it).name }, "🎮") { choose(h.dir) }
                    }
                    rows += Row("Cari sendiri", icon = "📁", desc = "Kembali ke senarai storan") { show(null) }
                }
                setRows(rows, keepSelection = false)
            }
        }.start()
    }

    private fun newFolder(parent: File) {
        val input = EditText(this).apply {
            setText(if (mode == Mode.MEDIA) "RetroFlix Gambar" else "RetroFlix")
            setSelectAllOnFocus(true)
        }
        AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Nama folder baru")
            .setView(input)
            .setPositiveButton("Buat") { _, _ ->
                val name = input.text.toString().trim().replace('/', '_')
                if (name.isEmpty()) return@setPositiveButton
                val f = File(parent, name)
                if (f.isDirectory || f.mkdirs()) show(f) else hint.text = "Tak dapat buat folder \"$name\"."
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun up() {
        val dir = current ?: return finish()
        val isDriveRoot = drives().any { it.dir.absolutePath == dir.absolutePath }
        show(if (isDriveRoot) null else dir.parentFile)
    }

    private fun choose(dir: File) {
        setResult(Activity.RESULT_OK, Intent().putExtra(EXTRA_PATH, dir.absolutePath))
        finish()
    }

    private fun chooseFile(f: File) {
        setResult(Activity.RESULT_OK, Intent().putExtra(EXTRA_PATH, f.absolutePath))
        finish()
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        if ((keyCode == KeyEvent.KEYCODE_BACK || keyCode == KeyEvent.KEYCODE_BUTTON_B) && current != null) {
            up()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun freeSpace(dir: File): String? = runCatching {
        val free = dir.usableSpace
        if (free <= 0) null else "${size(free)} kosong"
    }.getOrNull()

    companion object {
        const val EXTRA_PATH = "path"
        const val EXTRA_MODE = "mode"
        const val EXTRA_START = "start"
        private const val MAX_FILES = 40

        fun size(bytes: Long): String = when {
            bytes >= 1L shl 30 -> String.format(java.util.Locale.US, "%.1f GB", bytes / (1L shl 30).toDouble())
            bytes >= 1L shl 20 -> "${bytes shr 20} MB"
            bytes >= 1L shl 10 -> "${bytes shr 10} KB"
            else -> "$bytes B"
        }

        fun intent(ctx: Context, mode: Mode, start: String? = null): Intent =
            Intent(ctx, FileBrowserActivity::class.java).putExtra(EXTRA_MODE, mode.name).putExtra(EXTRA_START, start)
    }
}
