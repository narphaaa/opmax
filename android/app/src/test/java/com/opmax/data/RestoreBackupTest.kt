package com.opmax.data

import android.app.Application
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Moving from another app: a backup goes in, and whatever the strap handed over since then stays. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE, application = Application::class)
class RestoreBackupTest {
    private val app = RuntimeEnvironment.getApplication()
    private val live: File get() = app.getDatabasePath(WhoopDatabase.DB_NAME)

    // Before as well: another test in the same run may have left its own database open.
    @Before @After fun close() = WhoopDatabase.close()

    /** Fills the app's own database, then closes it. */
    private fun record(vararg sql: String) {
        val db = WhoopDatabase.get(app).openHelper.writableDatabase
        sql.forEach(db::execSQL)
        WhoopDatabase.close()
    }

    /** The app's database as a backup file. The app starts again from nothing. */
    private fun backUp(edit: (SQLiteDatabase) -> Unit = {}): Uri {
        SQLiteDatabase.openDatabase(live.path, null, SQLiteDatabase.OPEN_READWRITE).use(edit)
        val file = zip("noop.noopbak", "noop-backup.sqlite", live.readBytes())
        SQLiteDatabase.deleteDatabase(live)
        return file
    }

    private fun zip(name: String, entry: String, bytes: ByteArray): Uri {
        val file = File(app.cacheDir, name)
        ZipOutputStream(file.outputStream()).use {
            it.putNextEntry(ZipEntry(entry))
            it.write(bytes)
        }
        return Uri.fromFile(file)
    }

    private fun ask(sql: String): String =
        WhoopDatabase.get(app).openHelper.readableDatabase.query(sql).use { c ->
            generateSequence { if (c.moveToNext()) (0 until c.columnCount).joinToString(":") { c.getString(it) } else null }
                .joinToString(" ")
        }

    private fun heart(ts: Int, bpm: Int) = "INSERT INTO hrSample (deviceId, ts, bpm, synced) VALUES ('my-whoop', $ts, $bpm, 0)"

    private fun sleep(start: Int, end: Int) =
        "INSERT INTO sleepSession (deviceId, startTs, endTs, userEdited) VALUES ('my-whoop', $start, $end, 0)"

    private fun strap(id: String) =
        "INSERT INTO pairedDevice (id, brand, model, sourceKind, capabilities, status, addedAt, lastSeenAt) " +
            "VALUES ('$id', 'WHOOP', 'WHOOP 5.0', 'liveBLE', 'hr', 'active', 1, 1)"

    @Test fun readings_since_the_backup_are_kept() {
        record(heart(1000, 50), heart(1001, 51))
        val backup = backUp()
        record(heart(1001, 99), heart(1002, 52))

        assertEquals(DataBackup.ImportResult.NeedsRestart, DataBackup.importFrom(app, backup))
        assertEquals("1000:50 1001:51 1002:52", ask("SELECT ts, bpm FROM hrSample ORDER BY ts"))
    }

    @Test fun a_night_both_have_is_not_counted_twice() {
        record(sleep(1000, 9000))
        val backup = backUp()
        record(sleep(1060, 9000), sleep(90_000, 99_000))

        DataBackup.importFrom(app, backup)
        assertEquals("1000 90000", ask("SELECT startTs FROM sleepSession ORDER BY startTs"))
    }

    @Test fun only_one_strap_stays_active() {
        record()
        val backup = backUp()
        record("UPDATE pairedDevice SET status = 'paired'", strap("whoop-new"))

        DataBackup.importFrom(app, backup)
        assertEquals("my-whoop:active whoop-new:paired", ask("SELECT id, status FROM pairedDevice ORDER BY id"))
    }

    @Test fun works_on_a_phone_with_nothing_on_it() {
        record(heart(1000, 50))
        val backup = backUp()

        assertEquals(DataBackup.ImportResult.NeedsRestart, DataBackup.importFrom(app, backup))
        assertEquals("1000:50", ask("SELECT ts, bpm FROM hrSample"))
    }

    @Test fun an_old_coach_chat_does_not_come_back() {
        record(heart(1000, 50))
        val backup = backUp { it.execSQL("INSERT INTO coachMessage VALUES ('a', 'user', 'How did I sleep?', 'x', 1, 0)") }

        assertEquals(DataBackup.ImportResult.NeedsRestart, DataBackup.importFrom(app, backup))
        assertEquals("1000:50", ask("SELECT ts, bpm FROM hrSample"))
        assertEquals("0", ask("SELECT COUNT(*) FROM coachMessage"))
    }

    @Test fun a_backup_from_a_newer_app_changes_nothing() {
        record(heart(1000, 50))
        val backup = backUp { it.version = WhoopDatabase.SCHEMA_VERSION + 1 }
        record(heart(2000, 60))

        assertTrue(DataBackup.importFrom(app, backup) is DataBackup.ImportResult.Failed)
        assertEquals("2000:60", ask("SELECT ts, bpm FROM hrSample"))
    }

    @Test fun a_backup_that_cannot_be_opened_changes_nothing() {
        record(heart(1000, 50))
        val backup = backUp { it.execSQL("DROP TABLE workout"); it.execSQL("UPDATE room_master_table SET identity_hash = 'x'") }
        record(heart(2000, 60))

        assertTrue(DataBackup.importFrom(app, backup) is DataBackup.ImportResult.Failed)
        assertEquals("2000:60", ask("SELECT ts, bpm FROM hrSample"))
    }

    @Test fun setup_can_tell_a_backup_from_a_WHOOP_export() {
        record()
        assertTrue(DataBackup.isBackup(app, backUp()))
        assertFalse(DataBackup.isBackup(app, zip("whoop.zip", "physiological_cycles.csv", "a,b".toByteArray())))
        assertFalse(DataBackup.isBackup(app, Uri.fromFile(File(app.cacheDir, "notes.txt").apply { writeText("hello there, everyone") })))
        assertFalse(DataBackup.isBackup(app, Uri.fromFile(File(app.cacheDir, "missing"))))
    }
}
