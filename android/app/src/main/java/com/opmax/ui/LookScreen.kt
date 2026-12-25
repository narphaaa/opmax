package com.opmax.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.opmax.R

/** Pick a theme, whether it follows the phone, stays light or stays dark, and the home-screen icon. */
@Composable
fun LookScreen() {
    val context = LocalContext.current
    HomePage {
        HomeTitle(null, stringResource(R.string.look_title), back = true)
        HomeChoice(
            options = AppearanceMode.entries,
            selected = AppearancePrefs.mode,
            label = {
                stringResource(
                    when (it) {
                        AppearanceMode.SYSTEM -> R.string.look_automatic
                        AppearanceMode.LIGHT -> R.string.look_light
                        AppearanceMode.DARK -> R.string.look_dark
                    },
                )
            },
            onSelect = { AppearancePrefs.set(context, it) },
        )
        Column(Modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Look.entries.forEach { LookRow(it, it == LookStore.look) { LookStore.set(context, it) } }
        }
        HomeSection(stringResource(R.string.l10n_settings_screen_app_icon_abde7a74))
        IconPicker()
    }
}

@Composable
private fun LookRow(look: Look, selected: Boolean, onClick: () -> Unit) {
    val c = LookStore.colors
    val shape = RoundedCornerShape(24.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(c.card)
            .then(if (selected) Modifier.border(3.dp, c.ink, shape) else Modifier)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Swatch(look.light)
        Swatch(look.dark)
        Text(stringResource(look.labelRes), style = HomeType.strong, color = c.ink, modifier = Modifier.weight(1f))
        if (selected) TickBadge()
    }
}

/** Match the theme, or pick one of the icons by hand. */
@Composable
private fun IconPicker() {
    val context = LocalContext.current
    val c = LookStore.colors
    val matching = AppIconStore.picked == null
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(c.card)) {
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(value = matching, role = Role.Checkbox) {
                    AppIconStore.set(context, if (it) null else AppIconStore.current)
                }
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.icon_match), style = HomeType.strong, color = c.ink)
                Text(stringResource(R.string.icon_when), style = HomeType.small, color = c.dim)
            }
            CheckSquare(matching)
        }
        Column(
            Modifier.selectableGroup().padding(start = 10.dp, end = 10.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            AppIcon.entries.chunked(4).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { icon ->
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            IconChoice(icon, icon == AppIconStore.current) { AppIconStore.set(context, icon) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IconChoice(icon: AppIcon, selected: Boolean, onClick: () -> Unit) {
    val c = LookStore.colors
    val name = stringResource(icon.look.labelRes) + ", " +
        stringResource(if (icon.dark) R.string.look_dark else R.string.look_light)
    Box(
        Modifier
            .clip(RoundedCornerShape(22.dp))
            .then(if (selected) Modifier.border(3.dp, c.ink, RoundedCornerShape(22.dp)) else Modifier)
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .semantics { contentDescription = name }
            .padding(6.dp)
            .size(56.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(colorResource(icon.sky)),
    ) {
        // Android shows only the middle two thirds of an icon's canvas, so blow it up to match.
        Image(painterResource(icon.picture), contentDescription = null, modifier = Modifier.matchParentSize().scale(1.5f))
    }
}

@Composable
private fun CheckSquare(on: Boolean) {
    val c = LookStore.colors
    val shape = RoundedCornerShape(9.dp)
    Box(
        Modifier
            .size(26.dp)
            .clip(shape)
            .then(if (on) Modifier.background(c.ink) else Modifier.border(2.dp, c.dim, shape)),
        contentAlignment = Alignment.Center,
    ) {
        if (on) Icon(Icons.Rounded.Check, contentDescription = null, tint = c.card, modifier = Modifier.size(18.dp))
    }
}

/** The theme in miniature: its page, its sun and its three band colours. */
@Composable
private fun Swatch(colors: LookColors) {
    Column(
        Modifier
            .size(width = 62.dp, height = 76.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(colors.bg)
            .border(1.dp, colors.line, RoundedCornerShape(14.dp))
            .padding(6.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Box(Modifier.fillMaxWidth().height(26.dp).clip(RoundedCornerShape(8.dp)).background(colors.skyGood)) {
            Box(Modifier.align(Alignment.Center).size(13.dp).background(colors.sun, CircleShape))
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(6.dp).background(colors.hill))
        }
        listOf(colors.sleepFill, colors.recoveryFill, colors.activityFill).forEach {
            Box(Modifier.fillMaxWidth().height(9.dp).background(it, RoundedCornerShape(4.dp)))
        }
    }
}

/** Change what Today is built around, after setup. */
@Composable
fun GoalsScreen() {
    val context = LocalContext.current
    HomePage {
        HomeTitle(null, stringResource(R.string.goals_title), back = true)
        GoalPicker { HomeGoalStore.set(context, it) }
    }
}

/** Up to two goals. Shared by setup and Settings. */
@Composable
internal fun GoalPicker(onChange: (List<HomeGoal>) -> Unit) {
    val c = LookStore.colors
    val goals = HomeGoalStore.goals
    Text(
        stringResource(R.string.goals_hint),
        style = HomeType.body,
        color = c.dim,
        modifier = Modifier.padding(horizontal = 8.dp),
    )
    HomeGoal.entries.forEach { goal ->
        val on = goal in goals
        val shape = RoundedCornerShape(24.dp)
        val (icon, title, detail) = when (goal) {
            HomeGoal.SLEEP -> Triple(Icons.Rounded.Bedtime, R.string.goal_sleep, R.string.goal_sleep_detail)
            HomeGoal.FITNESS -> Triple(Icons.AutoMirrored.Rounded.DirectionsRun, R.string.goal_fitness, R.string.goal_fitness_detail)
            HomeGoal.CALM -> Triple(Icons.Rounded.Air, R.string.goal_calm, R.string.goal_calm_detail)
            HomeGoal.WATCH -> Triple(Icons.Rounded.Visibility, R.string.goal_watch, R.string.goal_watch_detail)
        }
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(c.card)
                .then(if (on) Modifier.border(3.dp, c.ink, shape) else Modifier)
                .toggleable(value = on, role = Role.Checkbox) { onChange(toggleGoal(goals, goal)) }
                .heightIn(min = 76.dp)
                .padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RowIcon(icon)
            Column(Modifier.weight(1f)) {
                Text(stringResource(title), style = HomeType.strong, color = c.ink)
                Text(stringResource(detail), style = HomeType.small, color = c.dim)
            }
            CheckSquare(on)
        }
    }
}
