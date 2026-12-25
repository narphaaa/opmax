package com.opmax.ble

import android.Manifest
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Looper
import com.opmax.BuildConfig
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Bluetooth goes off and comes back while no background service is running, as during setup. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE, application = Application::class)
class BluetoothOffOnTest {
    private val app = RuntimeEnvironment.getApplication()
    private val adapter = app.getSystemService(BluetoothManager::class.java).adapter
    private lateinit var client: WhoopBleClient

    @Before fun open() {
        assumeFalse("the demo never connects", BuildConfig.ENABLE_DEMO)
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE, true)
        shadowOf(app).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
        client = WhoopBleClient(app)
        BluetoothRadioWatcher.start(app, client::onBluetoothRadioOff, client::onBluetoothRadioOn)
        bluetooth(BluetoothAdapter.STATE_ON)
    }

    private fun bluetooth(state: Int) {
        shadowOf(adapter).setState(state)
        app.sendBroadcast(Intent(BluetoothAdapter.ACTION_STATE_CHANGED).putExtra(BluetoothAdapter.EXTRA_STATE, state))
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun offAndOn() {
        bluetooth(BluetoothAdapter.STATE_OFF)
        assertFalse(client.state.value.scanning)
        bluetooth(BluetoothAdapter.STATE_ON)
    }

    @Test fun `looks for the strap again`() {
        client.connect()
        assertTrue(client.state.value.scanning)
        offAndOn()
        assertTrue(client.state.value.scanning)
    }

    @Test fun `asked to connect while it was off`() {
        bluetooth(BluetoothAdapter.STATE_OFF)
        client.connect()
        bluetooth(BluetoothAdapter.STATE_ON)
        assertTrue(client.state.value.scanning)
    }

    @Test fun `leaves a strap alone that nobody connected or that was disconnected`() {
        offAndOn()
        assertFalse(client.state.value.scanning)
        client.connect()
        client.disconnect()
        offAndOn()
        assertFalse(client.state.value.scanning)
    }
}
