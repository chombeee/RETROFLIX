package com.chombb.retroflix.play

import android.os.Bundle
import com.chombb.retroflix.settings.Row
import com.chombb.retroflix.settings.RowListActivity

/** In-game menu shown over the paused game. The choice is returned as the result code. */
class GameMenuActivity : RowListActivity() {
    /** Reset asks once more before it throws the progress away. */
    private var confirmReset = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Semi-transparent so the paused game stays visible behind the menu.
        (findViewById<android.view.ViewGroup>(android.R.id.content)).getChildAt(0).setBackgroundColor(0xE0000000.toInt())
        setTitleText("Dijeda", intent.getStringExtra(EXTRA_GAME) ?: "")
        hint.text = "BACK = sambung main"
        build()
    }

    private fun build() {
        val hasState = intent.getBooleanExtra(EXTRA_HAS_STATE, false)
        val autoSave = intent.getBooleanExtra(EXTRA_AUTO_SAVE, true)
        val rows = mutableListOf(
            Row("Sambung main", icon = "▶", desc = "Kembali ke game") { done(RESULT_CANCELED) },
            Row("Simpan state", icon = "💾", desc = "Simpan kedudukan sekarang (satu slot)") { done(RESULT_SAVE) },
        )
        rows += Row("Tekan START", icon = "⏵", desc = "Skip intro / buka menu dalam game (remote TV takde butang START)") { done(RESULT_START) }
        rows += Row("Tekan SELECT", icon = "⏺", desc = "Butang SELECT untuk game") { done(RESULT_SELECT) }
        if (intent.getBooleanExtra(EXTRA_STICK_CHOICE, false)) {
            val analog = intent.getBooleanExtra(EXTRA_STICK_ANALOG, false)
            rows += Row(if (analog) "Stick kiri: analog sahaja" else "Stick kiri: D-pad + analog", icon = "🕹",
                desc = if (analog) "Stick tak gerak dalam game ni? Tekan OK untuk tukar ke D-pad + analog"
                else "Kawalan pelik dalam game ni (contoh game kereta)? Tekan OK untuk tukar ke analog sahaja") { done(RESULT_STICK) }
        }
        rows += if (hasState) Row("Muat state", icon = "📂", desc = "Kembali ke kedudukan yang disimpan") { done(RESULT_LOAD) }
        else Row("Muat state", icon = "📂", desc = "Belum ada save state untuk game ni") {}
        rows += Row(if (confirmReset) "Tekan OK sekali lagi untuk mula semula" else "Mula semula", icon = "↺",
            desc = "Game bermula dari awal. Kedudukan sekarang hilang kalau tak disimpan.") {
            if (confirmReset) done(RESULT_RESET) else { confirmReset = true; build() }
        }
        rows += Row("Keluar game", icon = "✕",
            desc = if (autoSave) "Kedudukan disimpan sendiri, sambung lain kali" else "Auto save OFF: simpan state dulu kalau perlu") { done(RESULT_EXIT) }
        setRows(rows, keepSelection = confirmReset)
    }

    private fun done(code: Int) {
        setResult(code)
        finish()
    }

    companion object {
        const val EXTRA_HAS_STATE = "hasState"
        const val EXTRA_GAME = "game"
        const val EXTRA_AUTO_SAVE = "autoSave"
        const val EXTRA_STICK_CHOICE = "stickChoice"
        const val EXTRA_STICK_ANALOG = "stickAnalog"
        const val RESULT_SAVE = 101
        const val RESULT_LOAD = 102
        const val RESULT_RESET = 103
        const val RESULT_EXIT = 104
        const val RESULT_START = 105
        const val RESULT_SELECT = 106
        const val RESULT_STICK = 107
    }
}
