package com.chombb.retroflix.core

/**
 * Over-the-air update info, read from `release/version.json` in the GitHub repo:
 * {"versionCode": 3, "versionName": "0.3.0", "apkUrl": "https://…/v0.3.0.apk", "notes": "…"}
 */
object Ota {
    const val VERSION_URL = "https://raw.githubusercontent.com/chombeee/RETROFLIX/main/release/version.json"

    data class UpdateInfo(val versionCode: Int, val versionName: String, val apkUrl: String, val notes: String)

    private fun intField(json: String, key: String) =
        Regex("\"$key\"\\s*:\\s*(\\d+)").find(json)?.groupValues?.get(1)?.toIntOrNull()

    private fun strField(json: String, key: String): String? =
        Regex("\"$key\"\\s*:\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").find(json)?.groupValues?.get(1)?.let(::unescape)

    private fun unescape(s: String): String {
        val sb = StringBuilder()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            if (c == '\\' && i + 1 < s.length) {
                when (val n = s[i + 1]) {
                    'n' -> sb.append('\n'); 't' -> sb.append('\t'); 'r' -> {}
                    'u' -> if (i + 5 < s.length) { sb.append(s.substring(i + 2, i + 6).toInt(16).toChar()); i += 4 }
                    else -> sb.append(n)
                }
                i += 2
            } else { sb.append(c); i++ }
        }
        return sb.toString()
    }

    /** @return null if the file is not a valid version.json (or the APK isn't on https). */
    fun parse(json: String): UpdateInfo? {
        val code = intField(json, "versionCode") ?: return null
        val name = strField(json, "versionName") ?: return null
        val url = strField(json, "apkUrl")?.takeIf { it.startsWith("https://") } ?: return null
        return UpdateInfo(code, name, url, strField(json, "notes") ?: "")
    }

    fun isNewer(info: UpdateInfo, installedCode: Int) = info.versionCode > installedCode
}
