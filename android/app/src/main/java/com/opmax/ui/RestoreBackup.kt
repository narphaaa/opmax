package com.opmax.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.opmax.OpmaxApplication
import com.opmax.data.DataBackup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Puts a backup in place and restarts the app, so this only returns if it didn't work.
 *
 * The strap is let go first. Otherwise it could hand over readings while the database is being swapped, and it
 * deletes them once they are handed over. The restart is automatic for the same reason: until then the app is
 * still holding the old database.
 */
internal suspend fun restoreBackup(
    context: Context,
    uri: Uri,
    allowOversize: Boolean = false,
    beforeRestart: () -> Unit = {},
): DataBackup.ImportResult = withContext(NonCancellable) {
    val app = context.applicationContext
    val ble = (app as? OpmaxApplication)?.ble
    val wasConnected = ble?.state?.value?.let { it.connected || it.connecting } == true
    if (wasConnected) {
        ble?.disconnect()
        withTimeoutOrNull(3_000) { ble?.state?.first { !it.connected } }
        delay(500) // a reading already on its way still gets saved
    }
    val result = withContext(Dispatchers.IO) { DataBackup.importFrom(app, uri, allowOversize) }
    if (result is DataBackup.ImportResult.NeedsRestart) {
        beforeRestart()
        restartApp(app)
    }
    if (wasConnected) OpmaxPrefs.lastDevice(app)?.let { (address, model) -> ble?.reconnectToAddress(address, model) }
    result
}

private suspend fun restartApp(app: Context) {
    // Settings are written in the background. Give them time to reach the disk.
    withContext(Dispatchers.IO) { OpmaxPrefs.of(app).edit().commit() }
    delay(800)
    app.startActivity(
        Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK),
    )
    Runtime.getRuntime().exit(0)
}
