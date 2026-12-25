package com.opmax.ble

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Reconnects the strap after the phone restarts or the app is updated, without the app being opened. */
class ResumeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        when (intent?.action) {
            Intent.ACTION_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            Intent.ACTION_MY_PACKAGE_REPLACED -> WhoopConnectionService.resumeIfWanted(context)
        }
    }
}
