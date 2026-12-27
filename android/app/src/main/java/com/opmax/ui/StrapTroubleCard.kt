package com.opmax.ui

import android.app.Activity
import android.bluetooth.BluetoothAdapter
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BluetoothDisabled
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opmax.BuildConfig
import com.opmax.R
import com.opmax.ble.AppClosed
import com.opmax.ble.BackgroundHealth
import com.opmax.ble.StrapTrouble
import com.opmax.ble.strapTrouble
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun canUseBluetooth(context: Context) = blePermissions().all {
    ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
}

private data class Link(
    val bluetoothOn: Boolean, val needsPairing: Boolean, val shared: Boolean, val connected: Boolean, val syncing: Boolean,
)

/** What [StrapTroubleCard] should say, or null while there is nothing you need to do. */
@Composable
internal fun rememberStrapTrouble(viewModel: AppViewModel, nowSec: Long): StrapTrouble? {
    if (BuildConfig.ENABLE_DEMO) return null
    val context = LocalContext.current
    // Not the whole state: it changes with every heartbeat, and this would redraw all of Today with it.
    val liveState = viewModel.live.collectAsStateWithLifecycle()
    val strap by remember {
        derivedStateOf { liveState.value.run { Link(bluetoothOn, reconnectGuide != null, strapShared, connected, backfilling) } }
    }
    // Counts up when you come back, as Bluetooth access or a battery setting may have changed in between.
    var returned by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) {
        returned++
        onPauseOrDispose { }
    }
    var lastSavedAt by remember { mutableStateOf<Long?>(null) }
    LaunchedEffect(returned, nowSec, strap) {
        lastSavedAt = withContext(Dispatchers.IO) { runCatching { viewModel.lastSavedReadingAt() }.getOrNull() }
    }
    val allowed = remember(returned) { canUseBluetooth(context) }
    val closedHours = remember(returned) { AppClosed.hours(context) }
    if (!viewModel.ble.activeDeviceIsWhoop) return null
    val neverConnected = !strap.connected && OpmaxPrefs.lastDevice(context) == null
    return strapTrouble(
        allowed, strap.bluetoothOn, strap.needsPairing, strap.shared, neverConnected, lastSavedAt, closedHours, nowSec,
    )
}

/** One plain sentence about why nights are missing. Tapping it does the fix. */
@Composable
internal fun StrapTroubleCard(trouble: StrapTrouble, viewModel: AppViewModel, openStrap: () -> Unit) {
    val context = LocalContext.current
    val liveState = viewModel.live.collectAsStateWithLifecycle()
    val connected by remember { derivedStateOf { liveState.value.connected } }
    val syncing by remember { derivedStateOf { liveState.value.backfilling } }
    val looking by remember { derivedStateOf { liveState.value.run { scanning || connecting } } }
    val turnOn = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { }
    val allow = rememberRequestScan {
        // Android stops asking after two refusals, so the app's own settings page is the only way left.
        if (canUseBluetooth(context)) viewModel.connect()
        else if (!canAskAgain(context)) openFirst(context, BackgroundHealth.appBatterySettingsIntent(context))
    }
    var tried by rememberSaveable { mutableStateOf(false) }
    val busy = looking || syncing

    val (title, detail, icon) = when (trouble) {
        StrapTrouble.NotAllowed -> Triple(
            stringResource(R.string.trouble_not_allowed),
            stringResource(R.string.trouble_not_allowed_detail),
            Icons.Rounded.BluetoothDisabled,
        )
        StrapTrouble.BluetoothOff -> Triple(
            stringResource(R.string.trouble_bluetooth_off),
            stringResource(R.string.trouble_bluetooth_off_detail),
            Icons.Rounded.BluetoothDisabled,
        )
        StrapTrouble.NeedsPairing -> Triple(
            stringResource(R.string.trouble_pairing),
            stringResource(R.string.trouble_pairing_detail),
            Icons.Rounded.Link,
        )
        StrapTrouble.SharedStrap -> Triple(
            stringResource(R.string.trouble_shared),
            stringResource(R.string.trouble_shared_detail),
            Icons.Rounded.Smartphone,
        )
        StrapTrouble.NotConnectedYet -> Triple(
            stringResource(R.string.trouble_connect),
            stringResource(if (busy) R.string.home_status_scanning else R.string.trouble_connect_detail),
            Icons.Rounded.Link,
        )
        is StrapTrouble.NoNewData -> Triple(
            pluralStringResource(R.plurals.trouble_no_data, trouble.days, trouble.days),
            stringResource(
                when {
                    syncing -> R.string.home_status_syncing
                    busy -> R.string.home_status_scanning
                    tried -> R.string.trouble_no_data_still
                    connected -> R.string.trouble_no_data_connected
                    else -> R.string.trouble_no_data_away
                },
            ),
            Icons.Rounded.CloudOff,
        )
        is StrapTrouble.AppWasClosed -> Triple(
            pluralStringResource(R.plurals.trouble_closed, trouble.hours, trouble.hours),
            stringResource(R.string.trouble_closed_detail),
            Icons.Rounded.BatteryAlert,
        )
    }
    HomeRows(listOf({
        HomeRow(
            title,
            detail,
            onClick = {
                when (trouble) {
                    StrapTrouble.NotAllowed -> allow()
                    StrapTrouble.NotConnectedYet -> if (!busy) allow()
                    StrapTrouble.BluetoothOff ->
                        runCatching { turnOn.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE)) }
                    StrapTrouble.NeedsPairing -> openStrap()
                    StrapTrouble.SharedStrap -> viewModel.ble.restartSync()
                    is StrapTrouble.NoNewData -> if (!busy) {
                        tried = true
                        if (connected) viewModel.ble.restartSync() else viewModel.connect()
                    }
                    is StrapTrouble.AppWasClosed -> {
                        AppClosed.seen(context)
                        openFirst(
                            context,
                            if (BackgroundHealth.isBatteryExempt(context)) BackgroundHealth.oemAutostartIntent(context)
                            else BackgroundHealth.batteryExemptionIntent(context),
                            BackgroundHealth.appBatterySettingsIntent(context),
                        )
                    }
                }
            },
            leading = { RowIcon(icon) },
            trailing = if (busy && (trouble is StrapTrouble.NoNewData || trouble == StrapTrouble.NotConnectedYet)) null else ({ OpenBadge() }),
        )
    }))
}

private fun canAskAgain(context: Context): Boolean {
    var c: Context? = context
    while (c is ContextWrapper && c !is Activity) c = c.baseContext
    val activity = c as? Activity ?: return true
    return blePermissions().any { ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }
}
