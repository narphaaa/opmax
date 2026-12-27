package com.opmax.ui

import com.opmax.analytics.ChargeDriver
import com.opmax.analytics.ChargeDriverLabel
import com.opmax.analytics.ChargeDriverUnit
import com.opmax.analytics.ChargeDriverVerdict
import com.opmax.analytics.VitalBands
import com.opmax.ble.LiveState
import com.opmax.data.DailyMetric
import com.opmax.data.SleepSession
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SimpleHomeLogicTest {

    private fun row(day: String, steps: Int? = null) =
        DailyMetric(deviceId = "my-whoop", day = day, recovery = 80.0, steps = steps)

    // Goals

    @Test fun goalsSurviveBeingSavedAndIgnoreJunk() {
        val goals = listOf(HomeGoal.FITNESS, HomeGoal.CALM)
        assertEquals(goals, HomeGoal.decode(HomeGoal.encode(goals)))
        assertEquals(listOf(HomeGoal.SLEEP), HomeGoal.decode("nonsense,sleep"))
        assertEquals(emptyList<HomeGoal>(), HomeGoal.decode(null))
    }

    @Test fun aThirdGoalReplacesTheOldest() {
        val two = listOf(HomeGoal.SLEEP, HomeGoal.FITNESS)
        assertEquals(listOf(HomeGoal.FITNESS, HomeGoal.CALM), toggleGoal(two, HomeGoal.CALM))
        assertEquals(listOf(HomeGoal.FITNESS), toggleGoal(two, HomeGoal.SLEEP))
    }

    @Test fun theGoalDecidesWhichBandComesFirst() {
        assertEquals(HomeBand.SLEEP, homeBands(listOf(HomeGoal.SLEEP)).first())
        assertEquals(HomeBand.ACTIVITY, homeBands(listOf(HomeGoal.FITNESS)).first())
        for (goals in HomeGoal.entries.map { listOf(it) } + listOf(emptyList())) {
            val bands = homeBands(goals)
            assertEquals("no band twice for $goals", bands.distinct(), bands)
            assertTrue("$goals", HomeBand.RECOVERY in bands && HomeBand.SLEEP in bands)
        }
    }

    // Reading the numbers

    @Test fun anEarlierDaysRowIsNeverShownAsToday() {
        assertNull(todaysRow(row("2026-12-22"), logicalDay = "2026-12-23", calendarDay = "2026-12-23"))
        assertEquals("2026-12-23", todaysRow(row("2026-12-23"), "2026-12-23", "2026-12-23")?.day)
    }

    @Test fun betweenMidnightAndFourBothDayKeysCount() {
        assertEquals("2026-12-22", todaysRow(row("2026-12-22"), "2026-12-22", "2026-12-23")?.day)
        assertEquals("2026-12-23", todaysRow(row("2026-12-23"), "2026-12-22", "2026-12-23")?.day)
    }

    @Test fun recoveryEdges() {
        assertNull(recoveryRead(null))
        assertEquals(RecoveryRead.LOW, recoveryRead(33.9))
        assertEquals(RecoveryRead.STEADY, recoveryRead(34.0))
        assertEquals(RecoveryRead.STEADY, recoveryRead(66.9))
        assertEquals(RecoveryRead.HIGH, recoveryRead(67.0))
    }

    @Test fun sleepAgainstTheGoal() {
        assertNull(sleepRead(null, 480.0))
        assertEquals(SleepRead.MET, sleepRead(480.0, 480.0))
        assertEquals(SleepRead.CLOSE, sleepRead(450.0, 480.0))
        assertEquals(SleepRead.SHORT, sleepRead(449.0, 480.0))
    }

    @Test fun aRunDownDayIsARestDayNotAnEmptyGoal() {
        assertEquals(ActivityRead.NoGoal, activityRead(50.0, null))
        assertEquals(ActivityRead.RestDay(enough = false), activityRead(null, 20.0))
        assertEquals(ActivityRead.RestDay(enough = true), activityRead(60.0, 20.0))
    }

    @Test fun activityFillsUpToTheGoal() {
        val none = activityRead(null, 80.0) as ActivityRead.Goal
        assertEquals(0, none.percent)
        // 14 out of 21 is where the suggested range starts on a well rested day.
        val half = activityRead(7 / 21.0 * 100, 80.0) as ActivityRead.Goal
        assertEquals(0.5f, half.progress, 0.001f)
        val over = activityRead(90.0, 80.0) as ActivityRead.Goal
        assertTrue(over.met)
        // The same number History and the week show for the day, so never cut off at 100.
        assertEquals(135, over.percent)
    }

    // The sentence at the top

    private val fresh = ActivityRead.Goal(0f)

    @Test fun beingRunDownBeatsTheWorkoutPlan() {
        assertEquals(
            HomeLine.FIT_LOW,
            homeLine(listOf(HomeGoal.FITNESS), SleepRead.MET, RecoveryRead.LOW, ActivityRead.RestDay(false)),
        )
        assertEquals(
            HomeLine.SLEEP_MET_LOW,
            homeLine(listOf(HomeGoal.SLEEP), SleepRead.MET, RecoveryRead.LOW, ActivityRead.RestDay(false)),
        )
    }

    @Test fun theSentenceFollowsTheGoal() {
        fun line(goal: HomeGoal) = homeLine(listOf(goal), SleepRead.SHORT, RecoveryRead.HIGH, fresh)
        assertEquals(HomeLine.SLEEP_SHORT_HIGH, line(HomeGoal.SLEEP))
        assertEquals(HomeLine.FIT_SHORT_HIGH, line(HomeGoal.FITNESS))
        assertEquals(HomeLine.SHORT_HIGH, line(HomeGoal.WATCH))
    }

    @Test fun theSentenceNeverMentionsSleepItDoesNotHave() {
        for (recovery in RecoveryRead.entries) {
            val line = homeLine(emptyList(), null, recovery, fresh)
            assertTrue("$line", line.name.startsWith("ONLY_"))
        }
    }

    @Test fun aFinishedActivityGoalIsCelebrated() {
        assertEquals(
            HomeLine.FIT_DONE,
            homeLine(listOf(HomeGoal.FITNESS), SleepRead.MET, RecoveryRead.HIGH, ActivityRead.Goal(1.2f)),
        )
    }

    @Test fun whyThereIsNoScoreYet() {
        fun state(line: HomeLine? = null, sleep: Boolean = false, nights: Int? = null, syncing: Boolean = false, on: Boolean = true) =
            homeHeadline(line, sleep, nights, syncing, on)
        assertEquals(HomeHeadline.Ready(HomeLine.HIGH), state(line = HomeLine.HIGH, nights = 2, syncing = true, on = false))
        assertEquals(HomeHeadline.Syncing, state(nights = 2, syncing = true))
        assertEquals(HomeHeadline.Learning(2), state(nights = 2))
        assertEquals(HomeHeadline.RecoveryPending, state(sleep = true))
        assertEquals(HomeHeadline.StrapAway, state(on = false))
        assertEquals(HomeHeadline.NothingYet, state())
    }

    // Why, and tonight

    private fun driver(label: ChargeDriverLabel, points: Int, value: Double = 1.0) =
        ChargeDriver(label, points, value, 1.0, ChargeDriverUnit.entries.first(), ChargeDriverVerdict.entries.first())

    @Test fun reasonsAreBiggestFirstAndSkipOnesThatDidNothing() {
        val reasons = topReasons(
            listOf(
                driver(ChargeDriverLabel.RESPIRATORY_RATE, 1),
                driver(ChargeDriverLabel.SLEEP_QUALITY, 0),
                driver(ChargeDriverLabel.RESTING_HEART_RATE, -9),
                driver(ChargeDriverLabel.HEART_RATE_VARIABILITY, 4),
            ),
        )
        assertEquals(listOf(-9, 4, 1), reasons.map { it.deltaPoints })
    }

    @Test fun aWristTemperatureIsNotReportedAsAChange() {
        assertTrue(topReasons(listOf(driver(ChargeDriverLabel.SKIN_TEMPERATURE, 8, value = 33.5))).isEmpty())
        assertEquals(1, topReasons(listOf(driver(ChargeDriverLabel.SKIN_TEMPERATURE, 8, value = 0.6))).size)
    }

    @Test fun bedtimeUsesTheUsualWakeTimeAndIgnoresOneLieIn() {
        fun at(day: Int, hour: Int, minute: Int) = day * 86_400L + hour * 3600 + minute * 60
        val mornings = listOf(at(1, 7, 0), at(2, 7, 2), at(3, 11, 30))
        assertEquals(Bedtime(LocalTime.of(23, 0), LocalTime.of(7, 0)), bedtimeTonight(mornings, 480.0, ZoneOffset.UTC))
        assertNull(bedtimeTonight(mornings.take(2), 480.0, ZoneOffset.UTC))
    }

    @Test fun wholeHoursDropTheMinutes() {
        assertEquals("7h", homeDuration(420.0))
        assertEquals("6h 30m", homeDuration(390.0))
        assertEquals("0m", homeDuration(0.0))
    }

    // Pictures

    @Test fun theWeekEndsTodayAndLeavesGapsEmpty() {
        val days = listOf(
            DailyMetric(deviceId = "x", day = "2026-12-22", totalSleepMin = 240.0, recovery = 80.0, strain = 7 / 21.0 * 100),
            DailyMetric(deviceId = "x", day = "2026-12-23", totalSleepMin = 480.0, recovery = 20.0, strain = 90.0),
        )
        val week = weekGlance(days, today, 480.0, 10.0)
        assertEquals(7, week.size)
        assertEquals(today, week.last().date)
        assertEquals("8h\u00A000", week.last().text(HomeBand.SLEEP))
        assertTrue("a rest day says so", week.last().rest)
        assertNull("no number is made up for it", week.last().text(HomeBand.ACTIVITY))
        assertEquals("50%", week[5].text(HomeBand.ACTIVITY))
        assertEquals("80%", week[5].text(HomeBand.RECOVERY))
        assertEquals(1f, week.last().sleep!!, 0.001f)
        assertNull("a rest day has no goal to fill", week.last().activity)
        assertEquals(0.5f, week[5].sleep!!, 0.001f)
        assertEquals(0.5f, week[5].activity!!, 0.001f)
        assertNull(week[0].sleep)
        assertNull(week[0].recovery)
    }

    @Test fun todaysActivityBarMatchesTheBandOnToday() {
        val days = listOf(DailyMetric(deviceId = "x", day = "2026-12-23", recovery = 80.0, strain = 1.0))
        val effort = 7 / 21.0 * 100
        val band = activityRead(effort, 80.0) as ActivityRead.Goal
        assertEquals(band.percent.toDouble(), activityPoints(days, "2026-12-23", effort).single().value, 0.5)
    }

    @Test fun theGaugeDotIsInsideNormalExactlyWhenTheNumberIs() {
        val normal = 50.0..60.0
        assertEquals(0.25f, gaugePosition(50.0, normal), 0.001f)
        assertEquals(0.5f, gaugePosition(55.0, normal), 0.001f)
        assertEquals(0.75f, gaugePosition(60.0, normal), 0.001f)
        assertEquals(0f, gaugePosition(1.0, normal), 0f)
        assertEquals(1f, gaugePosition(500.0, normal), 0f)
    }

    @Test fun aNightIsDrawnInOrderWithGapsLeftOpen() {
        val stages = """[{"start":0,"end":3600,"stage":"light"},{"start":3600,"end":7200,"stage":"deep"},""" +
            """{"start":10800,"end":14400,"stage":"rem"}]"""
        val night = nightFrom(listOf(SleepSession(deviceId = "x", startTs = 0, endTs = 14_400, stagesJSON = stages)))!!
        assertEquals(listOf(Stage.LIGHT, Stage.DEEP, Stage.DREAM), night.pieces.map { it.stage })
        assertEquals(0.5f, night.pieces[1].to, 0.001f)
        assertEquals(0.75f, night.pieces[2].from, 0.001f)
    }

    @Test fun aNightWithNoStagesIsNotInvented() {
        val night = nightFrom(listOf(SleepSession(deviceId = "x", startTs = 0, endTs = 14_400)))
        assertTrue(night!!.pieces.isEmpty())
    }

    // Body

    private fun result(band: VitalBands.Band, basis: VitalBands.Basis = VitalBands.Basis.PERSONAL) =
        VitalBands.Result(band, basis, 20)

    @Test fun onlyHeartStatsHaveAGoodDirection() {
        val out = result(VitalBands.Band.OUT_OF_RANGE)
        val usual = listOf(50.0, 50.0)
        assertEquals(Verdict.WORSE, verdict(BodyStat.RESTING_HEART, out, 60.0, usual))
        assertEquals(Verdict.BETTER, verdict(BodyStat.RESTING_HEART, out, 40.0, usual))
        assertEquals(Verdict.BETTER, verdict(BodyStat.HEART_VARIABILITY, out, 60.0, usual))
        assertEquals(Verdict.WORSE, verdict(BodyStat.HEART_VARIABILITY, out, 40.0, usual))
        for (value in listOf(40.0, 60.0)) {
            assertEquals(Verdict.UNUSUAL, verdict(BodyStat.BREATHING, out, value, usual))
            assertEquals(Verdict.UNUSUAL, verdict(BodyStat.SKIN_TEMP, out, value, usual))
        }
    }

    @Test fun noVerdictUntilWeKnowWhatIsNormal() {
        val population = result(VitalBands.Band.IN_RANGE, VitalBands.Basis.POPULATION)
        assertEquals(Verdict.LEARNING, verdict(BodyStat.RESTING_HEART, population, 50.0, emptyList()))
        assertEquals(Verdict.NORMAL, verdict(BodyStat.BLOOD_OXYGEN, population, 97.0, emptyList()))
        assertEquals(Verdict.NO_DATA, verdict(BodyStat.RESTING_HEART, population, null, emptyList()))
    }

    @Test fun aNumberThatReadsAsNormalIsCalledNormal() {
        fun resting(value: Double) = Vital(
            key = "rhr", label = "", unit = "bpm", value = value, format = { "%.0f".format(it) }, missingCaption = "",
            banding = VitalBands.Result(VitalBands.Band.OUT_OF_RANGE, VitalBands.Basis.PERSONAL, 24, 50.2..61.0),
            metricColor = androidx.compose.ui.graphics.Color.Red, sparkline = listOf(55.0, 56.0, value),
        )
        assertEquals("shown as 50, next to normal is 50 to 61", Verdict.NORMAL, verdict(BodyStat.RESTING_HEART, resting(49.6)))
        assertEquals(Verdict.BETTER, verdict(BodyStat.RESTING_HEART, resting(48.0)))
    }

    @Test fun betterIsNotCountedAsLookingOff() {
        assertEquals(2, looksOff(listOf(Verdict.BETTER, Verdict.WORSE, Verdict.UNUSUAL, Verdict.NORMAL, Verdict.LEARNING)))
    }

    // Fitness

    private val today = LocalDate.of(2026, 12, 23)

    @Test fun yesterdaysStepsAreNotTodays() {
        val yesterday = listOf(VitalReading("2026-12-22", 9000.0, "my-whoop"))
        assertNull(currentReading(FitnessStat.STEPS, yesterday, today))
        assertNull(currentReading(FitnessStat.CALORIES, yesterday, today))
        assertEquals(9000.0, currentReading(FitnessStat.STEPS, yesterday, LocalDate.of(2026, 12, 22))!!.value, 0.0)
    }

    @Test fun weeklyNumbersLastTwoWeeks() {
        fun on(day: String) = currentReading(FitnessStat.VO2_MAX, listOf(VitalReading(day, 48.0, "x")), today)
        assertEquals(48.0, on("2026-12-19")!!.value, 0.0)
        assertEquals(48.0, on("2026-12-09")!!.value, 0.0)
        assertNull(on("2026-12-08"))
        assertNull(currentReading(FitnessStat.VO2_MAX, emptyList(), today))
    }

    @Test fun fitnessAgeOnlySpeaksUpPastItsOwnError() {
        assertEquals(0, fitnessAgeGap(34.4, 30))
        assertEquals(5, fitnessAgeGap(35.0, 30))
        assertEquals(-8, fitnessAgeGap(22.0, 30))
    }

    @Test fun estimatedStepsAreLabelledAsEstimates() {
        val strap = VitalReading("2026-12-23", 5000.0, "my-whoop")
        assertTrue(stepsAreCounted(strap, listOf(row("2026-12-23", steps = 5000))))
        assertEquals(false, stepsAreCounted(strap, listOf(row("2026-12-23"))))
        assertTrue(stepsAreCounted(strap.copy(source = "health-connect"), emptyList()))
    }

    // Heart, sync and setup

    @Test fun aGapInHeartRateStaysAGap() {
        val points = listOf(0L, 300L, 600L, 3000L, 3300L).map { it to 60.0 }
        assertEquals(listOf(3, 2), heartRuns(points, 300).map { it.size })
        assertTrue(heartRuns(emptyList(), 300).isEmpty())
    }

    @Test fun syncAgeUsesTheLargestWholeUnit() {
        assertEquals(SyncAge.JustNow, syncAge(1000, 1030))
        assertEquals(SyncAge.Minutes(59), syncAge(0, 3599))
        assertEquals(SyncAge.Hours(1), syncAge(0, 3600))
        assertEquals(SyncAge.Days(2), syncAge(0, 48 * 3600))
        // A strap clock that runs ahead must not give a negative age.
        assertEquals(SyncAge.JustNow, syncAge(5000, 1000))
    }

    @Test fun liveHeartRateAloneIsNotFullyPaired() {
        assertEquals(StrapSetup.IDLE, strapSetup(LiveState()))
        assertEquals(StrapSetup.LOOKING, strapSetup(LiveState(scanning = true)))
        assertEquals("found, not connected yet", StrapSetup.LOOKING, strapSetup(LiveState(connecting = true)))
        assertEquals("gave up", StrapSetup.NOT_PAIRED, strapSetup(LiveState(reconnectGuide = "Forget it and pair again")))
        assertEquals("trying again", StrapSetup.LOOKING, strapSetup(LiveState(reconnectGuide = "guide", scanning = true)))
        assertEquals(StrapSetup.PAIRING, strapSetup(LiveState(connected = true)))
        assertEquals(StrapSetup.LIVE_ONLY, strapSetup(LiveState(connected = true, bonded = true)))
        assertEquals(StrapSetup.READY, strapSetup(LiveState(connected = true, bonded = true, encryptedBond = true)))
    }
}
