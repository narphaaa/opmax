package com.opmax.ui

import android.content.Context
import androidx.annotation.StringRes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.ui.graphics.Color
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opmax.BuildConfig
import com.opmax.R
import com.opmax.widget.WidgetOffer
import com.opmax.analytics.ClockFormat
import com.opmax.analytics.Baselines
import com.opmax.analytics.ChargeDriver
import com.opmax.analytics.ChargeDriverLabel
import com.opmax.analytics.StrainScorer
import com.opmax.data.DailyMetric
import com.opmax.data.WhoopRepository
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

/** Whether the app uses our own screens and tabs. On unless the person has asked for the full dashboard. */
object HomeStyleStore {
    private const val KEY = "noop.simpleHome"

    var simple by mutableStateOf(true)
        private set

    fun load(context: Context) {
        simple = OpmaxPrefs.of(context).getBoolean(KEY, true)
    }

    fun setSimple(context: Context, value: Boolean) {
        simple = value
        OpmaxPrefs.of(context).edit().putBoolean(KEY, value).apply()
    }
}

/** What the person asked for help with during setup. Can be changed later in Settings. */
object HomeGoalStore {
    private const val KEY = "noop.goals"

    var goals by mutableStateOf<List<HomeGoal>>(emptyList())
        private set

    fun load(context: Context) {
        goals = HomeGoal.decode(OpmaxPrefs.of(context).getString(KEY, null))
    }

    fun set(context: Context, value: List<HomeGoal>) {
        goals = value
        OpmaxPrefs.of(context).edit().putString(KEY, HomeGoal.encode(value)).apply()
    }
}

/** The strap facts this screen shows. Heart rate is left out so a new beat does not redraw everything. */
private data class StrapStatus(
    val connected: Boolean,
    val scanning: Boolean,
    val syncing: Boolean,
    val lastSyncAt: Long?,
    val paired: Boolean,
)

/** Where Today can send you. */
class HomeLinks(
    val sleep: () -> Unit,
    val metric: (String) -> Unit,
    val devices: () -> Unit,
    val settings: () -> Unit,
    val body: () -> Unit,
    val health: () -> Unit,
    val heart: () -> Unit,
    val breathe: () -> Unit,
    val activeWorkout: () -> Unit,
    val importHistory: () -> Unit,
    val history: () -> Unit,
    val helps: () -> Unit,
    val recap: () -> Unit,
)

/** How am I, and what should I do? Shaped by the goals picked in setup. */
@Composable
fun SimpleHomeScreen(viewModel: AppViewModel, links: HomeLinks) {
    val context = LocalContext.current
    val goals = HomeGoalStore.goals
    val latestRow by viewModel.today.collectAsStateWithLifecycle()
    val days by viewModel.recentDays.collectAsStateWithLifecycle()
    val baselines by viewModel.chargeBaselines.collectAsStateWithLifecycle()
    val dayCycle by viewModel.activeDayCycle.collectAsStateWithLifecycle()
    val healthAlert by viewModel.healthAlert.collectAsStateWithLifecycle()
    val activeWorkout by viewModel.activeWorkout.collectAsStateWithLifecycle()
    val live by viewModel.live.collectAsStateWithLifecycle()
    val strap by remember {
        derivedStateOf { StrapStatus(live.connected, live.scanning || live.connecting, live.backfilling, live.lastSyncAt, live.bonded) }
    }

    var nowSec by remember { mutableLongStateOf(System.currentTimeMillis() / 1000) }
    LaunchedEffect(strap.lastSyncAt) {
        while (true) {
            nowSec = System.currentTimeMillis() / 1000
            delay(30_000)
        }
    }

    val today = logicalDayNow()
    val row = todaysRow(latestRow, today.toString(), LocalDate.now().toString())
    val dayKey = row?.day ?: today.toString()
    val shownDay = remember(dayKey) { LocalDate.parse(dayKey) }

    var wakeTimes by remember { mutableStateOf<List<Long>>(emptyList()) }
    LaunchedEffect(days) {
        wakeTimes = loadWakeTimes(viewModel)
    }

    val profile = remember { ProfileStore.from(context) }
    val dayCycleMode = OpmaxPrefs.dayCycleMode(context)
    var liveEffort by remember { mutableStateOf<Double?>(null) }
    LaunchedEffect(days, dayKey, dayCycle, dayCycleMode) {
        // A whole day of heart beats is added up here, so it stays off the thread that draws the screen.
        liveEffort = withContext(Dispatchers.Default) {
            loadLiveTodayStrain(viewModel, context, profile, today, dayCycleMode, dayCycle?.onsetTs, row?.restingHr)
        }
    }

    val asleepMin = row?.totalSleepMin
    val sleepGoal = rememberSleepGoal(viewModel, row, days)
    val recovery = row?.recovery
    val effort = StrainScorer.effectiveEffort(live = liveEffort, stored = row?.strain)
    val activity = activityRead(effort, recovery)
    val nightsLeft = remember(baselines, recovery) {
        recoveryCalibrationNights(
            baselines?.hrvHistory?.values.orEmpty(),
            baselines?.hrvHistory?.dayKeys.orEmpty(),
            hasRecovery = recovery != null,
            hrvBaselineEpoch = OpmaxPrefs.of(context).getLong(Baselines.hrvBaselineEpochKey, 0L).toDouble(),
        )?.let { (Baselines.minNightsSeed - it).coerceAtLeast(1) }
    }
    val week = remember(days, shownDay, sleepGoal, effort) { weekGlance(days, shownDay, sleepGoal, effort) }

    val line = recoveryRead(recovery)?.let { homeLine(goals, sleepRead(asleepMin, sleepGoal), it, activity) }
    val headline = homeHeadline(line, asleepMin != null, nightsLeft, strap.syncing, strap.connected)

    val trouble = rememberStrapTrouble(viewModel, nowSec)

    val bedtime = remember(wakeTimes, sleepGoal) { bedtimeTonight(wakeTimes, sleepGoal, ZoneId.systemDefault()) }
    val part = remember(nowSec, bedtime, dayKey) {
        partOfDay(LocalTime.now(), bedtime, woke = row?.day == LocalDate.now().toString() && asleepMin != null)
    }
    val tonight = bedtime?.takeIf { part != PartOfDay.DAY }
    val learned = rememberLearned(viewModel, days, sleepGoal)
    val note = remember(days, shownDay, sleepGoal, learned) { learned?.let { worthKnowing(days, shownDay, sleepGoal, it) } }
    val lastWeek = lastMonday(shownDay)
    val recap = if (recapIsNews(shownDay) && DiaryStore.seenRecap != lastWeek.toString()) rememberRecap(viewModel, days, sleepGoal, lastWeek) else null

    // Once there is something worth glancing at.
    var offerWidget by remember(recovery != null) { mutableStateOf(recovery != null && WidgetOffer.worthOffering(context)) }

    // Out here so it stays open when the card that opened it makes way for the running workout.
    var starting by remember { mutableStateOf(false) }
    if (starting) StartWorkoutSheet(viewModel, onDismiss = { starting = false })

    HomePage(onRefresh = viewModel::refreshFromPull) {
        HomeTitle(
            shownDay.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())),
            stringResource(R.string.nav_today),
        ) {
            if (HomeGoal.FITNESS in goals || HomeGoal.CALM in goals) HeartPill(viewModel, strap.connected, links.heart)
            RoundButton(Icons.Outlined.Settings, stringResource(R.string.nav_settings), links.settings)
        }

        HomeCard {
            if (tonight != null) NightSky(height = 170.dp)
            else Sunrise(recovery, if (asleepMin == null) 0.06f else roughness(row.efficiency), height = 170.dp)
            val clock = rememberClock()
            Text(
                when {
                    tonight == null -> headlineText(headline, asleepMin, sleepGoal)
                    part == PartOfDay.BEDTIME -> stringResource(R.string.evening_now)
                    else -> stringResource(R.string.evening_title, tonight.asleepBy.format(clock))
                },
                style = HomeType.title(32),
                color = LookStore.colors.ink,
                modifier = Modifier.padding(horizontal = 20.dp).semantics { heading() },
            )
            if (tonight != null) Text(
                stringResource(R.string.evening_detail, homeDuration(sleepGoal), tonight.wake.format(clock)),
                style = HomeType.body,
                color = LookStore.colors.ink,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp),
            )
            Text(
                statusText(strap, nowSec),
                style = HomeType.small,
                color = LookStore.colors.dim,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClick = links.devices)
                    .padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 18.dp),
            )
        }

        trouble?.let { StrapTroubleCard(it, viewModel, links.devices) }
        activeWorkout?.let {
            HomeButton(stringResource(R.string.home_workout_running), links.activeWorkout)
        }
        healthAlert?.let {
            HomeRows(listOf({ HomeRow(it, onClick = links.health, leading = { RowIcon(Icons.Rounded.PriorityHigh) }, trailing = { OpenBadge() }) }))
        }

        recap?.let { RecapRow(it, links.recap) }

        val bands = homeBands(goals)
        val band: @Composable (HomeBand, Boolean, Modifier) -> Unit = { which, big, modifier ->
            when (which) {
                HomeBand.SLEEP -> SleepBand(asleepMin, sleepGoal, strap, big, modifier, links.sleep)
                HomeBand.RECOVERY -> RecoveryBand(recovery, nightsLeft, asleepMin != null, big, modifier) {
                    links.metric(HERO_CHARGE_METRIC_KEY)
                }
                HomeBand.ACTIVITY -> ActivityBand(activity, big, modifier) { links.metric(HERO_EFFORT_METRIC_KEY) }
            }
        }
        band(bands.first(), true, Modifier)
        SideBySide(bands.drop(1).map { which -> { modifier -> band(which, false, modifier) } })

        if (asleepMin == null && trouble == null) EmptyReason(strap)
        note?.let { NoteCard(it) { said -> links.open(said) } }
        if (nightsLeft != null) WhileYouWait(links)
        if (DiaryStore.onToday && asleepMin != null && tonight == null) DiaryCard(viewModel, dayKey, onHelps = links.helps)
        HomeCard(onClick = links.history, padding = 18.dp) {
            CardHead(Icons.Rounded.CalendarMonth, stringResource(R.string.home_week), opens = true)
            Spacer(Modifier.height(10.dp))
            val usual = remember(days, today) { usual(days.mapNotNull { d -> d.recovery?.let { ChartPoint(d.day, it) } }, today) }
            val goal = stringResource(R.string.chart_goal)
            WeekGrid(
                week,
                buildMap {
                    put(HomeBand.SLEEP, "$goal ${homeDuration(sleepGoal)}")
                    if (usual != null) put(HomeBand.RECOVERY, "${stringResource(R.string.chart_usual)} ${percentText(usual)}")
                    put(HomeBand.ACTIVITY, "$goal 100%")
                },
            )
        }
        if (HomeGoal.FITNESS in goals && activeWorkout == null && tonight == null) {
            WorkoutAdvice(row, days, effort) { StartButton(strap.paired, links.devices) { starting = true } }
        }
        if (HomeGoal.CALM in goals) {
            HeartToday(viewModel, days, links.heart)
            HomeButton(stringResource(R.string.home_breathe), links.breathe, quiet = true)
        }
        if ((goals.isEmpty() || HomeGoal.WATCH in goals) && row != null) BodySummaryRow(row, days, links.body)
        if (offerWidget && tonight == null) WidgetRow { offerWidget = false }
    }
}

@Composable
private fun WidgetRow(onAnswered: () -> Unit) {
    val context = LocalContext.current
    HomeCard(padding = 18.dp) {
        Text(stringResource(R.string.widget_offer), style = HomeType.strong, color = LookStore.colors.ink)
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            HomeButton(stringResource(R.string.setup_add), { WidgetOffer.add(context); onAnswered() }, Modifier.weight(1f))
            HomeLink(stringResource(R.string.widget_no), { WidgetOffer.answered(context); onAnswered() })
        }
    }
}

@Composable
private fun SleepBand(asleepMin: Double?, goal: Double, strap: StrapStatus, big: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val short = goal.roundToInt() - (asleepMin ?: 0.0).roundToInt()
    GoalBand(
        icon = HomeBand.SLEEP.icon,
        title = stringResource(R.string.home_sleep),
        value = asleepMin?.let { homeDuration(it) } ?: stringResource(R.string.home_no_data),
        detail = when {
            asleepMin == null && strap.syncing -> stringResource(R.string.home_working_out)
            asleepMin == null -> stringResource(R.string.home_sleep_none)
            short <= 0 -> stringResource(R.string.home_goal_met)
            else -> stringResource(R.string.home_sleep_of, homeDuration(goal))
        },
        progress = ((asleepMin ?: 0.0) / goal).toFloat(),
        colors = bandColors(HomeBand.SLEEP),
        modifier = modifier,
        big = big,
        done = asleepMin != null && short <= 0,
        onClick = onClick,
    )
}

@Composable
private fun RecoveryBand(recovery: Double?, nightsLeft: Int?, hasSleep: Boolean, big: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val total = Baselines.minNightsSeed
    val done = nightsLeft?.let { total - it }
    GoalBand(
        icon = HomeBand.RECOVERY.icon,
        title = stringResource(R.string.home_recovery),
        value = when {
            recovery != null -> stringResource(R.string.home_percent, recovery.roundToInt())
            done != null -> stringResource(R.string.home_nights, done, total)
            else -> stringResource(R.string.home_no_data)
        },
        detail = stringResource(
            when (recoveryRead(recovery)) {
                RecoveryRead.HIGH -> R.string.home_recovery_high
                RecoveryRead.STEADY -> R.string.home_recovery_steady
                RecoveryRead.LOW -> R.string.home_recovery_low
                null -> when {
                    done != null -> R.string.home_recovery_learning
                    hasSleep -> R.string.home_working_out
                    else -> R.string.home_recovery_none
                }
            },
        ),
        progress = when {
            recovery != null -> (recovery / 100).toFloat()
            done != null -> done / total.toFloat()
            else -> 0f
        },
        colors = bandColors(HomeBand.RECOVERY),
        modifier = modifier,
        big = big,
        onClick = onClick,
    )
}

@Composable
private fun ActivityBand(activity: ActivityRead, big: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val goal = activity as? ActivityRead.Goal
    GoalBand(
        icon = HomeBand.ACTIVITY.icon,
        title = stringResource(if (activity is ActivityRead.RestDay) R.string.home_rest_day else R.string.home_activity),
        value = when (activity) {
            is ActivityRead.Goal -> stringResource(R.string.home_percent, activity.percent)
            is ActivityRead.RestDay -> stringResource(R.string.home_rest)
            ActivityRead.NoGoal -> stringResource(R.string.home_no_data)
        },
        detail = stringResource(
            when (activity) {
                is ActivityRead.Goal -> when {
                    activity.met -> R.string.home_goal_met
                    activity.percent == 0 -> R.string.home_activity_not_started
                    else -> R.string.home_activity_part
                }
                is ActivityRead.RestDay -> if (activity.enough) R.string.home_rest_enough else R.string.home_rest_counts
                ActivityRead.NoGoal -> R.string.home_activity_no_goal
            },
        ),
        progress = goal?.progress ?: 0f,
        colors = bandColors(HomeBand.ACTIVITY),
        modifier = modifier,
        big = big,
        done = goal?.met == true,
        onClick = onClick,
    )
}

@Composable
private fun EmptyReason(strap: StrapStatus) {
    HomeSection(stringResource(R.string.home_empty_title))
    HomeRows(
        listOf({
            HomeRow(
                stringResource(if (strap.connected) R.string.home_empty_connected else R.string.home_empty_away),
                stringResource(if (strap.connected) R.string.home_empty_connected_detail else R.string.home_empty_away_detail),
                leading = { RowIcon(Icons.Rounded.Bedtime) },
            )
        }),
    )
}

@Composable
private fun WhileYouWait(links: HomeLinks) {
    HomeSection(stringResource(R.string.home_wait_title))
    HomeRows(
        listOf(
            {
                HomeRow(
                    stringResource(R.string.home_wait_heart),
                    stringResource(R.string.home_wait_heart_detail),
                    onClick = links.heart,
                    leading = { RowIcon(Icons.Rounded.FavoriteBorder) },
                    trailing = { OpenBadge() },
                )
            },
            {
                HomeRow(
                    stringResource(R.string.home_wait_history),
                    stringResource(R.string.home_wait_history_detail),
                    onClick = links.importHistory,
                    leading = { RowIcon(Icons.Rounded.History) },
                    trailing = { OpenBadge() },
                )
            },
        ),
    )
}

@Composable
internal fun Reasons(recovery: Double, reasons: List<ChargeDriver>, onSleep: () -> Unit, onMetric: (String) -> Unit) {
    if (reasons.isEmpty()) return
    val biggest = reasons.maxOf { abs(it.deltaPoints) }
    HomeCard {
        Box(Modifier.padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 4.dp)) {
            CardHead(HomeBand.RECOVERY.icon, stringResource(R.string.home_why, recovery.roundToInt()), opens = false)
        }
        reasons.forEach { reason ->
            val (icon, name, key) = when (reason.label) {
                ChargeDriverLabel.HEART_RATE_VARIABILITY -> Triple(Icons.Rounded.MonitorHeart, R.string.stat_variability, "hrv")
                ChargeDriverLabel.RESTING_HEART_RATE -> Triple(Icons.Rounded.Favorite, R.string.stat_resting, "rhr")
                ChargeDriverLabel.SLEEP_QUALITY -> Triple(Icons.Rounded.Bedtime, R.string.home_sleep, null)
                ChargeDriverLabel.RESPIRATORY_RATE -> Triple(Icons.Rounded.Air, R.string.stat_breathing, "resp")
                ChargeDriverLabel.SKIN_TEMPERATURE -> Triple(Icons.Rounded.Thermostat, R.string.stat_skin, "skin")
            }
            PushRow(icon, stringResource(name), reason.deltaPoints, biggest, stringResource(reasonTitle(reason)) + ". " + reasonDetail(reason)) {
                if (key == null) onSleep() else onMetric(key)
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 2.dp, bottom = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.End)) {
            Key(LookStore.colors.recoveryFill, stringResource(R.string.home_hurt))
            Key(LookStore.colors.sleepFill, stringResource(R.string.home_helped))
        }
    }
}

@Composable
internal fun Key(color: Color, text: String, hollow: Boolean = false) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).then(if (hollow) Modifier.border(2.dp, color, CircleShape) else Modifier.background(color, CircleShape)))
        Text(text, style = HomeType.small, color = LookStore.colors.dim)
    }
}

@StringRes
internal fun reasonTitle(reason: ChargeDriver): Int {
    val good = reason.deltaPoints > 0
    return when (reason.label) {
        ChargeDriverLabel.HEART_RATE_VARIABILITY -> if (good) R.string.why_hrv_good else R.string.why_hrv_bad
        ChargeDriverLabel.RESTING_HEART_RATE -> if (good) R.string.why_rhr_good else R.string.why_rhr_bad
        ChargeDriverLabel.SLEEP_QUALITY -> if (good) R.string.why_sleep_good else R.string.why_sleep_bad
        ChargeDriverLabel.RESPIRATORY_RATE -> if (good) R.string.why_breath_good else R.string.why_breath_bad
        ChargeDriverLabel.SKIN_TEMPERATURE -> if (reason.value > 0) R.string.why_skin_warm else R.string.why_skin_cool
    }
}

@Composable
private fun reasonDetail(reason: ChargeDriver): String {
    val value = reason.value
    val usual = reason.baseline ?: value
    return when (reason.label) {
        ChargeDriverLabel.HEART_RATE_VARIABILITY ->
            stringResource(R.string.why_hrv_detail, value.roundToInt(), usual.roundToInt())
        ChargeDriverLabel.RESTING_HEART_RATE ->
            stringResource(R.string.why_rhr_detail, value.roundToInt(), usual.roundToInt())
        ChargeDriverLabel.SLEEP_QUALITY -> stringResource(R.string.why_sleep_detail, value.roundToInt())
        ChargeDriverLabel.RESPIRATORY_RATE -> stringResource(R.string.why_breath_detail, oneDecimal(value), oneDecimal(usual))
        ChargeDriverLabel.SKIN_TEMPERATURE -> stringResource(R.string.why_skin_detail, oneDecimal(abs(value)))
    }
}

private fun oneDecimal(value: Double) = String.format(Locale.getDefault(), "%.1f", value)

@Composable
private fun rememberClock(): DateTimeFormatter {
    val context = LocalContext.current
    return remember(context) { DateTimeFormatter.ofPattern(ClockFormat.hourMinutePattern(ClockPrefs.uses24Hour(context)), Locale.getDefault()) }
}

private fun HomeLinks.open(note: Note) = when (note) {
    is Note.Found -> helps()
    is Note.Nights -> history()
    else -> note.metricKey()?.let(metric) ?: sleep()
}

@Composable
internal fun Tonight(bedtime: Bedtime?, goal: Double, onClick: (() -> Unit)? = null) {
    if (bedtime == null) return
    val format = rememberClock()
    HomeCard(onClick = onClick, padding = 18.dp) {
        CardHead(Icons.Rounded.Bedtime, stringResource(R.string.home_tonight), opens = onClick != null)
        Spacer(Modifier.height(12.dp))
        NightBar(bedtime.asleepBy.format(format), homeDuration(goal), bedtime.wake.format(format))
    }
}

@Composable
private fun BodySummaryRow(row: DailyMetric, days: List<DailyMetric>, onClick: () -> Unit) {
    val context = LocalContext.current
    val checks = remember(row, days) { bodyVitals(context, row, days).map { it.first to verdict(it.first, it.second) } }
    if (checks.none { it.second != Verdict.NO_DATA && it.second != Verdict.LEARNING }) return
    HomeCard(onClick = onClick, padding = 18.dp) { BodyChecks(checks, opens = true) }
}

@Composable
internal fun RoundButton(icon: ImageVector, label: String, onClick: () -> Unit) {
    val c = LookStore.colors
    Box(
        Modifier.size(48.dp).opens(CircleShape, onClick).background(c.card),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = label, tint = c.ink, modifier = Modifier.size(22.dp))
    }
}

/** Live heart rate in the corner. The strap only streams while this is on screen, to save its battery. */
@Composable
private fun HeartPill(viewModel: AppViewModel, connected: Boolean, onClick: () -> Unit) {
    val c = LookStore.colors
    val bpm = liveBpm(viewModel, connected)
    val label = if (bpm == null) stringResource(R.string.home_heart_off) else stringResource(R.string.home_heart_now, bpm)
    Row(
        Modifier
            .opens(RoundedCornerShape(24.dp), onClick)
            .background(c.card)
            .semantics { contentDescription = label }
            .heightIn(min = 48.dp)
            .padding(horizontal = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BeatingSun(bpm, 13.dp)
        Text(bpm?.toString() ?: "–", style = HomeType.strong.copy(fontFeatureSettings = "tnum"), color = c.ink)
    }
}

/** The current heart rate, or null when the strap is not there to give one. */
@Composable
internal fun liveBpm(viewModel: AppViewModel, connected: Boolean): Int? {
    LifecycleStartEffect(Unit) {
        viewModel.requestRealtimeHr()
        onStopOrDispose { viewModel.releaseRealtimeHr() }
    }
    // The demo never talks to a strap, so it plays a made-up heart rate to show what this looks like.
    if (BuildConfig.ENABLE_DEMO) return produceState(64) {
        while (true) {
            delay(1_500)
            value = (value + (-2..2).random()).coerceIn(58, 74)
        }
    }.value
    val bpm by viewModel.bpm.collectAsStateWithLifecycle()
    return bpm?.takeIf { connected && it > 0 }
}

@Composable
private fun headlineText(headline: HomeHeadline, asleepMin: Double?, goal: Double): String = when (headline) {
    is HomeHeadline.Ready ->
        stringResource(lineText(headline.line), homeDuration((goal - (asleepMin ?: goal)).coerceAtLeast(0.0)))
    is HomeHeadline.Learning -> if (asleepMin != null) {
        pluralStringResource(
            R.plurals.home_learning_slept, headline.nightsLeft, homeDuration(asleepMin), headline.nightsLeft,
        )
    } else {
        pluralStringResource(R.plurals.home_learning, headline.nightsLeft, headline.nightsLeft)
    }
    HomeHeadline.RecoveryPending -> stringResource(R.string.home_head_pending)
    HomeHeadline.Syncing -> stringResource(R.string.home_head_syncing)
    HomeHeadline.StrapAway -> stringResource(R.string.home_head_away)
    HomeHeadline.NothingYet -> stringResource(R.string.home_head_nothing)
}

@StringRes
internal fun lineText(line: HomeLine): Int = when (line) {
    HomeLine.FIT_DONE -> R.string.line_fit_done
    HomeLine.FIT_SHORT_LOW -> R.string.line_fit_short_low
    HomeLine.FIT_LOW -> R.string.line_fit_low
    HomeLine.FIT_STEADY -> R.string.line_fit_steady
    HomeLine.FIT_SHORT_HIGH -> R.string.line_fit_short_high
    HomeLine.FIT_HIGH -> R.string.line_fit_high
    HomeLine.SLEEP_SHORT -> R.string.line_sleep_short
    HomeLine.SLEEP_SHORT_HIGH -> R.string.line_sleep_short_high
    HomeLine.SLEEP_CLOSE -> R.string.line_sleep_close
    HomeLine.SLEEP_MET -> R.string.line_sleep_met
    HomeLine.SLEEP_MET_LOW -> R.string.line_sleep_met_low
    HomeLine.SHORT_LOW -> R.string.line_short_low
    HomeLine.SHORT_STEADY -> R.string.line_short_steady
    HomeLine.SHORT_HIGH -> R.string.line_short_high
    HomeLine.LOW -> R.string.line_low
    HomeLine.STEADY -> R.string.line_steady
    HomeLine.HIGH -> R.string.line_high
    HomeLine.ONLY_LOW -> R.string.line_only_low
    HomeLine.ONLY_STEADY -> R.string.line_only_steady
    HomeLine.ONLY_HIGH -> R.string.line_only_high
}

private suspend fun loadImportedSleepNeed(repo: WhoopRepository): Map<String, Double> = withContext(Dispatchers.Default) {
    runCatching { repo.metricSeries("my-whoop", "sleep_need_min", "0000-00-00", "9999-99-99") }
        .getOrDefault(emptyList()).associate { it.day to it.value }
}

/** The same goal away from the screen, for the morning message and the widgets. */
internal suspend fun sleepGoalFor(repo: WhoopRepository, row: DailyMetric?, days: List<DailyMetric>): Double =
    sleepNeedForDay(row, days, loadImportedSleepNeed(repo))

/** The night goal for a day, worked out the same way everywhere it is shown. */
@Composable
internal fun rememberSleepGoal(viewModel: AppViewModel, row: DailyMetric?, days: List<DailyMetric>): Double {
    var imported by remember { mutableStateOf<Map<String, Double>>(emptyMap()) }
    LaunchedEffect(days) { imported = loadImportedSleepNeed(viewModel.repo) }
    return remember(row, days, imported) { sleepNeedForDay(row, days, imported) }
}

/** When the last week's nights ended, in unix seconds. */
internal suspend fun loadWakeTimes(viewModel: AppViewModel): List<Long> = withContext(Dispatchers.Default) {
    runCatching {
        consistencyNightSpans(viewModel.repo.allSleepSessionsUnion(viewModel.activeStrapId, days = 10), limit = 7)
    }.getOrDefault(emptyList()).map { it.second }
}

@Composable
private fun statusText(strap: StrapStatus, nowSec: Long): String = when {
    BuildConfig.ENABLE_DEMO -> stringResource(R.string.home_status_demo)
    strap.syncing -> stringResource(R.string.home_status_syncing)
    strap.scanning -> stringResource(R.string.home_status_scanning)
    strap.lastSyncAt != null -> when (val age = syncAge(strap.lastSyncAt, nowSec)) {
        SyncAge.JustNow -> stringResource(R.string.home_synced_now)
        is SyncAge.Minutes -> pluralStringResource(R.plurals.home_synced_minutes, age.n, age.n)
        is SyncAge.Hours -> pluralStringResource(R.plurals.home_synced_hours, age.n, age.n)
        is SyncAge.Days -> pluralStringResource(R.plurals.home_synced_days, age.n, age.n)
    }
    strap.connected -> stringResource(R.string.home_status_connected)
    else -> stringResource(R.string.home_status_away)
}
