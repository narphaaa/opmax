package com.opmax.ui

import com.opmax.analytics.RestScorer
import com.opmax.data.DailyMetric
import org.junit.Assert.assertEquals
import org.junit.Test

/** Insights showed sleep efficiency, a 0 to 1 number, as Rest, so every night was "1%". */
class InsightsRestTest {
    @Test fun restIsTheRestScore() {
        val day = DailyMetric(
            deviceId = "my-whoop", day = "2026-06-02", totalSleepMin = 440.0,
            deepMin = 90.0, remMin = 100.0, lightMin = 250.0, efficiency = 0.92,
        )
        val rest = RestScorer.restFromDaily(day)!!
        assertEquals(rest, InsightsOutcome.Sleep.pick(day)!!, 0.0)
        assertEquals("${Math.round(rest)}%", InsightsOutcome.Sleep.format(rest))
    }
}
