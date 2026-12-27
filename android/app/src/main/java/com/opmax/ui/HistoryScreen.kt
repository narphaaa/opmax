package com.opmax.ui

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.opmax.R
import com.opmax.data.DailyMetric
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

// History: how sleep, recovery and activity have gone. The same cards are on the page behind each one, so
// the two always agree.

/** Where History can send you. */
class HistoryLinks(val sleep: () -> Unit, val metric: (String) -> Unit, val recap: () -> Unit, val more: () -> Unit)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(viewModel: AppViewModel, links: HistoryLinks) {
    val days by viewModel.recentDays.collectAsStateWithLifecycle()
    val latestRow by viewModel.today.collectAsStateWithLifecycle()
    val row = todaysRow(latestRow, logicalDayNow().toString(), LocalDate.now().toString())
    var span by rememberSaveable { mutableStateOf(Span.MONTH) }
    var sharing by rememberSaveable { mutableStateOf(false) }

    HomePage {
        HomeTitle(null, stringResource(R.string.nav_history)) {
            RoundButton(Icons.Rounded.IosShare, stringResource(R.string.history_share)) { sharing = true }
        }
        val goal = rememberSleepGoal(viewModel, row, days)
        rememberRecap(viewModel, days, goal, lastMonday(logicalDayNow()))?.let { RecapRow(it, links.recap) }
        SpanChoice(Span.entries, span) { span = it }
        SleepHistory(days, goal, span, links.sleep)
        RecoveryHistory(days, span) { links.metric(HERO_CHARGE_METRIC_KEY) }
        ActivityHistory(days, rememberTodayEffort(viewModel, row), span) { links.metric(HERO_EFFORT_METRIC_KEY) }
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { HomeLink(stringResource(R.string.more_detail), links.more) }
    }

    if (sharing) {
        ModalBottomSheet(
            onDismissRequest = { sharing = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = LookStore.colors.bg,
            contentColor = LookStore.colors.ink,
        ) {
            Box(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = 14.dp, end = 14.dp, bottom = 20.dp)) {
                TrendsReportExportSection(viewModel)
            }
        }
    }
}

@Composable
internal fun SpanChoice(options: List<Span>, span: Span, onSelect: (Span) -> Unit) =
    HomeChoice(options, span, { stringResource(it.labelRes) }, onSelect)

@Composable
internal fun SleepHistory(days: List<DailyMetric>, goal: Double, span: Span, onClick: (() -> Unit)? = null) {
    val points = remember(days) { days.mapNotNull { d -> d.totalSleepMin?.let { ChartPoint(d.day, it) } } }
    val sums = remember(points, span) { averages(points, span, chartToday(points)) }
    AverageCard(
        band = HomeBand.SLEEP,
        value = sums.overall?.let { homeDuration(it) },
        what = stringResource(R.string.avg_night),
        note = sums.overall?.let {
            val by = gap(it, goal)
            when {
                by < 0 -> stringResource(R.string.note_under_goal, homeDuration(-by))
                by > 0 -> stringResource(R.string.note_over_goal, homeDuration(by))
                else -> stringResource(R.string.note_on_goal)
            }
        },
        bars = chartBars(span, sums, ::barDuration),
        line = ChartLine(stringResource(R.string.chart_goal), homeDuration(goal), goal),
        onClick = onClick,
    )
}

@Composable
internal fun RecoveryHistory(days: List<DailyMetric>, span: Span, onClick: (() -> Unit)? = null) {
    val points = remember(days) { days.mapNotNull { d -> d.recovery?.let { ChartPoint(d.day, it) } } }
    val today = chartToday(points)
    val sums = remember(points, span) { averages(points, span, today) }
    val usual = remember(points) { usual(points, today) }
    AverageCard(
        band = HomeBand.RECOVERY,
        value = sums.overall?.let { percentText(it) },
        what = stringResource(R.string.avg_average),
        // Three months are nearly the same days as "usual", so how they have changed says more.
        note = (if (span == Span.QUARTER) movedNote(moved(points, span, today), span) else null)
            ?: sums.overall?.let { usualNote(it, usual, 0, ::percentText) },
        bars = chartBars(span, sums, ::percentText),
        line = usual?.let { ChartLine(stringResource(R.string.chart_usual), percentText(it), it) },
        onClick = onClick,
    )
}

@Composable
internal fun ActivityHistory(days: List<DailyMetric>, todayEffort: Double?, span: Span, onClick: (() -> Unit)? = null) {
    val today = remember(days) { activityDay(days) }
    val points = remember(days, todayEffort, today) { activityPoints(days, today.toString(), todayEffort) }
    val settled = remember(points) { settledActivity(points, today) }
    // A week shows every day as it stands. Longer averages wait for today to be over.
    val sums = remember(points, span) {
        averages(settled, span, today).let { if (span == Span.WEEK) Averages(it.slots, averages(points, span, today).bars, it.overall) else it }
    }
    AverageCard(
        band = HomeBand.ACTIVITY,
        value = sums.overall?.let { percentText(it) },
        what = stringResource(R.string.avg_goal),
        note = sums.overall?.let {
            movedNote(moved(settled, span, today), span)
                ?: goalDays(settled, span, today).let { (met, of) -> stringResource(R.string.note_goal_days, met, of) }
        },
        bars = chartBars(span, sums, ::percentText),
        line = ChartLine(stringResource(R.string.chart_goal), percentText(100.0), 100.0),
        onClick = onClick,
    )
}

/**
 * Any other number over time. [short] is what goes under a bar, where there is less room. [adding] is for
 * numbers that grow through the day. [counted] is off where "2 under" would not make sense, and [compare] is off
 * for numbers that come once a week, which are too few to have a usual.
 */
@Composable
internal fun StatHistory(
    points: List<ChartPoint>,
    span: Span,
    color: Color,
    show: (Double) -> String,
    unit: String,
    short: (Double) -> String = show,
    adding: Boolean = false,
    counted: Boolean = true,
    compare: Boolean = true,
) {
    val today = chartToday(points)
    val full = remember(points) { if (adding) finishedDays(points, today) else points }
    val sums = remember(points, span) {
        averages(full, span, today).let { if (span == Span.WEEK) Averages(it.slots, averages(points, span, today).bars, it.overall) else it }
    }
    val usual = remember(points) { if (compare) usual(full, today) else null }
    val decimals = if ('.' in show(0.5)) 1 else 0
    AverageCard(
        band = null,
        color = color,
        value = sums.overall?.let(show),
        what = listOf(unit, stringResource(if (adding) R.string.avg_day else R.string.avg_average)).filter { it.isNotEmpty() }.joinToString(" "),
        note = if (counted && compare) sums.overall?.let { usualNote(it, usual, decimals) { by -> listOf(show(by), unit).filter { it.isNotEmpty() }.joinToString(" ") } } else null,
        bars = chartBars(span, sums, short),
        line = usual?.let { ChartLine(stringResource(R.string.chart_usual), short(it), it) },
        fromZero = adding,
    )
}

@Composable
private fun AverageCard(
    band: HomeBand?,
    value: String?,
    what: String,
    note: String?,
    bars: List<ChartBar>,
    line: ChartLine?,
    onClick: (() -> Unit)? = null,
    fromZero: Boolean = true,
    color: Color = LookStore.colors.usual,
) {
    val c = LookStore.colors
    HomeCard(onClick = onClick, padding = 18.dp) {
        if (band != null && onClick != null) {
            CardHead(band.icon, stringResource(bandTitle(band)), opens = true)
            Spacer(Modifier.height(8.dp))
        }
        if (value == null) {
            Text(stringResource(R.string.history_empty), style = HomeType.body, color = c.dim)
            return@HomeCard
        }
        BigNumber(value, what, 30)
        if (note != null) Text(note, style = HomeType.small, color = c.dim)
        Spacer(Modifier.height(20.dp))
        BarChart(bars, band?.let { bandColors(it).fill } ?: color, line, fromZero)
    }
}

internal fun bandTitle(band: HomeBand): Int = when (band) {
    HomeBand.SLEEP -> R.string.home_sleep
    HomeBand.RECOVERY -> R.string.home_recovery
    HomeBand.ACTIVITY -> R.string.home_activity
}

private fun chartToday(points: List<ChartPoint>): LocalDate = chartDay(points.map { it.day }, logicalDayNow(), LocalDate.now())

/** The day an activity figure for "today" belongs to. */
internal fun activityDay(days: List<DailyMetric>): LocalDate =
    chartDay(days.filter { it.recovery != null }.map { it.day }, logicalDayNow(), LocalDate.now())

internal fun percentText(value: Double) = "${value.roundToInt()}%"

@Composable
private fun chartBars(span: Span, sums: Averages, text: (Double) -> String): List<ChartBar> {
    val today = stringResource(R.string.chart_today)
    val thisWeek = stringResource(R.string.chart_this_week)
    return remember(sums, today, thisWeek) {
        sums.slots.mapIndexed { i, slot ->
            val last = i == sums.slots.lastIndex
            val label = when (span) {
                Span.WEEK -> if (last) today else shortDay(slot.from)
                Span.MONTH -> if (last) thisWeek else dayAndMonth(slot.from)
                Span.QUARTER -> slot.from.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault())
            }
            ChartBar(label, sums.bars[i]?.let(text) ?: "–", sums.bars[i])
        }
    }
}

internal fun shortDay(day: LocalDate): String = day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())

/** "7 Dec" or "Dec 7", whichever the person's language uses. */
internal fun dayAndMonth(day: LocalDate): String =
    day.format(DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(Locale.getDefault(), "dMMM"), Locale.getDefault()))

@Composable
private fun usualNote(value: Double, usual: Double?, decimals: Int, show: (Double) -> String): String {
    if (usual == null) return stringResource(R.string.note_learning)
    val by = gap(value, usual, decimals)
    return when {
        by < 0 -> stringResource(R.string.note_under_usual, show(abs(by)))
        by > 0 -> stringResource(R.string.note_over_usual, show(by))
        else -> stringResource(R.string.note_on_usual)
    }
}

@Composable
private fun movedNote(moved: Moved?, span: Span): String? {
    if (moved == null) return null
    val quarter = span == Span.QUARTER
    val from = percentText(moved.from)
    val to = percentText(moved.to)
    return when {
        moved.gap > 0 -> if (quarter) stringResource(R.string.note_up_quarter, to, from) else stringResource(R.string.note_up_month, from)
        moved.gap < 0 -> if (quarter) stringResource(R.string.note_down_quarter, to, from) else stringResource(R.string.note_down_month, from)
        else -> stringResource(if (quarter) R.string.note_same_quarter else R.string.note_same_month)
    }
}
