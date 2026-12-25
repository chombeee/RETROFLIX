package com.chombb.retroflix.play

import android.app.Activity
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.lifecycle.lifecycleScope
import com.chombb.retroflix.core.BuiltinCores
import com.chombb.retroflix.core.CoreStore
import com.chombb.retroflix.core.DisplayModes
import com.chombb.retroflix.core.EmuErrors
import com.chombb.retroflix.core.Performance
import com.chombb.retroflix.core.PadInput
import com.chombb.retroflix.core.PadMapping
import com.chombb.retroflix.core.PadTarget
import com.chombb.retroflix.core.PadTypes
import com.chombb.retroflix.core.PspMode
import com.chombb.retroflix.core.SaveNames
import com.chombb.retroflix.core.StickInput
import com.chombb.retroflix.settings.Prefs
import com.chombb.retroflix.storage.Net
import com.chombb.retroflix.storage.Sinks
import com.chombb.retroflix.ui.Fonts
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroViewData
import com.swordfish.libretrodroid.ShaderConfig
import com.swordfish.libretrodroid.Variable
import kotlinx.coroutines.launch
import java.io.File
import java.util.zip.ZipFile

/**
 * Plays a game with a libretro core (LibretroDroid, same engine as Lemuroid). The core is downloaded
 * automatically the first time a system is played.
 *
 * Runs in its own process (":game", see the manifest), which is ended when the game closes:
 * LibretroDroid keeps ONE emulator per process, so a retry (PSP in software, a zipped ROM
 * extracted) must start in a fresh process, never next to the old one. A crashing core also
 * no longer takes the game list down with it. Errors and retries are handed back to
 * MainActivity as the activity result ([RESULT_FAILED], [RESULT_RETRY]).
 *
 * BACK on the remote, the gamepad's Home/Mode button, or SELECT+START opens the in-game menu.
 */
class GameActivity : ComponentActivity() {
    private lateinit var retroView: GLRetroView
    private lateinit var systemId: String
    private lateinit var romPath: String
    private var pendingMenuResult: Int? = null
    private var selectDown = false
    private var startDown = false
    /** True once the core has drawn a frame; before that, SRAM/state calls are unsafe. */
    @Volatile private var gameReady = false
    private var loadedFromMemory = false
    /** PSP drawn without the GPU (GLES 2 TVs such as Mi Box 3, or the GPU failed before). */
    private var pspSoftware = false
    private var glesMajor = 0

    private lateinit var prefs: Prefs
    private lateinit var storage: Sinks.Choice
    private lateinit var cores: CoreStore
    private var core: BuiltinCores.Core? = null
    private var started = false
    private var resumeBytes: ByteArray? = null
    private var resumed = false

    // ------------------------------------------------------------------ saves
    // Saves live on the pendrive when possible (".retroflix/saves" next to the system folders);
    // the TV's own storage is the fallback. All places are read, the newest file wins.

    private fun candidates(kind: String): List<File> {
        val rel = SaveNames.rel(kind, systemId, romPath)
        val old = SaveNames.oldRel(kind, systemId, romPath)
        return listOf(File(storage.base, "$SAVE_DIR/$rel"), File(storage.base, "$SAVE_DIR/$old"),
            File(filesDir, rel), File(filesDir, old))
    }

    private fun readSave(kind: String): ByteArray? =
        candidates(kind).filter { it.isFile && it.length() > 0 }.maxByOrNull { it.lastModified() }
            ?.let { runCatching { it.readBytes() }.getOrNull() }

    private fun hasState() = candidates(SaveNames.STATE).any { it.isFile }

    private fun writeSave(kind: String, bytes: ByteArray) {
        val rel = SaveNames.rel(kind, systemId, romPath)
        val tmp = File(cacheDir, "save.tmp")
        tmp.writeBytes(bytes)
        if (storage.sink.save("$SAVE_DIR/$rel", tmp) == null) {
            // Pendrive not writable: keep it on the TV (written safely, then renamed).
            val dest = File(filesDir, rel).apply { parentFile?.mkdirs() }
            val part = File(dest.path + ".part")
            part.writeBytes(bytes)
            dest.delete()
            part.renameTo(dest)
        }
        tmp.delete()
    }

    // ------------------------------------------------------------------ start

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        preferGameRefreshRate()
        systemId = intent.getStringExtra(EXTRA_SYSTEM) ?: return finish()
        romPath = intent.getStringExtra(EXTRA_ROM) ?: return finish()
        val core = BuiltinCores.forSystem(systemId) ?: return finish()
        this.core = core
        prefs = Prefs(this)
        Controllers.loadMappings(prefs) // buttons set in Setting → Controller
        stickAnalogOnly = prefs.stickAnalogOnly(stickKey)
        storage = Sinks.choose(this, prefs.romRoot)
        glesMajor = runCatching {
            (getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).deviceConfigurationInfo.reqGlEsVersion shr 16
        }.getOrDefault(0)

        val status = TextView(this).apply {
            setTextColor(0xFFFFFFFF.toInt())
            textSize = 22f
            gravity = Gravity.CENTER
            tag = "font:opensans_semibold"
            text = "Memuatkan ${File(romPath).nameWithoutExtension}…"
        }
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(0xFF000000.toInt())
            addView(status, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        })
        Fonts.apply(status)
        hideSystemBars()

        // The core (and its support files) is downloaded the first time this system is played, and a
        // zipped ROM is unpacked, in the background: a PSP ISO can be over 1 GB.
        val backup = storage.sink.takeIf { storage.kind != Sinks.Kind.TV }
        BuiltinCores.init(this)
        cores = CoreStore(File(filesDir, BuiltinCores.internalDirName), Sinks.coreDirs(this, prefs.romRoot), backup,
            BuiltinCores.pendriveDir)
        val forceExtract = intent.getBooleanExtra(EXTRA_FORCE_EXTRACT, false)
        fun show(text: String) = runOnUiThread { if (!isFinishing) status.text = text }
        Thread {
            val file = try {
                val f = cores.installed(core) ?: run {
                    show("Memuat turun emulator ${core.label}…")
                    cores.ensure(core, Net::download) { pct -> show("Memuat turun emulator ${core.label}…  $pct%") }
                }
                if (!cores.assetsInstalled(core, systemDir(core))) {
                    show("Memuat turun fail ${core.label}…")
                    cores.ensureAssets(core, systemDir(core), Net::download) { pct -> show("Memuat turun fail ${core.label}…  $pct%") }
                }
                f
            } catch (e: Exception) {
                runOnUiThread {
                    fail("Tak dapat muat turun emulator ${core.label} (${e.message ?: e.javaClass.simpleName}). " +
                        "Sambung TV ke internet sekali, kemudian cuba lagi.", null)
                }
                return@Thread
            }
            val romBytes = if (!forceExtract) readZipToMemory(File(romPath)) else null
            val gamePath = if (romBytes != null) null else try {
                prepareRom(File(romPath)) { pct -> show("Membuka zip…  $pct%") }
            } catch (e: Exception) {
                runOnUiThread { if (!isFinishing) fail("Tak dapat buka ROM: ${e.message}", null) }
                return@Thread
            }
            runOnUiThread { if (!isFinishing) startGame(core, file, romBytes, gamePath) }
        }.start()
    }

    private fun startGame(core: BuiltinCores.Core, coreFile: File, romBytes: ByteArray?, gamePath: String?) {
        loadedFromMemory = romBytes != null
        pspSoftware = systemId == "psp" && PspMode.useSoftware(prefs.pspRenderer, prefs.pspGpuFailed, glesMajor,
            intent.getBooleanExtra(EXTRA_SOFTWARE, false))
        val pspLevel = if (systemId == "psp") prefs.pspCrashLevel else PspMode.NORMAL
        if (pspLevel >= PspMode.BLOCKED) {
            // Crashed twice already, the second time with safe settings: don't crash a third time.
            fail("Emulator PSP tertutup sendiri 2 kali di TV ini, jadi PSP tak dibuka lagi. " +
                "TV ini mungkin terlalu lemah untuk PSP. Nak cuba lagi: Setting → Kelajuan → \"Cuba PSP lagi\".", null)
            return
        }
        prefs.gameRunning = "$systemId: ${File(romPath).name}${if (pspSoftware) " (software)" else ""}" +
            "${if (pspLevel >= PspMode.SAFE) " (safe)" else ""} [GLES $glesMajor]"
        val extraVars = (if (pspSoftware) listOf("ppsspp_backend" to "none", "ppsspp_software_rendering" to "enabled") else emptyList()) +
            PspMode.safeVariables(pspLevel) + (if (systemId == "psp") PspMode.speedVariables(prefs.pspSpeed) else emptyList())

        val data = GLRetroViewData(this).apply {
            coreFilePath = coreFile.absolutePath
            if (romBytes != null) gameFileBytes = romBytes else gameFilePath = gamePath
            variables = PspMode.merge(Performance.coreVariables(core.lib, prefs.frameskipAuto), extraVars)
                .map { (k, v) -> Variable(k, v) }.toTypedArray()
            systemDirectory = systemDir(core).absolutePath
            savesDirectory = File(filesDir, "saves/$systemId").apply { mkdirs() }.absolutePath
            saveRAMState = readSave(SaveNames.SRAM)
            resumeBytes = if (prefs.autoResume) readSave(SaveNames.AUTO) else null
            shader = when (prefs.picture) {
                "smooth" -> ShaderConfig.Default
                "crt" -> ShaderConfig.CRT
                "lcd" -> ShaderConfig.LCD
                else -> ShaderConfig.Sharp // crisp pixels, cheapest for small TV boxes
            }
            // A bigger sound buffer: the small "low latency" one runs dry on a slow TV box,
            // which makes sound crackle and the game hitch. Delay stays well under a frame or two.
            preferLowLatencyAudio = false
            // Repeated frames (menus, still screens, 30 fps games) must still be drawn: if a frame
            // is skipped the TV box swaps in a stale back buffer and the picture flickers.
            skipDuplicateFrames = false
            rumbleEventsEnabled = false
        }
        retroView = GLRetroView(this, data)
        Controllers.logAll() // which controllers the TV sees (saved with the log)
        // PSP in software: no frames until PPSSPP has finished loading (see PspBootGate).
        val gate = if (systemId == "psp" && pspSoftware) PspBootGate(this) else null
        (gate ?: this).lifecycle.addObserver(retroView)
        started = true

        val root = FrameLayout(this).apply { setBackgroundColor(0xFF000000.toInt()) }
        val full = prefs.screenSize == "full"
        if (full) {
            // Draw into a buffer shaped like the console's screen; Android's scaler then stretches
            // it over the whole TV (no extra GPU work, so no slowdown).
            val m = android.util.DisplayMetrics()
            @Suppress("DEPRECATION") windowManager.defaultDisplay.getRealMetrics(m)
            val h = m.heightPixels.coerceAtLeast(1)
            retroView.holder.setFixedSize((h * consoleAspect(systemId)).toInt().coerceAtLeast(1), h)
        }
        val size = if (full) FrameLayout.LayoutParams.MATCH_PARENT else FrameLayout.LayoutParams.WRAP_CONTENT
        root.addView(retroView, FrameLayout.LayoutParams(size, size, Gravity.CENTER))
        if (gate != null) {
            val wait = TextView(this).apply {
                setTextColor(0xFFFFFFFF.toInt())
                textSize = 20f
                gravity = Gravity.CENTER
                tag = "font:opensans_semibold"
                text = "Memuatkan game PSP…"
            }
            root.addView(wait, FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
            Fonts.apply(wait)
            Thread {
                val start = android.os.SystemClock.uptimeMillis()
                Thread.sleep(PSP_MIN_WAIT_MS)
                while (!isFinishing && android.os.SystemClock.uptimeMillis() - start < PSP_MAX_WAIT_MS &&
                    !PspBootGate.bootFinished()) {
                    Thread.sleep(400)
                }
                Thread.sleep(500) // let the loader thread end after its last line
                runOnUiThread {
                    if (!isFinishing) {
                        root.removeView(wait)
                        gate.release()
                    }
                }
            }.start()
        }
        setContentView(root)
        retroView.isFocusable = true
        retroView.requestFocus()
        hideSystemBars()
        if (pspLevel >= PspMode.SAFE) {
            toast("PSP: mod selamat (emulator tertutup sendiri tadi). Mungkin lebih perlahan.")
        } else if (pspSoftware && glesMajor in 1..2) {
            toast("PSP: grafik software (GPU TV ni OpenGL ES $glesMajor). Game 3D akan perlahan.")
        }

        lifecycleScope.launch {
            retroView.getGLRetroEvents().collect {
                if (it !is GLRetroView.GLRetroEvents.FrameRendered) return@collect
                if (!gameReady && pspSoftware && prefs.pspRenderer == "auto" && !prefs.pspGpuFailed && glesMajor >= 3) {
                    prefs.pspGpuFailed = true // software works here: use it straight away next time
                }
                if (!gameReady) {
                    // PS1: a DualShock, or the analog sticks are ignored. Set once the game is loaded.
                    PadTypes.forSystem(systemId)?.let { type ->
                        retroView.queueEvent { for (p in 0 until 2) retroView.setControllerType(p, type) }
                    }
                }
                gameReady = true
                val bytes = resumeBytes
                if (bytes != null && !resumed) {
                    resumed = true
                    resumeBytes = null
                    try {
                        if (retroView.unserializeState(bytes)) toast("Sambung dari tempat tadi  ·  BACK → Mula semula untuk mula dari awal")
                    } catch (e: Exception) {
                        // an old or broken auto save: just start the game normally
                    }
                }
            }
        }
        lifecycleScope.launch {
            retroView.getGLRetroErrors().collect { code -> onEmulatorError(code) }
        }
    }

    private fun onEmulatorError(code: Int) {
        if (isFinishing) return
        if (loadedFromMemory && !gameReady) {
            // This core wants a real file after all: retry the classic way (in a fresh process).
            return retry(forceExtract = true, software = pspSoftware)
        }
        if (systemId == "psp" && !gameReady && !pspSoftware && prefs.pspRenderer == "auto") {
            // The TV's GPU can't start PPSSPP's renderer: try again drawing in software.
            return retry(forceExtract = intent.getBooleanExtra(EXTRA_FORCE_EXTRACT, false), software = true)
        }
        if (code == EmuErrors.LOAD_LIBRARY) core?.let { c -> cores.installed(c)?.delete() } // re-download next time
        val reason = "Emulator error $code on $systemId: ${File(romPath).name}" +
            (if (pspSoftware) " (software)" else "") + " [GLES $glesMajor]"
        fail(EmuErrors.message(code, systemId, pspSoftware), reason)
    }

    /** Ends the game; MainActivity shows [message] and, with a [logReason], saves the log. */
    private fun fail(message: String, logReason: String?) {
        prefs.gameRunning = null
        setResult(RESULT_FAILED, Intent().putExtra(EXTRA_MESSAGE, message).putExtra(EXTRA_LOG_REASON, logReason))
        finish()
    }

    /** Ends this process and asks MainActivity to start the game again with other options. */
    private fun retry(forceExtract: Boolean, software: Boolean) {
        prefs.gameRunning = null
        setResult(RESULT_RETRY, intent(this, systemId, romPath, forceExtract, software)
            .putExtra(EXTRA_MESSAGE, if (software && systemId == "psp") "PSP: cuba grafik software (lebih perlahan)…" else null))
        finish()
    }

    /**
     * BIOS files (e.g. for Sega CD) can be put in a "bios" folder next to the system folders.
     * Cores with support files (PSP) always use the TV's own folder: the pendrive may be read-only.
     */
    private fun systemDir(core: BuiltinCores.Core): File {
        val userBios = prefs.romRoot?.let { File(it, "bios") }
        return if (core.assets == null && userBios != null && userBios.isDirectory) userBios
        else File(filesDir, "system").apply { mkdirs() }
    }

    /**
     * For cartridge systems, read the ROM out of the .zip straight into memory (no temp file).
     * Returns null when not applicable, so the caller falls back to [prepareRom].
     */
    private fun readZipToMemory(rom: File): ByteArray? {
        if (!rom.extension.equals("zip", true) || !BuiltinCores.loadsFromMemory(systemId)) return null
        return try {
            ZipFile(rom).use { zip ->
                val entry = zip.entries().asSequence().filter { !it.isDirectory }.maxByOrNull { it.size }
                    ?: return null
                if (entry.size > MAX_MEMORY_ROM) return null
                zip.getInputStream(entry).use { it.readBytes() }
            }
        } catch (e: Exception) {
            null
        }
    }

    /** Places a zipped game may be unpacked to: the TV first, then RetroFlix's folder on each drive. */
    private fun runDirs(): List<File> =
        (listOf(cacheDir) + getExternalFilesDirs(null).filterNotNull()).map { File(it, "run") }

    /**
     * Most cores can't read .zip files: extract the ROM. Arcade sets stay zipped. The last unpacked
     * game is kept, so playing it again (a big PSP ISO) starts right away. When the TV is full
     * (Mi Box 3 has little space) it goes to RetroFlix's folder on the pendrive instead.
     */
    private fun prepareRom(rom: File, onProgress: (Int) -> Unit): String {
        val ext = rom.extension.lowercase()
        if (ext == "7z" && !BuiltinCores.loadsZipDirectly(systemId)) error("fail .7z tak boleh dibuka di sini. Unzip dulu di PC.")
        if (ext != "zip" || BuiltinCores.loadsZipDirectly(systemId)) return rom.absolutePath
        val source = "${rom.absolutePath}|${rom.length()}|${rom.lastModified()}"
        ZipFile(rom).use { zip ->
            val entry = zip.entries().asSequence().filter { !it.isDirectory }.maxByOrNull { it.size }
                ?: error("zip kosong")
            val name = File(entry.name).name
            val dirs = runDirs()
            // Already unpacked (in any of the places)?
            for (d in dirs) {
                val out = File(d, name)
                val marker = File(d, ".source")
                if (marker.isFile && runCatching { marker.readText() }.getOrNull() == source && out.isFile && out.length() == entry.size) {
                    return out.absolutePath
                }
            }
            // Free the space the previous game used, everywhere.
            dirs.forEach { it.deleteRecursively() }
            val need = entry.size + 32L * 1024 * 1024
            val outDir = dirs.firstOrNull { d -> d.mkdirs(); d.isDirectory && (entry.size <= 0 || d.usableSpace >= need) }
                ?: error("tak cukup ruang untuk unzip (perlu ${need / (1024 * 1024)} MB). Unzip dulu di PC.")
            val out = File(outDir, name)
            zip.getInputStream(entry).use { input ->
                out.outputStream().use { output ->
                    val buf = ByteArray(1 shl 16)
                    var done = 0L
                    var lastPct = -1
                    while (true) {
                        if (isFinishing) { out.delete(); error("dibatalkan") }
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        done += n
                        if (entry.size > 0) {
                            val pct = (done * 100 / entry.size).toInt()
                            if (pct != lastPct) { lastPct = pct; onProgress(pct) }
                        }
                    }
                }
            }
            File(outDir, ".source").writeText(source)
            return out.absolutePath
        }
    }

    // ------------------------------------------------------------------ input

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (!started) {
            // Still downloading the emulator: BACK cancels.
            if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP) {
                if (::prefs.isInitialized) prefs.gameRunning = null
                finish()
            }
            return true
        }
        val down = event.action == KeyEvent.ACTION_DOWN
        // A controller set in Setting → Controller: its own buttons, whatever codes it sends.
        Controllers.mappingFor(event.device)?.let { mapping -> return dispatchMappedKey(event, mapping) }
        when (event.keyCode) {
            KeyEvent.KEYCODE_BUTTON_SELECT -> selectDown = down
            KeyEvent.KEYCODE_BUTTON_START -> startDown = down
        }
        val combo = selectDown && startDown
        Controllers.noteButton(event.device, event.keyCode)
        // A controller button always comes from a controller, even one Android doesn't call a gamepad.
        val port = Controllers.buttonPort(event.device).let { if (it < 0 && Controllers.isControllerButton(event.keyCode)) 0 else it }
        val isGamepad = port >= 0
        val menuKey = event.keyCode == KeyEvent.KEYCODE_BUTTON_MODE ||
            (event.keyCode == KeyEvent.KEYCODE_BACK && !isGamepad) || combo
        if (menuKey) {
            if (down && event.repeatCount == 0) {
                selectDown = false; startDown = false
                openMenu()
            }
            return true
        }
        // TV remote (not a gamepad): D-pad moves, OK = the system's "yes" button, MENU = START.
        if (!isGamepad) {
            val mapped = when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
                KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT -> event.keyCode
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER -> remoteOkKey(systemId)
                KeyEvent.KEYCODE_MENU -> KeyEvent.KEYCODE_BUTTON_START
                else -> null
            }
            if (mapped != null) {
                retroView.sendKeyEvent(event.action, mapped, 0)
                return true
            }
        }
        // Controllers: sent here with our own player numbers (the first controller is always player 1).
        if (isGamepad) {
            val key = Controllers.retroKey(event.keyCode)
            if (key != null) {
                if (event.repeatCount == 0) retroView.sendKeyEvent(event.action, key, port)
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun dispatchMappedKey(event: KeyEvent, mapping: PadMapping): Boolean {
        val down = event.action == KeyEvent.ACTION_DOWN
        // Not recorded (skipped): the standard layout, as before the controller was set.
        val key = mapping.keyTarget(event.keyCode)?.let(Controllers::retroKeyFor) ?: Controllers.retroKey(event.keyCode)
        if (key == null) {
            // BACK / Home still open the menu, anything else is ignored.
            if ((event.keyCode == KeyEvent.KEYCODE_BACK || event.keyCode == KeyEvent.KEYCODE_BUTTON_MODE) &&
                down && event.repeatCount == 0) openMenu()
            return true
        }
        when (key) {
            KeyEvent.KEYCODE_BUTTON_SELECT -> selectDown = down
            KeyEvent.KEYCODE_BUTTON_START -> startDown = down
        }
        val port = Controllers.buttonPort(event.device).coerceAtLeast(0)
        if (selectDown && startDown) {
            if (down && event.repeatCount == 0) {
                selectDown = false; startDown = false
                // Let go of SELECT/START in the game, then open the menu.
                retroView.sendKeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_SELECT, port)
                retroView.sendKeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_START, port)
                openMenu()
            }
            return true
        }
        if (event.repeatCount == 0) retroView.sendKeyEvent(event.action, key, port)
        return true
    }

    /** Buttons pressed through recorded axes, per player (to send one press and one release). */
    private val axisPressed = Array(4) { HashSet<PadTarget>() }

    /** Sticks, D-pad and buttons of a controller set in Setting → Controller. */
    private fun dispatchMappedMotion(event: MotionEvent, mapping: PadMapping): Boolean {
        val s = mapping.axisState { event.getAxisValue(it) }
        val b = mapping.bindings
        // What wasn't recorded keeps the standard axes.
        fun std(axis: Int) = event.getAxisValue(axis)
        val lx = if (PadTarget.LSTICK_LEFT in b) s.lx else std(MotionEvent.AXIS_X)
        val ly = if (PadTarget.LSTICK_UP in b) s.ly else std(MotionEvent.AXIS_Y)
        val rx = if (PadTarget.RSTICK_LEFT in b) s.rx else std(MotionEvent.AXIS_Z)
        val ry = if (PadTarget.RSTICK_UP in b) s.ry else std(MotionEvent.AXIS_RZ)
        val dpadOnAxes = listOf(PadTarget.UP, PadTarget.DOWN, PadTarget.LEFT, PadTarget.RIGHT).any { b[it] is PadInput.Axis }
        val hatX = if (dpadOnAxes) s.dpadX else std(MotionEvent.AXIS_HAT_X)
        val hatY = if (dpadOnAxes) s.dpadY else std(MotionEvent.AXIS_HAT_Y)
        val active = s.pressed.isNotEmpty() || listOf(MotionEvent.AXIS_LTRIGGER, MotionEvent.AXIS_RTRIGGER).any { std(it) >= StickInput.PRESS } || listOf(hatX, hatY, lx, ly, rx, ry).any { kotlin.math.abs(it) >= StickInput.PRESS }
        val port = Controllers.motionPort(event.device, active)
        if (port < 0) return true
        val stickDpad = StickInput.stickMovesDpad(systemId, stickAnalogOnly)
        retroView.sendMotionEvent(GLRetroView.MOTION_SOURCE_DPAD,
            StickInput.dpadAxis(hatX, lx, stickDpad), StickInput.dpadAxis(hatY, ly, stickDpad), port)
        retroView.sendMotionEvent(GLRetroView.MOTION_SOURCE_ANALOG_LEFT, lx, ly, port)
        retroView.sendMotionEvent(GLRetroView.MOTION_SOURCE_ANALOG_RIGHT, rx, ry, port)
        // L2/R2 not recorded: analog triggers work as by default.
        val pressed = s.pressed.toMutableSet()
        if (PadTarget.L2 !in b && maxOf(std(MotionEvent.AXIS_LTRIGGER), std(MotionEvent.AXIS_BRAKE)) >= StickInput.PRESS) pressed += PadTarget.L2
        if (PadTarget.R2 !in b && maxOf(std(MotionEvent.AXIS_RTRIGGER), std(MotionEvent.AXIS_GAS)) >= StickInput.PRESS) pressed += PadTarget.R2
        val held = axisPressed[port]
        for (t in held - pressed) Controllers.retroKeyFor(t)?.let { retroView.sendKeyEvent(KeyEvent.ACTION_UP, it, port) }
        for (t in pressed - held) Controllers.retroKeyFor(t)?.let { retroView.sendKeyEvent(KeyEvent.ACTION_DOWN, it, port) }
        held.clear(); held.addAll(pressed)
        return true
    }

    /** This game's left stick is analog only (in-game menu, PS1). Read once: sticks move 100 times a second. */
    private val stickKey by lazy { "$systemId/${File(romPath).name}" }
    private var stickAnalogOnly = false

    /** L2/R2 held via analog triggers, per player (to send one press and one release). */
    private val triggerL = BooleanArray(4)
    private val triggerR = BooleanArray(4)

    /**
     * Analog sticks, hat D-pads and analog triggers, with the same player numbers as the buttons.
     * Systems without an analog stick (NES, SNES, GBA, Mega Drive, arcade...) get the left stick
     * as the D-pad too; L2/R2 sent as trigger axes become L2/R2 buttons.
     */
    override fun dispatchGenericMotionEvent(event: MotionEvent): Boolean {
        if (!started) return true
        if (event.source and InputDevice.SOURCE_JOYSTICK != InputDevice.SOURCE_JOYSTICK) {
            return super.dispatchGenericMotionEvent(event)
        }
        Controllers.mappingFor(event.device)?.let { mapping -> return dispatchMappedMotion(event, mapping) }
        val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
        val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
        val lx = event.getAxisValue(MotionEvent.AXIS_X)
        val ly = event.getAxisValue(MotionEvent.AXIS_Y)
        val rx = event.getAxisValue(MotionEvent.AXIS_Z)
        val ry = event.getAxisValue(MotionEvent.AXIS_RZ)
        val lt = maxOf(event.getAxisValue(MotionEvent.AXIS_LTRIGGER), event.getAxisValue(MotionEvent.AXIS_BRAKE))
        val rt = maxOf(event.getAxisValue(MotionEvent.AXIS_RTRIGGER), event.getAxisValue(MotionEvent.AXIS_GAS))
        val active = listOf(hatX, hatY, lx, ly, rx, ry, lt, rt).any { kotlin.math.abs(it) >= StickInput.PRESS }
        val port = Controllers.motionPort(event.device, active)
        if (port < 0) return super.dispatchGenericMotionEvent(event)
        val stickDpad = StickInput.stickMovesDpad(systemId, stickAnalogOnly)
        retroView.sendMotionEvent(GLRetroView.MOTION_SOURCE_DPAD,
            StickInput.dpadAxis(hatX, lx, stickDpad), StickInput.dpadAxis(hatY, ly, stickDpad), port)
        retroView.sendMotionEvent(GLRetroView.MOTION_SOURCE_ANALOG_LEFT, lx, ly, port)
        retroView.sendMotionEvent(GLRetroView.MOTION_SOURCE_ANALOG_RIGHT, rx, ry, port)
        val l = StickInput.triggerDown(lt)
        if (l != triggerL[port]) {
            triggerL[port] = l
            retroView.sendKeyEvent(if (l) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_L2, port)
        }
        val r = StickInput.triggerDown(rt)
        if (r != triggerR[port]) {
            triggerR[port] = r
            retroView.sendKeyEvent(if (r) KeyEvent.ACTION_DOWN else KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_R2, port)
        }
        return true
    }

    /** Presses and releases a RetroPad button for player 1 (in-game menu: remote has no START). */
    private fun tapButton(keyCode: Int) {
        retroView.sendKeyEvent(KeyEvent.ACTION_DOWN, keyCode, 0)
        retroView.postDelayed({ retroView.sendKeyEvent(KeyEvent.ACTION_UP, keyCode, 0) }, 150)
    }

    private fun openMenu() {
        @Suppress("DEPRECATION")
        startActivityForResult(Intent(this, GameMenuActivity::class.java)
            .putExtra(GameMenuActivity.EXTRA_HAS_STATE, hasState())
            .putExtra(GameMenuActivity.EXTRA_GAME, File(romPath).nameWithoutExtension)
            .putExtra(GameMenuActivity.EXTRA_AUTO_SAVE, prefs.autoResume)
            .putExtra(GameMenuActivity.EXTRA_STICK_CHOICE, StickInput.stickChoice(systemId))
            .putExtra(GameMenuActivity.EXTRA_STICK_ANALOG, stickAnalogOnly), REQUEST_MENU)
    }

    @Deprecated("Deprecated in ComponentActivity")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        @Suppress("DEPRECATION")
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQUEST_MENU) pendingMenuResult = resultCode
    }

    // ------------------------------------------------------------------ lifecycle

    override fun onResume() {
        super.onResume()
        hideSystemBars()
        if (!started) return
        val action = pendingMenuResult ?: return
        pendingMenuResult = null
        // Run after the emulation thread is up again.
        retroView.postDelayed({ runMenuAction(action) }, 200)
    }

    private fun runMenuAction(action: Int) {
        if (action == GameMenuActivity.RESULT_EXIT) return finish()
        if (!gameReady) return
        try {
            when (action) {
                GameMenuActivity.RESULT_SAVE -> {
                    writeSave(SaveNames.STATE, retroView.serializeState())
                    toast("Save state disimpan")
                }
                GameMenuActivity.RESULT_LOAD -> {
                    val bytes = readSave(SaveNames.STATE)
                    if (bytes != null && retroView.unserializeState(bytes)) toast("Save state dimuatkan") else toast("Tiada save state")
                }
                GameMenuActivity.RESULT_STICK -> {
                    stickAnalogOnly = !stickAnalogOnly
                    prefs.setStickAnalogOnly(stickKey, stickAnalogOnly)
                    toast(if (stickAnalogOnly) "Stick kiri: analog sahaja" else "Stick kiri: D-pad + analog")
                }
                GameMenuActivity.RESULT_START -> tapButton(KeyEvent.KEYCODE_BUTTON_START)
                GameMenuActivity.RESULT_SELECT -> tapButton(KeyEvent.KEYCODE_BUTTON_SELECT)
                GameMenuActivity.RESULT_RESET -> {
                    retroView.reset()
                    toast("Game dimulakan semula")
                }
            }
        } catch (e: Exception) {
            toast("Gagal: ${e.javaClass.simpleName}")
        }
    }

    override fun onPause() {
        super.onPause()
        // Emulation is paused now: safe to read SRAM directly (in-game saves).
        if (started && gameReady) {
            try {
                val sram = retroView.serializeSRAM(false)
                if (sram.isNotEmpty()) writeSave(SaveNames.SRAM, sram)
            } catch (e: Exception) {
                // never lose the session over a failed save write
            }
        }
        // Leaving normally: MainActivity resumes right after this and must not report a crash.
        if (isFinishing && ::prefs.isInitialized) prefs.gameRunning = null
    }

    override fun onStop() {
        super.onStop()
        // Leaving the game (exit, HOME, or the TV switching off): remember exactly where we were.
        if (!started || !gameReady || !prefs.autoResume) return
        try {
            val state = retroView.serializeState(false)
            if (state.isNotEmpty()) writeSave(SaveNames.AUTO, state)
        } catch (e: Exception) {
            // never block leaving the game
        }
    }

    override fun onDestroy() {
        super.onDestroy() // LibretroDroid's own ON_DESTROY runs here and frees the emulator
        // One game per process: end it so the next game (or a retry) starts with a clean emulator
        // and all of its memory back (PPSSPP needs a lot on a 32-bit TV box).
        if (isFinishing) {
            // Remove the "game is open" note now: the background delete may not have run yet,
            // and a note left behind looked like Android had killed the game.
            com.chombb.retroflix.RetroFlixApp.gameClosed(this)
            android.os.Process.killProcess(android.os.Process.myPid())
        }
    }

    /**
     * Ask for a 60 Hz TV output (same resolution) while the game runs, when the box outputs 50 Hz
     * and the TV accepts 60 (see [DisplayModes]). Only this window asks: the menu keeps the TV's
     * own mode. Android 6+ only.
     */
    private fun preferGameRefreshRate() {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.M) return
        runCatching {
            @Suppress("DEPRECATION") val display = windowManager.defaultDisplay
            fun conv(m: android.view.Display.Mode) =
                DisplayModes.Mode(m.modeId, m.physicalWidth, m.physicalHeight, m.refreshRate)
            val current = conv(display.mode)
            val pick = DisplayModes.pick(current, display.supportedModes.map(::conv))
            android.util.Log.i("RetroFlix", "Display ${current.width}x${current.height}@${current.hz} -> " +
                (pick?.let { "${it.width}x${it.height}@${it.hz}" } ?: "no change"))
            if (pick != null) window.attributes = window.attributes.apply { preferredDisplayModeId = pick.id }
        }
    }

    @Suppress("DEPRECATION")
    private fun hideSystemBars() {
        window.decorView.systemUiVisibility = (View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
            or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_LAYOUT_STABLE)
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    companion object {
        const val EXTRA_SYSTEM = "system"
        const val EXTRA_ROM = "rom"
        const val EXTRA_MESSAGE = "message"
        const val EXTRA_LOG_REASON = "logReason"
        private const val EXTRA_FORCE_EXTRACT = "forceExtract"
        private const val EXTRA_SOFTWARE = "software"
        /** PSP loading: wait at least this long, and at most this long, before the first frame. */
        private const val PSP_MIN_WAIT_MS = 1500L
        private const val PSP_MAX_WAIT_MS = 30_000L
        /** Folder on the pendrive (next to the system folders) holding saves, states and cores. */
        private val SAVE_DIR = CoreStore.PENDRIVE_DIR.substringBefore('/')

        const val REQUEST_GAME = 70
        /** Result: the game could not run; [EXTRA_MESSAGE] says why, [EXTRA_LOG_REASON] asks for a log. */
        const val RESULT_FAILED = 201
        /** Result: start again with the intent given as data (fresh process). */
        const val RESULT_RETRY = 202

        /** Width / height of each console's screen, for "Fit to screen". Others are 4:3. */
        fun consoleAspect(systemId: String): Float = when (systemId) {
            "gb", "gbc", "gamegear" -> 160f / 144f
            "gba" -> 3f / 2f
            "psp" -> 480f / 272f
            "ngp", "ngpc" -> 160f / 152f
            "wonderswan", "wonderswancolor" -> 224f / 144f
            "lynx" -> 160f / 102f
            else -> 4f / 3f
        }
        private const val REQUEST_MENU = 7

        /**
         * RetroPad button the remote's OK presses: the bottom button (Cross) on PlayStation, where
         * Cross is "yes" in European and US games; the right button (A) elsewhere (Nintendo style).
         */
        fun remoteOkKey(systemId: String): Int =
            if (systemId == "psp" || systemId == "psx") KeyEvent.KEYCODE_BUTTON_B else KeyEvent.KEYCODE_BUTTON_A
        private const val MAX_MEMORY_ROM = 64L * 1024 * 1024

        fun intent(ctx: Context, systemId: String, romPath: String, forceExtract: Boolean = false, software: Boolean = false): Intent =
            Intent(ctx, GameActivity::class.java)
                .putExtra(EXTRA_SYSTEM, systemId).putExtra(EXTRA_ROM, romPath)
                .putExtra(EXTRA_FORCE_EXTRACT, forceExtract).putExtra(EXTRA_SOFTWARE, software)
                .addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)

        /** Starts a game; its result comes back to [activity] with [REQUEST_GAME]. */
        @Suppress("DEPRECATION")
        fun start(activity: Activity, systemId: String, romPath: String) {
            activity.startActivityForResult(intent(activity, systemId, romPath), REQUEST_GAME)
        }
    }
}
