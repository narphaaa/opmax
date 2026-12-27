package com.opmax.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opmax.R
import com.opmax.analytics.StrainScorer
import com.opmax.data.DailyMetric
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// The pages behind the cards on Today and Body: one stat, last night, and the heart. Each is a number and a
// picture first. The older, fuller page is one tap further for anyone who wants it.

/** Where a stat page can send you. */
class StatLinks(val sleep: () -> Unit, val metric: (String) -> Unit, val helps: () -> Unit, val more: () -> Unit)

/** One stat: the number now, where it sits against normal, and how it has moved. */
@Composable
fun StatScreen(viewModel: AppViewModel, key: String, links: StatLinks) {
    val context = LocalContext.current
    val c = LookStore.colors
    val days by viewModel.recentDays.collectAsStateWithLifecycle()
    val latestRow by viewModel.today.collectAsStateWithLifecycle()
    val today = logicalDayNow()
    val row = todaysRow(latestRow, today.toString(), LocalDate.now().toString())
    val effort = if (key == HERO_EFFORT_METRIC_KEY) rememberTodayEffort(viewModel, row) else null

    var model by remember(key) { mutableStateOf<VitalDetailModel?>(null) }
    LaunchedEffect(days, key) {
        model = withContext(Dispatchers.Default) {
            runCatching {
                if (key in SERIES_BACKED_VITAL_KEYS) buildSeriesVitalDetail(viewModel, key)
                else buildVitalDetail(days, key, UnitPrefs.temperature(context), skinTempPreferred = UnitPrefs.skinTempPreferred(context))
            }.getOrNull()
        }
    }
    val body = remember(row, days, key) {
        row?.let { r -> bodyVitals(context, r, days).firstOrNull { it.second.key == key } }
    }
    val fitness = FitnessStat.entries.firstOrNull { it.key == key }
    val page = statPage(key)

    HomePage {
        HomeTitle(null, page?.let { stringResource(it.title) } ?: model?.title.orEmpty(), back = true)
        val loaded = model
        if (key == HERO_EFFORT_METRIC_KEY) {
            // Shown as a share of each day's goal, the same number as the band on Today.
            val now = remember(days, effort) {
                val day = activityDay(days).toString()
                activityPoints(days, day, effort).lastOrNull()?.takeIf { it.day == day }
            }
            HomeCard(padding = 20.dp) {
                BigNumber(now?.let { "${it.value.roundToInt()}%" } ?: "–", stringResource(R.string.home_activity_part), 60)
                if (page != null) Meaning(page.meaning)
            }
            Over { ActivityHistory(days, effort, it) }
        } else if (loaded != null) {
            val latest = if (fitness != null) currentReading(fitness, loaded.readings, today) else loaded.readings.lastOrNull()?.takeIf { it.day == row?.day }
            val vital = body?.second
            val normal = vital?.banding?.range
            val unit = body?.let { statUnit(it.first, it.second) } ?: if (fitness == null) loaded.unit else ""
            HomeCard(padding = 20.dp) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { BigNumber(latest?.let { loaded.format(it.value) } ?: "–", unit, 60) }
                    if (body != null) VerdictTag(verdict(body.first, body.second))
                }
                val value = vital?.value
                if (value != null && normal != null) {
                    RangeGauge(value, normal, verdict(body.first, vital), Modifier.padding(top = 10.dp))
                    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        // The normal stretch is the middle half of the gauge, so its two ends sit under these.
                        Spacer(Modifier.weight(0.15f))
                        Text(vital.format(normal.start), style = HomeType.small, color = c.dim, textAlign = TextAlign.Center, modifier = Modifier.weight(0.2f))
                        Text(stringResource(R.string.chart_normal), style = HomeType.small, color = c.dim, textAlign = TextAlign.Center, modifier = Modifier.weight(0.3f))
                        Text(vital.format(normal.endInclusive), style = HomeType.small, color = c.dim, textAlign = TextAlign.Center, modifier = Modifier.weight(0.2f))
                        Spacer(Modifier.weight(0.15f))
                    }
                }
                if (key == FitnessStat.FITNESS_AGE.key && latest != null) {
                    val age = remember { ProfileStore.from(context).age }
                    AgeLine(age, latest.value)
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Key(c.ink, stringResource(R.string.fitness_age))
                        Key(c.dim, stringResource(R.string.fitness_age_you, age), hollow = true)
                    }
                }
                if (page != null) Meaning(page.meaning)
            }
            val weekly = fitness == FitnessStat.VO2_MAX || fitness == FitnessStat.FITNESS_AGE
            val adding = fitness == FitnessStat.STEPS || fitness == FitnessStat.CALORIES
            if (key == HERO_CHARGE_METRIC_KEY) {
                val baselines by viewModel.chargeBaselines.collectAsStateWithLifecycle()
                val recovery = row?.recovery
                val reasons = remember(baselines, row) { topReasons(recoveryChargeDrivers(baselines, row)) }
                if (recovery != null) Reasons(recovery, reasons, links.sleep, links.metric)
                HomeCard(onClick = links.helps) {
                    HomeRow(stringResource(R.string.helps_title), leading = { RowIcon(Icons.Rounded.Lightbulb) }, trailing = { OpenBadge() })
                }
                Over { RecoveryHistory(days, it) }
            } else if (loaded.readings.isNotEmpty()) {
                val points = remember(loaded) { loaded.readings.map { ChartPoint(it.day, it.value) } }
                // Worked out once a week, so a week of days would be a single bar.
                Over(if (weekly) listOf(Span.MONTH, Span.QUARTER) else Span.entries) {
                    StatHistory(
                        points, it,
                        color = if (adding) c.activityFill else c.usual,
                        show = if (unit == "%") { value -> loaded.format(value) + "%" } else loaded.format,
                        unit = if (fitness != null || unit == "%") "" else unit,
                        short = when {
                            adding -> { value -> barCount(value) }
                            unit == "%" -> { value -> loaded.format(value) + "%" }
                            else -> loaded.format
                        },
                        adding = adding,
                        // A change of 0.2 degrees can't be written the same way as a temperature.
                        counted = key != BodyStat.SKIN_TEMP.vitalKey,
                        compare = !weekly,
                    )
                }
            }
        }
        More(links.more)
    }
}

/** A choice of how far back to look, and the chart for it. */
@Composable
private fun Over(spans: List<Span> = Span.entries, chart: @Composable (Span) -> Unit) {
    var span by rememberSaveable { mutableStateOf(spans.first()) }
    SpanChoice(spans, span) { span = it }
    chart(span)
}

/** One short line on what a stat is. The only sentence on the page. */
@Composable
private fun Meaning(text: Int) {
    Text(stringResource(text), style = HomeType.body, color = LookStore.colors.dim, modifier = Modifier.padding(top = 12.dp))
}

@Composable
private fun More(onClick: () -> Unit) {
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { HomeLink(stringResource(R.string.more_detail), onClick) }
}

private class StatPage(val title: Int, val meaning: Int)

private fun statPage(key: String): StatPage? = when (key) {
    HERO_CHARGE_METRIC_KEY -> StatPage(R.string.home_recovery, R.string.mean_recovery)
    HERO_EFFORT_METRIC_KEY -> StatPage(R.string.home_activity, R.string.mean_activity)
    "rhr" -> StatPage(R.string.stat_resting, R.string.mean_rhr)
    "hrv" -> StatPage(R.string.stat_variability, R.string.mean_hrv)
    "resp" -> StatPage(R.string.stat_breathing, R.string.mean_resp)
    "spo2" -> StatPage(R.string.stat_oxygen, R.string.mean_spo2)
    "skin" -> StatPage(R.string.stat_skin, R.string.mean_skin)
    "vo2max_est" -> StatPage(R.string.fitness_vo2, R.string.mean_vo2)
    "fitness_age" -> StatPage(R.string.fitness_age, R.string.mean_fitness_age)
    "steps_est" -> StatPage(R.string.fitness_steps, R.string.mean_steps)
    "active_kcal" -> StatPage(R.string.fitness_calories, R.string.mean_calories)
    else -> null
}

/** Today's activity so far, from the live heart rate when there is enough of it. */
@Composable
internal fun rememberTodayEffort(viewModel: AppViewModel, row: DailyMetric?): Double? {
    val context = LocalContext.current
    val cycle by viewModel.activeDayCycle.collectAsStateWithLifecycle()
    var live by remember { mutableStateOf<Double?>(null) }
    LaunchedEffect(row, cycle) {
        live = withContext(Dispatchers.Default) {
            loadLiveTodayStrain(
                viewModel, context, ProfileStore.from(context), logicalDayNow(), OpmaxPrefs.dayCycleMode(context), cycle?.onsetTs, row?.restingHr,
            )
        }
    }
    return StrainScorer.effectiveEffort(live = live, stored = row?.strain)
}

/** Last night: how long, what kind of sleep, and how it compares. */
@Composable
fun NightScreen(viewModel: AppViewModel, onMore: () -> Unit) {
    val context = LocalContext.current
    val days by viewModel.recentDays.collectAsStateWithLifecycle()
    val latestRow by viewModel.today.collectAsStateWithLifecycle()
    val today = logicalDayNow().toString()
    val row = todaysRow(latestRow, today, LocalDate.now().toString())
    val goal = rememberSleepGoal(viewModel, row, days)
    var night by remember { mutableStateOf<Night?>(null) }
    var wakeTimes by remember { mutableStateOf<List<Long>>(emptyList()) }
    LaunchedEffect(days, row?.day) {
        night = withContext(Dispatchers.Default) {
            runCatching {
                nightFrom(viewModel.repo.allSleepSessionsUnion(viewModel.activeStrapId, days = 3).filter { localDayString(it.endTs) == row?.day })
            }.getOrNull()
        }
        wakeTimes = loadWakeTimes(viewModel)
    }
    val asleep = row?.totalSleepMin

    HomePage {
        HomeTitle(null, stringResource(R.string.home_sleep), back = true)
        GoalBand(
            icon = Icons.Rounded.Bedtime,
            title = stringResource(R.string.night_last),
            value = asleep?.let { homeDuration(it) } ?: stringResource(R.string.home_no_data),
            detail = if (asleep == null) stringResource(R.string.home_sleep_none) else stringResource(R.string.home_sleep_of, homeDuration(goal)),
            progress = ((asleep ?: 0.0) / goal).toFloat(),
            colors = bandColors(HomeBand.SLEEP),
            big = true,
            done = asleep != null && asleep.roundToInt() >= goal.roundToInt(),
        )
        val drawn = night
        if (drawn != null && drawn.pieces.isNotEmpty() && row != null) {
            HomeCard(padding = 18.dp) {
                NightChart(drawn, stringResource(R.string.night_spoken))
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    val is24h = ClockPrefs.uses24Hour(context)
                    NightTime(Icons.Rounded.Bedtime, clockTimeLabel(drawn.startTs, is24h))
                    NightTime(Icons.Rounded.WbSunny, clockTimeLabel(drawn.endTs, is24h))
                }
                Spacer(Modifier.height(16.dp))
                val awake = drawn.pieces.filter { it.stage == Stage.AWAKE }.sumOf { (it.to - it.from).toDouble() } * (drawn.endTs - drawn.startTs) / 60
                StageTotals(listOf(Stage.DEEP to row.deepMin, Stage.DREAM to row.remMin, Stage.LIGHT to row.lightMin, Stage.AWAKE to awake))
            }
        }
        Over { SleepHistory(days, goal, it) }
        Tonight(remember(wakeTimes, goal) { bedtimeTonight(wakeTimes, goal, ZoneId.systemDefault()) }, goal)
        More(onMore)
    }
}

@Composable
private fun NightTime(icon: androidx.compose.ui.graphics.vector.ImageVector, time: String) {
    val c = LookStore.colors
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = c.dim, modifier = Modifier.size(18.dp))
        Text(time, style = HomeType.strong, color = c.ink)
    }
}

/** The key to the night picture, and how long each kind of sleep added up to. */
@Composable
private fun StageTotals(totals: List<Pair<Stage, Double?>>) {
    val c = LookStore.colors
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        val longest = totals.maxOf { it.second ?: 0.0 }.coerceAtLeast(1.0)
        totals.forEach { (stage, minutes) ->
            if (minutes == null) return@forEach
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    stringResource(
                        when (stage) {
                            Stage.AWAKE -> R.string.stage_awake
                            Stage.DREAM -> R.string.stage_dream
                            Stage.LIGHT -> R.string.stage_light
                            Stage.DEEP -> R.string.stage_deep
                        },
                    ),
                    style = HomeType.strong, color = c.ink, modifier = Modifier.weight(0.28f),
                )
                Box(Modifier.weight(0.46f)) {
                    Box(
                        Modifier.fillMaxWidth((minutes / longest).toFloat().coerceIn(0.03f, 1f)).height(16.dp)
                            .clip(RoundedCornerShape(8.dp)).background(c.stage(stage)),
                    )
                }
                Text(homeDuration(minutes), style = HomeType.strong, color = c.ink, textAlign = TextAlign.End, modifier = Modifier.weight(0.26f))
            }
        }
    }
}

/** The heart now and through today. The strap only streams while this is open. */
@Composable
fun HeartScreen(viewModel: AppViewModel, onStat: (String) -> Unit, onBreathe: () -> Unit, onConnect: () -> Unit, onMore: () -> Unit) {
    val context = LocalContext.current
    val days by viewModel.recentDays.collectAsStateWithLifecycle()
    val latestRow by viewModel.today.collectAsStateWithLifecycle()
    val live by viewModel.live.collectAsStateWithLifecycle()
    val connected by remember { derivedStateOf { live.connected } }
    val row = todaysRow(latestRow, logicalDayNow().toString(), LocalDate.now().toString())
    val stats = remember(row, days) {
        row?.let { bodyVitals(context, it, days) }.orEmpty()
            .filter { it.first == BodyStat.RESTING_HEART || it.first == BodyStat.HEART_VARIABILITY }
    }
    HomePage {
        HomeTitle(null, stringResource(R.string.body_heart), back = true)
        HeartNow(viewModel, connected, onConnect)
        HeartToday(viewModel, days)
        TileGrid(stats.map { (stat, vital) -> { modifier -> BodyTile(stat, vital, modifier) { onStat(vital.key) } } })
        HomeButton(stringResource(R.string.home_breathe), onBreathe)
        More(onMore)
    }
}

@Composable
private fun HeartNow(viewModel: AppViewModel, connected: Boolean, onConnect: () -> Unit) {
    val c = LookStore.colors
    val bpm = liveBpm(viewModel, connected)
    HomeCard(padding = 20.dp) {
        Box(Modifier.fillMaxWidth().height(230.dp), contentAlignment = Alignment.Center) {
            BeatingSun(bpm, 180.dp)
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val ink = if (bpm == null) c.ink else c.onSun
                Text(bpm?.toString() ?: "–", style = HomeType.live(64), color = ink)
                if (bpm != null) Text("bpm", style = HomeType.strong, color = ink)
            }
        }
        if (bpm == null) HomeButton(stringResource(R.string.setup_strap), onConnect)
    }
}
