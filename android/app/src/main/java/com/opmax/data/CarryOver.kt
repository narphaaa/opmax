package com.opmax.data

import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabaseCorruptException
import java.io.File

/**
 * Keeps what this phone recorded after a backup was made.
 *
 * Restoring puts the backup's database in place of the current one. The strap deletes readings once the app
 * has saved them, so anything synced between making the backup and restoring it exists nowhere else.
 */
internal object CarryOver {

    // Sleep and workouts are added below, only where they don't overlap one the backup already has.
    private val SPANS = listOf("sleepSession", "workout")

    // Straps are added below. The rest is Android's and Room's own, or worked out again from the readings.
    private val SKIP = SPANS + listOf(
        "pairedDevice", "room_master_table", "android_metadata", "sqlite_sequence", "scoreInputProvenance", "dayOwnership",
    )

    /** Adds to [restored] every row of [previous] that it lacks. The backup wins where both have one. */
    fun into(restored: File, previous: File) {
        SQLiteDatabase.openDatabase(restored.path, null, SQLiteDatabase.OPEN_READWRITE) { throw SQLiteDatabaseCorruptException("${it.path} is damaged") }.use { db ->
            db.execSQL("ATTACH DATABASE ? AS old", arrayOf(previous.path))
            db.beginTransaction()
            try {
                val shared = tables(db, "main") intersect tables(db, "old")
                for (table in shared - SKIP.toSet()) copy(db, table)
                for (table in SPANS.filter { it in shared }) copy(
                    db, table,
                    "WHERE NOT EXISTS (SELECT 1 FROM main.`$table` b WHERE b.deviceId = o.deviceId " +
                        "AND b.startTs < o.endTs AND b.endTs > o.startTs)",
                )
                if ("pairedDevice" in shared) {
                    copy(db, "pairedDevice", "WHERE o.status != 'active'")
                    // Only one strap can be the active one, and the backup has already picked it.
                    copy(db, "pairedDevice", "WHERE o.status = 'active'", mapOf("status" to "'paired'"))
                }
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
            db.execSQL("DETACH DATABASE old")
        }
    }

    private fun copy(db: SQLiteDatabase, table: String, where: String = "", instead: Map<String, String> = emptyMap()) {
        val columns = (columns(db, "main", table) intersect columns(db, "old", table)).toList()
        val into = columns.joinToString { "`$it`" }
        val from = columns.joinToString { instead[it] ?: "o.`$it`" }
        db.execSQL("INSERT OR IGNORE INTO main.`$table` ($into) SELECT $from FROM old.`$table` o $where")
    }

    private fun tables(db: SQLiteDatabase, schema: String) =
        strings(db, "SELECT name FROM $schema.sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%'")

    private fun columns(db: SQLiteDatabase, schema: String, table: String) =
        strings(db, "PRAGMA $schema.table_info(`$table`)", column = 1)

    private fun strings(db: SQLiteDatabase, sql: String, column: Int = 0): Set<String> =
        db.rawQuery(sql, null).use { c -> buildSet { while (c.moveToNext()) add(c.getString(column)) } }
}
