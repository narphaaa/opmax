package com.opmax.ble

import android.Manifest
import android.app.Application
import android.content.Intent
import com.opmax.ui.OpmaxPrefs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The phone restarts and nobody opens the app. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE, application = Application::class)
class AfterRestartTest {
    private val app = RuntimeEnvironment.getApplication()

    @Before fun connected_before_the_restart() {
        shadowOf(app).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        OpmaxPrefs.setLastDevice(app, "AA:BB:CC:DD:EE:FF", WhoopModel.WHOOP4)
        WhoopConnectionService.start(app)
        WhoopConnectionService.setWanted(app, true)
        shadowOf(app).clearStartedServices()
    }

    private fun started(): String? {
        ResumeReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        return shadowOf(app).nextStartedService?.component?.className
    }

    @Test fun brings_the_strap_back() = assertEquals(WhoopConnectionService::class.java.name, started())

    @Test fun a_strap_disconnected_on_purpose_stays_disconnected() {
        WhoopConnectionService.stop(app)
        shadowOf(app).clearStartedServices()
        assertNull(started())
    }

    @Test fun not_with_keep_connected_in_the_background_off() {
        OpmaxPrefs.setBackgroundConnection(app, false)
        assertNull(started())
    }

    @Test fun not_without_bluetooth_access() {
        // Android crashes an app that starts this service and then can't show it.
        shadowOf(app).denyPermissions(Manifest.permission.BLUETOOTH_CONNECT)
        assertNull(started())
    }
}
