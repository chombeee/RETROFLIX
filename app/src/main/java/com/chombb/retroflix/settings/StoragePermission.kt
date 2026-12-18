package com.chombb.retroflix.settings

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings

/** Direct file-path access to ROM folders (internal storage and USB). */
object StoragePermission {
    const val REQUEST_CODE = 42
    const val ADB_COMMAND = "adb shell appops set com.chombb.retroflix MANAGE_EXTERNAL_STORAGE allow"

    fun has(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) return Environment.isExternalStorageManager()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            return ctx.checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    /** @return false if this device has no screen to grant access (use [ADB_COMMAND] instead). */
    fun request(activity: Activity): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val perApp = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:${activity.packageName}"))
            val global = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
            for (i in listOf(perApp, global)) {
                try { activity.startActivity(i); return true } catch (e: ActivityNotFoundException) { /* try next */ }
            }
            return false
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            activity.requestPermissions(arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE, // lets us save into a ROM folder on the TV's own storage
            ), REQUEST_CODE)
        }
        return true
    }
}
