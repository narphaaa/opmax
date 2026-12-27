package com.opmax.ui

import com.opmax.data.WorkoutRow
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HistoryLogicTest {

    // A Wednesday
    private val today = LocalDate.of(2026, 12, 23)
    private fun at(ago: Long, value: Double) = ChartPoint(today.minusDays(ago).toString(), value)

    // What each bar covers

    @Test fun thereAreNeverMoreThanSevenBarsAndTheLastOneEndsToday() {
        var day = LocalDate.of(2026, 1, 1)
        repeat(800) {
            for (span in Span.entries) {
                val slots = slots(span, day)
                assertTrue("$span", slots.size in 3..7)
                assertEquals("$span", day, slots.last().to)
                slots.forEach { assertTrue("$span $day", it.from <= it.to) }
                slots.zipWithNext { a, b -> assertEquals("no day missed or counted twice", a.to.plusDays(1), b.from) }
            }
            assertTrue(slots(Span.MONTH, day).all { it.from.dayOfWeek == DayOfWeek.MONDAY })
            assertTrue(slots(Span.QUARTER, day).all { it.from.dayOfMonth == 1 })
            day = day.plusDays(1)
        }
    }

    @Test fun aMonthIsFourWeeksAndThreeMonthsAreCalendarMonths() {
        assertEquals(listOf("2026-11-30", "2026-12-07", "2026-12-14", "2026-12-21"), slots(Span.MONTH, today).map { it.from.toString() })
        assertEquals(listOf(10, 11, 12), slots(Span.QUARTER, today).map { it.from.monthValue })
    }

    @Test fun theNewDayStartsWhenSomethingIsRecordedForIt() {
        val evening = today.minusDays(1)
        assertEquals("01:00 with nothing new yet", evening, chartDay(listOf(evening.toString()), evening, today))
        assertEquals("up at 03:30 with a night in", today, chartDay(listOf(evening.toString(), today.toString()), evening, today))
    }

    // Averages

    @Test fun aMissingDayIsNotAZero() {
        val sums = averages(listOf(at(0, 400.0), at(2, 500.0)), Span.WEEK, today)
        assertEquals(450.0, sums.overall!!, 0.001)
        assertEquals(listOf(null, null, null, null, 500.0, null, 400.0), sums.bars)
    }

    @Test fun theAverageIsOfDaysNotOfBars() {
        // Three days this week so far and seven last week. Averaging the two bars would give 200.
        val points = (0L..2L).map { at(it, 300.0) } + (3L..9L).map { at(it, 100.0) }
        val sums = averages(points, Span.MONTH, today)
        assertEquals(listOf(null, null, 100.0, 300.0), sums.bars)
        assertEquals(160.0, sums.overall!!, 0.001)
    }

    @Test fun nothingRecordedIsNothingNotZero() {
        for (span in Span.entries) {
            val sums = averages(emptyList(), span, today)
            assertNull(sums.overall)
            assertTrue(sums.bars.all { it == null })
        }
    }

    @Test fun olderDaysAreLeftOut() {
        assertNull(averages(listOf(at(7, 50.0)), Span.WEEK, today).overall)
        assertNotNull(averages(listOf(at(6, 50.0)), Span.WEEK, today).overall)
    }

    // What the bars are measured against

    @Test fun usualWaitsForTwoWeeksAndForgetsAfterThreeMonths() {
        assertNull(usual((0L..12L).map { at(it, 50.0) }, today))
        assertEquals(50.0, usual((0L..13L).map { at(it, 50.0) }, today)!!, 0.001)
        val changed = (0L..89L).map { at(it, 60.0) } + (90L..200L).map { at(it, 10.0) }
        assertEquals(60.0, usual(changed, today)!!, 0.001)
    }

    @Test fun theGapMatchesTheTwoNumbersOnScreen() {
        // Shown as 44% and 47%, so the words have to say 3 even though the real gap rounds to 4.
        assertEquals(-3.0, gap(43.6, 47.4), 0.0)
        assertEquals(0.0, gap(46.6, 47.4), 0.0)
        assertEquals(0.3, gap(14.32, 13.98, decimals = 1), 0.0001)
    }

    @Test fun aMonthIsComparedWithTheFourWeeksBefore() {
        val start = slots(Span.MONTH, today).first().from
        fun on(day: LocalDate, value: Double) = ChartPoint(day.toString(), value)
        val now = (0L..20L).map { on(start.plusDays(it), 71.0) }
        val before = (1L..28L).map { on(start.minusDays(it), 68.0) }
        val longAgo = (29L..60L).map { on(start.minusDays(it), 5.0) }
        assertEquals(Moved(68.0, 71.0), moved(now + before + longAgo, Span.MONTH, today))
        assertEquals(3.0, moved(now + before, Span.MONTH, today)!!.gap, 0.0)
        assertNull("six days are too few to compare with", moved(now + before.take(6), Span.MONTH, today))
        assertNull(moved(now + before, Span.WEEK, today))
    }

    @Test fun threeMonthsCompareTheLastWithTheFirst() {
        val october = (1..31).map { ChartPoint(LocalDate.of(2026, 10, it).toString(), 40.0) }
        val november = (1..30).map { ChartPoint(LocalDate.of(2026, 11, it).toString(), 90.0) }
        val december = (1..23).map { ChartPoint(LocalDate.of(2026, 12, it).toString(), 50.0) }
        assertEquals(Moved(40.0, 50.0), moved(october + november + december, Span.QUARTER, today))
        assertNull("no October", moved(november + december, Span.QUARTER, today))
    }

    @Test fun anUnfinishedTodayDoesNotDragTheAverageDown() {
        val steps = listOf(at(1, 9000.0), at(0, 200.0))
        assertEquals(listOf(9000.0), finishedDays(steps, today).map { it.value })
        assertEquals("the first day ever still shows", listOf(200.0), finishedDays(steps.takeLast(1), today).map { it.value })

        val quiet = listOf(at(1, 80.0), at(0, 10.0))
        assertEquals(listOf(80.0), settledActivity(quiet, today).map { it.value })
        val met = listOf(at(1, 80.0), at(0, 110.0))
        assertEquals("a goal that is already met counts", 2, settledActivity(met, today).size)
    }

    @Test fun goalDaysOnlyCountDaysThatHadAGoal() {
        val points = listOf(at(9, 150.0), at(5, 99.4), at(4, 100.0), at(2, 130.0))
        assertEquals(2 to 3, goalDays(points, Span.WEEK, today))
    }

    // Labels

    @Test fun numbersFitUnderABar() {
        assertEquals("36m", barDuration(36.2))
        assertEquals("6h\u00A005", barDuration(365.0))
        assertEquals("1h\u00A000", barDuration(59.7))
        assertEquals("8,412", barCount(8412.0, Locale.UK))
        assertEquals("12.4k", barCount(12412.0, Locale.UK))
        assertEquals("10.0k", barCount(9999.8, Locale.UK))
    }

    @Test fun aPushSaysWhichWayItWent() {
        assertEquals("+6%", signedPercent(6))
        assertEquals("\u22124%", signedPercent(-4))
        assertEquals("0%", signedPercent(0))
    }

    // Workouts

    private val zone = ZoneId.of("Europe/London")
    private fun workout(ago: Long, minutes: Long, hour: Int = 18, timed: Boolean = true): WorkoutRow {
        val start = today.minusDays(ago).atTime(LocalTime.of(hour, 0)).atZone(zone).toEpochSecond()
        return WorkoutRow(
            deviceId = "x", startTs = start, endTs = start + minutes * 60, sport = "Running", source = "x",
            durationS = if (timed) minutes * 60.0 else null,
        )
    }

    @Test fun workoutTimeIsAddedUpByDay() {
        val week = workoutWeek(listOf(workout(0, 49), workout(5, 52), workout(5, 8, hour = 7), workout(7, 60), workout(13, 30), workout(14, 500)), today, zone)
        assertEquals(7, week.days.size)
        assertEquals(today, week.days.last().first)
        assertEquals(listOf(0.0, 60.0, 0.0, 0.0, 0.0, 0.0, 49.0), week.days.map { it.second })
        assertEquals(109.0, week.total, 0.001)
        assertEquals(90.0, week.before, 0.001)
    }

    @Test fun aWorkoutWithNoStoredLengthUsesItsTimes() {
        assertEquals(40.0, workout(0, 40, timed = false).minutes, 0.001)
        assertEquals("21m 50s is 21m on its own page too", 21.0, workout(0, 1).copy(durationS = 1310.0).minutes, 0.001)
    }

    @Test fun aWorkoutIsInTheDayItStartedForThisPerson() {
        val lateNight = workout(1, 45, hour = 23)
        assertEquals(45.0, workoutWeek(listOf(lateNight), today, zone).days[5].second, 0.001)
        assertEquals("already tomorrow in Tokyo", 45.0, workoutWeek(listOf(lateNight), today, ZoneId.of("Asia/Tokyo")).days[6].second, 0.001)
    }

    @Test fun effortUsesTheSameEdgesAsTheAdvice() {
        assertNull(effortWord(null))
        val medium = optimalStrainRange(50.0)!!
        assertEquals(EffortWord.EASY, effortWord((medium.low - 0.1) / 21 * 100))
        assertEquals(EffortWord.MEDIUM, effortWord((medium.low + 0.1) / 21 * 100))
        assertEquals(EffortWord.MEDIUM, effortWord((medium.high - 0.1) / 21 * 100))
        assertEquals(EffortWord.HARD, effortWord((medium.high + 0.1) / 21 * 100))
        assertEquals("a hard day's target is a hard workout", optimalStrainRange(90.0)!!.low, medium.high)
    }
}
