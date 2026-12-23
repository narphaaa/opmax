package com.noop.ble

import com.noop.protocol.HIST_STALE_CLOCK_THRESHOLD_SEC
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StrapClockTest {
    private val now = 1_798_055_103L
    private val day = 86_400L

    private fun u32(v: Long) = ByteArray(4) { (v shr (8 * it)).toByte() }

    /** aa, length, header check, type 36, seq, GET_CLOCK, the request's seq, result, body, checksum */
    private fun reply(result: Int, body: ByteArray) =
        byteArrayOf(0xAA.toByte(), 0, 0, 0, 36, 7, 11, 7, result.toByte()) + body + ByteArray(4)

    @Test fun readsBothReplyLayouts() {
        assertEquals(now, StrapClock.read(reply(1, u32(now) + ByteArray(4)), now + 1))
        assertEquals(now, StrapClock.read(reply(1, byteArrayOf(1) + u32(now) + ByteArray(2)), now + 1))
    }

    @Test fun readsAClockThatIsMonthsBehind() {
        val behind = now - 90 * day
        assertEquals(behind, StrapClock.read(reply(1, u32(behind) + ByteArray(4)), now))
        assertEquals(behind, StrapClock.read(reply(1, byteArrayOf(1) + u32(behind) + ByteArray(2)), now))
    }

    @Test fun aFailedReadIsNotAClock() {
        assertNull(StrapClock.read(reply(0, byteArrayOf(1) + ByteArray(6)), now))
        assertNull("success with no time in it", StrapClock.read(reply(1, ByteArray(8)), now))
        assertNull(StrapClock.read(reply(1, byteArrayOf(1) + ByteArray(6)), now))
        assertNull("cut short", StrapClock.read(reply(1, byteArrayOf(1)), now))
    }

    @Test fun aStrapLeftOffForAWeekendKeepsItsDates() {
        val clock = ClockRef(device = now.toInt(), wall = now.toInt() + 1)
        val ref = StrapClock.reference(clock, 0, newestRecord = now - 2 * day, newestRecordWall = now)!!
        assertTrue(abs(ref.wall - ref.device) < HIST_STALE_CLOCK_THRESHOLD_SEC)
    }

    @Test fun aStrapThatIsReallyBehindIsCorrectedByItsClock() {
        val clock = ClockRef(device = (now - 90 * day).toInt(), wall = now.toInt())
        val ref = StrapClock.reference(clock, 0, newestRecord = now - 95 * day, newestRecordWall = now)!!
        assertEquals((90 * day).toInt(), ref.wall - ref.device)
    }

    @Test fun theNewestRecordIsOnlyUsedWhenTheStrapNeverAnswers() {
        for (tries in 0 until StrapClock.RETRIES) {
            assertNull(StrapClock.reference(null, tries, now - 2 * day, now))
        }
        assertEquals(
            ClockRef((now - 2 * day).toInt(), now.toInt()),
            StrapClock.reference(null, StrapClock.RETRIES, now - 2 * day, now),
        )
        assertNull(StrapClock.reference(null, StrapClock.RETRIES, null, now))
    }
}
