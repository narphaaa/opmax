package com.opmax.ui

import androidx.annotation.StringRes
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Icon
import androidx.compose.material.icons.automirrored.rounded.DirectionsRun
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.opmax.R

/** The tabs, each answering one question. Workouts only shows for people who asked to get fitter. */
internal enum class HomeTab(val dest: Destination, @StringRes val labelRes: Int, val icon: ImageVector) {
    TODAY(Destination.Today, R.string.nav_today, Icons.Rounded.WbSunny),
    BODY(Destination.Body, R.string.nav_body, Icons.Rounded.Favorite),
    WORKOUTS(Destination.Workouts, R.string.nav_workouts, Icons.AutoMirrored.Rounded.DirectionsRun),
    HISTORY(Destination.Trends, R.string.nav_history, Icons.Rounded.BarChart),
}

internal fun homeTabs(goals: List<HomeGoal>): List<HomeTab> =
    HomeTab.entries.filter { it != HomeTab.WORKOUTS || HomeGoal.FITNESS in goals }

@Composable
internal fun HomeTabBar(current: HomeTab, onSelect: (HomeTab) -> Unit, modifier: Modifier = Modifier) {
    val c = LookStore.colors
    Column(modifier.fillMaxWidth().background(c.card)) {
        HorizontalDivider(color = c.line)
        Row(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp).selectableGroup(),
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            homeTabs(HomeGoalStore.goals).forEach { tab ->
                val selected = tab == current
                Column(
                    Modifier
                        .weight(1f)
                        .selectable(selected = selected, role = Role.Tab) { onSelect(tab) }
                        .heightIn(min = 60.dp)
                        .padding(horizontal = 4.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        Modifier.size(width = 56.dp, height = 30.dp).background(if (selected) c.track else Color.Transparent, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(tab.icon, contentDescription = null, tint = if (selected) c.ink else c.dim, modifier = Modifier.size(22.dp))
                    }
                    Text(
                        stringResource(tab.labelRes),
                        // Four words share one row, so past this they would be cut off rather than bigger.
                        style = HomeType.small.let { it.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, fontSize = it.fontSize * (1.15f / LocalDensity.current.fontScale).coerceAtMost(1f)) },
                        color = if (selected) c.ink else c.dim,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
