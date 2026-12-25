package com.opmax.ble

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class StrapTroubleTest {
    private val now = 1_800_000_000L
    private val hour = 3_600L

    private fun trouble(
        allowed: Boolean = true,
        bluetoothOn: Boolean = true,
        needsPairing: Boolean = false,
        shared: Boolean = false,
        neverConnected: Boolean = false,
        savedHoursAgo: Long? = 1,
        closedHours: Int? = null,
    ) = strapTrouble(allowed, bluetoothOn, needsPairing, shared, neverConnected, savedHoursAgo?.let { now - it * hour }, closedHours, now)

    @Test fun says_nothing_while_nights_come_in() = assertNull(trouble())

    @Test fun says_nothing_before_the_last_reading_has_been_looked_up() = assertNull(trouble(savedHoursAgo = null))

    @Test fun counts_whole_days_without_new_data() {
        assertNull(trouble(savedHoursAgo = 23))
        assertEquals(StrapTrouble.NoNewData(1), trouble(savedHoursAgo = 24))
        assertEquals(StrapTrouble.NoNewData(1), trouble(savedHoursAgo = 47))
        assertEquals(StrapTrouble.NoNewData(2), trouble(savedHoursAgo = 50))
    }

    @Test fun names_the_cause_when_it_is_known() {
        assertEquals(StrapTrouble.BluetoothOff, trouble(bluetoothOn = false, savedHoursAgo = 72))
        assertEquals(StrapTrouble.NeedsPairing, trouble(needsPairing = true, savedHoursAgo = 72))
        // Bluetooth can't be turned on by an app that isn't allowed to use it.
        assertEquals(StrapTrouble.NotAllowed, trouble(allowed = false, bluetoothOn = false))
    }

    @Test fun missing_nights_matter_more_than_the_app_having_been_closed() {
        assertEquals(StrapTrouble.AppWasClosed(7), trouble(closedHours = 7))
        assertEquals(StrapTrouble.NoNewData(2), trouble(savedHoursAgo = 48, closedHours = 40))
    }

    @Test fun another_app_on_the_strap_explains_the_missing_nights() {
        assertEquals(StrapTrouble.SharedStrap, trouble(shared = true))
        assertEquals(StrapTrouble.SharedStrap, trouble(shared = true, savedHoursAgo = 72))
        assertEquals(StrapTrouble.NeedsPairing, trouble(shared = true, needsPairing = true))
    }

    @Test fun a_restored_backup_asks_for_its_strap() {
        assertEquals(StrapTrouble.NotConnectedYet, trouble(neverConnected = true, savedHoursAgo = 72))
        assertEquals(StrapTrouble.BluetoothOff, trouble(neverConnected = true, bluetoothOn = false))
        // Skipped it during setup: nothing to nag about.
        assertNull(trouble(neverConnected = true, bluetoothOn = false, allowed = false, savedHoursAgo = null))
    }

    @Test fun forgets_the_other_app_when_the_link_ends() =
        assertFalse(WhoopBleClient.disconnectedLiveState(LiveState(connected = true, strapShared = true)).strapShared)

    private fun closed(fromHour: Long, toHour: Long, bootHour: Long = 0, outside: Boolean = true) =
        AppClosed.closedHours(fromHour * hour * 1000, toHour * hour * 1000, bootHour * hour * 1000, outside)

    @Test fun says_how_long_the_app_was_closed() {
        assertEquals(8, closed(10, 18))
        assertNull(closed(10, 12))
    }

    @Test fun a_phone_that_was_off_or_an_app_that_crashed_is_not_a_battery_setting() {
        assertNull(closed(10, 18, bootHour = 17))
        assertNull(closed(10, 18, outside = false))
    }
}
