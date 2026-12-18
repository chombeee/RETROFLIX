package com.chombb.retroflix.update

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import com.chombb.retroflix.BuildConfig
import com.chombb.retroflix.core.Ota
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** OTA updates from GitHub: reads release/version.json, downloads the APK, opens Android's installer. */
object Updater {
    private val main = Handler(Looper.getMainLooper())
    private var lastCheckAt = 0L

    /**
     * Quiet check each time the main screen opens (at most every 10 minutes): only speaks up if
     * there is an update. An Android TV keeps the app in memory for days, so "once per app start"
     * meant a new update was often never noticed.
     */
    fun checkOnStart(activity: Activity) {
        val now = android.os.SystemClock.elapsedRealtime()
        if (lastCheckAt != 0L && now - lastCheckAt < RECHECK_MS) return
        lastCheckAt = now
        check(activity, quiet = true)
    }

    private const val RECHECK_MS = 10 * 60 * 1000L

    fun check(activity: Activity, quiet: Boolean) {
        if (!quiet) toast(activity, "Checking for updates…")
        Thread {
            val info = try {
                Ota.parse(getText("${Ota.VERSION_URL}?t=${System.currentTimeMillis()}"))
            } catch (e: Exception) {
                null
            }
            main.post {
                if (activity.isFinishing) return@post
                when {
                    info != null && Ota.isNewer(info, BuildConfig.VERSION_CODE) -> ask(activity, info)
                    quiet -> {}
                    info == null -> toast(activity, "Could not check for updates. Is the TV online?")
                    else -> toast(activity, "RetroFlix is up to date (v${BuildConfig.VERSION_NAME})")
                }
            }
        }.start()
    }

    private fun ask(activity: Activity, info: Ota.UpdateInfo) {
        AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Update available: v${info.versionName}")
            .setMessage(info.notes.ifBlank { "A new version of RetroFlix is ready." } +
                "\n\nInstalled: v${BuildConfig.VERSION_NAME}")
            .setPositiveButton("Install") { _, _ -> download(activity, info) }
            .setNegativeButton("Later", null)
            .show()
    }

    private fun download(activity: Activity, info: Ota.UpdateInfo) {
        val dialog = AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Downloading v${info.versionName}")
            .setMessage("0%")
            .setCancelable(false)
            .show()
        val dir = activity.externalCacheDir ?: activity.cacheDir
        val apk = File(dir, "retroflix-update.apk")
        Thread {
            try {
                getFile(info.apkUrl, apk) { pct -> main.post { if (alive(activity)) dialog.setMessage("$pct%") } }
                main.post {
                    close(activity, dialog)
                    if (!alive(activity)) return@post
                    val problem = checkApk(activity, apk)
                    if (problem != null) { apk.delete(); explain(activity, problem) } else install(activity, apk)
                }
            } catch (e: Exception) {
                apk.delete()
                main.post {
                    close(activity, dialog)
                    if (alive(activity)) toast(activity, "Muat turun gagal: ${e.message ?: e.javaClass.simpleName}")
                }
            }
        }.start()
    }

    private fun alive(activity: Activity) = !activity.isFinishing && !activity.isDestroyed

    /** The screen may have closed during the download: dismissing then would crash the app. */
    private fun close(activity: Activity, dialog: AlertDialog) {
        if (alive(activity)) runCatching { dialog.dismiss() }
    }

    /**
     * Android only says "App not installed" when an update can't go in. Check the usual reasons
     * first and explain them: @return what is wrong, or null when the APK can be installed.
     */
    @Suppress("DEPRECATION")
    private fun checkApk(activity: Activity, apk: File): String? {
        val pm = activity.packageManager
        val incoming = runCatching { pm.getPackageArchiveInfo(apk.path, PackageManager.GET_SIGNATURES) }.getOrNull()
            ?: return "Fail update yang dimuat turun rosak (bukan APK). Cuba lagi nanti."
        if (incoming.packageName != null && incoming.packageName != activity.packageName) {
            return "Fail di GitHub bukan APK RetroFlix (${incoming.packageName})."
        }
        if (incoming.versionCode <= BuildConfig.VERSION_CODE) {
            return "APK di GitHub masih versi lama (versionCode ${incoming.versionCode}, TV ni ${BuildConfig.VERSION_CODE}).\n\n" +
                "Upload APK yang betul ke GitHub Release dulu."
        }
        val mine = runCatching { pm.getPackageInfo(activity.packageName, PackageManager.GET_SIGNATURES).signatures }.getOrNull()
        val theirs = incoming.signatures
        if (mine != null && theirs != null && mine.isNotEmpty() && theirs.isNotEmpty() && !mine.contentEquals(theirs)) {
            return "APK baru ditandatangan dengan key lain (dibuild di PC lain, atau debug key PC dah bertukar). " +
                "Android takkan benarkan update ni.\n\nUninstall RetroFlix dulu, kemudian pasang APK baru. " +
                "Setting, save game dan gambar dalam pendrive tak hilang (pilih Pulihkan bila ditanya)."
        }
        return null
    }

    private fun explain(activity: Activity, text: String) {
        AlertDialog.Builder(activity, android.R.style.Theme_Material_Dialog_Alert)
            .setTitle("Update tak dapat dipasang")
            .setMessage(text)
            .setPositiveButton("OK", null)
            .show()
    }

    private fun install(activity: Activity, apk: File) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !activity.packageManager.canRequestPackageInstalls()) {
            try {
                activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${activity.packageName}")))
                toast(activity, "Allow RetroFlix to install apps, then go back and choose Settings → Check for update again.")
            } catch (e: ActivityNotFoundException) {
                toast(activity, "Allow \"Unknown sources\" for RetroFlix in TV Settings → Security, then try again.")
            }
            return
        }
        val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            FileProvider.getUriForFile(activity, "${activity.packageName}.files", apk)
        } else {
            Uri.fromFile(apk)
        }
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            activity.startActivity(intent)
        } catch (e: Exception) {
            toast(activity, "Could not open the installer: ${e.javaClass.simpleName}")
        }
    }

    private fun open(url: String): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 10_000
        c.readTimeout = 30_000
        c.instanceFollowRedirects = true // GitHub release downloads redirect to its CDN (https -> https)
        c.setRequestProperty("User-Agent", "RetroFlix")
        c.setRequestProperty("Cache-Control", "no-cache")
        if (c.responseCode !in 200..299) {
            val code = c.responseCode
            c.disconnect()
            throw IOException("HTTP $code")
        }
        return c
    }

    private fun getText(url: String): String {
        val c = open(url)
        try { return c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
    }

    private fun getFile(url: String, dest: File, onPercent: (Int) -> Unit) {
        val c = open(url)
        try {
            val total = c.contentLength.toLong()
            var done = 0L
            var lastPct = -1
            c.inputStream.use { input ->
                dest.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        if (total > 0) {
                            val pct = (done * 100 / total).toInt()
                            if (pct >= lastPct + 5) { lastPct = pct; onPercent(pct) }
                        }
                    }
                }
            }
            if (total > 0 && done != total) throw IOException("incomplete download")
        } finally {
            c.disconnect()
        }
    }

    private fun toast(activity: Activity, text: String) = Toast.makeText(activity, text, Toast.LENGTH_LONG).show()
}
