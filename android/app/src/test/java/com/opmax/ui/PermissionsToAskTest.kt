package com.opmax.ui

import android.Manifest.permission.BLUETOOTH_CONNECT
import android.Manifest.permission.BLUETOOTH_SCAN
import android.Manifest.permission.POST_NOTIFICATIONS
import org.junit.Assert.assertEquals
import org.junit.Test

class PermissionsToAskTest {
    private val bluetooth = listOf(BLUETOOTH_SCAN, BLUETOOTH_CONNECT)
    private val needed = bluetooth + POST_NOTIFICATIONS

    @Test fun nothingIsAskedOnceEverythingIsAllowed() =
        assertEquals(emptyList<String>(), permissionsToAsk(needed, granted = { true }, asked = { false }, canAskAgain = { true }))

    @Test fun onlyWhatIsMissingIsAskedFor() =
        assertEquals(listOf(POST_NOTIFICATIONS), permissionsToAsk(needed, { it != POST_NOTIFICATIONS }, { false }, { false }))

    @Test fun aFirstNoToBluetoothIsAskedAgainButNotNotifications() =
        assertEquals(bluetooth, permissionsToAsk(needed, { false }, { true }, { it in bluetooth }))

    @Test fun aFinalNoIsNeverAskedAgain() =
        assertEquals(emptyList<String>(), permissionsToAsk(needed, { false }, { true }, { false }))
}
