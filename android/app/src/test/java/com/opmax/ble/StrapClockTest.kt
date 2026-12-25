package com.opmax.ble

import android.app.Application
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE, application = Application::class)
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

    @Test fun onlyMoreThanADayOffIsWrong() {
        assertFalse(StrapClock.isWrong(ClockRef(now.toInt(), now.toInt() + 3_600)))
        assertTrue(StrapClock.isWrong(ClockRef((now - 2 * day).toInt(), now.toInt())))
        assertTrue(StrapClock.isWrong(ClockRef((now + 2 * day).toInt(), now.toInt())))
    }

    @Test fun aWrongClockIsRememberedForThatStrapOnly() {
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("t", 0)
        val clock = ClockRef((now - 3 * day).toInt(), now.toInt())
        StrapClock.save(prefs, "AA:BB", clock)
        assertEquals(clock, StrapClock.saved(prefs, "aa:bb"))
        assertNull(StrapClock.saved(prefs, "CC:DD"))
        assertNull(StrapClock.saved(prefs, null))
    }
}
