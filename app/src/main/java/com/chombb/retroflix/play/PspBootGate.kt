package com.chombb.retroflix.play

import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry

/**
 * Holds the emulator back while PPSSPP is still loading the game.
 *
 * PPSSPP loads a game on its own background thread. When it draws in software (Mi Box 3: OpenGL
 * ES 2, so always), every frame asked for while that thread is still busy crashes it: it tries to
 * show a picture before its software GPU exists (SIGSEGV at address 0 in retro_run, the first
 * frame, every time). LibretroDroid only asks for frames once its lifecycle is RESUMED, so the
 * emulator view is given this stand-in lifecycle instead of the activity's: it follows the
 * activity in every way, except that it stays at STARTED until [release] is called.
 */
class PspBootGate(private val host: LifecycleOwner) : LifecycleOwner, LifecycleEventObserver {
    private val registry = LifecycleRegistry(this)
    private var held = true

    override val lifecycle: Lifecycle get() = registry

    init {
        host.lifecycle.addObserver(this)
    }

    /** Lets the emulator run (if the screen is showing; otherwise as soon as it is). */
    fun release() {
        if (!held) return
        held = false
        sync()
    }

    override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) = sync()

    private fun sync() {
        val state = host.lifecycle.currentState
        if (state == Lifecycle.State.INITIALIZED) return
        registry.currentState =
            if (held && state.isAtLeast(Lifecycle.State.RESUMED)) Lifecycle.State.STARTED else state
    }

    companion object {
        /** Lines PPSSPP writes to the log when its loader thread has finished. */
        val BOOT_DONE = listOf("[SYSTEM] Starting modules", "Installed exception handler")
        /** Lines PPSSPP writes when loading failed (release so the normal error is shown). */
        val BOOT_FAILED = listOf("[BOOT] Error", "Failed to load executable", "Could not boot")

        /**
         * Reads this process's own log and says whether PPSSPP has finished (true), failed (true:
         * let the normal error path handle it), or is still loading (false).
         */
        fun bootFinished(): Boolean = runCatching {
            val pid = android.os.Process.myPid()
            val p = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-t", "600", "--pid=$pid"))
            val text = p.inputStream.bufferedReader().use { it.readText() }
            p.waitFor()
            (BOOT_DONE + BOOT_FAILED).any { text.contains(it) }
        }.getOrDefault(false)
    }
}
