package com.opmax.data

import androidx.room.Room
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** "No new data for 2 days" counts from here. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class LastSavedReadingTest {
    private fun lastSaved(readings: List<GravitySample>, addedAt: Long): Long? {
        val db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(), WhoopDatabase::class.java,
        ).allowMainThreadQueries().build()
        try {
            return runBlocking {
                db.whoopDao().upsertPairedDevice(strap("new", addedAt))
                db.whoopDao().upsertPairedDevice(strap("old", 1))
                db.whoopDao().insertGravity(readings)
                WhoopRepository(db.whoopDao()).lastSavedReadingAt("new", nowSec = 1_000)
            }
        } finally {
            db.close()
        }
    }

    private fun strap(id: String, addedAt: Long) = PairedDeviceRow(
        id = id, brand = "WHOOP", model = "WHOOP 4.0", nickname = null, sourceKind = "liveBLE",
        capabilities = "hr", status = if (id == "new") "active" else "archived", addedAt = addedAt, lastSeenAt = addedAt,
    )

    private fun at(id: String, ts: Long) = GravitySample(id, ts, 0.0, 0.0, 1.0)

    @Test fun `the newest reading from any strap`() =
        assertEquals(700L, lastSaved(listOf(at("new", 300), at("old", 700)), addedAt = 100))

    @Test fun `a strap added today is not days behind because of the old one`() =
        assertEquals(900L, lastSaved(listOf(at("old", 200)), addedAt = 900))

    @Test fun `a reading dated in the future does not hide the problem`() =
        assertEquals(300L, lastSaved(listOf(at("new", 300), at("new", 5_000)), addedAt = 100))
}
