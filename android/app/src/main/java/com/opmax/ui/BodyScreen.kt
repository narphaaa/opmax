package com.opmax.ui

import android.content.Context
import androidx.annotation.StringRes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import androidx.compose.material.icons.automirrored.rounded.DirectionsWalk
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material.icons.rounded.Thermostat
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.HourglassEmpty
import androidx.compose.material.icons.rounded.PriorityHigh
import androidx.compose.material.icons.rounded.MonitorHeart
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Cake
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Air
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opmax.BuildConfig
import com.opmax.R
import com.opmax.data.DailyMetric
import com.opmax.data.HrBucket
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

/** Where Body can send you. */
class BodyLinks(
    val heart: () -> Unit,
    val metric: (String) -> Unit,
    val stress: () -> Unit,
    val breathe: () -> Unit,
    val helps: () -> Unit,
    val dashboard: () -> Unit,
    val everything: () -> Unit,
)

/** The stats Body checks, for a day that has any. */
internal fun bodyVitals(context: Context, row: DailyMetric, days: List<DailyMetric>): List<Pair<BodyStat, Vital>> {
    val vitals = vitalsFor(
        row, days, UnitPrefs.temperature(context), skinTempPreferred = UnitPrefs.skinTempPreferred(context),
    ).associateBy { it.key }
    return BodyStat.entries.mapNotNull { stat -> vitals[stat.vitalKey]?.let { stat to it } }
}

/** Is everything normal? Each stat as a number, a picture of where normal is, and one word. */
@Composable
fun BodyScreen(viewModel: AppViewModel, links: BodyLinks) {
    val context = LocalContext.current
    val latestRow by viewModel.today.collectAsStateWithLifecycle()
    val days by viewModel.recentDays.collectAsStateWithLifecycle()
    val live by viewModel.live.collectAsStateWithLifecycle()
    val connected by remember { derivedStateOf { live.connected } }

    val today = logicalDayNow().toString()
    val row = todaysRow(latestRow, today, LocalDate.now().toString())
    val stats = remember(row, days) { bodyVitals(context, row ?: DailyMetric(deviceId = "", day = today), days) }
    val tiles = stats
        // A strap that has never measured something should not leave a permanently empty tile.
        .filter { (_, vital) -> vital.value != null || vital.sparkline.isNotEmpty() }
        .map<Pair<BodyStat, Vital>, @Composable (Modifier) -> Unit> { (stat, vital) ->
            { modifier -> BodyTile(stat, vital, modifier) { links.metric(vital.key) } }
        }

    HomePage {
        HomeTitle(null, stringResource(R.string.nav_body))
        HeartNowRow(viewModel, connected, links.heart)
        HomeCard(padding = 18.dp) { BodyChecks(stats.map { it.first to verdict(it.first, it.second) }, opens = false) }
        TileGrid(tiles)

        HomeSection(stringResource(R.string.body_fitness))
        FitnessTiles(viewModel, days, links.metric)

        HomeSection(stringResource(R.string.body_tools))
        TileGrid(
            listOf(
                { ToolTile(Icons.Rounded.Air, R.string.nav_breathe, it, links.breathe) },
                { ToolTile(Icons.Rounded.Spa, R.string.nav_stress, it, links.stress) },
                { ToolTile(Icons.Rounded.Lightbulb, R.string.helps_title, it, links.helps) },
                { ToolTile(Icons.Rounded.BarChart, R.string.body_dashboard, it, links.dashboard) },
                { ToolTile(Icons.Rounded.MoreHoriz, R.string.body_everything, it, links.everything) },
            ),
        )
    }
}

/** Every check as a circle. Plain means fine, coloured means have a look. */
@Composable
internal fun BodyChecks(checks: List<Pair<BodyStat, Verdict>>, opens: Boolean) {
    val c = LookStore.colors
    val off = looksOff(checks.map { it.second })
    val icon = when {
        off > 0 -> Icons.Rounded.PriorityHigh
        checks.all { it.second == Verdict.NO_DATA || it.second == Verdict.LEARNING } -> Icons.Rounded.HourglassEmpty
        else -> Icons.Rounded.Check
    }
    CardHead(
        icon,
        when {
            checks.all { it.second == Verdict.NO_DATA } -> stringResource(R.string.body_waiting)
            off > 0 -> pluralStringResource(R.plurals.body_off, off, off)
            checks.any { it.second == Verdict.LEARNING } -> stringResource(R.string.body_learning)
            else -> stringResource(R.string.body_all_good)
        },
        opens,
    )
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        checks.forEach { (stat, verdict) ->
            val alarm = verdict == Verdict.WORSE || verdict == Verdict.UNUSUAL
            val known = verdict == Verdict.NORMAL || verdict == Verdict.BETTER
            Box(
                Modifier.size(46.dp).background(if (alarm) c.bad else if (known) c.sleepFill else c.track, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    statIcon(stat),
                    contentDescription = stringResource(statName(stat)) + ", " + stringResource(verdictRes(verdict)),
                    tint = if (alarm) c.card else if (known) c.sleepInk else c.dim,
                    modifier = Modifier.size(24.dp),
                )
            }
        }
    }
}

@Composable
internal fun BodyTile(stat: BodyStat, vital: Vital, modifier: Modifier, onClick: () -> Unit) {
    val value = vital.value
    val verdict = verdict(stat, vital)
    StatTile(
        statIcon(stat), stringResource(statName(stat)),
        value?.let { statNumber(stat, vital, it) } ?: "–", if (value == null) "" else statUnit(stat, vital), modifier, onClick,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val normal = vital.banding.range
            if (value != null && normal != null) {
                RangeGauge(value, normal, verdict)
                Text(
                    stringResource(R.string.tile_normal, vital.format(normal.start), vital.format(normal.endInclusive)),
                    style = HomeType.small, color = LookStore.colors.dim,
                )
            }
            if (verdict != Verdict.NORMAL) VerdictTag(verdict)
        }
    }
}

@Composable
private fun ToolTile(icon: ImageVector, @StringRes title: Int, modifier: Modifier, onClick: () -> Unit) {
    val c = LookStore.colors
    Row(
        modifier.fillMaxWidth().opens(RoundedCornerShape(24.dp), onClick).background(c.card).heightIn(min = 68.dp).padding(horizontal = 14.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RowIcon(icon)
        Text(stringResource(title), style = HomeType.strong, color = c.ink, modifier = Modifier.weight(1f))
        OpenBadge()
    }
}

@Composable
internal fun RowArrow() {
    Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = LookStore.colors.dim)
}

@Composable
private fun HeartNowRow(viewModel: AppViewModel, connected: Boolean, onClick: () -> Unit) {
    val bpm = liveBpm(viewModel, connected)
    HomeCard(onClick = onClick) {
        HomeRow(
            stringResource(R.string.body_heart_now),
            if (bpm == null) stringResource(R.string.home_status_away) else null,
            leading = { BeatingSun(bpm, 32.dp) },
            trailing = {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(bpm?.toString() ?: "–", style = HomeType.live(36), color = LookStore.colors.ink)
                    OpenBadge()
                }
            },
        )
    }
}

/**
 * The numbers people otherwise have to go hunting for. They are always here with their value showing, read
 * from the same place as the page each one opens, so the two cannot disagree.
 */
@Composable
private fun FitnessTiles(viewModel: AppViewModel, days: List<DailyMetric>, onOpen: (String) -> Unit) {
    val c = LookStore.colors
    var stats by remember { mutableStateOf<Map<FitnessStat, VitalDetailModel?>>(emptyMap()) }
    LaunchedEffect(days) {
        stats = withContext(Dispatchers.Default) {
            FitnessStat.entries.associateWith { runCatching { buildSeriesVitalDetail(viewModel, it.key) }.getOrNull() }
        }
    }
    val today = LocalDate.now()
    val context = LocalContext.current
    val age = remember { ProfileStore.from(context).age }
    TileGrid(
        FitnessStat.entries.map { stat ->
            { modifier ->
                val model = stats[stat]
                val readings = model?.readings.orEmpty()
                val reading = currentReading(stat, readings, today)
                val estimate = reading != null && (stat != FitnessStat.STEPS || !stepsAreCounted(reading, days))
                StatTile(
                    fitnessIcon(stat), stringResource(stat.titleRes),
                    if (reading == null || model == null) "–" else model.format(reading.value),
                    if (estimate) stringResource(R.string.fitness_estimate) else "",
                    modifier, { onOpen(stat.key) },
                ) {
                    when {
                        reading == null || model == null -> Unit
                        stat == FitnessStat.VO2_MAX -> {
                            val recent = readings.takeLast(8)
                            Caption(changeNote(recent.first(), reading, model.format)) { MiniLine(recent.map { it.value }) }
                        }
                        stat == FitnessStat.FITNESS_AGE -> Caption(stringResource(R.string.fitness_age_you, age)) { AgeLine(age, reading.value) }
                        else -> {
                            val usual = remember(model) {
                                val points = readings.map { ChartPoint(it.day, it.value) }
                                usual(finishedDays(points, today), today)
                            }
                            if (usual != null) {
                                Caption(stringResource(R.string.tile_usual_day, barCount(usual))) {
                                    ShareBar((reading.value / usual.coerceAtLeast(1.0)).toFloat(), c.activityFill)
                                }
                            }
                        }
                    }
                }
            }
        },
    )
}

/** A small picture and the line that says what it means. */
@Composable
private fun Caption(text: String, picture: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        picture()
        Text(text, style = HomeType.small, color = LookStore.colors.dim)
    }
}

/** How a weekly number has moved from the start of its little line to the end. */
@Composable
private fun changeNote(first: VitalReading, now: VitalReading, format: (Double) -> String): String {
    if (first.day == now.day) return stringResource(R.string.tile_first)
    val by = gap(now.value, first.value, decimals = 1)
    val since = dayAndMonth(LocalDate.parse(first.day))
    return when {
        by > 0 -> stringResource(R.string.tile_up, format(by), since)
        by < 0 -> stringResource(R.string.tile_down, format(-by), since)
        else -> stringResource(R.string.tile_same, since)
    }
}

private fun fitnessIcon(stat: FitnessStat): ImageVector = when (stat) {
    FitnessStat.VO2_MAX -> Icons.Rounded.Speed
    FitnessStat.FITNESS_AGE -> Icons.Rounded.Cake
    FitnessStat.STEPS -> Icons.AutoMirrored.Rounded.DirectionsWalk
    FitnessStat.CALORIES -> Icons.Rounded.LocalFireDepartment
}

internal fun statIcon(stat: BodyStat): ImageVector = when (stat) {
    BodyStat.RESTING_HEART -> Icons.Rounded.Favorite
    BodyStat.HEART_VARIABILITY -> Icons.Rounded.MonitorHeart
    BodyStat.BREATHING -> Icons.Rounded.Air
    BodyStat.BLOOD_OXYGEN -> Icons.Rounded.WaterDrop
    BodyStat.SKIN_TEMP -> Icons.Rounded.Thermostat
}

@StringRes
internal fun statName(stat: BodyStat): Int = when (stat) {
    BodyStat.RESTING_HEART -> R.string.stat_resting
    BodyStat.HEART_VARIABILITY -> R.string.stat_variability
    BodyStat.BREATHING -> R.string.stat_breathing
    BodyStat.BLOOD_OXYGEN -> R.string.stat_oxygen
    BodyStat.SKIN_TEMP -> R.string.stat_skin
}

internal fun statNumber(stat: BodyStat, vital: Vital, value: Double): String =
    if (stat == BodyStat.SKIN_TEMP && abs(value) < 0.05) "0.0" else vital.format(value)

internal fun statUnit(stat: BodyStat, vital: Vital): String = when (stat) {
    BodyStat.BREATHING -> "/ min"
    BodyStat.SKIN_TEMP -> vital.unit.replace("Δ", "")
    else -> vital.unit
}

/** Today's heart rate so far. Time with the strap off is left as a gap. */
@Composable
internal fun HeartToday(viewModel: AppViewModel, days: List<DailyMetric>, onClick: (() -> Unit)? = null) {
    val c = LookStore.colors
    var buckets by remember { mutableStateOf<List<HrBucket>>(emptyList()) }
    val start = remember(days) { LocalDate.now().atStartOfDay(ZoneId.systemDefault()).toEpochSecond() }
    LaunchedEffect(start, days) {
        val now = System.currentTimeMillis() / 1000
        buckets = runCatching { viewModel.repo.hrBucketsUnion(viewModel.activeStrapId, start, now, HEART_STEP_SEC) }
            .getOrDefault(emptyList())
        // The demo has no beats to draw, so it makes up a day to show what this looks like.
        if (BuildConfig.ENABLE_DEMO && buckets.isEmpty()) buckets = madeUpHeart(start, now)
    }
    HomeCard(onClick = onClick, padding = 18.dp) {
        CardHead(Icons.Rounded.Favorite, stringResource(R.string.home_heart_today), opens = onClick != null)
        if (buckets.size < 2) {
            Text(stringResource(R.string.home_heart_none), style = HomeType.small, color = c.dim, modifier = Modifier.padding(top = 8.dp))
            return@HomeCard
        }
        val low = buckets.minOf { it.minBpm }
        val high = buckets.maxOf { it.maxBpm }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            HeartEnd(Icons.Rounded.ArrowDownward, stringResource(R.string.home_heart_low), low.toDouble().roundToInt())
            HeartEnd(Icons.Rounded.ArrowUpward, stringResource(R.string.home_heart_high), high.toDouble().roundToInt())
        }
        val runs = remember(buckets) { heartRuns(buckets.map { it.bucket to it.avgBpm }, HEART_STEP_SEC) }
        val from = buckets.first().bucket
        val to = buckets.last().bucket
        Canvas(Modifier.fillMaxWidth().height(130.dp).padding(vertical = 10.dp)) {
            val bottom = buckets.minOf { it.avgBpm } - 4
            val span = buckets.maxOf { it.avgBpm } + 4 - bottom
            fun at(point: Pair<Long, Double>) = Offset(
                size.width * (point.first - from) / (to - from).coerceAtLeast(1),
                (size.height * (1 - (point.second - bottom) / span)).toFloat(),
            )
            for (run in runs) {
                if (run.size == 1) drawCircle(c.heart, 2.dp.toPx(), at(run[0]))
                val path = Path()
                run.forEachIndexed { i, p -> at(p).let { if (i == 0) path.moveTo(it.x, it.y) else path.lineTo(it.x, it.y) } }
                drawPath(path, c.heart, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val is24h = ClockPrefs.uses24Hour(LocalContext.current)
            Text(clockTimeLabel(from, is24h), style = HomeType.small, color = c.dim)
            Text(clockTimeLabel(to, is24h), style = HomeType.small, color = c.dim)
        }
    }
}

private fun madeUpHeart(start: Long, now: Long): List<HrBucket> = (start until now step HEART_STEP_SEC).map { at ->
    val hour = (at - start) / 3600.0
    val base = if (hour < 7) 54.0 else 72.0
    val run = if (hour in 12.0..13.0) 62 * sin((hour - 12) * PI) else 0.0
    val bpm = base + run + 6 * sin(hour * 2.7) + 4 * sin(hour * 7.1)
    HrBucket(bucket = at, avgBpm = bpm, minBpm = bpm - 3, maxBpm = bpm + 4)
}

@Composable
private fun HeartEnd(icon: ImageVector, label: String, bpm: Int) {
    val c = LookStore.colors
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Icon(icon, contentDescription = null, tint = c.dim, modifier = Modifier.size(18.dp))
        Text(label, style = HomeType.small, color = c.dim)
        Text("$bpm", style = HomeType.live(24), color = c.ink)
    }
}

private const val HEART_STEP_SEC = 900L
