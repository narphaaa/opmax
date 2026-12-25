package com.opmax.ble

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import android.os.Process
import android.os.SystemClock
import androidx.annotation.RequiresApi
import com.opmax.ui.OpmaxPrefs

/** Why no new nights are coming in, when the app can't put it right without you. Most urgent first. */
sealed interface StrapTrouble {
    data object NotAllowed : StrapTrouble
    data object BluetoothOff : StrapTrouble
    data object NeedsPairing : StrapTrouble
    data object SharedStrap : StrapTrouble
    data object NotConnectedYet : StrapTrouble
    data class NoNewData(val days: Int) : StrapTrouble
    data class AppWasClosed(val hours: Int) : StrapTrouble
}

/**
 * @param lastSavedAt when the newest saved reading was taken. Not when the last sync finished: a sync can
 *   finish with nothing in it, and a WHOOP 4.0 often copies a whole night without ever saying it's done.
 * @param neverConnected this install has had no strap yet. Without readings from one, that's someone still in
 *   setup or only looking at imported history. With them, a backup was put back and the strap comes next.
 */
fun strapTrouble(
    allowed: Boolean,
    bluetoothOn: Boolean,
    needsPairing: Boolean,
    shared: Boolean,
    neverConnected: Boolean,
    lastSavedAt: Long?,
    closedHours: Int?,
    nowSec: Long,
): StrapTrouble? {
    val days = lastSavedAt?.let { (nowSec - it) / 86_400 } ?: 0
    return when {
        neverConnected && lastSavedAt == null -> null
        !allowed -> StrapTrouble.NotAllowed
        !bluetoothOn -> StrapTrouble.BluetoothOff
        needsPairing -> StrapTrouble.NeedsPairing
        shared -> StrapTrouble.SharedStrap
        neverConnected -> StrapTrouble.NotConnectedYet
        days >= 1 -> StrapTrouble.NoNewData(days.toInt())
        closedHours != null -> StrapTrouble.AppWasClosed(closedHours)
        else -> null
    }
}

/** This many records we didn't ask for (#494) are another app's sync: two chunks. Ours can leave a few behind. */
internal const val SOMEONE_ELSES_SYNC = 100

/** How long the app was closed before it was last started, when it should have been looking after the strap. */
object AppClosed {
    private const val KEY_SEEN = "noop.appClosedSeen"
    private const val WORTH_SAYING_MS = 3 * 3_600_000L

    /** Whole hours, or null if there is nothing to say. */
    fun hours(context: Context): Int? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || !WhoopConnectionService.isWanted(context)) return null
        val exit = lastExit(context) ?: return null
        if (exit.timestamp <= OpmaxPrefs.of(context).getLong(KEY_SEEN, 0L)) return null
        val now = System.currentTimeMillis()
        val sinceBoot = SystemClock.elapsedRealtime()
        return closedHours(
            closedAt = exit.timestamp,
            openedAt = now - (sinceBoot - Process.getStartElapsedRealtime()),
            bootedAt = now - sinceBoot,
            byPhoneOrPerson = exit.reason in CLOSED_FROM_OUTSIDE,
        )
    }

    /** Don't mention this one again. */
    fun seen(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val exit = lastExit(context) ?: return
        OpmaxPrefs.of(context).edit().putLong(KEY_SEEN, exit.timestamp).apply()
    }

    internal fun closedHours(closedAt: Long, openedAt: Long, bootedAt: Long, byPhoneOrPerson: Boolean): Int? {
        // A phone that was switched off is not a phone that stops apps.
        if (!byPhoneOrPerson || closedAt < bootedAt || openedAt - closedAt < WORTH_SAYING_MS) return null
        return ((openedAt - closedAt) / 3_600_000L).toInt()
    }

    @RequiresApi(Build.VERSION_CODES.R)
    private fun lastExit(context: Context): ApplicationExitInfo? = runCatching {
        context.getSystemService(ActivityManager::class.java)
            .getHistoricalProcessExitReasons(context.packageName, 0, 1).firstOrNull()
    }.getOrNull()

    /** Not crashes or updates: a battery setting doesn't help with those. */
    private val CLOSED_FROM_OUTSIDE = if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) emptySet() else setOf(
        ApplicationExitInfo.REASON_SIGNALED,
        ApplicationExitInfo.REASON_LOW_MEMORY,
        ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE,
        ApplicationExitInfo.REASON_USER_REQUESTED,
        ApplicationExitInfo.REASON_OTHER,
    )
}
