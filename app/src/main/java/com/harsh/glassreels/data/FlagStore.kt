package com.harsh.glassreels.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/**
 * Persistent local store (likes, saves, hidden, search history, collections).
 * Plain SQLite on purpose: no annotation processor, so the build stays simple.
 * Only video ids are stored; original files are never copied or moved.
 */
class FlagStore(context: Context) : SQLiteOpenHelper(context, "glassreels.db", null, 2) {
    /** Write-ahead logging: reads (UI) never wait for a write (like / save / hide). */
    override fun onConfigure(db: SQLiteDatabase) { db.setWriteAheadLoggingEnabled(true) }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE flags(video_id INTEGER NOT NULL, kind TEXT NOT NULL, ts INTEGER NOT NULL, PRIMARY KEY(video_id, kind))")
        db.execSQL("CREATE TABLE history(q TEXT PRIMARY KEY, ts INTEGER NOT NULL)")
        db.execSQL("CREATE TABLE collections(id INTEGER PRIMARY KEY AUTOINCREMENT, name TEXT NOT NULL)")
        db.execSQL("CREATE TABLE collection_items(cid INTEGER NOT NULL, video_id INTEGER NOT NULL, PRIMARY KEY(cid, video_id))")
        createIndexes(db)
    }

    // The primary keys start with video_id / cid, so "WHERE kind = ?" and "WHERE video_id = ?" (collection_items) scanned the table.
    private fun createIndexes(db: SQLiteDatabase) {
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_flags_kind ON flags(kind)")
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_collection_items_video ON collection_items(video_id)")
    }

    /** v1 -> v2 only adds indexes; no user data is touched. */
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createIndexes(db)
    }

    /** likes, saves and hidden in ONE query (was three). */
    fun loadAll(): Map<Flag, Set<Long>> {
        val out = Flag.entries.associateWith { HashSet<Long>() }
        readableDatabase.rawQuery("SELECT video_id, kind FROM flags", null).use {
            while (it.moveToNext()) {
                val f = Flag.entries.firstOrNull { f -> f.db == it.getString(1) } ?: continue
                out.getValue(f).add(it.getLong(0))
            }
        }
        return out
    }

    fun load(flag: Flag): Set<Long> {
        val out = HashSet<Long>()
        readableDatabase.rawQuery("SELECT video_id FROM flags WHERE kind=?", arrayOf(flag.db)).use {
            while (it.moveToNext()) out += it.getLong(0)
        }
        return out
    }

    fun set(ids: Collection<Long>, flag: Flag, on: Boolean) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (id in ids) {
                if (on) {
                    val v = ContentValues().apply {
                        put("video_id", id); put("kind", flag.db); put("ts", System.currentTimeMillis())
                    }
                    db.insertWithOnConflict("flags", null, v, SQLiteDatabase.CONFLICT_REPLACE)
                } else db.delete("flags", "video_id=? AND kind=?", arrayOf(id.toString(), flag.db))
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun removeEverywhere(ids: Collection<Long>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (id in ids) {
                db.delete("flags", "video_id=?", arrayOf(id.toString()))
                db.delete("collection_items", "video_id=?", arrayOf(id.toString()))
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    // ---- search history
    fun history(): List<String> {
        val out = ArrayList<String>()
        readableDatabase.rawQuery("SELECT q FROM history ORDER BY ts DESC LIMIT 12", null).use {
            while (it.moveToNext()) out += it.getString(0)
        }
        return out
    }

    fun addHistory(q: String) {
        val v = ContentValues().apply { put("q", q); put("ts", System.currentTimeMillis()) }
        writableDatabase.insertWithOnConflict("history", null, v, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun clearHistory() { writableDatabase.delete("history", null, null) }

    // ---- collections
    fun collections(): List<VideoCollection> {
        val out = ArrayList<VideoCollection>()
        readableDatabase.rawQuery(
            "SELECT c.id, c.name, (SELECT COUNT(*) FROM collection_items i WHERE i.cid=c.id) FROM collections c ORDER BY c.name COLLATE NOCASE",
            null,
        ).use { while (it.moveToNext()) out += VideoCollection(it.getLong(0), it.getString(1), it.getInt(2)) }
        return out
    }

    fun createCollection(name: String): Long {
        val v = ContentValues().apply { put("name", name) }
        return writableDatabase.insert("collections", null, v)
    }

    fun deleteCollection(id: Long) {
        val db = writableDatabase
        db.delete("collection_items", "cid=?", arrayOf(id.toString()))
        db.delete("collections", "id=?", arrayOf(id.toString()))
    }

    fun addToCollection(cid: Long, ids: Collection<Long>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (id in ids) {
                val v = ContentValues().apply { put("cid", cid); put("video_id", id) }
                db.insertWithOnConflict("collection_items", null, v, SQLiteDatabase.CONFLICT_IGNORE)
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    fun collectionItems(cid: Long): Set<Long> {
        val out = HashSet<Long>()
        readableDatabase.rawQuery("SELECT video_id FROM collection_items WHERE cid=?", arrayOf(cid.toString())).use {
            while (it.moveToNext()) out += it.getLong(0)
        }
        return out
    }
}
