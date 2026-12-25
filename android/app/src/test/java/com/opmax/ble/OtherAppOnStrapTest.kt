package com.opmax.ble

import android.Manifest
import android.app.Application
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.pm.PackageManager
import android.os.Looper
import com.opmax.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowBluetoothDevice
import org.robolectric.shadows.ShadowBluetoothManager
import java.time.Duration

/** The straps this phone has a connection to, whichever app opened it. The library's own list can't shrink. */
@Implements(BluetoothManager::class)
class PhoneBluetooth : ShadowBluetoothManager() {
    @Implementation
    override fun getDevicesMatchingConnectionStates(profile: Int, states: IntArray): List<BluetoothDevice> = linked

    companion object { var linked = emptyList<BluetoothDevice>() }
}

/** Android lets a second app join a strap's connection without either of them being told. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], manifest = Config.NONE, application = Application::class, shadows = [PhoneBluetooth::class])
class OtherAppOnStrapTest {
    private val app = RuntimeEnvironment.getApplication()
    private val manager = app.getSystemService(BluetoothManager::class.java)
    private val strap = ShadowBluetoothDevice.newInstance("C0:FF:EE:00:00:05")
    private lateinit var client: WhoopBleClient

    @Before fun open() {
        assumeFalse("the demo never connects", BuildConfig.ENABLE_DEMO)
        shadowOf(app.packageManager).setSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE, true)
        shadowOf(app).grantPermissions(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
        shadowOf(manager.adapter).setState(BluetoothAdapter.STATE_ON)
        shadowOf(strap).setName("WHOOP 5AG0000000")
        shadowOf(manager.adapter).setBondedDevices(setOf(strap))
        held(false)
        client = WhoopBleClient(app)
    }

    private fun held(yes: Boolean) {
        PhoneBluetooth.linked = if (yes) listOf(strap) else emptyList()
    }

    private fun pass(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    @Test fun `says so when another app already has the strap`() {
        held(true)
        client.connect()
        pass(3_000)
        assertEquals(true, client.state.value.strapShared)
    }

    @Test fun `does not blame another app for our own last link`() {
        held(true)
        client.connect()
        assertEquals("still finding out", true, client.state.value.connecting)
        held(false)
        pass(3_000)
        assertEquals(false, client.state.value.strapShared)
        assertEquals("and goes on to connect", true, client.state.value.connecting)
    }

    @Test fun `asking twice in a row is still one look`() {
        held(true)
        client.connect()
        pass(500)
        client.connect()
        assertEquals(false, client.state.value.strapShared)
        held(false)
        pass(3_000)
        assertEquals(false, client.state.value.strapShared)
    }

    @Test fun `disconnecting in the meantime stops it`() {
        held(true)
        client.connect()
        client.disconnect()
        pass(3_000)
        assertEquals(false, client.state.value.strapShared)
        assertEquals(false, client.state.value.connecting)
    }

    @Test fun `our own link is not another app`() {
        client.connect()
        held(true)
        client.connect()
        pass(3_000)
        assertEquals(false, client.state.value.strapShared)
    }
}
