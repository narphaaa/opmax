package com.opmax.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opmax.BuildConfig
import com.opmax.R
import com.opmax.data.DailyMetric
import com.opmax.data.WorkoutRow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

// Workouts: what to do today, how much the last week added up to, and the latest few. Everything else, such
// as filters, totals and heart rate zones, is behind "See all".

/** Where Workouts can send you. */
class WorkoutLinks(val active: () -> Unit, val connect: () -> Unit, val all: () -> Unit)

@Composable
fun WorkoutsHomeScreen(viewModel: AppViewModel, links: WorkoutLinks) {
    val days by viewModel.recentDays.collectAsStateWithLifecycle()
    val latestRow by viewModel.today.collectAsStateWithLifecycle()
    val rows by viewModel.workouts.collectAsStateWithLifecycle()
    val running by viewModel.activeWorkout.collectAsStateWithLifecycle()
    val live by viewModel.live.collectAsStateWithLifecycle()
    val paired by remember { derivedStateOf { live.bonded } }
    val row = todaysRow(latestRow, logicalDayNow().toString(), LocalDate.now().toString())
    val effort = rememberTodayEffort(viewModel, row)

    var loaded by remember { mutableStateOf(false) }
    var starting by remember { mutableStateOf(false) }
    var adding by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf<WorkoutRow?>(null) }
    LaunchedEffect(Unit) {
        viewModel.loadWorkouts().join()
        loaded = true
    }

    HomePage {
        HomeTitle(null, stringResource(R.string.nav_workouts)) {
            RoundButton(Icons.Rounded.Add, stringResource(R.string.l10n_workouts_screen_add_workout_a196a2cc)) { adding = true }
        }
        WorkoutAdvice(row, days, effort) {
            if (running != null) HomeButton(stringResource(R.string.home_workout_running), links.active)
            else StartButton(paired, links.connect) { starting = true }
        }
        if (rows.isNotEmpty()) {
            TimeSpent(rows)
            HomeRows(
                buildList<@Composable () -> Unit> {
                    rows.take(4).forEach { workout -> add { WorkoutLine(workout) { open = workout } } }
                    add { SeeAll(links.all) }
                },
            )
        } else if (loaded) {
            HomeCard(padding = 20.dp) {
                Text(stringResource(R.string.l10n_workouts_screen_no_workouts_yet_85a92042), style = HomeType.strong, color = LookStore.colors.ink)
                Text(stringResource(R.string.workouts_none_detail), style = HomeType.small, color = LookStore.colors.dim)
            }
        }
    }

    if (starting) StartWorkoutSheet(viewModel, onDismiss = { starting = false })
    if (adding) {
        ManualWorkoutDialog(
            editing = null,
            onDismiss = { adding = false },
            onSave = { workout, replacing ->
                viewModel.saveManualWorkout(workout, replacing)
                adding = false
            },
        )
    }
    open?.let { WorkoutDetailSheet(viewModel, it, onDismiss = { open = null }) }
}

/** A workout needs the strap, so without one this is the way to connect it. */
@Composable
internal fun StartButton(paired: Boolean, onConnect: () -> Unit, onStart: () -> Unit) {
    // The demo has no strap, but should still show how this works.
    if (paired || BuildConfig.ENABLE_DEMO) HomeButton(stringResource(R.string.l10n_workout_start_start_a_workout_32caf94d), onStart)
    else HomeButton(stringResource(R.string.setup_strap), onConnect)
}

/** How hard to go today and why, in words. Also on Today. */
@Composable
internal fun WorkoutAdvice(row: DailyMetric?, days: List<DailyMetric>, effort: Double?, button: @Composable () -> Unit) {
    val c = LookStore.colors
    val recovery = row?.recovery
    val usual = remember(days) {
        usual(days.mapNotNull { d -> d.recovery?.let { ChartPoint(d.day, it) } }, LocalDate.now())
    }
    val done = (activityRead(effort, recovery) as? ActivityRead.Goal)?.met == true
    HomeCard(padding = 18.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(
                    if (done) R.string.home_goal_met else when (recoveryRead(recovery)) {
                        RecoveryRead.HIGH -> R.string.go_hard
                        RecoveryRead.STEADY -> R.string.go_medium
                        RecoveryRead.LOW -> R.string.go_easy
                        null -> R.string.go_any
                    },
                ),
                style = HomeType.title(26), color = c.ink, modifier = Modifier.weight(1f),
            )
            if (done) TickBadge()
        }
        val now = recovery?.roundToInt()
        val then = usual?.roundToInt()
        Text(
            when {
                done -> stringResource(R.string.go_done_why)
                now == null -> stringResource(R.string.go_any_why)
                then == null -> stringResource(R.string.go_why, now)
                now < then -> stringResource(R.string.go_why_under, now, then)
                now > then -> stringResource(R.string.go_why_over, now, then)
                else -> stringResource(R.string.go_why_same, now)
            },
            style = HomeType.body, color = c.dim, modifier = Modifier.padding(top = 2.dp, bottom = 14.dp),
        )
        button()
    }
}

@Composable
private fun TimeSpent(rows: List<WorkoutRow>) {
    val c = LookStore.colors
    val today = LocalDate.now()
    val week = remember(rows, today) { workoutWeek(rows, today, ZoneId.systemDefault()) }
    val rest = stringResource(R.string.chart_rest)
    val todayLabel = stringResource(R.string.chart_today)
    HomeCard(padding = 18.dp) {
        CardHead(Icons.Rounded.CalendarMonth, stringResource(R.string.workout_time), opens = false)
        Spacer(Modifier.height(8.dp))
        BigNumber(homeDuration(week.total), "", 30)
        val by = gap(week.total, week.before)
        Text(
            when {
                by > 0 -> stringResource(R.string.workout_time_more, homeDuration(by))
                by < 0 -> stringResource(R.string.workout_time_less, homeDuration(-by))
                else -> stringResource(R.string.workout_time_same)
            },
            style = HomeType.small, color = c.dim,
        )
        if (week.total > 0) {
            Spacer(Modifier.height(20.dp))
            BarChart(
                week.days.map { (day, minutes) ->
                    ChartBar(if (day == today) todayLabel else shortDay(day), if (minutes > 0) barDuration(minutes) else rest, minutes.takeIf { it > 0 })
                },
                c.activityFill,
            )
        }
    }
}

@Composable
private fun WorkoutLine(workout: WorkoutRow, onClick: () -> Unit) {
    val c = LookStore.colors
    HomeRow(
        WorkoutEditing.displaySport(workout.sport),
        workoutWhen(workout),
        onClick = onClick,
        leading = { RowIcon(sportIcon(workout.sport)) },
        trailing = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(horizontalAlignment = Alignment.End) {
                    Text(homeDuration(workout.minutes), style = HomeType.strong, color = c.ink)
                    effortWord(workout.strain)?.let { Text(stringResource(it.labelRes), style = HomeType.small, color = c.dim) }
                }
                OpenBadge()
            }
        },
    )
}

/** "Today, 5:20 PM", then the weekday for a week, then the date. */
@Composable
private fun workoutWhen(workout: WorkoutRow): String {
    val day = Instant.ofEpochSecond(workout.startTs).atZone(ZoneId.systemDefault()).toLocalDate()
    val today = LocalDate.now()
    val name = when {
        day == today -> stringResource(R.string.nav_today)
        day > today.minusDays(7) -> day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
        else -> dayAndMonth(day)
    }
    return "$name, ${clockTimeLabel(workout.startTs, ClockPrefs.uses24Hour(LocalContext.current))}"
}

@Composable
private fun SeeAll(onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 56.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(stringResource(R.string.see_all), style = HomeType.strong, color = LookStore.colors.ink, textAlign = TextAlign.Center)
    }
}
