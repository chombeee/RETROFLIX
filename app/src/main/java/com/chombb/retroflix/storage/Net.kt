package com.chombb.retroflix.storage

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

object Net {
    /** Downloads [url] into [dest] (following GitHub's redirect to its CDN), reporting 0..100. */
    fun download(url: String, dest: File, onPercent: (Int) -> Unit) {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", "RetroFlix")
            val code = c.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            val total = c.contentLength.toLong()
            var done = 0L
            var last = -1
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
                            if (pct != last) { last = pct; onPercent(pct) }
                        }
                    }
                }
            }
            if (total > 0 && done != total) throw IOException("incomplete download")
        } finally {
            c.disconnect()
        }
    }
}
