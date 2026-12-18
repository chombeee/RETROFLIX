package com.chombb.retroflix.launch

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.content.FileProvider
import com.chombb.retroflix.core.BuiltinCores
import com.chombb.retroflix.core.EmulatorDef
import com.chombb.retroflix.core.Game
import com.chombb.retroflix.core.Playable
import com.chombb.retroflix.core.PspMode
import com.chombb.retroflix.core.SystemDef
import com.chombb.retroflix.core.SystemInfo
import com.chombb.retroflix.core.toLaunchSpec
import com.chombb.retroflix.play.GameActivity
import com.chombb.retroflix.settings.Prefs
import java.io.File

object GameLauncher {
    fun isInstalled(pm: PackageManager, pkg: String): Boolean = try {
        pm.getPackageInfo(pkg, 0); true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    /** OpenGL ES major version of this TV (2 on Mi Box 3), 0 if unknown. */
    fun glesMajor(ctx: Context): Int = runCatching {
        (ctx.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager).deviceConfigurationInfo.reqGlEsVersion shr 16
    }.getOrDefault(0)

    private fun builtinUsable(ctx: Context, sys: SystemDef, prefs: Prefs): Boolean =
        Playable.builtinUsable(sys.id, BuiltinCores.emulatorFor(sys.id) != null, glesMajor(ctx),
            prefs.pspCrashLevel >= PspMode.BLOCKED)

    /**
     * Built-in core first (no other app needed), then external emulators that are installed.
     * A built-in core this TV can't run (N64 on OpenGL ES 2) is left out, so it is never chosen.
     */
    fun installedFor(ctx: Context, sys: SystemDef, prefs: Prefs = Prefs(ctx)): List<EmulatorDef> =
        listOfNotNull(BuiltinCores.emulatorFor(sys.id)?.takeIf { builtinUsable(ctx, sys, prefs) }) +
            sys.emulators.filter { isInstalled(ctx.packageManager, it.pkg) }

    /** null when games of this system can start on this TV, else why not (shown grey on the main screen). */
    fun unavailableReason(ctx: Context, sys: SystemDef, prefs: Prefs, glesMajor: Int): String? =
        Playable.reason(sys.id, BuiltinCores.emulatorFor(sys.id) != null, glesMajor,
            prefs.pspCrashLevel >= PspMode.BLOCKED,
            externalInstalled = sys.emulators.any { isInstalled(ctx.packageManager, it.pkg) },
            externalApp = sys.emulators.firstOrNull()?.label)

    /** The user's choice if still installed, else the first installed emulator in priority order. */
    fun choose(ctx: Context, sys: SystemDef, prefs: Prefs): EmulatorDef? {
        val installed = installedFor(ctx, sys, prefs)
        val wanted = prefs.emulatorId(sys.id)
        return installed.firstOrNull { it.id == wanted } ?: installed.firstOrNull()
    }

    /** Starts the game. @return null on success, or a message to show. */
    fun launch(activity: Activity, sys: SystemDef, game: Game, prefs: Prefs): String? {
        val emu = choose(activity, sys, prefs)
            ?: return unavailableReason(activity, sys, prefs, glesMajor(activity))
                ?: "No emulator for ${SystemInfo.of(sys.id).name}. Install ${sys.emulators.firstOrNull()?.label ?: "an emulator"}."
        if (!File(game.romPath).isFile) return "ROM not found:\n${game.romPath}"
        if (emu.id == BuiltinCores.EMULATOR_ID) {
            GameActivity.start(activity, sys.id, game.romPath)
            return null
        }

        // The PPSSPP app treats a .zip as homebrew to install, not a game: Redump PSP zips need Built-in.
        val ext = File(game.romPath).extension.lowercase()
        if (sys.id == "psp" && (ext == "zip" || ext == "7z")) {
            return "${emu.label} can't open zipped PSP games. Pick \"Built-in\" for PSP in Settings, or unzip the ISO on your PC."
        }

        val spec = emu.toLaunchSpec(game.romPath)
        val uri: Uri? = if (spec.useContentUri) contentUri(activity, game.romPath) else null

        fun build(explicitClass: Boolean): Intent {
            val i = Intent(spec.action ?: Intent.ACTION_MAIN)
            if (explicitClass && spec.cls != null) i.setClassName(spec.pkg, spec.cls) else i.setPackage(spec.pkg)
            if (uri != null) {
                i.data = uri
                i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            for ((k, v) in spec.extras) i.putExtra(k, v.replace("{romuri}", uri?.toString() ?: game.romPath))
            i.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION)
            return i
        }

        return try {
            activity.startActivity(build(explicitClass = true))
            null
        } catch (e: ActivityNotFoundException) {
            // Activity renamed in a newer emulator version: let the emulator's own VIEW filter pick it.
            if (spec.action == EmulatorDef.ACTION_VIEW) {
                try { activity.startActivity(build(explicitClass = false)); null }
                catch (e2: Exception) { "${emu.label} could not open this game. Try another emulator in Settings." }
            } else {
                "${emu.label} could not open this game. Try another emulator in Settings."
            }
        } catch (e: Exception) {
            "${emu.label}: ${e.javaClass.simpleName}. Try another emulator in Settings."
        }
    }

    private fun contentUri(ctx: Context, path: String): Uri = try {
        FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", File(path))
    } catch (e: IllegalArgumentException) {
        Uri.fromFile(File(path))
    }
}
