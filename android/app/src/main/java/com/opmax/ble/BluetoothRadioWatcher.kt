package com.opmax.ble

import android.bluetooth.BluetoothAdapter
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat

/**
 * Tells the strap connection when the phone's Bluetooth goes off and comes back, for as long as the app is
 * running (#314). Android never says the link is gone, so without this the app stays "connected", and once it
 * notices it doesn't come back. This used to belong to [WhoopConnectionService], which isn't running during
 * setup or when "Keep connected in the background" is off.
 */
internal object BluetoothRadioWatcher {
    fun start(context: Context, onOff: () -> Unit, onOn: () -> Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                when (intent?.getIntExtra(BluetoothAdapter.EXTRA_STATE, BluetoothAdapter.ERROR)) {
                    // TURNING_OFF comes first, while there is still time to stop writing.
                    BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF -> onOff()
                    BluetoothAdapter.STATE_ON -> onOn()
                }
            }
        }
        ContextCompat.registerReceiver(
            context, receiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }
}
