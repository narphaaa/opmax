package com.opmax.widget

import com.opmax.ui.HomeBand
import com.opmax.ui.HomeGoal
import com.opmax.ui.homeBands
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetBandsTest {
    private fun bands(snap: WidgetSnapshot, goals: List<HomeGoal> = emptyList()) = widgetBands(snap, goals, "Rest")
    private fun List<WidgetBand>.of(band: HomeBand) = single { it.band == band }

    @Test fun nothingIsMadeUpWhileThereIsNoData() {
        bands(WidgetSnapshot()).forEach {
            assertEquals("–", it.value)
            assertNull(it.progress)
        }
    }

    @Test fun sleepFillsTowardsTheGoal() {
        val sleep = bands(WidgetSnapshot(sleepMin = 240, sleepGoalMin = 480)).of(HomeBand.SLEEP)
        assertEquals(0.5f, sleep.progress!!, 0.001f)
        assertTrue(sleep.value.contains("4"))
    }

    @Test fun recoveryIsOutOfAHundred() {
        val recovery = bands(WidgetSnapshot(recoveryPct = 62)).of(HomeBand.RECOVERY)
        assertEquals("62%", recovery.value)
        assertEquals(0.62f, recovery.progress!!, 0.001f)
    }

    @Test fun activityIsTheShareOfTodaysGoalLikeInTheApp() {
        val read = com.opmax.ui.activityRead(30.0, 80.0) as com.opmax.ui.ActivityRead.Goal
        val activity = bands(WidgetSnapshot(effortPct = 30, recoveryPct = 80)).of(HomeBand.ACTIVITY)
        assertEquals("${read.percent}%", activity.value)
        assertEquals(read.progress, activity.progress!!, 0.001f)
    }

    @Test fun aRestDaySaysSoInsteadOfAPercentage() {
        val activity = bands(WidgetSnapshot(effortPct = 10, recoveryPct = 10)).of(HomeBand.ACTIVITY)
        assertEquals("Rest", activity.value)
        assertNull(activity.progress)
    }

    @Test fun theOrderIsTheSameAsToday() {
        for (goal in HomeGoal.entries) assertEquals(homeBands(listOf(goal)), bands(WidgetSnapshot(), listOf(goal)).map { it.band })
    }

    @Test fun theFillStaysInsideTheBand() {
        assertEquals(0, fillUntil(-1f))
        assertEquals(62, fillUntil(0.62f))
        assertEquals(100, fillUntil(1.4f))
    }
}
