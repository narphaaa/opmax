package com.opmax.ui

import com.opmax.R
import com.opmax.data.WorkoutRow
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.roundToLong

// The sums behind History, Workouts and every bar chart, kept free of Compose so they can be tested.
//
// A day with nothing recorded is left out of an average. It is never counted as zero.

internal class ChartPoint(val day: String, val value: Double)

/** How far back a chart looks. There are never more than seven bars, so each has room for its own number. */
internal enum class Span(val labelRes: Int) {
    WEEK(R.string.span_week),
    MONTH(R.string.span_month),
    QUARTER(R.string.span_quarter),
}

/** What one bar covers, both ends included. The last one always ends today. */
internal data class Slot(val from: LocalDate, val to: LocalDate)

/** Seven days, four weeks that start on Monday, or three calendar months. */
internal fun slots(span: Span, today: LocalDate): List<Slot> = when (span) {
    Span.WEEK -> (6L downTo 0L).map { ago -> today.minusDays(ago).let { Slot(it, it) } }
    Span.MONTH -> {
        val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        (3L downTo 0L).map { ago -> monday.minusWeeks(ago).let { Slot(it, minOf(it.plusDays(6), today)) } }
    }
    Span.QUARTER -> {
        val first = today.withDayOfMonth(1)
        (2L downTo 0L).map { ago -> first.minusMonths(ago).let { Slot(it, minOf(it.plusMonths(1).minusDays(1), today)) } }
    }
}

/** The average of the days in [slot] that have a number, or null when none do. */
internal fun List<ChartPoint>.averageIn(slot: Slot): Double? {
    val days = slot.from.toString()..slot.to.toString()
    return filter { it.day in days }.map { it.value }.takeIf { it.isNotEmpty() }?.average()
}

/** After midnight the new day only starts once something is recorded for it. Until then it is still last evening. */
internal fun chartDay(recorded: List<String>, logicalDay: LocalDate, calendarDay: LocalDate): LocalDate =
    if (calendarDay.toString() in recorded) calendarDay else logicalDay

/** Every bar's number, and the average of all the days they cover. */
internal class Averages(val slots: List<Slot>, val bars: List<Double?>, val overall: Double?)

internal fun averages(points: List<ChartPoint>, span: Span, today: LocalDate): Averages {
    val slots = slots(span, today)
    return Averages(slots, slots.map { points.averageIn(it) }, points.averageIn(Slot(slots.first().from, today)))
}

private const val USUAL_DAYS = 90L
private const val USUAL_NEEDS = 14

/** What is normal for this person: their last three months. Null until there are two weeks to go on. */
internal fun usual(points: List<ChartPoint>, today: LocalDate): Double? {
    val since = today.minusDays(USUAL_DAYS).toString()
    return points.filter { it.day > since && it.day <= today.toString() }.takeIf { it.size >= USUAL_NEEDS }?.map { it.value }?.average()
}

/** Steps and calories are still adding up today, so today is shown but not averaged. */
internal fun finishedDays(points: List<ChartPoint>, today: LocalDate): List<ChartPoint> =
    points.filter { it.day != today.toString() }.ifEmpty { points }

/** Today's activity only counts once its goal is met. Before that it would just drag the average down. */
internal fun settledActivity(points: List<ChartPoint>, today: LocalDate): List<ChartPoint> =
    points.filter { it.day != today.toString() || it.value >= 100 }.ifEmpty { points }

/**
 * How far [value] is from [against], with both rounded the way the screen shows them. Rounding the difference
 * instead could put "3% under" next to a 44% and a 48%.
 */
internal fun gap(value: Double, against: Double, decimals: Int = 0): Double {
    val scale = 10.0.pow(decimals)
    return ((value * scale).roundToLong() - (against * scale).roundToLong()) / scale
}

/** An average then and now. */
internal data class Moved(val from: Double, val to: Double) {
    val gap: Double get() = gap(to, from)
}

/**
 * How things have changed: a month against the four weeks before it, three months as the last against the
 * first. Null for a week, which is too short to call a trend, and when there is too little to compare with.
 */
internal fun moved(points: List<ChartPoint>, span: Span, today: LocalDate): Moved? {
    val slots = slots(span, today)
    val (then, now) = when (span) {
        Span.WEEK -> return null
        Span.MONTH -> {
            val start = slots.first().from
            Slot(start.minusWeeks(4), start.minusDays(1)) to Slot(start, today)
        }
        Span.QUARTER -> slots.first() to slots.last()
    }
    val days = then.from.toString()..then.to.toString()
    if (points.count { it.day in days } < 7) return null
    return Moved(points.averageIn(then) ?: return null, points.averageIn(now) ?: return null)
}

/** Days the activity goal was met, out of the days that had one. Rest days have no goal. */
internal fun goalDays(points: List<ChartPoint>, span: Span, today: LocalDate): Pair<Int, Int> {
    val since = slots(span, today).first().from.toString()
    val shown = points.filter { it.day >= since && it.day <= today.toString() }
    return shown.count { it.value >= 100 } to shown.size
}

/** "36m", or "6h 05" so a row of them lines up. */
internal fun barDuration(minutes: Double): String {
    val m = minutes.roundToInt().coerceAtLeast(0)
    return if (m < 60) "${m}m" else String.format(Locale.US, "%dh\u00A0%02d", m / 60, m % 60)
}

/** "8,412" as it is, but "12.4k", because five digits don't fit under a bar. */
internal fun barCount(value: Double, locale: Locale = Locale.getDefault()): String =
    if (value.roundToInt() < 10_000) String.format(locale, "%,d", value.roundToInt()) else String.format(locale, "%.1fk", value / 1000)

// Workouts

/** Whole minutes, cut short like the workout's own page does it, so the days always add up to the total. */
internal val WorkoutRow.minutes: Double get() = floor((durationS ?: (endTs - startTs).toDouble()).coerceAtLeast(0.0) / 60)

/** Minutes of workouts on each of the last seven days, and in total for the seven before those. */
internal class WorkoutWeek(val days: List<Pair<LocalDate, Double>>, val before: Double) {
    val total: Double get() = days.sumOf { it.second }
}

internal fun workoutWeek(rows: List<WorkoutRow>, today: LocalDate, zone: ZoneId): WorkoutWeek {
    val byDay = rows.groupBy { Instant.ofEpochSecond(it.startTs).atZone(zone).toLocalDate() }
        .mapValues { (_, day) -> day.sumOf { it.minutes } }
    fun on(ago: Long) = byDay[today.minusDays(ago)] ?: 0.0
    return WorkoutWeek((6L downTo 0L).map { today.minusDays(it) to on(it) }, (7L..13L).sumOf { on(it) })
}

internal enum class EffortWord(val labelRes: Int) {
    EASY(R.string.effort_easy),
    MEDIUM(R.string.effort_medium),
    HARD(R.string.effort_hard),
}

/** The same edges as the advice for the day, so a "medium" day is met by a medium workout. */
internal fun effortWord(strain: Double?): EffortWord? {
    val effort = (strain ?: return null) / 100 * 21
    return when {
        effort < 10 -> EffortWord.EASY
        effort < 14 -> EffortWord.MEDIUM
        else -> EffortWord.HARD
    }
}
