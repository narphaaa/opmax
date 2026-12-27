package com.opmax.ui

import androidx.annotation.StringRes
import com.opmax.R
import com.opmax.analytics.EffectRanker
import com.opmax.data.DailyMetric
import com.opmax.data.JournalEntry
import com.opmax.data.WorkoutRow
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs
import kotlin.math.roundToInt

// What Opmax works out about one person over time: the diary, what helps them, the one thing worth knowing
// today, last week, and when it is evening. Kept free of Compose so it can be tested.
//
// People give up on trackers once they have "learnt everything they could" from them, so this is the part that
// keeps having something new to say. Two rules keep it honest: nothing is called a pattern until there are
// enough nights to back it up, and nobody is ever told off for a missed day.

// The diary

/** The questions with their own short name. [question] is how the answer is saved, and never changes. */
internal enum class DiaryTag(val question: String, @StringRes val labelRes: Int, private vararg val also: String) {
    ALCOHOL("Did you drink any alcohol?", R.string.diary_alcohol, "Any alcohol?", "Have any alcoholic drinks?"),
    CAFFEINE("Did you have caffeine late in the day?", R.string.diary_caffeine, "Caffeine after 4pm?"),
    LATE_MEAL("Did you eat close to bedtime?", R.string.diary_late_meal),
    SCREEN("Did you view a screen in bed?", R.string.diary_screen),
    STRESS("Did you feel stressed?", R.string.diary_stress, "Felt stressed?"),
    READ("Did you read before bed?", R.string.diary_read),
    MAGNESIUM("Did you take magnesium?", R.string.diary_magnesium),
    SAUNA("Did you use a sauna?", R.string.diary_sauna),
    SHARED_BED("Did you share your bed?", R.string.diary_shared_bed),
    ILL("Did you feel sick or ill?", R.string.diary_ill);

    companion object {
        val usual = listOf(ALCOHOL, CAFFEINE, LATE_MEAL, SCREEN, STRESS, READ)

        private val byKey = entries.flatMap { tag -> (tag.also.toList() + tag.question).map { normJournalKey(it) to tag } }.toMap()

        fun of(question: String): DiaryTag? = byKey[normJournalKey(question)]
    }
}

/** What to save for one day: yes for everything picked, no for everything else that was asked. */
internal fun diaryAnswers(asked: List<String>, picked: Set<String>, day: String): List<JournalEntry> =
    asked.map { JournalEntry(JOURNAL_DEVICE_ID, day, it, answeredYes = it in picked) }

// What helps you

/** Something that may change recovery: the days it was there, and the days we know it wasn't. */
internal class Cause(val key: String, val with: Set<String>, val without: Set<String>)

/** Causes nobody has to write down. */
internal const val CAUSE_LATE_NIGHT = "auto:late"
internal const val CAUSE_SLEEP_GOAL = "auto:sleep"
internal const val CAUSE_HARD_DAY = "auto:hard"
internal const val CAUSE_WEEKEND = "auto:weekend"

/** Diary answers grouped by question. A day nobody answered is in neither list. */
internal fun diaryCauses(entries: List<JournalEntry>): List<Cause> =
    entries.groupBy { DiaryTag.of(it.question)?.question ?: it.question.trim() }.map { (question, answers) ->
        val yes = answers.filter { it.answeredYes }.mapTo(HashSet()) { it.day }
        Cause(question, yes, answers.mapTo(HashSet()) { it.day } - yes)
    }

/** Later than this against the usual bedtime counts as a late night. */
private const val LATE_BY_MIN = 45

/** [bedtimes] is when each day's night began, in minutes after noon the day before. */
internal fun automaticCauses(days: List<DailyMetric>, bedtimes: Map<String, Int>, sleepGoal: Double): List<Cause> {
    fun <T> split(key: String, items: List<T>, day: (T) -> String, test: (T) -> Boolean) =
        Cause(key, items.filter(test).mapTo(HashSet(), day), items.filterNot(test).mapTo(HashSet(), day))

    val usualBed = bedtimes.values.sorted().let { it.getOrNull(it.size / 2) }
    val effortBy = days.mapNotNull { d -> d.strain?.let { d.day to it } }.toMap()
    val afterEffort = days.mapNotNull { d ->
        effortBy[LocalDate.parse(d.day).minusDays(1).toString()]?.let { d.day to it }
    }
    return listOfNotNull(
        usualBed?.let { usual -> split(CAUSE_LATE_NIGHT, bedtimes.toList(), { it.first }) { it.second > usual + LATE_BY_MIN } },
        split(CAUSE_SLEEP_GOAL, days.filter { it.totalSleepMin != null }, { it.day }) { sleepRead(it.totalSleepMin, sleepGoal) == SleepRead.MET },
        split(CAUSE_HARD_DAY, afterEffort, { it.first }) { effortWord(it.second) == EffortWord.HARD },
        split(CAUSE_WEEKEND, days, { it.day }) { LocalDate.parse(it.day).dayOfWeek in setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY) },
    )
}

/** UNSURE is a gap that could still be luck. SAME is a gap too small to matter. */
internal enum class Effect { HELPS, HURTS, UNSURE, SAME, LEARNING }

/**
 * Average recovery with and without one thing. [nights] counts towards [NIGHTS_NEEDED] of each, so it goes up with
 * every answer until one side has enough and only the other is missing.
 */
internal data class Learned(val key: String, val with: Double?, val without: Double?, val nights: Int, val effect: Effect) {
    val gap: Double get() = if (with == null || without == null) 0.0 else gap(with, without)
}

/** Nights needed with and without something before we say anything about it. */
internal const val NIGHTS_NEEDED = 5

/** Smaller differences than this aren't worth changing a habit for. */
private const val WORTH_SAYING = 3

/** Ten things are checked at once, so a one in twenty fluke would show up all the time. */
private const val FLUKE = 0.01

/**
 * What goes with better or worse recovery, clearest first. "Helps" and "hurts" need enough nights, a difference
 * big enough to care about, and one that is very unlikely to be luck.
 */
internal fun learn(causes: List<Cause>, recovery: Map<String, Double>): List<Learned> = causes.mapNotNull { cause ->
    val with = cause.with.mapNotNull { recovery[it] }
    val without = cause.without.mapNotNull { recovery[it] }
    if (with.isEmpty() && without.isEmpty()) return@mapNotNull null
    val nights = minOf(with.size, NIGHTS_NEEDED) + minOf(without.size, NIGHTS_NEEDED)
    val gap = if (with.isEmpty() || without.isEmpty()) 0.0 else gap(with.average(), without.average())
    val effect = when {
        nights < 2 * NIGHTS_NEEDED -> Effect.LEARNING
        abs(gap) < WORTH_SAYING -> Effect.SAME
        (EffectRanker.effect(cause.with, cause.without, recovery, cause.key, "")?.pApprox ?: 1.0) >= FLUKE -> Effect.UNSURE
        gap > 0 -> Effect.HELPS
        else -> Effect.HURTS
    }
    Learned(cause.key, with.takeIf { it.isNotEmpty() }?.average(), without.takeIf { it.isNotEmpty() }?.average(), nights, effect)
}.sortedWith(
    compareBy<Learned> { if (it.effect == Effect.HURTS) Effect.HELPS else it.effect }
        .thenByDescending { if (it.effect == Effect.LEARNING) it.nights.toDouble() else abs(it.gap) }
        .thenBy { it.key },
)

// The one thing worth knowing

internal enum class NoteStat { RECOVERY, SLEEP, HEART_VARIABILITY, RESTING_HEART }

internal sealed interface Note {
    /** A round number of nights recorded, on the day it happens. */
    data class Nights(val count: Int) : Note

    /** Today beats every day for [days] days, or every day there is when [ever]. */
    data class Best(val stat: NoteStat, val value: Double, val days: Int, val ever: Boolean) : Note

    data class Bounce(val from: Int, val to: Int) : Note

    data class OnGoal(val met: Int, val of: Int) : Note

    /** The last four weeks against the four before. */
    data class Moving(val stat: NoteStat, val from: Double, val to: Double) : Note

    data class Found(val learned: Learned) : Note
}

private val MILESTONES = setOf(7, 30, 50, 100, 200, 300, 365, 500, 730)

/** A best has to beat at least this many days, or it is just a good day. */
private const val BEST_DAYS = 21
private const val BOUNCE = 25

private fun DailyMetric.stat(stat: NoteStat): Double? = when (stat) {
    NoteStat.RECOVERY -> recovery
    NoteStat.SLEEP -> totalSleepMin
    NoteStat.HEART_VARIABILITY -> avgHrv
    NoteStat.RESTING_HEART -> restingHr?.toDouble()
}

private fun better(stat: NoteStat, a: Double, b: Double) = if (stat == NoteStat.RESTING_HEART) a < b else a > b

private fun best(stat: NoteStat, days: List<DailyMetric>, today: LocalDate): Note.Best? {
    val points = days.mapNotNull { d -> d.stat(stat)?.let { d.day to it } }.filter { it.first <= today.toString() }
    val now = points.lastOrNull()?.takeIf { it.first == today.toString() }?.second ?: return null
    val earlier = points.dropLast(1)
    val beaten = earlier.takeLastWhile { better(stat, now, it.second) }
    val ever = beaten.size == earlier.size
    val since = LocalDate.parse((if (ever) earlier.firstOrNull() else earlier.getOrNull(earlier.size - beaten.size - 1))?.first ?: return null)
    // Two weeks without the strap must not turn an ordinary day into a record.
    if (beaten.size < BEST_DAYS) return null
    return Note.Best(stat, now, ChronoUnit.DAYS.between(since, today).toInt(), ever)
}

/** How much the four week average has to move before it is worth a mention. */
private fun bigEnough(stat: NoteStat, from: Double, by: Double) = abs(by) >= when (stat) {
    NoteStat.RECOVERY -> 5.0
    NoteStat.SLEEP -> 15.0
    NoteStat.HEART_VARIABILITY -> from * 0.08
    NoteStat.RESTING_HEART -> 2.0
}

/**
 * One thing for the top of the day. Something that happened today always comes first. Otherwise it takes turns
 * through what is true right now, so it is different tomorrow. Null when there is nothing to say, which is
 * better than filling the space.
 */
internal fun worthKnowing(days: List<DailyMetric>, today: LocalDate, sleepGoal: Double, learned: List<Learned>): Note? {
    val row = days.lastOrNull { it.day == today.toString() } ?: return null
    if (row.totalSleepMin == null) return null
    val nights = days.count { it.totalSleepMin != null }
    if (nights in MILESTONES) return Note.Nights(nights)
    NoteStat.entries.firstNotNullOfOrNull { best(it, days, today) }?.let { return it }
    val before = days.firstOrNull { it.day == today.minusDays(1).toString() }?.recovery?.roundToInt()
    val now = row.recovery?.roundToInt()
    if (before != null && now != null && now - before >= BOUNCE) return Note.Bounce(before, now)

    val week = days.filter { it.day > today.minusDays(7).toString() && it.day <= today.toString() }.mapNotNull { it.totalSleepMin }
    val met = week.count { sleepRead(it, sleepGoal) != SleepRead.SHORT }
    val turns = buildList {
        addAll(learned.filter { it.effect == Effect.HELPS || it.effect == Effect.HURTS }.take(3).map { Note.Found(it) })
        if (week.size >= 5 && met >= 5) add(Note.OnGoal(met, week.size))
        NoteStat.entries.forEach { stat ->
            val points = days.mapNotNull { d -> d.stat(stat)?.let { ChartPoint(d.day, it) } }
            moved(points, Span.MONTH, today)?.takeIf { bigEnough(stat, it.from, it.gap) }?.let { add(Note.Moving(stat, it.from, it.to)) }
        }
    }
    return turns.getOrNull((today.toEpochDay() % turns.size.coerceAtLeast(1)).toInt())
}

// Last week

internal enum class WeekMood { BEST, STRONG, STEADY, TOUGH }

/** One thing to try in the week ahead. */
internal sealed interface NextStep {
    data class SleepMore(val minutes: Int) : NextStep
    data object MoveMore : NextStep
    data object KeepGoing : NextStep
}

/** A finished week, Monday to Sunday, and the one before it to compare with. */
internal data class Recap(
    val monday: LocalDate,
    val sleep: Double,
    val sleepBefore: Double?,
    val recovery: Double?,
    val recoveryBefore: Double?,
    val goalDays: Pair<Int, Int>,
    val workoutMin: Double,
    val workoutBefore: Double,
    val bestDay: Pair<LocalDate, Double>?,
    val goodWeeks: Int,
    val mood: WeekMood,
    val next: NextStep,
)

/** Fewer nights than this and it says more about when the strap was worn than about the week. */
private const val RECAP_NIGHTS = 4

internal fun lastMonday(today: LocalDate): LocalDate = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).minusWeeks(1)

/** The first half of the week, while last week is still news. */
internal fun recapIsNews(today: LocalDate): Boolean = today.dayOfWeek <= DayOfWeek.WEDNESDAY

internal fun recap(days: List<DailyMetric>, workouts: List<WorkoutRow>, monday: LocalDate, sleepGoal: Double, zone: ZoneId): Recap? {
    fun week(start: LocalDate) = (start.toString()..start.plusDays(6).toString()).let { range -> days.filter { it.day in range } }
    fun List<DailyMetric>.mean(of: (DailyMetric) -> Double?) = mapNotNull(of).takeIf { it.isNotEmpty() }?.average()
    fun List<DailyMetric>.enough() = count { it.totalSleepMin != null } >= RECAP_NIGHTS

    val rows = week(monday)
    if (!rows.enough()) return null
    val before = week(monday.minusWeeks(1)).takeIf { it.enough() }.orEmpty()
    val sleep = rows.mean { it.totalSleepMin } ?: return null
    val recovery = rows.mean { it.recovery }
    val activity = activityPoints(rows, "", null)
    val goalDays = activity.count { it.value >= 100 } to activity.size

    // The seven weeks before this one, to know what a normal week looks like.
    val earlier = (1L..7L).map { week(monday.minusWeeks(it)) }.filter { it.enough() }.mapNotNull { w -> w.mean { it.recovery } }
    val mood = when {
        recovery == null || earlier.isEmpty() -> WeekMood.STEADY
        earlier.size >= 3 && recovery.roundToInt() > earlier.max().roundToInt() -> WeekMood.BEST
        gap(recovery, earlier.average()) >= 4 -> WeekMood.STRONG
        gap(recovery, earlier.average()) <= -4 -> WeekMood.TOUGH
        else -> WeekMood.STEADY
    }
    val short = sleepGoal - sleep
    fun good(rows: List<DailyMetric>) = rows.count { it.totalSleepMin != null && sleepRead(it.totalSleepMin, sleepGoal) != SleepRead.SHORT } >= RECAP_NIGHTS
    return Recap(
        monday = monday,
        sleep = sleep,
        sleepBefore = before.mean { it.totalSleepMin },
        recovery = recovery,
        recoveryBefore = before.mean { it.recovery },
        goalDays = goalDays,
        workoutMin = minutesBetween(workouts, monday, zone),
        workoutBefore = minutesBetween(workouts, monday.minusWeeks(1), zone),
        bestDay = rows.mapNotNull { r -> r.recovery?.let { LocalDate.parse(r.day) to it } }.maxByOrNull { it.second },
        goodWeeks = generateSequence(monday) { it.minusWeeks(1) }.takeWhile { good(week(it)) }.count(),
        mood = mood,
        next = when {
            // Half an hour is about as much as anyone can move a week's bedtimes.
            short >= 15 -> NextStep.SleepMore((minOf(short, 30.0) / 5).roundToInt() * 5)
            mood != WeekMood.TOUGH && goalDays.second > 0 && goalDays.first * 2 < goalDays.second -> NextStep.MoveMore
            else -> NextStep.KeepGoing
        },
    )
}

private fun minutesBetween(workouts: List<WorkoutRow>, monday: LocalDate, zone: ZoneId): Double {
    val from = monday.atStartOfDay(zone).toEpochSecond()
    val to = monday.plusWeeks(1).atStartOfDay(zone).toEpochSecond()
    return workouts.filter { it.startTs in from until to }.sumOf { it.minutes }
}

// Evening

internal enum class PartOfDay { DAY, EVENING, BEDTIME }

private const val EVENING_BEFORE_BED_MIN = 4 * 60
private const val BEDTIME_FOR_MIN = 5 * 60

/** Today turns to tonight four hours before bed. [woke] is true once this calendar day's night is in. */
internal fun partOfDay(now: LocalTime, bedtime: Bedtime?, woke: Boolean): PartOfDay {
    if (bedtime == null || woke && now.hour < 12) return PartOfDay.DAY
    val past = Math.floorMod(ChronoUnit.MINUTES.between(bedtime.asleepBy, now).toInt() + EVENING_BEFORE_BED_MIN, 24 * 60) - EVENING_BEFORE_BED_MIN
    return when {
        past < 0 -> PartOfDay.EVENING
        past < BEDTIME_FOR_MIN -> PartOfDay.BEDTIME
        else -> PartOfDay.DAY
    }
}

/** Minutes after noon, so half past eleven at night comes before half past twelve. */
internal fun minutesAfterNoon(time: LocalTime): Int = Math.floorMod(time.toSecondOfDay() / 60 - 12 * 60, 24 * 60)
