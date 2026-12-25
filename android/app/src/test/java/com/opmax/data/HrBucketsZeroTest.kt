package com.opmax.data

import androidx.room.Room
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** A stored heart rate of 0 means the strap had no reading. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE)
class HrBucketsZeroTest {
    private fun buckets(hr: List<HrSample>, ppg: List<PpgHrSample> = emptyList()): List<HrBucket> {
        val db = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(), WhoopDatabase::class.java,
        ).allowMainThreadQueries().build()
        try {
            return runBlocking {
                db.whoopDao().insertHr(hr)
                db.whoopDao().insertPpgHr(ppg)
                db.whoopDao().hrBuckets("s", 0, 299, 300)
            }
        } finally {
            db.close()
        }
    }

    @Test fun `zero is left out of the average and the lowest`() =
        assertEquals(
            listOf(HrBucket(0, 60.0, 50.0, 70.0)),
            buckets(listOf(HrSample("s", 1, 50), HrSample("s", 2, 0), HrSample("s", 3, 70))),
        )

    @Test fun `only zeros gives nothing`() =
        assertEquals(emptyList<HrBucket>(), buckets(listOf(HrSample("s", 1, 0))))

    @Test fun `a derived reading fills in for a zero but not for a real one`() =
        assertEquals(
            listOf(HrBucket(0, 60.0, 50.0, 70.0)),
            buckets(
                listOf(HrSample("s", 1, 50), HrSample("s", 2, 0)),
                listOf(PpgHrSample("s", 1, 90, 1.0), PpgHrSample("s", 2, 70, 1.0)),
            ),
        )
}
