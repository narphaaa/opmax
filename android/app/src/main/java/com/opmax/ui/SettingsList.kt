package com.opmax.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddToHomeScreen
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Watch
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.opmax.R
import com.opmax.widget.WidgetOffer

/** The pages inside Settings. [parent] is where Back goes; null means the list. */
internal enum class SettingsPage(@StringRes val title: Int, val parent: SettingsPage? = null) {
    YOU(R.string.set_you),
    UNITS(R.string.set_units),
    STRAP(R.string.set_strap),
    DATA(R.string.set_data),
    HEALTH(R.string.set_health),
    ADVANCED(R.string.l10n_settings_screen_advanced_4d064726),
    EXTRA_LOOK(R.string.set_extra_look, parent = ADVANCED),
    ABOUT(R.string.set_about),
}

/** Settings that open a screen of their own. */
internal class SettingsLinks(
    val look: () -> Unit = {},
    val goals: () -> Unit = {},
    val notifications: () -> Unit = {},
    val alarms: () -> Unit = {},
    val importHistory: () -> Unit = {},
    val testCentre: () -> Unit = {},
    val backupSync: () -> Unit = {},
    val selfHostedPush: () -> Unit = {},
    val stepsCalibration: () -> Unit = {},
    val whatsNew: () -> Unit = {},
)

/** Everything in Settings on one screen, most used first. */
@Composable
internal fun ColumnScope.SettingsList(links: SettingsLinks, open: (SettingsPage) -> Unit) {
    val context = LocalContext.current
    val canAddWidget = remember { WidgetOffer.possible(context) }
    SettingsRows(
        SettingsEntry(Icons.Rounded.Person, R.string.set_you, R.string.set_you_detail) { open(SettingsPage.YOU) },
        SettingsEntry(Icons.Rounded.Flag, R.string.goals_title, R.string.goals_detail, links.goals),
        SettingsEntry(Icons.Rounded.Palette, R.string.look_title, R.string.look_detail, links.look),
        SettingsEntry(Icons.Rounded.Straighten, SettingsPage.UNITS.title, R.string.set_units_detail) { open(SettingsPage.UNITS) },
    )
    SettingsRows(
        SettingsEntry(Icons.Rounded.Watch, R.string.set_strap, R.string.set_strap_detail) { open(SettingsPage.STRAP) },
        SettingsEntry(Icons.Rounded.Notifications, R.string.nav_notifications, R.string.set_notifications_detail, links.notifications),
        SettingsEntry(Icons.Rounded.Alarm, R.string.nav_alarms, R.string.set_alarms_detail, links.alarms),
        if (canAddWidget) {
            SettingsEntry(Icons.Rounded.AddToHomeScreen, R.string.widget_add, null) { WidgetOffer.add(context) }
        } else {
            null
        },
    )
    SettingsRows(
        SettingsEntry(Icons.Rounded.Save, R.string.set_data, R.string.set_data_detail) { open(SettingsPage.DATA) },
        SettingsEntry(Icons.Rounded.SwapHoriz, R.string.set_import, R.string.set_import_detail, links.importHistory),
        SettingsEntry(Icons.Rounded.HealthAndSafety, R.string.set_health, R.string.set_health_detail) { open(SettingsPage.HEALTH) },
    )
    SettingsRows(
        SettingsEntry(Icons.Rounded.Info, R.string.set_about, R.string.set_about_detail) { open(SettingsPage.ABOUT) },
        SettingsEntry(Icons.Rounded.Build, SettingsPage.ADVANCED.title, R.string.set_advanced_detail) { open(SettingsPage.ADVANCED) },
    )
}

/** One row: what it is, what is in it, and where it goes. */
internal class SettingsEntry(
    val icon: ImageVector,
    @StringRes val title: Int,
    @StringRes val detail: Int?,
    val open: () -> Unit,
)

@Composable
internal fun SettingsRows(vararg entries: SettingsEntry?) {
    HomeRows(
        entries.filterNotNull().map { entry ->
            {
                HomeRow(
                    stringResource(entry.title),
                    entry.detail?.let { stringResource(it) },
                    onClick = entry.open,
                    leading = { RowIcon(entry.icon) },
                    trailing = { RowArrow() },
                )
            }
        },
    )
}
