package com.opmax.ui

import com.opmax.data.DailyMetric
import com.opmax.data.JournalEntry
import com.opmax.data.WorkoutRow
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LearnLogicTest {

    private val today = LocalDate.of(2026, 12, 23) // a Wednesday
    private val zone = ZoneId.of("UTC")
    private val goal = 450.0

    private fun row(ago: Int, recovery: Double? = 50.0, sleep: Double? = 420.0, strain: Double? = 30.0, hrv: Double? = 60.0, rhr: Int? = 55) =
        DailyMetric(
            deviceId = "x", day = today.minusDays(ago.toLong()).toString(), totalSleepMin = sleep,
            recovery = recovery, strain = strain, avgHrv = hrv, restingHr = rhr,
        )

    private fun history(n: Int, edit: (Int) -> DailyMetric = { row(it) }) = (n - 1 downTo 0).map(edit)

    // The diary

    @Test
    fun everyQuestionAskedGetsAnAnswer() {
        val saved = diaryAnswers(listOf("a", "b", "c"), setOf("b"), "2026-12-23")
        assertEquals(listOf(false, true, false), saved.map { it.answeredYes })
        assertTrue(saved.all { it.deviceId == JOURNAL_DEVICE_ID && it.day == "2026-12-23" })
    }

    @Test
    fun shortNamesUseTheSameQuestionsAsTheOldJournal() {
        assertEquals(STARTER_JOURNAL_QUESTIONS.toSet(), DiaryTag.entries.map { it.question }.toSet())
    }

    @Test
    fun differentWordingsOfTheSameQuestionCountTogether() {
        val causes = diaryCauses(
            listOf(
                JournalEntry("my-whoop", "2026-12-01", "any alcohol? ", true),
                JournalEntry(JOURNAL_DEVICE_ID, "2026-12-02", DiaryTag.ALCOHOL.question, false),
                JournalEntry(JOURNAL_DEVICE_ID, "2026-12-02", "Cold shower", true),
            ),
        )
        val alcohol = causes.first { it.key == DiaryTag.ALCOHOL.question }
        assertEquals(setOf("2026-12-01"), alcohol.with)
        assertEquals(setOf("2026-12-02"), alcohol.without)
        assertEquals(setOf("2026-12-02"), causes.first { it.key == "Cold shower" }.with)
    }

    // What helps you

    private fun cause(with: IntRange, without: IntRange) = Cause(
        "x", with.map { row(it).day }.toSet(), without.map { row(it).day }.toSet(),
    )

    private fun recovery(value: (Int) -> Double) = (0..60).associate { row(it).day to value(it) }

    @Test
    fun aClearDifferenceIsNamed() {
        val low = learn(listOf(cause(0..7, 8..30)), recovery { if (it <= 7) 40.0 + it % 3 else 60.0 + it % 3 }).single()
        assertEquals(Effect.HURTS, low.effect)
        assertEquals(-20.0, low.gap, 1.0)
        val high = learn(listOf(cause(0..7, 8..30)), recovery { if (it <= 7) 60.0 + it % 3 else 40.0 + it % 3 }).single()
        assertEquals(Effect.HELPS, high.effect)
    }

    @Test
    fun aFewNightsAreNotEnoughHoweverBigTheDifference() {
        val learned = learn(listOf(cause(0..3, 8..30)), recovery { if (it <= 3) 10.0 else 90.0 }).single()
        assertEquals(Effect.LEARNING, learned.effect)
        // Four with it, and the five without it that are all it needs.
        assertEquals(9, learned.nights)
    }

    @Test
    fun aGapThatCouldBeLuckIsNotCalledAnythingElse() {
        // Ten points apart on average, but swinging far more than that from night to night.
        assertEquals(Effect.UNSURE, learn(listOf(cause(0..5, 6..11)), recovery { (if (it <= 5) 55.0 else 45.0) + (if (it % 2 == 0) 30 else -30) }).single().effect)
        // Certain, but only two points.
        assertEquals(Effect.SAME, learn(listOf(cause(0..20, 21..50)), recovery { (if (it <= 20) 52.0 else 50.0) + it % 2 * 0.1 }).single().effect)
    }

    @Test
    fun unansweredDaysAreNotCountedAsNo() {
        val learned = learn(listOf(Cause("x", setOf(row(1).day), emptySet())), recovery { 50.0 }).single()
        assertNull(learned.without)
        assertEquals(1, learned.nights)
        assertTrue(learn(listOf(Cause("x", emptySet(), emptySet())), recovery { 50.0 }).isEmpty())
    }

    @Test
    fun clearAnswersComeFirstAndUnfinishedOnesLast() {
        val base = recovery { if (it in 0..7) 40.0 + it % 2 else 60.0 + it % 2 }
        val order = learn(
            listOf(
                Cause("learning", setOf(row(1).day), setOf(row(20).day)),
                Cause("same", (10..20).map { row(it).day }.toSet(), (21..31).map { row(it).day }.toSet()),
                Cause("hurts", (0..7).map { row(it).day }.toSet(), (10..30).map { row(it).day }.toSet()),
            ),
            base,
        ).map { it.key }
        assertEquals(listOf("hurts", "same", "learning"), order)
    }

    @Test
    fun automaticCausesNeedNothingWrittenDown() {
        val days = listOf(row(3, strain = 80.0), row(2, sleep = 460.0), row(1, sleep = 300.0, strain = null), row(0))
        val beds = mapOf(row(2).day to 660, row(1).day to 780, row(0).day to 670)
        val causes = automaticCauses(days, beds, goal).associateBy { it.key }
        assertEquals(setOf(row(1).day), causes.getValue(CAUSE_LATE_NIGHT).with)
        assertEquals(setOf(row(2).day), causes.getValue(CAUSE_SLEEP_GOAL).with)
        // The day after the hard one, and nothing for the day after one with no effort saved.
        assertEquals(setOf(row(2).day), causes.getValue(CAUSE_HARD_DAY).with)
        assertEquals(setOf(row(1).day), causes.getValue(CAUSE_HARD_DAY).without)
        assertFalse(CAUSE_LATE_NIGHT in automaticCauses(days, emptyMap(), goal).map { it.key })
    }

    @Test
    fun bedtimesEitherSideOfMidnightAreInOrder() {
        assertEquals(690, minutesAfterNoon(LocalTime.of(23, 30)))
        assertEquals(750, minutesAfterNoon(LocalTime.of(0, 30)))
        assertEquals(0, minutesAfterNoon(LocalTime.NOON))
    }

    // Worth knowing

    @Test
    fun roundNumbersOfNightsAreMarkedOnTheDay() {
        assertEquals(Note.Nights(30), worthKnowing(history(30), today, goal, emptyList()))
        assertFalse(worthKnowing(history(31), today, goal, emptyList()) is Note.Nights)
    }

    @Test
    fun aRecordSaysHowLongItHasBeen() {
        val days = history(60) { if (it == 0) row(it, recovery = 80.0) else if (it == 40) row(it, recovery = 90.0) else row(it) }
        assertEquals(Note.Best(NoteStat.RECOVERY, 80.0, 40, ever = false), worthKnowing(days, today, goal, emptyList()))
        val ever = history(60) { if (it == 0) row(it, recovery = 95.0) else row(it) }
        assertEquals(Note.Best(NoteStat.RECOVERY, 95.0, 59, ever = true), worthKnowing(ever, today, goal, emptyList()))
    }

    @Test
    fun aLowRestingHeartIsTheGoodKindOfRecord() {
        assertEquals(NoteStat.RESTING_HEART, (worthKnowing(history(60) { if (it == 0) row(it, rhr = 48) else row(it) }, today, goal, emptyList()) as Note.Best).stat)
        assertFalse(worthKnowing(history(60) { if (it == 0) row(it, rhr = 70) else row(it) }, today, goal, emptyList()) is Note.Best)
    }

    @Test
    fun timeWithTheStrapOffDoesNotMakeARecord() {
        val gap = listOf(row(90, recovery = 90.0)) + history(10).dropLast(1) + row(0, recovery = 60.0)
        assertFalse(worthKnowing(gap, today, goal, emptyList()) is Note.Best)
    }

    @Test
    fun aBigJumpFromYesterdayIsNews() {
        val days = history(20) { if (it == 1) row(it, recovery = 30.0) else row(it, recovery = 60.0 + (if (it == 5) 5 else 0)) }
        assertEquals(Note.Bounce(30, 60), worthKnowing(days, today, goal, emptyList()))
    }

    @Test
    fun nothingIsSaidWithoutTodaysNightOrAnythingTrue() {
        assertNull(worthKnowing(history(20).dropLast(1), today, goal, emptyList()))
        assertNull(worthKnowing(history(20) { row(it, sleep = if (it == 0) null else 420.0) }, today, goal, emptyList()))
        assertNull(worthKnowing(history(20) { row(it, sleep = 300.0) }, today, goal, emptyList()))
    }

    @Test
    fun quietDaysTakeTurns() {
        val learned = listOf(Learned("a", 40.0, 50.0, 9, Effect.HURTS), Learned("b", 60.0, 50.0, 9, Effect.HELPS), Learned("c", 50.0, 50.0, 9, Effect.SAME), Learned("d", 40.0, 50.0, 9, Effect.UNSURE))
        val days = (0..70).map { row(70 - it, sleep = 300.0) }
        val said = (0L..1L).map { ago ->
            val day = today.minusDays(ago)
            worthKnowing(days.filter { it.day <= day.toString() }.let { if (it.size in setOf(50, 100)) it.drop(1) else it }, day, goal, learned)
        }
        assertEquals(2, said.toSet().size)
        assertTrue(said.all { it is Note.Found && it.learned.effect in setOf(Effect.HELPS, Effect.HURTS) })
    }

    @Test
    fun aMonthThatMovedIsWorthSaying() {
        val days = history(56) { row(it, sleep = 300.0, rhr = if (it <= 23) 52 else 57) }
        // Today is no record: the same 52 was there yesterday.
        val note = worthKnowing(days, today, goal, emptyList()) as Note.Moving
        assertEquals(NoteStat.RESTING_HEART, note.stat)
        assertEquals(52.0, note.to, 0.6)
    }

    // Last week

    private val monday = LocalDate.of(2026, 12, 14)

    @Test
    fun lastWeekIsTheFinishedOne() {
        assertEquals(monday, lastMonday(today))
        assertEquals(monday, lastMonday(LocalDate.of(2026, 12, 21)))
        assertEquals(monday.minusWeeks(1), lastMonday(LocalDate.of(2026, 12, 20)))
        assertTrue(recapIsNews(LocalDate.of(2026, 12, 21)))
        assertFalse(recapIsNews(LocalDate.of(2026, 12, 24)))
    }

    private fun week(monday: LocalDate, recovery: Double, sleep: Double, strain: Double = 50.0) = (0L..6L).map {
        DailyMetric(deviceId = "x", day = monday.plusDays(it).toString(), totalSleepMin = sleep, recovery = recovery + it, strain = strain)
    }

    @Test
    fun aWeekIsComparedWithTheOneBefore() {
        val days = week(monday.minusWeeks(1), 40.0, 400.0) + week(monday, 50.0, 425.0) + week(monday.plusWeeks(1), 90.0, 600.0)
        val workouts = listOf(
            WorkoutRow(deviceId = "x", startTs = monday.atTime(18, 0).atZone(zone).toEpochSecond(), endTs = 0, sport = "Running", source = "x", durationS = 1800.0),
            WorkoutRow(deviceId = "x", startTs = monday.minusDays(1).atTime(18, 0).atZone(zone).toEpochSecond(), endTs = 0, sport = "Running", source = "x", durationS = 3600.0),
        )
        val recap = recap(days, workouts, monday, goal, zone)!!
        assertEquals(425.0, recap.sleep, 0.01)
        assertEquals(400.0, recap.sleepBefore!!, 0.01)
        assertEquals(53.0, recap.recovery!!, 0.01)
        assertEquals(30.0, recap.workoutMin, 0.01)
        assertEquals(60.0, recap.workoutBefore, 0.01)
        assertEquals(LocalDate.of(2026, 12, 20) to 56.0, recap.bestDay)
        assertEquals(WeekMood.STRONG, recap.mood)
        assertEquals(NextStep.SleepMore(25), recap.next)
    }

    @Test
    fun aWeekWithTheStrapMostlyOffHasNoRecap() {
        assertNull(recap(week(monday, 50.0, 420.0).take(3), emptyList(), monday, goal, zone))
        val recap = recap(week(monday.minusWeeks(1), 50.0, 420.0).take(3) + week(monday, 50.0, 420.0), emptyList(), monday, goal, zone)!!
        assertNull(recap.sleepBefore)
    }

    @Test
    fun aWeekIsOnlyTheBestWithSomethingToBeat() {
        val three = (1L..3L).flatMap { week(monday.minusWeeks(it), 40.0 + it, 460.0) }
        assertEquals(WeekMood.BEST, recap(three + week(monday, 45.0, 460.0), emptyList(), monday, goal, zone)!!.mood)
        assertEquals(WeekMood.TOUGH, recap(three + week(monday, 30.0, 460.0), emptyList(), monday, goal, zone)!!.mood)
        assertEquals(WeekMood.STEADY, recap(week(monday, 45.0, 460.0), emptyList(), monday, goal, zone)!!.mood)
    }

    @Test
    fun goodWeeksCountBackUntilOneWasnt() {
        val days = week(monday.minusWeeks(3), 50.0, 460.0) + week(monday.minusWeeks(2), 50.0, 300.0) + week(monday.minusWeeks(1), 50.0, 430.0) + week(monday, 50.0, 460.0)
        assertEquals(2, recap(days, emptyList(), monday, goal, zone)!!.goodWeeks)
        assertEquals(0, recap(week(monday, 50.0, 300.0), emptyList(), monday, goal, zone)!!.goodWeeks)
    }

    @Test
    fun theNextStepIsOneSmallThing() {
        assertEquals(NextStep.SleepMore(30), recap(week(monday, 50.0, 300.0), emptyList(), monday, goal, zone)!!.next)
        assertEquals(NextStep.MoveMore, recap(week(monday, 50.0, 460.0, strain = 10.0), emptyList(), monday, goal, zone)!!.next)
        assertEquals(NextStep.KeepGoing, recap(week(monday, 50.0, 460.0, strain = 70.0), emptyList(), monday, goal, zone)!!.next)
        // Nobody is told to do more after a rough week.
        val rough = (1L..3L).flatMap { week(monday.minusWeeks(it), 60.0, 460.0) } + week(monday, 40.0, 460.0, strain = 10.0)
        assertEquals(NextStep.KeepGoing, recap(rough, emptyList(), monday, goal, zone)!!.next)
    }

    // Evening

    @Test
    fun todayTurnsToTonight() {
        val bed = Bedtime(LocalTime.of(23, 15), LocalTime.of(6, 45))
        assertEquals(PartOfDay.DAY, partOfDay(LocalTime.of(19, 14), bed, woke = true))
        assertEquals(PartOfDay.EVENING, partOfDay(LocalTime.of(19, 15), bed, woke = true))
        assertEquals(PartOfDay.EVENING, partOfDay(LocalTime.of(23, 14), bed, woke = true))
        assertEquals(PartOfDay.BEDTIME, partOfDay(LocalTime.of(23, 15), bed, woke = true))
        assertEquals(PartOfDay.BEDTIME, partOfDay(LocalTime.of(2, 0), bed, woke = false))
        assertEquals(PartOfDay.DAY, partOfDay(LocalTime.of(7, 0), bed, woke = false))
    }

    @Test
    fun wakingInTheNightStartsTheDay() {
        val bed = Bedtime(LocalTime.of(0, 30), LocalTime.of(8, 0))
        assertEquals(PartOfDay.BEDTIME, partOfDay(LocalTime.of(4, 30), bed, woke = false))
        assertEquals(PartOfDay.DAY, partOfDay(LocalTime.of(4, 30), bed, woke = true))
        assertEquals(PartOfDay.EVENING, partOfDay(LocalTime.of(21, 0), bed, woke = true))
        assertEquals(PartOfDay.DAY, partOfDay(LocalTime.of(21, 0), null, woke = true))
    }
}
