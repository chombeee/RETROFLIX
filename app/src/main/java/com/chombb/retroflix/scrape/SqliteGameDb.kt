package com.chombb.retroflix.scrape

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import com.chombb.retroflix.core.DbGame
import com.chombb.retroflix.core.GameDb
import java.io.Closeable
import java.io.File

/** The bundled libretro game database (assets/gamedb.sqlite), copied out once because SQLite needs a real file. */
class SqliteGameDb(ctx: Context) : GameDb, Closeable {
    private val db: SQLiteDatabase

    init {
        val file = File(ctx.filesDir, DB_FILE)
        if (!file.isFile) {
            ctx.filesDir.listFiles()?.filter { it.name.startsWith("gamedb") }?.forEach { it.delete() }
            val tmp = File(file.path + ".tmp")
            ctx.assets.open("gamedb.sqlite").use { input -> tmp.outputStream().use { input.copyTo(it) } }
            tmp.renameTo(file)
        }
        db = SQLiteDatabase.openDatabase(file.path, null,
            SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS)
    }

    override fun byCrc(systems: List<String>, crc: String) = one("crc = ?", arrayOf(crc), systems)
    override fun byRom(systems: List<String>, fileName: String) = one("rom = ?", arrayOf(fileName), systems)
    override fun byNorm(systems: List<String>, norm: String) = one("norm = ?", arrayOf(norm), systems)
    override fun byNormPrefix(systems: List<String>, prefix: String) =
        one("norm >= ? AND norm < ?", arrayOf(prefix, "$prefix{"), systems)

    private fun one(where: String, args: Array<String>, systems: List<String>): DbGame? {
        if (systems.isEmpty()) return null
        val sql = "SELECT name, dev FROM games WHERE $where AND sys IN (${systems.joinToString(",") { "?" }}) ORDER BY rank LIMIT 1"
        return db.rawQuery(sql, args + systems.toTypedArray()).use { c ->
            if (c.moveToFirst()) DbGame(c.getString(0), if (c.isNull(1)) null else c.getString(1)) else null
        }
    }

    override fun close() = db.close()

    companion object {
        /** Bump when assets/gamedb.sqlite changes so the new copy replaces the old one. */
        private const val DB_FILE = "gamedb-v1.sqlite"
    }
}
