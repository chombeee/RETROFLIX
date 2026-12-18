package com.chombb.retroflix

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import android.view.TextureView
import android.view.View
import android.view.WindowManager
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.chombb.retroflix.core.RecentGames
import com.bumptech.glide.Glide
import com.bumptech.glide.MemoryCategory
import com.chombb.retroflix.core.Game
import com.chombb.retroflix.core.LibraryCache
import com.chombb.retroflix.core.Overlay
import com.chombb.retroflix.core.RomScanner
import com.chombb.retroflix.core.SystemEntry
import com.chombb.retroflix.core.SystemInfo
import com.chombb.retroflix.core.Systems
import com.chombb.retroflix.launch.GameLauncher
import com.chombb.retroflix.play.GameActivity
import com.chombb.retroflix.scrape.ScrapeRunner
import com.chombb.retroflix.settings.Prefs
import com.chombb.retroflix.settings.SettingsActivity
import com.chombb.retroflix.settings.StoragePermission
import com.chombb.retroflix.ui.BgSwitcher
import com.chombb.retroflix.ui.Fonts
import com.chombb.retroflix.ui.Images
import com.chombb.retroflix.ui.CardAdapter
import com.chombb.retroflix.ui.VideoBg
import com.chombb.retroflix.storage.ProfileSync
import com.chombb.retroflix.update.Updater
import java.io.File
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/**
 * One screen, two modes. SYSTEMS = main menu: console cards (left/right) and a "Baru dimain" row.
 * GAMES = one console's games: big picture and info on top, a row of all its games and a row of
 * the ones played lately below. Consoles this TV can't play stay listed, drawn grey.
 */
class MainActivity : Activity(), ScrapeRunner.Listener {
    private enum class Mode { SYSTEMS, GAMES }
    /** Which row has the remote's focus: the main one (consoles / all games) or "Baru dimain". */
    private enum class Row { MAIN, RECENT }

    private lateinit var prefs: Prefs
    private lateinit var bgs: BgSwitcher
    private lateinit var video: VideoBg
    private lateinit var dim: View
    private lateinit var scrimLeft: View
    private lateinit var scrimRows: View
    private lateinit var sysPane: View
    private lateinit var gamePane: View
    private lateinit var sysList: RecyclerView
    private lateinit var recentList: RecyclerView
    private lateinit var gameList: RecyclerView
    private lateinit var recentList2: RecyclerView
    private lateinit var sysName: TextView
    private lateinit var sysMeta: TextView
    private lateinit var recentLabel2: TextView
    private lateinit var rowCount: TextView
    private lateinit var title: TextView
    private lateinit var gameLogo: ImageView
    private lateinit var meta: TextView
    private lateinit var desc: TextView
    private lateinit var btnPlay: TextView
    private lateinit var btnSecond: TextView
    private lateinit var crumb: TextView
    private lateinit var footer: TextView
    private lateinit var settingsBtn: TextView
    /** The ⚙ SETTING button is highlighted (OK opens Settings, DOWN goes back to the list). */
    private var settingsFocus = false
    private lateinit var message: TextView

    private val sysAdapter = CardAdapter(CardAdapter.Kind.CONSOLE)
    private val recentAdapter = CardAdapter(CardAdapter.Kind.RECENT)
    private val gameAdapter = CardAdapter(CardAdapter.Kind.GAME)
    private val recentAdapter2 = CardAdapter(CardAdapter.Kind.RECENT)
    private val handler = Handler(Looper.getMainLooper())
    /** The thread reading the library; named, so a stuck-loading log can show what it is doing. */
    @Volatile private var ioThread: Thread? = null
    private val io: ExecutorService = Executors.newSingleThreadExecutor { r ->
        Thread(r, "library").also { ioThread = it }
    }
    /** Bumped for every library load; the watchdog only reports the load it was started for. */
    @Volatile private var loadId = 0
    @Volatile private var loadedOk = 0
    /** What the library thread is doing now, shown on screen and written into a stuck-loading log. */
    @Volatile private var loadStep = ""

    /** Library as scanned from disk; [systems] is this plus downloaded artwork. */
    private var raw: List<SystemEntry> = emptyList()
    private var systems: List<SystemEntry> = emptyList()
    private var scrapeStatus = ""
    private var lastOverlayAt = 0
    private var mode = Mode.SYSTEMS
    private var row = Row.MAIN
    private var sysIndex = 0
    private var gameIndex = 0
    private var recentIndex = 0
    /** Last game picked in each console, so going back in starts where you were. */
    private val lastGameIndex = HashMap<String, Int>()
    /** "Baru dimain": all consoles (main menu) and the open console only (game list). */
    private var recentAll: List<Pair<SystemEntry, Game>> = emptyList()
    private var recentSys: List<Pair<SystemEntry, Game>> = emptyList()
    /** Why a console can't be played on this TV (null = it can); worked out once per visit. */
    private val unavailable = HashMap<String, String>()
    private var glesMajor = 0
    private var density = 1f
    private var loadedRoot: String? = null
    private var loadedVersion = -1
    private var needsSetup = false
    private var autoOpenedSettings = false
    private var profileChecked = false
    private var lastBackAt = 0L

    private val imageTask = Runnable { loadImages() }
    private val videoTask = Runnable { playVideo() }

    /** Preview while a game is focused: gameplay picture and title screen take turns. */
    private var slides: List<String> = emptyList()
    private var slideIndex = 0
    private val slideTask = object : Runnable {
        override fun run() {
            if (slides.size < 2) return
            slideIndex = (slideIndex + 1) % slides.size
            bgs.show(slides[slideIndex])
            handler.postDelayed(this, SLIDE_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        Fonts.apply(findViewById(android.R.id.content))
        prefs = Prefs(this)
        Glide.get(this).setMemoryCategory(MemoryCategory.LOW)
        Images.lowRam = RetroFlixApp.isLowRam(this)
        density = resources.displayMetrics.density
        glesMajor = GameLauncher.glesMajor(this)

        bgs = BgSwitcher(findViewById(R.id.bg), findViewById(R.id.bg2))
        video = VideoBg(this, findViewById<TextureView>(R.id.video))
        dim = findViewById(R.id.dim)
        scrimLeft = findViewById(R.id.scrimLeft)
        scrimRows = findViewById(R.id.scrimRows)
        sysPane = findViewById(R.id.sysPane)
        gamePane = findViewById(R.id.gamePane)
        sysName = findViewById(R.id.sysName)
        sysMeta = findViewById(R.id.sysMeta)
        recentLabel2 = findViewById(R.id.recentLabel2)
        rowCount = findViewById(R.id.rowCount)
        title = findViewById(R.id.title)
        gameLogo = findViewById(R.id.gameLogo)
        meta = findViewById(R.id.meta)
        desc = findViewById(R.id.desc)
        btnPlay = findViewById(R.id.btnPlay)
        btnSecond = findViewById(R.id.btnSecond)
        crumb = findViewById(R.id.crumb)
        footer = findViewById(R.id.footer)
        settingsBtn = findViewById(R.id.settingsBtn)
        settingsBtn.setOnClickListener { openSettings() }
        message = findViewById(R.id.message)

        sysList = setupRow(R.id.sysList, sysAdapter)
        recentList = setupRow(R.id.recentList, recentAdapter)
        gameList = setupRow(R.id.gameList, gameAdapter)
        recentList2 = setupRow(R.id.recentList2, recentAdapter2)
        sysList.addOnLayoutChangeListener { _, left, _, right, _, oldLeft, _, oldRight, _ ->
            if (right - left != oldRight - oldLeft) {
                // Padding lets the first and last consoles sit in the middle too.
                val pad = ((right - left) - sysAdapter.itemWidthPx(density)) / 2
                sysList.setPadding(pad, 0, pad, 0)
                sysList.post { scrollRows() }
            }
        }
    }

    private fun setupRow(id: Int, adapter: CardAdapter): RecyclerView {
        val list = findViewById<RecyclerView>(id)
        list.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        list.itemAnimator = null
        list.adapter = adapter
        return list
    }

    override fun onResume() {
        super.onResume()
        if (!prefs.pspBootFixSeen) {
            // The PSP crashes came from one bug, fixed now: unblock PSP once.
            prefs.pspBootFixSeen = true
            prefs.pspCrashLevel = 0
        }
        checkGameCrash()
        unavailable.clear() // an emulator app may have been installed meanwhile
        ScrapeRunner.listener = this
        Updater.checkOnStart(this)
        refreshState()
    }

    private fun refreshState() {
        val root = prefs.romRoot
        when {
            root == null -> {
                setupNeeded("Selamat datang ke RetroFlix!\n\nPilih folder game (ROM) dalam pendrive atau memori TV.\n\nTekan OK untuk buka Setting.")
                if (StoragePermission.has(this) && !profileChecked) {
                    // Fresh install: a pendrive used with RetroFlix before carries the whole setup.
                    profileChecked = true
                    ProfileSync.offerRestore(this, quietIfNone = true) { restored ->
                        if (restored) refreshState()
                        else if (!autoOpenedSettings) { autoOpenedSettings = true; openSettings() }
                    }
                } else if (!autoOpenedSettings) { autoOpenedSettings = true; openSettings() }
            }
            !StoragePermission.has(this) ->
                setupNeeded("RetroFlix perlu kebenaran baca fail untuk nampak game kau.\n\nTekan OK untuk buka Setting.")
            root != loadedRoot || prefs.libraryVersion != loadedVersion -> {
                needsSetup = false
                loadLibrary(root)
            }
            else -> {
                needsSetup = false
                // Back from a game or Settings: images were released, load them again.
                display(Overlay.apply(raw, ScrapeRunner.store(this).snapshot()))
                maybeStartScrape()
            }
        }
    }

    override fun onStop() {
        super.onStop()
        // Don't compete with the emulator for CPU or USB bandwidth; resumes on return.
        ScrapeRunner.stop()
        ScrapeRunner.listener = null
        handler.removeCallbacksAndMessages(null)
        video.release()
    }

    override fun onDestroy() {
        super.onDestroy()
        io.shutdownNow()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        Glide.get(this).trimMemory(level)
        // RAM is running out while the list is on screen: stop downloading pictures and drop
        // cached ones, before Android has to kill the app (Mi Box 3). Resumes next time.
        if (level >= android.content.ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW &&
            level < android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) {
            ScrapeRunner.stop()
            Glide.get(this).clearMemory()
            handler.postDelayed({ maybeStartScrape() }, SCRAPE_RETRY_MS)
        }
    }

    // ---------------------------------------------------------------- library

    private fun loadLibrary(root: String) {
        loadedRoot = root
        loadedVersion = prefs.libraryVersion
        if (systems.isEmpty()) showMessage("Memuatkan senarai game…")
        val cacheFile = File(filesDir, "library.txt")
        val rootDir = File(root)
        val id = ++loadId
        startLoadWatchdog(id, root)
        fun step(text: String, onScreen: Boolean = false) {
            loadStep = text
            if (onScreen) post(root) { if (systems.isEmpty() && loadId == id) showMessage("Memuatkan senarai game…\n\n$text") }
        }
        io.execute {
            try {
                step("Baca senarai simpanan")
                val cached = LibraryCache.read(cacheFile)?.takeIf { it.first.startsWith(rootDir.absolutePath) }
                if (cached != null && cached.second.isNotEmpty()) post(root) { show(cached.second) }
                step("Buka folder $root", onScreen = true)
                if (!rootDir.isDirectory) {
                    post(root) { showMessage("Folder game tak dijumpai:\n$root\n\nCucuk pendrive, atau pilih folder lain dalam Setting.") }
                    return@execute
                }
                step("Semak folder sistem")
                val sig = LibraryCache.signature(rootDir)
                if (cached?.first == sig) {
                    loadedOk = id
                    post(root) { maybeStartScrape() }
                    return@execute
                }
                // The picture download uses the same pendrive: pause it while the list is read
                // (it starts again right after, in maybeStartScrape).
                com.chombb.retroflix.scrape.ScrapeRunner.stop()
                step("Cari folder gambar")
                val mediaRoots = com.chombb.retroflix.storage.Sinks.mediaRoots(this, root)
                val fresh = RomScanner.scan(rootDir, mediaRoots) { sysId, n, total ->
                    step("Mengimbas ${SystemInfo.of(sysId).name}…  ($n / $total)", onScreen = true)
                }
                step("Simpan senarai")
                runCatching { LibraryCache.write(cacheFile, sig, fresh) }
                loadedOk = id
                post(root) { show(fresh); maybeStartScrape() }
            } catch (e: Throwable) {
                loadedOk = id
                post(root) { showMessage("Tak dapat baca game:\n${e.message ?: e.javaClass.simpleName}") }
            }
        }
    }

    /**
     * If loading the library takes too long, saves a log showing exactly where the app waits
     * (the library thread and the screen thread), and says where the log went. Runs on its own
     * thread, so it works even when the screen itself is stuck.
     */
    private fun startLoadWatchdog(id: Int, root: String) {
        val app = applicationContext
        val mainThread = Looper.getMainLooper().thread
        Thread({
            try { Thread.sleep(LOAD_WATCHDOG_MS) } catch (e: InterruptedException) { return@Thread }
            if (loadedOk == id || loadId != id || isFinishing) return@Thread
            val report = buildString {
                appendLine("Library loading stuck for ${LOAD_WATCHDOG_MS / 1000} s. Folder: $root. Step: $loadStep")
                for (t in listOfNotNull(ioThread, mainThread)) {
                    appendLine("--- thread ${t.name} (${t.state})")
                    t.stackTrace.forEach { appendLine("    at $it") }
                }
            }
            android.util.Log.w("RetroFlix", report)
            val path = com.chombb.retroflix.play.DebugLog.save(app, Prefs(app), report)
            post(root) {
                if (systems.isEmpty() && loadId == id && loadedOk != id) showMessage("Masih memuatkan…\n\n$loadStep\n\n" +
                    (if (path != null) "Log disimpan:\n$path\nHantar fail ni untuk semakan." else "Log tak dapat disimpan."))
            }
        }, "load-watchdog").start()
    }

    /** Runs on the UI thread only if the ROM folder hasn't changed meanwhile. */
    private fun post(root: String, block: () -> Unit) = runOnUiThread { if (loadedRoot == root && !isFinishing) block() }

    private fun show(newRaw: List<SystemEntry>) {
        raw = newRaw
        display(Overlay.apply(newRaw, ScrapeRunner.store(this).snapshot()))
    }

    private fun display(newSystems: List<SystemEntry>) {
        val curSys = systems.getOrNull(sysIndex)?.id
        val curRom = currentSystem()?.games?.getOrNull(gameIndex)?.romPath
        val curRecent = focusedRecent()?.second?.romPath
        systems = newSystems
        if (newSystems.isEmpty()) {
            mode = Mode.SYSTEMS
            row = Row.MAIN
            sysAdapter.submit(emptyList(), 0)
            recentAdapter.submit(emptyList(), 0)
            sysPane.visibility = View.INVISIBLE
            showMessage("Tiada game dalam:\n$loadedRoot\n\nFolder ni patut ada folder sistem seperti snes, psx, psp, gba…\nSetting → Game & folder → Folder game → \"Cari folder ROM automatik\".")
            return
        }
        hideMessage()
        sysIndex = newSystems.indexOfFirst { it.id == curSys }.coerceAtLeast(0)
        if (mode == Mode.GAMES) {
            if (newSystems[sysIndex].id != curSys) { mode = Mode.SYSTEMS; row = Row.MAIN }
            else gameIndex = newSystems[sysIndex].games.indexOfFirst { it.romPath == curRom }.coerceAtLeast(0)
        }
        loadRecent()
        val recent = if (mode == Mode.SYSTEMS) recentAll else recentSys
        recentIndex = recent.indexOfFirst { it.second.romPath == curRecent }.coerceAtLeast(0)
        if (row == Row.RECENT && recent.isEmpty()) row = Row.MAIN
        render()
    }

    /** Looks up the games played lately (paths saved in Prefs) in the library on screen. */
    private fun loadRecent() {
        val paths = prefs.recentGames
        if (paths.isEmpty()) { recentAll = emptyList(); recentSys = emptyList(); return }
        val wanted = paths.toHashSet()
        val found = HashMap<String, Pair<SystemEntry, Game>>()
        for (sys in systems) for (g in sys.games) if (g.romPath in wanted) found.putIfAbsent(g.romPath, sys to g)
        val all = paths.mapNotNull { found[it] }
        recentAll = all.take(RECENT_MENU)
        val open = currentSystem()?.id
        recentSys = all.filter { it.first.id == open }.take(RECENT_GAMES)
    }

    // ---------------------------------------------------------------- rendering

    private fun currentSystem(): SystemEntry? = systems.getOrNull(sysIndex)
    private fun recentRow() = if (mode == Mode.SYSTEMS) recentAll else recentSys
    private fun focusedRecent(): Pair<SystemEntry, Game>? = if (row == Row.RECENT) recentRow().getOrNull(recentIndex) else null

    /** The game the remote is on (and its console), or null on a console card. */
    private fun focused(): Pair<SystemEntry, Game>? = when {
        row == Row.RECENT -> focusedRecent()
        mode == Mode.GAMES -> currentSystem()?.let { s -> s.games.getOrNull(gameIndex)?.let { s to it } }
        else -> null
    }
    private fun currentGame(): Game? = focused()?.second

    /** Cached per console ("" = playable): asked for every card, and the check asks Android about apps. */
    private fun reasonFor(systemId: String): String? = unavailable.getOrPut(systemId) {
        Systems.byId(systemId)?.let { GameLauncher.unavailableReason(this, it, prefs, glesMajor) } ?: ""
    }.ifEmpty { null }

    private fun gameCard(sys: SystemEntry, g: Game) =
        CardAdapter.Item(g.image ?: g.title ?: g.fanart ?: Images.systemBg(sys.id), null, g.name, reasonFor(sys.id) != null)

    private fun render() {
        val sys = currentSystem() ?: return
        val inMenu = mode == Mode.SYSTEMS
        sysPane.visibility = if (inMenu) View.VISIBLE else View.GONE
        gamePane.visibility = if (inMenu) View.GONE else View.VISIBLE
        dim.visibility = if (inMenu) View.VISIBLE else View.GONE
        scrimLeft.visibility = if (inMenu) View.GONE else View.VISIBLE
        scrimRows.visibility = if (inMenu) View.GONE else View.VISIBLE
        if (inMenu) {
            sysAdapter.submit(systems.map {
                CardAdapter.Item(Images.systemBg(it.id), Images.systemLogo(it.id), SystemInfo.of(it.id).name, reasonFor(it.id) != null)
            }, sysIndex)
            recentAdapter.submit(recentAll.map { (s, g) -> gameCard(s, g) }, recentIndex)
            val show = if (recentAll.isEmpty()) View.INVISIBLE else View.VISIBLE
            recentList.visibility = show
        } else {
            gameAdapter.submit(sys.games.map { gameCard(sys, it) }, gameIndex)
            recentAdapter2.submit(recentSys.map { (s, g) -> gameCard(s, g) }, recentIndex)
            recentLabel2.text = "Baru dimain di ${SystemInfo.of(sys.id).name}"
            val show = if (recentSys.isEmpty()) View.INVISIBLE else View.VISIBLE
            recentLabel2.visibility = show
            recentList2.visibility = show
        }
        applyRowFocus()
        scrollRows()
        updateCrumb()
        updateSelection(immediate = true)
    }

    private fun applyRowFocus() {
        sysAdapter.active = mode == Mode.SYSTEMS && row == Row.MAIN && !settingsFocus
        recentAdapter.active = mode == Mode.SYSTEMS && row == Row.RECENT && !settingsFocus
        gameAdapter.active = mode == Mode.GAMES && row == Row.MAIN
        recentAdapter2.active = mode == Mode.GAMES && row == Row.RECENT
        footer.text = when {
            settingsFocus -> "OK  buka Setting        ▼  kembali"
            mode == Mode.SYSTEMS && row == Row.MAIN ->
                "◀ ▶  pilih konsol        OK  masuk" + (if (recentAll.isEmpty()) "" else "        ▼  baru dimain") + "        ▲  Setting"
            mode == Mode.SYSTEMS -> "◀ ▶  pilih game        OK  terus main        ▲  pilih konsol"
            row == Row.MAIN -> "◀ ▶  pilih game        OK  main" + (if (recentSys.isEmpty()) "" else "        ▼  baru dimain") +
                "        L1 / R1  lompat 10        BACK  balik ke konsol"
            else -> "◀ ▶  pilih game        OK  main        ▲  semua game        BACK  balik ke konsol"
        }
    }

    /** Keeps the selected card on screen: consoles in the middle, games second from the left. */
    private fun scrollRows() {
        (sysList.layoutManager as LinearLayoutManager).scrollToPositionWithOffset(sysIndex, 0)
        fun keepSecond(list: RecyclerView, adapter: CardAdapter, i: Int) {
            (list.layoutManager as LinearLayoutManager)
                .scrollToPositionWithOffset(i, if (i == 0) 0 else adapter.itemWidthPx(density))
        }
        if (mode == Mode.GAMES) keepSecond(gameList, gameAdapter, gameIndex)
        keepSecond(recentList, recentAdapter, if (mode == Mode.SYSTEMS) recentIndex else 0)
        keepSecond(recentList2, recentAdapter2, if (mode == Mode.GAMES) recentIndex else 0)
    }

    private fun rowSize() = when {
        row == Row.RECENT -> recentRow().size
        mode == Mode.SYSTEMS -> systems.size
        else -> currentSystem()?.games?.size ?: 0
    }

    private fun rowIndex() = when {
        row == Row.RECENT -> recentIndex
        mode == Mode.SYSTEMS -> sysIndex
        else -> gameIndex
    }

    private fun rowAdapter() = when {
        row == Row.RECENT -> if (mode == Mode.SYSTEMS) recentAdapter else recentAdapter2
        mode == Mode.SYSTEMS -> sysAdapter
        else -> gameAdapter
    }

    private fun move(delta: Int, wrap: Boolean) {
        val n = rowSize()
        if (n == 0) return
        val raw = rowIndex() + delta
        val i = if (wrap) ((raw % n) + n) % n else raw.coerceIn(0, n - 1)
        if (i == rowIndex()) return
        when {
            row == Row.RECENT -> recentIndex = i
            mode == Mode.SYSTEMS -> sysIndex = i
            else -> gameIndex = i
        }
        rowAdapter().select(i)
        scrollRows()
        updateCrumb()
        updateSelection(immediate = false)
    }

    private fun setRow(r: Row) {
        if (r == row) return
        if (r == Row.RECENT && recentRow().isEmpty()) return
        row = r
        if (r == Row.RECENT) {
            recentIndex = 0
            rowAdapter().select(0)
        }
        applyRowFocus()
        scrollRows()
        updateCrumb()
        updateSelection(immediate = false)
    }

    /** Text updates at once; images wait until the selection settles (spec: 150 ms), video longer. */
    private fun updateSelection(immediate: Boolean) {
        handler.removeCallbacks(imageTask)
        handler.removeCallbacks(videoTask)
        handler.removeCallbacks(slideTask)
        slides = emptyList()
        video.stop()
        val sys = currentSystem() ?: return
        val picked = focused()
        if (mode == Mode.SYSTEMS) {
            // The big text always names the console: a "Baru dimain" card carries its own name.
            val info = SystemInfo.of(sys.id)
            val reason = reasonFor(sys.id)
            sysName.text = info.name
            sysName.setTextColor(if (reason != null) GREY else WHITE)
            val heavy = if (Systems.byId(sys.id)?.heavy == true) "Berat untuk TV box kecil" else ""
            sysMeta.text = reason ?: join("${sys.games.size} game", info.year, info.maker, heavy)
            if (row == Row.RECENT) return // same console picture; nothing else to load
        } else if (picked != null) {
            val (s, game) = picked
            title.text = game.name
            title.visibility = if (game.marquee != null) View.INVISIBLE else View.VISIBLE
            gameLogo.visibility = if (game.marquee != null) View.VISIBLE else View.GONE
            if (game.marquee == null) Images.clear(gameLogo)
            meta.text = join(game.year, game.developer)
            val reason = reasonFor(s.id)
            desc.text = reason ?: game.desc
            btnPlay.text = if (reason != null) "✕  TAK BOLEH MAIN" else "▶  MAIN"
            btnPlay.alpha = if (reason != null) 0.5f else 1f
            btnSecond.visibility = if (game.genre.isBlank()) View.GONE else View.VISIBLE
            btnSecond.text = game.genre
        }
        if (immediate) loadImages() else handler.postDelayed(imageTask, IMAGE_DELAY_MS)
        if (picked?.second?.video != null && prefs.videoEnabled && mode == Mode.GAMES) handler.postDelayed(videoTask, VIDEO_DELAY_MS)
    }

    private fun loadImages() {
        val sys = currentSystem() ?: return
        val picked = focused()
        if (picked == null || mode == Mode.SYSTEMS) {
            bgs.show(Images.systemBg(sys.id))
            Images.preloadBg(this, systems.getOrNull(sysIndex + 1)?.let { Images.systemBg(it.id) })
            Images.preloadBg(this, systems.getOrNull(sysIndex - 1)?.let { Images.systemBg(it.id) })
        } else {
            val (s, game) = picked
            // No pictures yet: this game jumps to the front of the download queue.
            if (game.image == null && game.fanart == null && game.title == null) ScrapeRunner.prioritize(game.romPath)
            slides = listOfNotNull(bgFor(s, game), game.title).distinct()
            slideIndex = 0
            bgs.show(slides[0])
            // A video (if present and enabled) is the preview instead; otherwise alternate pictures.
            val videoPreview = game.video != null && prefs.videoEnabled
            if (slides.size > 1 && !videoPreview) handler.postDelayed(slideTask, SLIDE_MS)
            game.title?.let { Images.preloadBg(this, it) }
            game.marquee?.let { src ->
                Images.logo(gameLogo, src, 680, 172) {
                    if (currentGame() === game) { gameLogo.visibility = View.GONE; title.visibility = View.VISIBLE }
                }
            }
            if (row == Row.MAIN) {
                sys.games.getOrNull(gameIndex + 1)?.let { Images.preloadBg(this, bgFor(sys, it)) }
                sys.games.getOrNull(gameIndex - 1)?.let { Images.preloadBg(this, bgFor(sys, it)) }
            }
        }
    }

    private fun bgFor(sys: SystemEntry, g: Game) = g.fanart ?: g.image ?: Images.systemBg(sys.id)

    private fun playVideo() {
        currentGame()?.video?.let { video.play(it) }
    }

    private fun join(vararg parts: String) = parts.filter { it.isNotBlank() }.joinToString("   ·   ")

    // ---------------------------------------------------------------- artwork download

    /** Pictures left in the running job (0 when none is running). */
    private var scrapeLeft = 0

    private fun maybeStartScrape() {
        val root = loadedRoot ?: return
        if (prefs.autoScrape && raw.isNotEmpty()) ScrapeRunner.start(this, raw, root)
    }

    override fun onScrapeGameDone(romPath: String) {
        // The game on screen just got its pictures: show them right away.
        if (currentGame()?.romPath == romPath) {
            lastOverlayAt = -OVERLAY_EVERY // also counts as a refresh for the batch logic
            display(Overlay.apply(raw, ScrapeRunner.store(this).snapshot()))
        }
    }

    override fun onScrapeProgress(done: Int, total: Int) {
        // Keep the TV awake while pictures download, so the screen saver doesn't pause them.
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // Count what is left: a job that pauses and starts again (game, low RAM, network) carries
        // on with the rest, so this number only goes down instead of jumping back to 1.
        scrapeLeft = (total - done).coerceAtLeast(0)
        scrapeStatus = "Muat turun gambar · tinggal $scrapeLeft"
        // Show new pictures as they arrive, without rebuilding the screen on every single one.
        if (done - lastOverlayAt >= OVERLAY_EVERY || done == total) {
            lastOverlayAt = done
            display(Overlay.apply(raw, ScrapeRunner.store(this).snapshot()))
        } else {
            updateCrumb()
        }
    }

    override fun onScrapeFinished() {
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        scrapeStatus = ""
        // Stopped early (network or low RAM) with pictures still to fetch: try again a bit later.
        if (scrapeLeft > 0) handler.postDelayed({ maybeStartScrape() }, SCRAPE_RETRY_MS)
        scrapeLeft = 0
        lastOverlayAt = 0
        if (raw.isNotEmpty()) display(Overlay.apply(raw, ScrapeRunner.store(this).snapshot()))
    }

    private fun updateCrumb() {
        val sys = currentSystem() ?: return
        if (mode == Mode.GAMES) {
            val n = if (row == Row.RECENT) recentSys.size else sys.games.size
            val i = if (row == Row.RECENT) recentIndex else gameIndex
            rowCount.text = "${i + 1} / $n"
        }
        crumb.text = listOf(if (mode == Mode.GAMES) SystemInfo.of(sys.id).name else "", scrapeStatus)
            .filter { it.isNotBlank() }.joinToString("   ·   ")
    }

    // ---------------------------------------------------------------- input

    private fun setSettingsFocus(on: Boolean) {
        settingsFocus = on
        settingsBtn.isSelected = on
        applyRowFocus()
    }

    private fun isOk(k: Int) = k == KeyEvent.KEYCODE_DPAD_CENTER || k == KeyEvent.KEYCODE_ENTER ||
        k == KeyEvent.KEYCODE_NUMPAD_ENTER || k == KeyEvent.KEYCODE_BUTTON_A
    private fun isBack(k: Int) = k == KeyEvent.KEYCODE_BACK || k == KeyEvent.KEYCODE_BUTTON_B || k == KeyEvent.KEYCODE_ESCAPE
    private fun isMenu(k: Int) = k == KeyEvent.KEYCODE_MENU || k == KeyEvent.KEYCODE_BUTTON_START ||
        k == KeyEvent.KEYCODE_BUTTON_SELECT || k == KeyEvent.KEYCODE_SETTINGS

    override fun onKeyDown(keyCode: Int, event: KeyEvent): Boolean {
        val first = event.repeatCount == 0
        if (settingsFocus) {
            when {
                isOk(keyCode) || isMenu(keyCode) -> if (first) { setSettingsFocus(false); openSettings() }
                isBack(keyCode) -> if (first) back()
                keyCode == KeyEvent.KEYCODE_DPAD_DOWN || keyCode == KeyEvent.KEYCODE_DPAD_LEFT ||
                    keyCode == KeyEvent.KEYCODE_DPAD_RIGHT -> setSettingsFocus(false)
                else -> return super.onKeyDown(keyCode, event)
            }
            return true
        }
        if (needsSetup) {
            if (isOk(keyCode) || isMenu(keyCode)) { if (first) openSettings(); return true }
            if (isBack(keyCode)) { if (first) back(); return true }
            return super.onKeyDown(keyCode, event)
        }
        when {
            keyCode == KeyEvent.KEYCODE_DPAD_LEFT -> move(-1, wrap = first && mode == Mode.SYSTEMS && row == Row.MAIN)
            keyCode == KeyEvent.KEYCODE_DPAD_RIGHT -> move(1, wrap = first && mode == Mode.SYSTEMS && row == Row.MAIN)
            keyCode == KeyEvent.KEYCODE_BUTTON_L1 || keyCode == KeyEvent.KEYCODE_PAGE_UP -> move(-JUMP, wrap = false)
            keyCode == KeyEvent.KEYCODE_BUTTON_R1 || keyCode == KeyEvent.KEYCODE_PAGE_DOWN -> move(JUMP, wrap = false)
            keyCode == KeyEvent.KEYCODE_DPAD_UP -> if (first) {
                if (row == Row.RECENT) setRow(Row.MAIN)
                else if (mode == Mode.SYSTEMS) setSettingsFocus(true)
            }
            keyCode == KeyEvent.KEYCODE_DPAD_DOWN -> if (first) setRow(Row.RECENT)
            isOk(keyCode) -> if (first) enter()
            isBack(keyCode) -> if (first) back()
            isMenu(keyCode) -> if (first) openSettings()
            else -> return super.onKeyDown(keyCode, event)
        }
        return true
    }

    private fun enter() {
        val sys = currentSystem() ?: return
        val picked = focused()
        if (picked != null) { launch(picked.first, picked.second); return }
        // A console card.
        reasonFor(sys.id)?.let { Toast.makeText(this, it, Toast.LENGTH_LONG).show(); return }
        mode = Mode.GAMES
        row = Row.MAIN
        gameIndex = (lastGameIndex[sys.id] ?: 0).coerceIn(0, (sys.games.size - 1).coerceAtLeast(0))
        loadRecent()
        recentIndex = 0
        render()
    }

    private fun back() {
        if (mode == Mode.SYSTEMS && row == Row.RECENT) { setRow(Row.MAIN); return }
        if (mode == Mode.GAMES) {
            currentSystem()?.let { lastGameIndex[it.id] = gameIndex }
            mode = Mode.SYSTEMS
            row = Row.MAIN
            loadRecent()
            recentIndex = 0
            render()
            return
        }
        val now = SystemClock.uptimeMillis()
        if (now - lastBackAt < 2000) finish()
        else {
            lastBackAt = now
            setSettingsFocus(true) // remote without MENU: BACK shows the way to Settings
            Toast.makeText(this, "OK = buka Setting      BACK sekali lagi = keluar", Toast.LENGTH_SHORT).show()
        }
    }

    private fun launch(entry: SystemEntry, game: Game) {
        reasonFor(entry.id)?.let { Toast.makeText(this, it, Toast.LENGTH_LONG).show(); return }
        // A PSP disc listed under PlayStation (or the other way round, e.g. an old list shown while
        // the folder is still being scanned) always starts with the right emulator.
        val realId = com.chombb.retroflix.core.DiscType.systemFor(entry.id, File(game.romPath)) ?: entry.id
        val sys = Systems.byId(realId) ?: return
        // Give the emulator every byte of RAM we can: stop video, drop all bitmaps.
        handler.removeCallbacksAndMessages(null)
        video.release()
        bgs.clear()
        Images.clear(gameLogo)
        Glide.get(this).clearMemory()
        val error = GameLauncher.launch(this, sys, game, prefs)
        if (error == null) prefs.recentGames = RecentGames.add(prefs.recentGames, game.romPath)
        if (error != null) {
            Toast.makeText(this, error, Toast.LENGTH_LONG).show()
            updateSelection(immediate = true)
        }
    }

    /**
     * Still marked as running = the game's process died without closing the game (a crash in the
     * emulator). Keep its log for a PC to read, and on PSP use software graphics next time.
     */
    private fun checkGameCrash() {
        // Written by RetroFlixApp when any part of the app crashed (with the exact error).
        val crash = RetroFlixApp.takeLastCrash(this)
        // No error at all, but a screen was still open: Android killed the app (RAM full).
        val killed = RetroFlixApp.takeSilentDeath(this)?.takeIf { crash == null }
        val game = prefs.gameRunning
        if (game == null && crash == null && killed == null) return
        prefs.gameRunning = null
        if (game != null && game.startsWith("psp:") && !game.contains("(software)") && prefs.pspRenderer == "auto") {
            prefs.pspGpuFailed = true
            Toast.makeText(this, "Game PSP tertutup sendiri. Lain kali guna grafik software. Menyimpan log…", Toast.LENGTH_LONG).show()
        } else if (game != null && game.startsWith("psp:") && game.contains("(software)")) {
            // Already in software: the GPU isn't to blame. Safe settings next, then stop trying
            // (Mi Box 3: PPSSPP crashed on its first frame, again and again).
            val level = com.chombb.retroflix.core.PspMode.levelAfterCrash(prefs.pspCrashLevel)
            prefs.pspCrashLevel = level
            Toast.makeText(this, if (level >= com.chombb.retroflix.core.PspMode.BLOCKED)
                "Emulator PSP tertutup sendiri lagi. PSP tak akan dibuka di TV ini (Setting untuk cuba lagi). Menyimpan log…"
                else "Emulator PSP tertutup sendiri. Lain kali cuba mod selamat. Menyimpan log…", Toast.LENGTH_LONG).show()
        } else if (game != null) {
            Toast.makeText(this, "Game tadi tertutup sendiri. Menyimpan log…", Toast.LENGTH_LONG).show()
        } else if (crash != null) {
            Toast.makeText(this, "RetroFlix tertutup sendiri tadi. Menyimpan log…", Toast.LENGTH_LONG).show()
        } else {
            Toast.makeText(this, "RetroFlix ditutup oleh Android tadi (RAM TV penuh?). Menyimpan log…", Toast.LENGTH_LONG).show()
        }
        val reason = listOfNotNull(game?.let { "App closed during game: $it" }, crash,
            killed?.let { "Killed by Android without an error. Last seen:\n$it" }).joinToString("\n")
        com.chombb.retroflix.play.DebugLog.saveAndShow(this, prefs, reason, com.chombb.retroflix.play.DebugLog.CRASH_FILE_NAME)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != GameActivity.REQUEST_GAME || data == null) return
        data.getStringExtra(GameActivity.EXTRA_MESSAGE)?.let { Toast.makeText(this, it, Toast.LENGTH_LONG).show() }
        when (resultCode) {
            GameActivity.RESULT_RETRY -> {
                // Give the old game process a moment to end, so the retry gets a fresh one.
                val retry = Intent(data).setClass(this, GameActivity::class.java)
                handler.postDelayed({
                    @Suppress("DEPRECATION")
                    if (!isFinishing) startActivityForResult(retry, GameActivity.REQUEST_GAME)
                }, RETRY_DELAY_MS)
            }
            GameActivity.RESULT_FAILED ->
                data.getStringExtra(GameActivity.EXTRA_LOG_REASON)?.let { com.chombb.retroflix.play.DebugLog.saveAndShow(this, prefs, it) }
        }
    }

    private fun openSettings() {
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    // ---------------------------------------------------------------- messages

    private fun setupNeeded(text: String) {
        needsSetup = true
        showMessage(text)
    }

    private fun showMessage(text: String) {
        message.text = text
        message.visibility = View.VISIBLE
    }

    private fun hideMessage() {
        message.visibility = View.GONE
    }

    companion object {
        private const val IMAGE_DELAY_MS = 150L
        private const val SCRAPE_RETRY_MS = 60_000L
        private const val VIDEO_DELAY_MS = 1000L
        private const val SLIDE_MS = 2500L
        private const val JUMP = 10
        /** Cards in "Baru dimain": main menu (all consoles), and inside one console. */
        private const val RECENT_MENU = 0 // main menu shows consoles only
        /** 0: inside a console the row of big game pictures gets all the room. */
        private const val RECENT_GAMES = 0
        private const val WHITE = 0xFFFFFFFF.toInt()
        private const val GREY = 0xFF8C8C8C.toInt()
        private const val OVERLAY_EVERY = 10
        private const val RETRY_DELAY_MS = 700L
        private const val LOAD_WATCHDOG_MS = 20_000L
    }
}
