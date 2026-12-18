package com.chombb.retroflix.storage

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.documentfile.provider.DocumentFile
import com.chombb.retroflix.core.CoreStore
import com.chombb.retroflix.core.DirSink
import com.chombb.retroflix.core.FallbackSink
import com.chombb.retroflix.core.MediaSink
import com.chombb.retroflix.settings.Prefs
import java.io.File

/**
 * Picks where downloads (pictures, gamelist.xml, core backups) are saved, best first:
 * 1. straight into the ROM folder (pendrive) when Android lets us write there;
 * 2. into the ROM folder through the folder permission granted in Settings ("Allow writing to USB");
 * 3. RetroFlix's own folder on the same drive (Android/data/…), else the TV's internal storage.
 */
object Sinks {
    enum class Kind { ROM_FOLDER, ROM_FOLDER_PERMISSION, APP_FOLDER_USB, TV, CUSTOM }

    /** [base] is the folder the sink's relative paths live in, to read files back. */
    data class Choice(val sink: MediaSink, val kind: Kind, val base: File)

    fun choose(ctx: Context, romRoot: String?): Choice {
        val root = romRoot?.let(::File)?.takeIf { it.isDirectory }
        if (root != null) {
            if (DirSink.canWrite(root)) return Choice(DirSink(root, inRomFolder = true), Kind.ROM_FOLDER, root)
            val tree = Prefs(ctx).usbTreeFor(root.absolutePath)
            if (tree != null && hasPermission(ctx, tree)) {
                return Choice(SafSink(ctx, tree, root), Kind.ROM_FOLDER_PERMISSION, root)
            }
        }
        val usbApp = root?.let { appFolderOnSameDrive(ctx, it) }
        if (usbApp != null) return Choice(DirSink(usbApp, inRomFolder = false), Kind.APP_FOLDER_USB, usbApp)
        val tv = File(ctx.filesDir, "downloads")
        return Choice(DirSink(tv, inRomFolder = false), Kind.TV, tv)
    }

    /** Pictures on the TV when "Memori TV" is chosen (also the last fallback of [choose]). */
    fun tvMediaDir(ctx: Context) = File(ctx.filesDir, "downloads")

    /**
     * Where downloaded pictures go, as chosen in Settings: the user's own folder, the ROM folder
     * (see [choose] for its fallbacks) or the TV. A chosen folder that can't be written falls back
     * to [choose], so pictures are never lost.
     */
    fun forMedia(ctx: Context, romRoot: String?): Choice {
        val prefs = Prefs(ctx)
        val chosen = when (prefs.mediaMode) {
            "tv" -> tvMediaDir(ctx).let { Choice(DirSink(it, inRomFolder = false), Kind.TV, it) }
            "custom" -> prefs.mediaDir?.let(::File)?.takeIf { (it.isDirectory || it.mkdirs()) && DirSink.canWrite(it) }
                ?.let { Choice(DirSink(it, inRomFolder = false), Kind.CUSTOM, it) } ?: choose(ctx, romRoot)
            else -> choose(ctx, romRoot)
        }
        if (chosen.kind == Kind.TV) return chosen
        // If the chosen place stops taking files mid-way (pendrive full, pulled out, or Android
        // refuses it after all), the rest go to the TV instead of being downloaded over and over.
        val tv = tvMediaDir(ctx)
        return chosen.copy(sink = FallbackSink(chosen.sink, DirSink(tv, inRomFolder = false)))
    }

    /** Short text for the user when the last download job had to use the TV, or couldn't save at all. */
    fun describe(sink: MediaSink): String? {
        val f = sink as? FallbackSink ?: return null
        return when {
            f.failed -> "Gambar tak dapat disimpan (memori TV penuh?). Muat turun gambar dihentikan."
            f.switched -> "Pendrive tak boleh ditulis: gambar disimpan dalam memori TV.\nSetting → Gambar → \"Benarkan simpan terus dalam folder game\" untuk simpan dalam pendrive."
            else -> null
        }
    }

    /** Every place pictures may have been saved to before, searched when the library is scanned. */
    fun mediaRoots(ctx: Context, romRoot: String?): List<File> {
        val prefs = Prefs(ctx)
        val root = romRoot?.let(::File)
        return listOfNotNull(
            prefs.mediaDir?.let(::File),
            root?.let { appFolderOnSameDrive(ctx, it, needWrite = false) },
            tvMediaDir(ctx),
        ).filter { it.isDirectory && it.absolutePath != root?.absolutePath }.distinctBy { it.absolutePath }
    }

    /** Where a pendrive copy of the cores may already be (checked before downloading). */
    fun coreDirs(ctx: Context, romRoot: String?): List<File> {
        val root = romRoot?.let(::File) ?: return emptyList()
        return listOfNotNull(
            File(root, com.chombb.retroflix.core.BuiltinCores.pendriveDir),
            appFolderOnSameDrive(ctx, root, needWrite = false)?.let { File(it, com.chombb.retroflix.core.BuiltinCores.pendriveDir) },
        )
    }

    /**
     * `…/Android/data/com.chombb.retroflix/files` on the drive holding [root]. With [needWrite], only
     * if a file can really be created there: on Android 9 an NTFS/exFAT pendrive (Mi Box 3) has
     * this folder, but Android refuses every write into it. Without [needWrite] (reading old
     * pictures or cores back) it only has to exist.
     */
    private fun appFolderOnSameDrive(ctx: Context, root: File, needWrite: Boolean = true): File? =
        ctx.getExternalFilesDirs(null).filterNotNull().firstOrNull { d ->
            val cut = d.absolutePath.indexOf("/Android/")
            cut > 0 && root.absolutePath.startsWith(d.absolutePath.substring(0, cut)) &&
                (if (needWrite) (d.isDirectory || d.mkdirs()) && DirSink.canWrite(d) else d.isDirectory)
        }

    private fun hasPermission(ctx: Context, tree: Uri) =
        ctx.contentResolver.persistedUriPermissions.any { it.uri == tree && it.isWritePermission }

    /**
     * The document id Android uses for [root] ("primary:ROMS" or "1A2B-3C4D:ROMS"), to check the
     * user picked the ROM folder itself in the folder permission screen.
     */
    fun expectedTreeId(root: String): String? {
        val primary = "/storage/emulated/0"
        if (root == primary || root.startsWith("$primary/")) return "primary:" + root.removePrefix(primary).trimStart('/')
        val m = Regex("^/storage/([^/]+)(/.*)?$").find(root) ?: return null
        return m.groupValues[1] + ":" + m.groupValues[2].trimStart('/')
    }

    fun treeId(tree: Uri): String? = runCatching { DocumentsContract.getTreeDocumentId(tree) }.getOrNull()
}

/** Writes into the ROM folder through a folder permission (needed for USB drives on Android 9/10). */
class SafSink(private val ctx: Context, private val tree: Uri, private val rootDir: File) : MediaSink {
    override val inRomFolder = true
    private val root: DocumentFile? = DocumentFile.fromTreeUri(ctx, tree)
    private val dirs = HashMap<String, DocumentFile>()

    private fun dir(path: List<String>): DocumentFile? {
        var cur = root ?: return null
        val key = StringBuilder()
        for (seg in path) {
            key.append('/').append(seg)
            cur = dirs[key.toString()] ?: (child(cur, seg)?.takeIf { it.isDirectory } ?: cur.createDirectory(seg) ?: return null)
                .also { dirs[key.toString()] = it }
        }
        return cur
    }

    /**
     * [name] inside [parent], or null if it isn't there. USB documents are named "<drive>:<path>",
     * so the child is looked up by name directly. DocumentFile.findFile would list the whole
     * folder instead, for every picture: with 2000 pictures in one folder that took minutes.
     */
    private fun child(parent: DocumentFile, name: String): DocumentFile? {
        val parentId = runCatching { DocumentsContract.getDocumentId(parent.uri) }.getOrNull()
        if (parentId == null || !parentId.contains(':')) return parent.findFile(name)
        val id = if (parentId.endsWith(":") || parentId.endsWith("/")) parentId + name else "$parentId/$name"
        // fromTreeUri on a child's uri gives a folder-capable document for that child (documentfile 1.0.1+).
        val doc = DocumentFile.fromTreeUri(ctx, DocumentsContract.buildDocumentUriUsingTree(tree, id)) ?: return null
        return doc.takeIf { runCatching { it.exists() }.getOrDefault(false) }
    }

    /**
     * Writes [relPath] safely: into "<name>.part" first, and only when that worked is the old file
     * replaced. A pulled pendrive or a full drive never leaves a half-written save behind.
     */
    private fun write(relPath: String, body: (java.io.OutputStream) -> Unit): Boolean {
        val parts = relPath.split('/').filter { it.isNotEmpty() }
        val parent = dir(parts.dropLast(1)) ?: return false
        val name = parts.last()
        val tmpName = "$name.part"
        child(parent, tmpName)?.delete()
        val tmp = parent.createFile("application/octet-stream", tmpName) ?: return false
        try {
            val out = ctx.contentResolver.openOutputStream(tmp.uri, "w") ?: throw java.io.IOException("cannot open")
            out.use(body)
        } catch (e: Exception) {
            tmp.delete()
            return false
        }
        child(parent, name)?.delete()
        if (tmp.renameTo(name)) return true
        tmp.delete()
        return false
    }

    @Synchronized override fun save(relPath: String, src: File): String? = try {
        if (write(relPath) { out -> src.inputStream().use { it.copyTo(out) } }) {
            File(rootDir, relPath).absolutePath // same file, read back through its normal path
        } else null
    } catch (e: Exception) {
        null
    }

    @Synchronized override fun writeText(relPath: String, text: String): Boolean = try {
        write(relPath) { it.write(text.toByteArray()) }
    } catch (e: Exception) {
        false
    }
}
