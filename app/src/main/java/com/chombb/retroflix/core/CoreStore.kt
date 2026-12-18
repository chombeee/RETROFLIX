package com.chombb.retroflix.core

import java.io.File
import java.io.IOException

/**
 * Emulator cores, downloaded the first time a system is played.
 * Android only runs native code from the app's own internal storage, so the core that *runs* lives
 * in [internalDir]; a copy is kept on the pendrive ([pendriveDirs] / [sink]) so a reinstall or another
 * TV gets it back without internet.
 */
class CoreStore(
    private val internalDir: File,
    private val pendriveDirs: List<File>,
    private val sink: MediaSink?,
    /** Backup folder on the pendrive, relative to the ROM folder ([BuiltinCores.pendriveDir]). */
    private val backupDir: String = PENDRIVE_DIR,
) {
    fun installed(core: BuiltinCores.Core): File? =
        File(internalDir, core.lib).takeIf { it.isFile && it.length() > MIN_CORE_BYTES }

    /**
     * Returns the runnable core file, copying it from the pendrive or downloading it if needed.
     * [fetch] downloads url into the file, reporting 0..100; it throws IOException on failure.
     */
    fun ensure(core: BuiltinCores.Core, fetch: (String, File, (Int) -> Unit) -> Unit, onProgress: (Int) -> Unit): File {
        installed(core)?.let { return it }
        internalDir.mkdirs()
        val dest = File(internalDir, core.lib)
        val tmp = File(internalDir, core.lib + ".part")
        tmp.delete()

        val onUsb = pendriveDirs.map { File(it, core.lib) }.firstOrNull { it.isFile && it.length() > MIN_CORE_BYTES }
        if (onUsb != null) {
            onUsb.inputStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
        } else {
            fetch(core.url, tmp, onProgress)
            if (core.zipped) unzipCore(tmp)
            if (tmp.length() <= MIN_CORE_BYTES) { tmp.delete(); throw IOException("download too small") }
        }
        if (!tmp.renameTo(dest)) { tmp.delete(); throw IOException("cannot install core") }
        dest.setReadable(true)
        if (onUsb == null) sink?.save("$backupDir/${core.lib}", dest) // best effort backup on the pendrive
        return dest
    }

    /** True when [core] needs no support files, or they are already unpacked in [systemDir]. */
    fun assetsInstalled(core: BuiltinCores.Core, systemDir: File): Boolean {
        val a = core.assets ?: return true
        return File(File(systemDir, a.dir), ASSETS_MARKER).isFile
    }

    /**
     * Unpacks [core]'s support files into `<systemDir>/<assets.dir>`, from the pendrive copy if there
     * is one, else downloaded (and then backed up to the pendrive). Same [fetch] contract as [ensure].
     */
    fun ensureAssets(core: BuiltinCores.Core, systemDir: File, fetch: (String, File, (Int) -> Unit) -> Unit, onProgress: (Int) -> Unit) {
        val a = core.assets ?: return
        if (assetsInstalled(core, systemDir)) return
        internalDir.mkdirs()
        val onUsb = pendriveDirs.map { File(it, a.backupName) }.firstOrNull { it.isFile && it.length() > MIN_CORE_BYTES }
        val zip = onUsb ?: File(internalDir, a.backupName + ".part").also { tmp ->
            tmp.delete()
            fetch(a.url, tmp, onProgress)
            if (tmp.length() <= MIN_CORE_BYTES) { tmp.delete(); throw IOException("download too small") }
        }
        val dest = File(systemDir, a.dir)
        val work = File(systemDir, a.dir + ".part").apply { deleteRecursively(); mkdirs() }
        try {
            java.util.zip.ZipFile(zip).use { z ->
                for (e in z.entries()) {
                    val out = File(work, e.name)
                    if (!out.canonicalPath.startsWith(work.canonicalPath + File.separator)) continue // bad entry name
                    if (e.isDirectory) { out.mkdirs(); continue }
                    out.parentFile?.mkdirs()
                    z.getInputStream(e).use { input -> out.outputStream().use { input.copyTo(it) } }
                }
            }
        } catch (e: java.util.zip.ZipException) {
            work.deleteRecursively()
            if (onUsb == null) zip.delete()
            throw IOException("bad assets zip")
        }
        File(work, ASSETS_MARKER).writeText(a.url)
        dest.deleteRecursively()
        if (!work.renameTo(dest)) { work.deleteRecursively(); throw IOException("cannot install assets") }
        if (onUsb == null) {
            sink?.save("$backupDir/${a.backupName}", zip) // best effort backup on the pendrive
            zip.delete()
        }
    }

    /** Replaces [file] (a .zip from the libretro buildbot) with the .so inside it. */
    private fun unzipCore(file: File) {
        val out = File(file.path + ".so")
        try {
            java.util.zip.ZipFile(file).use { zip ->
                val entry = zip.entries().asSequence().firstOrNull { !it.isDirectory && it.name.endsWith(".so") }
                    ?: throw IOException("no core inside zip")
                zip.getInputStream(entry).use { input -> out.outputStream().use { input.copyTo(it) } }
            }
        } catch (e: java.util.zip.ZipException) {
            throw IOException("bad core zip")
        } finally {
            file.delete()
        }
        if (!out.renameTo(file)) throw IOException("cannot unpack core")
    }

    companion object {
        /** Folder (relative to the ROM root) holding the pendrive copy of the cores. */
        const val PENDRIVE_DIR = ".retroflix/cores"
        private const val MIN_CORE_BYTES = 64L * 1024
        private const val ASSETS_MARKER = ".retroflix-assets"
    }
}
