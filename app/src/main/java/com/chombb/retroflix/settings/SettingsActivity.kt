package com.chombb.retroflix.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.view.View
import android.widget.Toast
import com.chombb.retroflix.BuildConfig
import com.chombb.retroflix.core.LibraryCache
import com.chombb.retroflix.core.SystemInfo
import com.chombb.retroflix.core.Systems
import com.chombb.retroflix.launch.GameLauncher
import com.chombb.retroflix.play.DebugLog
import com.chombb.retroflix.scrape.ScrapeRunner
import com.chombb.retroflix.storage.ProfileSync
import com.chombb.retroflix.storage.Sinks
import com.chombb.retroflix.update.Updater
import java.io.File

/**
 * Settings, split into short pages: the first page lists the sections with their main value,
 * OK opens a section. Every page is the same D-pad list (see [RowListActivity]).
 */
class SettingsActivity : RowListActivity() {
    private enum class Page(val title: String, val icon: String) {
        MAIN("Setting", "⚙"),
        GAMES("Game & folder", "📁"),
        PICTURES("Gambar game", "🖼"),
        DISPLAY("Paparan & kelajuan", "📺"),
        CONTROLLER("Controller", "🎮"),
        EMULATORS("Emulator", "🕹"),
        SAVES("Save & setting", "💾"),
        HELP("Log & bantuan", "📝"),
        ABOUT("Tentang", "ℹ"),
    }

    private lateinit var prefs: Prefs
    private lateinit var page: Page
    private var showAdbHelp = false
    private var usbHelp: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)
        page = runCatching { Page.valueOf(intent.getStringExtra(EXTRA_PAGE) ?: "") }.getOrDefault(Page.MAIN)
        setTitleText(if (page == Page.MAIN) page.title else "${page.icon}  ${page.title}",
            if (page == Page.MAIN) "OK = buka     BACK = keluar" else "OK = tukar     BACK = kembali")
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun open(p: Page) = startActivity(Intent(this, SettingsActivity::class.java).putExtra(EXTRA_PAGE, p.name))

    private fun refresh() {
        val rows = ArrayList<Row>()
        when (page) {
            Page.MAIN -> main(rows)
            Page.GAMES -> games(rows)
            Page.PICTURES -> pictures(rows)
            Page.DISPLAY -> display(rows)
            Page.CONTROLLER -> controllers(rows)
            Page.EMULATORS -> emulators(rows)
            Page.SAVES -> saves(rows)
            Page.HELP -> help(rows)
            Page.ABOUT -> about(rows)
        }
        setRows(rows)
        hint.text = when {
            showAdbHelp && !StoragePermission.has(this) -> "TV ini takde skrin kebenaran fail. Dari PC, run:\n${StoragePermission.ADB_COMMAND}"
            usbHelp != null -> usbHelp
            else -> ""
        }
        hint.visibility = if (hint.text.isNullOrEmpty()) View.GONE else View.VISIBLE
    }

    private fun onOff(on: Boolean) = if (on) "ON" else "OFF"

    // ---------------------------------------------------------------- pages

    private fun main(rows: ArrayList<Row>) {
        val granted = StoragePermission.has(this)
        if (prefs.romRoot == null || !granted) {
            rows += Row.header("Mula di sini")
            if (!granted) rows += Row("Bagi kebenaran baca fail", "Belum", "RetroFlix perlu kebenaran ini untuk nampak game.", "🔓") { askPermission() }
            if (prefs.romRoot == null) rows += Row("Pilih folder game (ROM)", "Belum pilih",
                "Cari sendiri atau biar RetroFlix cari dalam pendrive.", "📁") { pickRomFolder() }
        }
        rows += Row.header("Bahagian")
        rows += Row(Page.GAMES.title, prefs.romRoot?.let(::shortPath) ?: "Belum pilih", "Folder ROM, imbas semula game", Page.GAMES.icon) { open(Page.GAMES) }
        rows += Row(Page.PICTURES.title, mediaLabel(), "Tempat simpan gambar, muat turun gambar", Page.PICTURES.icon) { open(Page.PICTURES) }
        rows += Row(Page.DISPLAY.title, pictureLabel(), "Saiz skrin, gaya gambar, frameskip, grafik PSP", Page.DISPLAY.icon) { open(Page.DISPLAY) }
        rows += Row(Page.CONTROLLER.title, "${prefs.padMappedModels().size} diset",
            "Set butang mana-mana controller untuk semua game", Page.CONTROLLER.icon) { open(Page.CONTROLLER) }
        rows += Row(Page.EMULATORS.title, null, "Pilih emulator untuk setiap sistem", Page.EMULATORS.icon) { open(Page.EMULATORS) }
        rows += Row(Page.SAVES.title, "Auto save " + onOff(prefs.autoResume), "Save game, simpan & ambil setting", Page.SAVES.icon) { open(Page.SAVES) }
        rows += Row(Page.HELP.title, null, "Simpan log bila game tak jalan", Page.HELP.icon) { open(Page.HELP) }
        rows += Row(Page.ABOUT.title, "v${BuildConfig.VERSION_NAME}", "Semak update", Page.ABOUT.icon) { open(Page.ABOUT) }
    }

    private fun games(rows: ArrayList<Row>) {
        val granted = StoragePermission.has(this)
        rows += Row("Folder game (ROM)", prefs.romRoot?.let(::shortPath) ?: "Belum pilih",
            prefs.romRoot ?: "Tempat semua game kau, dalam pendrive atau TV.", "📁") { pickRomFolder() }
        rows += Row("Kebenaran baca fail", if (granted) "Dibenarkan ✓" else "Belum — tekan OK",
            "RetroFlix perlu kebenaran ini untuk nampak game dalam pendrive.", "🔓") { if (!granted) askPermission() }
        rows += Row("Imbas semula game", null, "Cari game baru yang kau masukkan dalam pendrive.", "🔄") {
            rescan()
            Toast.makeText(this, "Senarai game akan diimbas semula", Toast.LENGTH_SHORT).show()
        }
    }

    private fun pictures(rows: ArrayList<Row>) {
        val where = Sinks.forMedia(this, prefs.romRoot)
        rows += Row.header("Tempat simpan gambar")
        val modes = listOf(
            Triple("custom", "Folder pilihan sendiri", prefs.mediaDir ?: "Belum pilih — tekan OK untuk pilih folder"),
            Triple("rom", "Pendrive (folder game)", "Dalam <folder game>/<sistem>/media, ikut pendrive ke TV lain"),
            Triple("tv", "Memori TV", "Laju, tapi hilang bila app dibuang"),
        )
        for ((id, label, desc) in modes) {
            val on = prefs.mediaMode == id
            rows += Row(label, if (on) "✓ Dipilih" else null, desc, if (on) "🔘" else "⚪") {
                if (id == "custom") pickFolder(FileBrowserActivity.Mode.MEDIA, PICK_MEDIA_FOLDER, prefs.mediaDir)
                else { prefs.mediaMode = id; rescan(); refresh() }
            }
        }
        if (prefs.mediaMode == "custom" && where.kind != Sinks.Kind.CUSTOM) {
            rows += Row("Sekarang disimpan di: ${shortPath(where.base.absolutePath)}", null,
                "Folder pilihan belum ada / tak boleh ditulis, jadi guna tempat ini dulu.", "⚠", dim = true)
        } else {
            rows += Row("Sekarang disimpan di: ${shortPath(where.base.absolutePath)}", null, where.base.absolutePath, "📍", dim = true)
        }
        // The pendrive can't be written directly (Android 9/10): pictures go to RetroFlix's folder or the TV.
        if ((where.kind == Sinks.Kind.APP_FOLDER_USB || where.kind == Sinks.Kind.TV) && prefs.mediaMode == "rom") {
            rows += Row("Benarkan simpan terus dalam folder game", null,
                "Android 9/10: pilih folder ROM dalam skrin Android, kemudian tekan Allow.", "🔑") { askUsbWrite() }
        }
        rows += Row.header("Muat turun")
        rows += Row("Muat turun gambar sendiri", onOff(prefs.autoScrape),
            "Cari gambar dan nama game dari internet (libretro, melalui GitHub).", "⤓") {
            prefs.autoScrape = !prefs.autoScrape
            if (!prefs.autoScrape) ScrapeRunner.stop()
            refresh()
        }
        rows += Row("Cari semula gambar yang tiada", null, "Cuba lagi untuk game yang belum ada gambar.", "🔍") {
            ScrapeRunner.store(this).apply { removeMisses(); save() }
            File(filesDir, "thumbs").deleteRecursively() // fresh picture lists too
            Toast.makeText(this, "Akan dicari bila kau kembali ke senarai game", Toast.LENGTH_SHORT).show()
        }
    }

    private fun display(rows: ArrayList<Row>) {
        rows += Row.header("Paparan masa main")
        val sizes = listOf("original" to "Ikut asal", "full" to "Penuh skrin")
        val size = sizes.indexOfFirst { it.first == prefs.screenSize }.coerceAtLeast(0)
        rows += Row("Saiz skrin game", sizes[size].second,
            if (size == 0) "Bentuk asal konsol, ada jalur hitam di tepi." else "Gambar game diregang penuh skrin TV.", "📺") {
            prefs.screenSize = sizes[(size + 1) % sizes.size].first
            refresh()
        }
        val pictures = listOf("sharp" to "Tajam", "smooth" to "Lembut", "crt" to "TV lama (CRT)", "lcd" to "Skrin LCD")
        val pictureDesc = listOf("Paling ringan dan jelas.", "Piksel dilembutkan sedikit.",
            "Garis macam TV tabung lama.", "Corak grid macam skrin Game Boy.")
        val pic = pictures.indexOfFirst { it.first == prefs.picture }.coerceAtLeast(0)
        rows += Row("Gaya gambar", pictures[pic].second, pictureDesc[pic], "🎨") {
            prefs.picture = pictures[(pic + 1) % pictures.size].first
            refresh()
        }
        rows += Row.header("Kelajuan")
        rows += Row("Frameskip", if (prefs.frameskipAuto) "Auto" else "OFF",
            if (prefs.frameskipAuto) "Langkau frame bila TV lambat, supaya game tak jadi perlahan." else "Semua frame dilukis. Lancar di TV laju sahaja.", "⚡") {
            prefs.frameskipAuto = !prefs.frameskipAuto
            refresh()
        }
        val gles = glesMajor()
        val renderers = listOf("auto" to "Auto", "gpu" to "GPU", "software" to "Software")
        val ren = renderers.indexOfFirst { it.first == prefs.pspRenderer }.coerceAtLeast(0)
        val renDesc = when {
            gles in 1..2 -> "GPU TV ni cuma OpenGL ES $gles: PSP sentiasa guna Software (game 3D perlahan)."
            ren == 0 && prefs.pspGpuFailed -> "GPU TV ini gagal untuk PSP, jadi guna Software (lebih perlahan)."
            ren == 0 -> "Cuba GPU dulu, tukar ke Software sendiri kalau gagal."
            ren == 1 -> "Paling laju, tapi tak jalan di semua TV."
            else -> "Jalan di semua TV, tapi game 3D jadi perlahan."
        }
        val renValue = if (gles in 1..2) "Software" else renderers[ren].second + if (ren == 0 && prefs.pspGpuFailed) " (Software)" else ""
        val speeds = listOf("normal" to "Biasa", "fast" to "Laju", "fastest" to "Paling laju")
        val sp = speeds.indexOfFirst { it.first == prefs.pspSpeed }.let { if (it < 0) 1 else it }
        rows += Row("Kelajuan PSP", speeds[sp].second, when (sp) {
            0 -> "Semua frame dilukis. Cantik tapi perlahan di TV box."
            1 -> "Langkau 1 frame dan buang kesan gambar berat. Gerakan kurang licin, game lagi laju."
            else -> "Langkau 3 frame. Paling laju, tapi gerakan nampak tersentak."
        }, "🚀") {
            prefs.pspSpeed = speeds[(sp + 1) % speeds.size].first
            refresh()
        }
        rows += Row("Grafik PSP", renValue, renDesc, "🎮") {
            prefs.pspRenderer = renderers[(ren + 1) % renderers.size].first
            if (prefs.pspRenderer == "auto") prefs.pspGpuFailed = false // try the GPU again
            refresh()
        }
        val pspLevel = prefs.pspCrashLevel
        if (pspLevel > 0) {
            rows += Row("Cuba PSP lagi", if (pspLevel >= 2) "Disekat" else "Mod selamat",
                if (pspLevel >= 2) "Emulator PSP tertutup sendiri 2 kali di TV ini, jadi PSP tak dibuka. Tekan untuk cuba semula."
                else "Emulator PSP tertutup sendiri tadi, jadi PSP guna setting selamat. Tekan untuk guna setting biasa.", "↻") {
                prefs.pspCrashLevel = 0
                refresh()
            }
        }
        rows += Row("Video latar menu", onOff(prefs.videoEnabled),
            if (prefs.videoEnabled) "Main video game di latar menu." else "Menu paling lancar.", "🎞") {
            prefs.videoEnabled = !prefs.videoEnabled
            refresh()
        }
    }

    private fun setButtons(deviceId: Int) = startActivity(
        Intent(this, ControllerMapActivity::class.java).putExtra(ControllerMapActivity.EXTRA_DEVICE, deviceId))

    private fun controllers(rows: ArrayList<Row>) {
        val saved = prefs.padMappedModels()
        val connected = android.view.InputDevice.getDeviceIds().toList()
            .mapNotNull { android.view.InputDevice.getDevice(it) }
            .filter { !it.isVirtual && (com.chombb.retroflix.play.Controllers.isController(it) ||
                com.chombb.retroflix.play.Controllers.modelKey(it) in saved) }
            .distinctBy { com.chombb.retroflix.play.Controllers.modelKey(it) }
        rows += Row.header("Controller yang disambung")
        if (connected.isEmpty()) rows += Row("Tiada controller dikesan", icon = "·", dim = true,
            desc = "Guna \"Set controller lain\" dan tekan butang controller tu.")
        for (d in connected) {
            val set = com.chombb.retroflix.play.Controllers.modelKey(d) in saved
            rows += Row(d.name ?: "Controller", if (set) "Diset ✓" else "Belum",
                "OK = set butang satu-satu", "🎮") { setButtons(d.id) }
        }
        rows += Row("Set controller lain…", null,
            "Controller tak ada dalam senarai? Tekan OK, kemudian tekan butang pada controller tu.", "➕") { setButtons(-1) }
        rows += Row("Reset semua ke asal", if (saved.isEmpty()) null else "${saved.size} diset",
            "Buang semua butang yang diset. Controller guna susunan asal.", "↺") {
            prefs.clearPadMappings()
            Toast.makeText(this, "Semua controller kembali ke asal", Toast.LENGTH_SHORT).show()
            refresh()
        }
    }

    private fun emulators(rows: ArrayList<Row>) {
        // Only systems that have games, or all if the library isn't scanned yet.
        val present = LibraryCache.read(File(filesDir, "library.txt"))?.second?.map { it.id }?.toSet()
        val systems = Systems.all.filter { present == null || it.id in present }
        if (systems.isEmpty()) rows += Row("Tiada game lagi", icon = "·", dim = true)
        for (sys in systems) {
            val installed = GameLauncher.installedFor(this, sys, prefs)
            val current = GameLauncher.choose(this, sys, prefs)
            val desc = when {
                current == null -> GameLauncher.unavailableReason(this, sys, prefs, GameLauncher.glesMajor(this))
                    ?: "Perlu app ${sys.emulators.firstOrNull()?.label ?: "emulator"}."
                installed.size > 1 -> "${installed.size} pilihan. Tekan OK untuk tukar."
                else -> null
            }
            rows += Row(SystemInfo.of(sys.id).name, current?.label ?: "Tiada", desc, "🕹") {
                if (installed.size > 1) {
                    val next = installed[(installed.indexOf(current) + 1) % installed.size]
                    prefs.setEmulatorId(sys.id, next.id)
                    refresh()
                }
            }
        }
    }

    private fun saves(rows: ArrayList<Row>) {
        val storage = Sinks.choose(this, prefs.romRoot)
        rows += Row.header("Save game")
        rows += Row("Auto save & sambung", onOff(prefs.autoResume),
            "Keluar game bila-bila masa, lain kali sambung tempat sama.", "⏯") {
            prefs.autoResume = !prefs.autoResume
            refresh()
        }
        val (whereValue, whereDesc) = when (storage.kind) {
            Sinks.Kind.ROM_FOLDER, Sinks.Kind.ROM_FOLDER_PERMISSION ->
                "Pendrive ✓" to "Save, save state dan emulator disimpan dalam <folder game>/.retroflix."
            Sinks.Kind.APP_FOLDER_USB -> "Pendrive (folder RetroFlix)" to "Tekan OK untuk benarkan simpan terus dalam folder game."
            else -> "TV" to "Pendrive tak dijumpai / tak boleh ditulis. Tekan OK untuk benarkan."
        }
        rows += Row("Tempat simpan save", whereValue, whereDesc, "💾") {
            if (storage.kind == Sinks.Kind.APP_FOLDER_USB || storage.kind == Sinks.Kind.TV) askUsbWrite()
        }
        rows += Row.header("Setting (profile.txt)")
        rows += Row("Folder simpan setting", prefs.profileDir?.let(::shortPath) ?: "Folder game",
            prefs.profileDir?.let { "Fail: $it/${ProfileSync.PROFILE_FILE} (dan dalam folder game)" }
                ?: "Disimpan dalam <folder game>/.retroflix. Tekan OK untuk pilih folder lain juga.", "📍") {
            pickFolder(FileBrowserActivity.Mode.PROFILE_SAVE, PICK_PROFILE_FOLDER, prefs.profileDir)
        }
        rows += Row("Simpan setting sekarang", null, "Bawa setting kau ke TV lain dengan pendrive yang sama.", "⬆") {
            Thread {
                val where = ProfileSync.saveNow(this)
                runOnUiThread {
                    Toast.makeText(this, if (where.isNotEmpty()) "Setting disimpan:\n${where.joinToString("\n")}"
                        else "Tak dapat simpan: pilih folder game atau folder setting dulu", Toast.LENGTH_LONG).show()
                }
            }.start()
        }
        rows += Row("Ambil setting dari pendrive", null, "Cari profile.txt dalam pendrive secara automatik.", "⬇") {
            ProfileSync.offerRestore(this, quietIfNone = false) { restored -> if (restored) restored() }
        }
        rows += Row("Ambil setting dari fail…", null, "Pilih sendiri fail profile.txt.", "📄") {
            pickFolder(FileBrowserActivity.Mode.PROFILE_LOAD, PICK_PROFILE_FILE, prefs.profileDir ?: prefs.romRoot)
        }
    }

    private fun help(rows: ArrayList<Row>) {
        rows += Row("Folder simpan log", prefs.logDir?.let(::shortPath) ?: "Auto",
            prefs.logDir?.let { "Fail: $it/${DebugLog.FILE_NAME}. Tekan OK untuk tukar." }
                ?: "Tekan OK untuk pilih folder sendiri (memori TV atau pendrive).", "📍") {
            pickFolder(FileBrowserActivity.Mode.LOG, PICK_LOG_FOLDER, prefs.logDir)
        }
        rows += Row("Simpan log sekarang", null,
            prefs.lastLogPath?.let { "Log terakhir: $it" } ?: "Log juga disimpan sendiri bila game error atau tertutup.", "📝") {
            DebugLog.saveAndShow(this, prefs, "Saved from Settings")
            listView.postDelayed({ refresh() }, 1500)
        }
        if (prefs.logDir != null) rows += Row("Guna folder log automatik", null, "Pendrive kalau boleh, kalau tak memori TV.", "↺") {
            prefs.logDir = null
            refresh()
        }
        rows += Row.header("Kalau game tak jalan")
        rows += Row("1. Simpan log, kemudian buka retroflix_log.txt di PC", icon = "·", dim = true)
        rows += Row("2. PSP di Mi Box 3: guna grafik Software (automatik). Game 3D berat memang perlahan.", icon = "·", dim = true)
        rows += Row("3. Fail .7z: unzip dulu di PC. Fail .zip dibuka sendiri.", icon = "·", dim = true)
    }

    private fun about(rows: ArrayList<Row>) {
        rows += Row("Semak update", "v${BuildConfig.VERSION_NAME}", "Cari versi baru RetroFlix dari GitHub.", "⤓") {
            Updater.check(this, quiet = false)
        }
        rows += Row("RetroFlix ${BuildConfig.VERSION_NAME}", null, "Tema: Alekfull ARTFLIX (kegunaan peribadi). Enjin: LibretroDroid.", "ℹ", dim = true)
    }

    // ---------------------------------------------------------------- helpers

    private fun mediaLabel() = when (prefs.mediaMode) {
        "custom" -> prefs.mediaDir?.let(::shortPath) ?: "Pilih folder"
        "tv" -> "Memori TV"
        else -> "Pendrive"
    }

    private fun pictureLabel() = when (prefs.picture) { "smooth" -> "Lembut"; "crt" -> "CRT"; "lcd" -> "LCD"; else -> "Tajam" }

    private fun glesMajor(): Int = runCatching {
        (getSystemService(ACTIVITY_SERVICE) as android.app.ActivityManager).deviceConfigurationInfo.reqGlEsVersion shr 16
    }.getOrDefault(0)

    private fun rescan() {
        File(filesDir, "library.txt").delete()
        prefs.libraryVersion = prefs.libraryVersion + 1
    }

    private fun restored() {
        Toast.makeText(this, "Setting dipulihkan", Toast.LENGTH_SHORT).show()
        refresh()
    }

    @Suppress("DEPRECATION")
    private fun pickFolder(mode: FileBrowserActivity.Mode, request: Int, start: String?) {
        if (!StoragePermission.has(this)) return askPermission()
        startActivityForResult(FileBrowserActivity.intent(this, mode, start), request)
    }

    private fun pickRomFolder() = pickFolder(FileBrowserActivity.Mode.ROM, PICK_ROM_FOLDER, prefs.romRoot?.let { File(it).parent })

    /** "/storage/1A2B-3C4D/GAMES" -> "USB › GAMES" so long paths fit. */
    private fun shortPath(path: String): String {
        val parts = path.trimEnd('/').split('/').filter { it.isNotEmpty() }
        return when {
            parts.size >= 2 && parts[0] == "storage" && parts[1] == "emulated" -> "TV › " + parts.drop(3).joinToString(" › ").ifEmpty { "/" }
            parts.size >= 2 && parts[0] == "storage" -> "USB › " + parts.drop(2).joinToString(" › ").ifEmpty { "/" }
            path.startsWith(filesDir.absolutePath) -> "TV (dalam app)"
            else -> path
        }
    }

    /** Android 9/10 can only write into a USB folder the user picked once in this system screen. */
    @Suppress("DEPRECATION")
    private fun askUsbWrite() {
        val root = prefs.romRoot ?: return
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
        val id = Sinks.expectedTreeId(root)
        if (id != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            i.putExtra(DocumentsContract.EXTRA_INITIAL_URI,
                DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", id))
        }
        try {
            startActivityForResult(i, PICK_USB_TREE)
            Toast.makeText(this, "Pilih folder game ($root), kemudian tekan Allow / Use this folder", Toast.LENGTH_LONG).show()
        } catch (e: ActivityNotFoundException) {
            usbHelp = "TV ini takde skrin kebenaran folder. Data disimpan dalam folder RetroFlix di pendrive (atau TV)."
            refresh()
        }
    }

    private fun askPermission() {
        if (!StoragePermission.request(this)) {
            showAdbHelp = true
            refresh()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK) return
        val path = data?.getStringExtra(FileBrowserActivity.EXTRA_PATH)
        when (requestCode) {
            PICK_ROM_FOLDER -> path?.let {
                prefs.romRoot = it
                Toast.makeText(this, "Folder game: $it", Toast.LENGTH_LONG).show()
            }
            PICK_MEDIA_FOLDER -> path?.let {
                prefs.mediaDir = it
                prefs.mediaMode = "custom"
                rescan()
                Toast.makeText(this, "Gambar akan disimpan dalam:\n$it", Toast.LENGTH_LONG).show()
            }
            PICK_LOG_FOLDER -> path?.let { dir ->
                Thread {
                    val ok = DebugLog.canWrite(this, prefs, File(dir))
                    runOnUiThread {
                        if (ok) {
                            prefs.logDir = dir
                            Toast.makeText(this, "Log akan disimpan di:\n$dir", Toast.LENGTH_LONG).show()
                        } else {
                            Toast.makeText(this, "Android tak bagi tulis dalam folder tu. Pilih folder lain.", Toast.LENGTH_LONG).show()
                        }
                        refresh()
                    }
                }.start()
            }
            PICK_PROFILE_FOLDER -> path?.let {
                prefs.profileDir = it
                Thread { ProfileSync.saveNow(this) }.start()
                Toast.makeText(this, "Setting akan disimpan juga dalam:\n$it", Toast.LENGTH_LONG).show()
            }
            PICK_PROFILE_FILE -> path?.let { file ->
                if (ProfileSync.restore(this, File(file))) restored()
                else Toast.makeText(this, "Itu bukan fail setting RetroFlix", Toast.LENGTH_LONG).show()
            }
            PICK_USB_TREE -> {
                val tree = data?.data ?: return
                val root = prefs.romRoot ?: return
                val expected = Sinks.expectedTreeId(root)
                if (expected != null && Sinks.treeId(tree) != expected) {
                    Toast.makeText(this, "Itu folder lain. Sila pilih: $root", Toast.LENGTH_LONG).show()
                    return
                }
                try {
                    contentResolver.takePersistableUriPermission(tree,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                    prefs.setUsbTree(root, tree)
                    Toast.makeText(this, "Siap: gambar, senarai game dan save disimpan dalam folder game", Toast.LENGTH_LONG).show()
                } catch (e: SecurityException) {
                    Toast.makeText(this, "Android tak bagi tulis di situ", Toast.LENGTH_LONG).show()
                }
            }
        }
        refresh()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refresh()
    }

    companion object {
        private const val EXTRA_PAGE = "page"
        private const val PICK_ROM_FOLDER = 1
        private const val PICK_USB_TREE = 2
        private const val PICK_LOG_FOLDER = 3
        private const val PICK_MEDIA_FOLDER = 4
        private const val PICK_PROFILE_FOLDER = 5
        private const val PICK_PROFILE_FILE = 6
    }
}
