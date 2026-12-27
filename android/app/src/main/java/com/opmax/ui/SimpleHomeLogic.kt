package com.opmax.ui

import androidx.annotation.StringRes
import com.opmax.R
import com.opmax.analytics.AnalyticsEngine
import com.opmax.analytics.ChargeDriver
import com.opmax.analytics.ChargeDriverLabel
import com.opmax.analytics.VitalBands
import com.opmax.data.DailyMetric
import com.opmax.data.SleepSession
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.roundToInt
import org.json.JSONArray

// The decisions behind Today and Body, kept free of Compose and Context so they can be tested.
//
// One rule runs through all of it: a number from an earlier day is never shown as today's. When today's
// value is not in yet the screen says so in words.

/** What someone told us they want help with. Decides what Today shows. */
enum class HomeGoal(val storageValue: String) {
    SLEEP("sleep"),
    FITNESS("fitness"),
    CALM("calm"),
    WATCH("watch");

    companion object {
        const val MAX = 2

        fun decode(raw: String?): List<HomeGoal> =
            raw.orEmpty().split(",").mapNotNull { key -> entries.firstOrNull { it.storageValue == key } }.take(MAX)

        fun encode(goals: List<HomeGoal>): String = goals.joinToString(",") { it.storageValue }
    }
}

/** Picking a third goal replaces the oldest, so there is never a dead tap. */
internal fun toggleGoal(goals: List<HomeGoal>, goal: HomeGoal): List<HomeGoal> =
    if (goal in goals) goals - goal else (goals + goal).takeLast(HomeGoal.MAX)

internal enum class HomeBand { SLEEP, RECOVERY, ACTIVITY }

/** The bands on Today, biggest first. */
internal fun homeBands(goals: List<HomeGoal>): List<HomeBand> {
    if (goals.isEmpty() || goals == listOf(HomeGoal.WATCH)) return listOf(HomeBand.SLEEP, HomeBand.RECOVERY, HomeBand.ACTIVITY)
    val fit = HomeGoal.FITNESS in goals
    return buildList {
        if (HomeGoal.SLEEP in goals) add(HomeBand.SLEEP)
        if (fit) add(HomeBand.ACTIVITY)
        add(HomeBand.RECOVERY)
        add(HomeBand.SLEEP)
    }.distinct()
}

internal enum class RecoveryRead { LOW, STEADY, HIGH }

/** The same edges [optimalStrainRange] uses, so "run down" and "rest day" always arrive together. */
internal fun recoveryRead(score: Double?): RecoveryRead? = when {
    score == null -> null
    score < 34 -> RecoveryRead.LOW
    score < 67 -> RecoveryRead.STEADY
    else -> RecoveryRead.HIGH
}

internal enum class SleepRead { SHORT, CLOSE, MET }

/** A few minutes under the goal is not worth telling anyone off about, so half an hour counts as close. */
internal fun sleepRead(asleepMin: Double?, goalMin: Double): SleepRead? = when {
    asleepMin == null -> null
    asleepMin.roundToInt() >= goalMin.roundToInt() -> SleepRead.MET
    asleepMin >= goalMin - 30 -> SleepRead.CLOSE
    else -> SleepRead.SHORT
}

internal sealed interface ActivityRead {
    /** No recovery score yet, so there is no goal to measure against. */
    data object NoGoal : ActivityRead
    /** [enough] is true once a run-down day has had as much activity as it should. */
    data class RestDay(val enough: Boolean) : ActivityRead
    /** [progress] is 1 at the goal and can go past it. */
    data class Goal(val progress: Float) : ActivityRead {
        val met: Boolean get() = progress >= 1f
        val percent: Int get() = (progress * 100).toInt().coerceAtLeast(0)
    }
}

internal fun activityRead(effort: Double?, recovery: Double?): ActivityRead {
    val range = optimalStrainRange(recovery) ?: return ActivityRead.NoGoal
    val done = effort ?: 0.0
    if (recoveryRead(recovery) == RecoveryRead.LOW) return ActivityRead.RestDay(enough = done >= range.high / 21.0 * 100)
    return ActivityRead.Goal((done / (range.low / 21.0 * 100)).toFloat())
}

/** What the sentence at the top of Today is about. */
internal sealed interface HomeHeadline {
    data class Ready(val line: HomeLine) : HomeHeadline
    data class Learning(val nightsLeft: Int) : HomeHeadline
    /** Last night is in, recovery is not. */
    data object RecoveryPending : HomeHeadline
    data object Syncing : HomeHeadline
    data object StrapAway : HomeHeadline
    data object NothingYet : HomeHeadline
}

internal enum class HomeLine {
    FIT_DONE,
    FIT_SHORT_LOW, FIT_LOW, FIT_STEADY, FIT_SHORT_HIGH, FIT_HIGH,
    SLEEP_SHORT, SLEEP_SHORT_HIGH, SLEEP_CLOSE, SLEEP_MET, SLEEP_MET_LOW,
    SHORT_LOW, SHORT_STEADY, SHORT_HIGH, LOW, STEADY, HIGH,
    ONLY_LOW, ONLY_STEADY, ONLY_HIGH,
}

/** Being run down comes first, then whatever the person said they care about. */
internal fun homeLine(
    goals: List<HomeGoal>,
    sleep: SleepRead?,
    recovery: RecoveryRead,
    activity: ActivityRead,
): HomeLine {
    val short = sleep == SleepRead.SHORT
    val fit = HomeGoal.FITNESS in goals
    if (fit && (activity as? ActivityRead.Goal)?.met == true) return HomeLine.FIT_DONE
    if (fit && recovery == RecoveryRead.LOW) return if (short) HomeLine.FIT_SHORT_LOW else HomeLine.FIT_LOW
    if (HomeGoal.SLEEP in goals && sleep != null) return when {
        short -> if (recovery == RecoveryRead.HIGH) HomeLine.SLEEP_SHORT_HIGH else HomeLine.SLEEP_SHORT
        recovery == RecoveryRead.LOW -> HomeLine.SLEEP_MET_LOW
        sleep == SleepRead.CLOSE -> HomeLine.SLEEP_CLOSE
        else -> HomeLine.SLEEP_MET
    }
    if (fit) return when {
        recovery == RecoveryRead.STEADY -> HomeLine.FIT_STEADY
        short -> HomeLine.FIT_SHORT_HIGH
        else -> HomeLine.FIT_HIGH
    }
    return when (recovery) {
        RecoveryRead.LOW -> if (sleep == null) HomeLine.ONLY_LOW else if (short) HomeLine.SHORT_LOW else HomeLine.LOW
        RecoveryRead.STEADY -> if (sleep == null) HomeLine.ONLY_STEADY else if (short) HomeLine.SHORT_STEADY else HomeLine.STEADY
        RecoveryRead.HIGH -> if (sleep == null) HomeLine.ONLY_HIGH else if (short) HomeLine.SHORT_HIGH else HomeLine.HIGH
    }
}

internal fun homeHeadline(
    line: HomeLine?,
    hasSleep: Boolean,
    nightsLeft: Int?,
    syncing: Boolean,
    connected: Boolean,
): HomeHeadline = when {
    line != null -> HomeHeadline.Ready(line)
    syncing -> HomeHeadline.Syncing
    nightsLeft != null -> HomeHeadline.Learning(nightsLeft)
    hasSleep -> HomeHeadline.RecoveryPending
    !connected -> HomeHeadline.StrapAway
    else -> HomeHeadline.NothingYet
}

/**
 * [row] only if it really is today's. The view model can hand over yesterday's finished row while today
 * has no score, which suits a dated dashboard but would read as "last night" here. Both keys are accepted
 * because the logical day rolls over at 04:00 and the calendar day at midnight.
 */
internal fun todaysRow(row: DailyMetric?, logicalDay: String, calendarDay: String): DailyMetric? =
    row?.takeIf { it.day == logicalDay || it.day == calendarDay }

/** What moved recovery, biggest first. Ones that barely moved it are left out. */
internal fun topReasons(drivers: List<ChargeDriver>): List<ChargeDriver> = drivers
    .filter { it.deltaPoints != 0 }
    // An imported night can hold a wrist temperature here instead of a change from normal.
    .filterNot { it.label == ChargeDriverLabel.SKIN_TEMPERATURE && VitalBands.isAbsoluteSkinTemp(it.value) }
    .sortedByDescending { abs(it.deltaPoints) }
    .take(4)

internal data class Bedtime(val asleepBy: LocalTime, val wake: LocalTime)

/**
 * When to be asleep tonight to hit [goalMin] by the usual wake time. The usual time is the middle one of
 * the last week, so a single lie-in does not move it. Null until there are three mornings to go on.
 */
internal fun bedtimeTonight(wakeTimes: List<Long>, goalMin: Double, zone: ZoneId): Bedtime? {
    val recent = wakeTimes.takeLast(7)
    if (recent.size < 3) return null
    val minutes = recent.map { Instant.ofEpochSecond(it).atZone(zone).toLocalTime().toSecondOfDay() / 60 }.sorted()
    val wake = LocalTime.MIDNIGHT.plusMinutes((minutes[minutes.size / 2] / 5 * 5).toLong())
    val goal = (goalMin / 5).roundToInt() * 5L
    return Bedtime(wake.minusMinutes(goal), wake)
}

/** "7h", not "7h 0m". */
internal fun homeDuration(minutes: Double): String = durationText(minutes).removeSuffix(" 0m")

/** One day of the week picture. Null means there is nothing to draw. A [rest] day has no activity goal. */
internal data class WeekDay(
    val date: LocalDate,
    val sleepMin: Double?,
    val sleep: Float?,
    val recovery: Float?,
    val activity: Float?,
    val rest: Boolean,
) {
    fun level(band: HomeBand): Float? = when (band) {
        HomeBand.SLEEP -> sleep
        HomeBand.RECOVERY -> recovery
        HomeBand.ACTIVITY -> activity
    }

    fun text(band: HomeBand): String? = if (band == HomeBand.SLEEP) sleepMin?.let { barDuration(it) } else level(band)?.let { percent(it) }
}

/** The seven days up to [today]. [todayEffort] is the live figure, which today's saved row can lag behind. */
internal fun weekGlance(days: List<DailyMetric>, today: LocalDate, sleepGoal: Double, todayEffort: Double?): List<WeekDay> {
    val byDay = days.associateBy { it.day }
    return (6L downTo 0L).map { ago ->
        val date = today.minusDays(ago)
        val row = byDay[date.toString()]
        val effort = if (ago == 0L) todayEffort else row?.strain
        val read = effort?.let { activityRead(it, row?.recovery) }
        WeekDay(
            date = date,
            sleepMin = row?.totalSleepMin,
            sleep = row?.totalSleepMin?.let { (it / sleepGoal).toFloat() },
            recovery = row?.recovery?.let { (it / 100).toFloat() },
            activity = (read as? ActivityRead.Goal)?.progress,
            rest = read is ActivityRead.RestDay,
        )
    }
}

/** Each day's activity as a percentage of its own goal. Rest days have no goal, so they are left out. */
internal fun activityPoints(days: List<DailyMetric>, today: String, todayEffort: Double?): List<ChartPoint> =
    days.mapNotNull { row ->
        val effort = (if (row.day == today) todayEffort else row.strain) ?: return@mapNotNull null
        (activityRead(effort, row.recovery) as? ActivityRead.Goal)?.let { ChartPoint(row.day, (it.progress * 100).toDouble()) }
    }

/** How much of a gauge's length sits either side of the normal stretch. */
internal const val GAUGE_NORMAL_FROM = 0.25f

/** Where [value] goes on a gauge whose middle half is [normal]. Never off the end, however unusual it is. */
internal fun gaugePosition(value: Double, normal: ClosedFloatingPointRange<Double>): Float {
    val width = (normal.endInclusive - normal.start).takeIf { it > 0 } ?: 1.0
    val share = ((value - normal.start) / width).toFloat()
    return (GAUGE_NORMAL_FROM + share * (1 - 2 * GAUGE_NORMAL_FROM)).coerceIn(0f, 1f)
}

/** The stages of a night, in the order they are drawn from the top. */
internal enum class Stage { AWAKE, DREAM, LIGHT, DEEP }

/** A stretch of the night as fractions of its width. Anything not covered by a piece was not recorded. */
internal data class NightPiece(val from: Float, val to: Float, val stage: Stage)

internal data class Night(val startTs: Long, val endTs: Long, val pieces: List<NightPiece>)

/** One night from the same blocks and the same bed and wake times as the older Sleep page. */
internal fun nightFrom(blocks: List<SleepSession>): Night? {
    val (start, end) = mainSleepSpan(blocks, null) ?: return null
    val span = (end - start).toFloat()
    if (span <= 0f) return null
    val pieces = mainSleepGroup(blocks, null).flatMap { block ->
        blockStages(block).mapNotNull { (from, to, name) ->
            val a = ((from - start) / span).coerceIn(0f, 1f)
            val b = ((to - start) / span).coerceIn(0f, 1f)
            val stage = when (name) {
                "wake", "awake" -> Stage.AWAKE
                "rem" -> Stage.DREAM
                "deep", "sws" -> Stage.DEEP
                else -> Stage.LIGHT
            }
            if (b <= a) null else NightPiece(a, b, stage)
        }
    }
    return Night(start, end, joinTouching(pieces))
}

/** Stage runs in unix seconds. Empty when the night was only recorded as a total. */
private fun blockStages(block: SleepSession): List<Triple<Long, Long, String>> =
    AnalyticsEngine.decodeStages(block.stagesJSON)
        .filter { it.end > block.effectiveStartTs }
        .map { Triple(maxOf(it.start, block.effectiveStartTs), it.end, it.stage) }
        .ifEmpty { orderedMinutes(block).orEmpty() }

/**
 * The `[{stage, min}]` shape: runs in order with lengths but no clock times. Stretched to fill the block,
 * because minutes that do not add up exactly are rounding, not time the strap failed to record.
 */
private fun orderedMinutes(block: SleepSession): List<Triple<Long, Long, String>>? = runCatching {
    val json = JSONArray(block.stagesJSON ?: return null)
    val runs = (0 until json.length()).map { json.getJSONObject(it) }.map { it.getString("stage") to it.getDouble("min") }
    val total = runs.sumOf { it.second }
    if (total <= 0) return null
    var done = 0.0
    fun clock(minutes: Double) = block.effectiveStartTs + ((block.endTs - block.effectiveStartTs) * minutes / total).toLong()
    runs.map { (stage, minutes) -> Triple(clock(done), clock(done + minutes), stage).also { done += minutes } }
}.getOrNull()

private fun joinTouching(pieces: List<NightPiece>): List<NightPiece> {
    val out = ArrayList<NightPiece>()
    for (piece in pieces.sortedBy { it.from }) {
        val last = out.lastOrNull()
        if (last != null && last.stage == piece.stage && piece.from - last.to < 0.002f) {
            out[out.lastIndex] = last.copy(to = maxOf(last.to, piece.to))
        } else {
            out += piece
        }
    }
    return out
}

/** How rough the night was, 0 to 1, from the share of time in bed spent asleep. Only shapes the picture. */
internal fun roughness(efficiency: Double?): Float {
    val share = efficiency?.let { if (it > 1.5) it / 100 else it } ?: return 0.35f
    return ((0.96 - share) / 0.2).coerceIn(0.1, 1.0).toFloat()
}

internal enum class Verdict { BETTER, NORMAL, WORSE, UNUSUAL, LEARNING, NO_DATA }

internal enum class BodyStat(val vitalKey: String) {
    RESTING_HEART("rhr"),
    HEART_VARIABILITY("hrv"),
    BREATHING("resp"),
    BLOOD_OXYGEN("spo2"),
    SKIN_TEMP("skin"),
}

/**
 * Above or below normal means nothing without saying which way is good. Only resting heart rate and heart
 * rate variability have a good direction. For the rest any big change is just "unusual".
 */
internal fun verdict(stat: BodyStat, banding: VitalBands.Result, value: Double?, earlier: List<Double>): Verdict {
    if (value == null || banding.band == VitalBands.Band.NO_DATA) return Verdict.NO_DATA
    // Blood oxygen has one healthy range for everybody. The others wait until we know this person's normal.
    if (stat != BodyStat.BLOOD_OXYGEN && banding.basis != VitalBands.Basis.PERSONAL) return Verdict.LEARNING
    if (banding.band == VitalBands.Band.IN_RANGE) return Verdict.NORMAL
    if (earlier.isEmpty()) return Verdict.UNUSUAL
    val higher = value > earlier.average()
    return when (stat) {
        BodyStat.RESTING_HEART -> if (higher) Verdict.WORSE else Verdict.BETTER
        BodyStat.HEART_VARIABILITY -> if (higher) Verdict.BETTER else Verdict.WORSE
        else -> Verdict.UNUSUAL
    }
}

internal fun verdict(stat: BodyStat, vital: Vital): Verdict {
    val value = vital.value
    val normal = vital.banding.range
    // A resting heart of 49.6 is written as 50, so next to "normal is 50 to 61" it can't be called unusual.
    val onEdge = value != null && normal != null && vital.format(value).let { it == vital.format(normal.start) || it == vital.format(normal.endInclusive) }
    val verdict = verdict(stat, vital.banding, value, vital.sparkline.dropLast(1))
    return if (onEdge && verdict in setOf(Verdict.BETTER, Verdict.WORSE, Verdict.UNUSUAL)) Verdict.NORMAL else verdict
}

internal fun looksOff(verdicts: Collection<Verdict>): Int = verdicts.count { it == Verdict.WORSE || it == Verdict.UNUSUAL }

/** The fitness numbers on Body. [key] is the page each one opens. */
internal enum class FitnessStat(val key: String, @StringRes val titleRes: Int) {
    VO2_MAX("vo2max_est", R.string.fitness_vo2),
    FITNESS_AGE("fitness_age", R.string.fitness_age),
    STEPS("steps_est", R.string.fitness_steps),
    CALORIES("active_kcal", R.string.fitness_calories),
}

/** Steps and calories only count if they are today's. The other two are worked out once a week. */
internal fun currentReading(stat: FitnessStat, readings: List<VitalReading>, today: LocalDate): VitalReading? {
    val oldest = when (stat) {
        FitnessStat.STEPS, FitnessStat.CALORIES -> today
        else -> today.minusDays(14)
    }.toString()
    return readings.lastOrNull()?.takeIf { it.day >= oldest }
}

/** Years older than [age], negative for younger. The estimate is only good to about 5 years, so less than that is 0. */
internal fun fitnessAgeGap(fitnessAge: Double, age: Int): Int =
    (fitnessAge - age).roundToInt().let { if (abs(it) < 5) 0 else it }

/** True for a real count from the strap or the phone, false when the number was worked out from movement. */
internal fun stepsAreCounted(reading: VitalReading, days: List<DailyMetric>): Boolean =
    reading.source == "apple-health" || reading.source == "health-connect" ||
        days.lastOrNull { it.day == reading.day }?.steps != null

/** The day's heart rate as unbroken stretches of (seconds, bpm). A gap in the data stays a gap. */
internal fun heartRuns(points: List<Pair<Long, Double>>, stepSec: Long): List<List<Pair<Long, Double>>> {
    val runs = ArrayList<MutableList<Pair<Long, Double>>>()
    for (point in points) {
        val last = runs.lastOrNull()?.lastOrNull()
        if (last != null && point.first - last.first <= stepSec * 2) runs.last() += point else runs += mutableListOf(point)
    }
    return runs
}

/** How long ago the last sync was, in the largest whole unit. */
internal sealed interface SyncAge {
    data object JustNow : SyncAge
    data class Minutes(val n: Int) : SyncAge
    data class Hours(val n: Int) : SyncAge
    data class Days(val n: Int) : SyncAge
}

internal fun syncAge(lastSyncSec: Long, nowSec: Long): SyncAge {
    val minutes = (nowSec - lastSyncSec).coerceAtLeast(0) / 60
    return when {
        minutes < 1 -> SyncAge.JustNow
        minutes < 60 -> SyncAge.Minutes(minutes.toInt())
        minutes < 48 * 60 -> SyncAge.Hours((minutes / 60).toInt())
        else -> SyncAge.Days((minutes / (24 * 60)).toInt())
    }
}
