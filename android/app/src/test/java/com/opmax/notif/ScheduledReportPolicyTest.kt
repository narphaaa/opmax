package com.opmax.notif

import com.opmax.data.DailyMetric
import com.opmax.ui.ActivityRead
import com.opmax.ui.HomeGoal
import com.opmax.ui.homeLine
import com.opmax.ui.recoveryRead
import com.opmax.ui.sleepRead
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the pure gate + message of the #517 scheduled report notifications (the CallAlertPolicy/IllnessAlertPolicy
 * idiom). The Android notifier just wires these to a channel + the persisted dedupe markers, so all the
 * decision logic is verified here without android.*. The HONESTY contract: an absent score is omitted, never
 * shown as 0; both reports fire at most once per logical event, never twice.
 */
class ScheduledReportPolicyTest {

    // MARK: - shouldNotifyMorning (once-per-day gate)

    // MARK: - the morning floor (#2289)

    @Test fun morningSuppressedJustAfterMidnight() {
        // The reported shape: a night banked at 00:40 posted a "Good morning" at 00:40, to someone asleep.
        assertFalse(
            ScheduledReportPolicy.shouldNotifyMorning(
                enabled = true, chargeOrRestPresent = true, lastNotifiedDay = null,
                reportDay = "2026-06-21", nowMinuteOfDay = 40,
            ),
        )
    }

    @Test fun morningFiresOnceThePhoneReachesTheFloor() {
        // Nothing is lost by waiting: the same inputs that were held at 00:40 post at 07:00, because the
        // gate is re-evaluated on every republish and the once-per-night key has not been consumed.
        assertTrue(
            ScheduledReportPolicy.shouldNotifyMorning(
                enabled = true, chargeOrRestPresent = true, lastNotifiedDay = null,
                reportDay = "2026-06-21", nowMinuteOfDay = 7 * 60,
            ),
        )
    }

    @Test fun theFloorIsInclusive() {
        assertTrue(
            ScheduledReportPolicy.shouldNotifyMorning(
                enabled = true, chargeOrRestPresent = true, lastNotifiedDay = null,
                reportDay = "2026-06-21",
                nowMinuteOfDay = ScheduledReportPolicy.EARLIEST_MORNING_MINUTE,
            ),
        )
    }

    @Test fun aLateSyncStillDelivers() {
        // A floor, not a window: someone who has not synced all day still gets last night's recap when they
        // finally do, rather than silence because "morning" had passed.
        //
        // This is a TRADE, not a clean win, and pinning it here is what makes that a decision rather than
        // an accident. A floor fixes "too early" and does nothing about "too late": a wearer who wakes at
        // 04:30 while the recap is still held, and does not open the app again until 23:00, now gets a
        // "Good morning" at 23:00 where before they would have got one at 04:30. Delivering late still
        // beats delivering to someone asleep, and beats dropping the recap, which is why it stands, but it
        // is the reason a floor is a stopgap and the wake-based version (#2289) is the real answer.
        assertTrue(
            ScheduledReportPolicy.shouldNotifyMorning(
                enabled = true, chargeOrRestPresent = true, lastNotifiedDay = null,
                reportDay = "2026-06-21", nowMinuteOfDay = 16 * 60,
            ),
        )
    }

    @Test fun theFloorDoesNotOverrideTheOncePerNightKey() {
        // Deferring must not become a way to post twice: the day key still wins after the floor passes.
        assertFalse(
            ScheduledReportPolicy.shouldNotifyMorning(
                enabled = true, chargeOrRestPresent = true, lastNotifiedDay = "2026-06-21",
                reportDay = "2026-06-21", nowMinuteOfDay = 9 * 60,
            ),
        )
    }

    @Test fun morningFiresWhenEnabledScorePresentAndNotYetToday() {
        assertTrue(
            ScheduledReportPolicy.shouldNotifyMorning(
                enabled = true, chargeOrRestPresent = true, lastNotifiedDay = "2026-06-20", reportDay = "2026-06-21",
                nowMinuteOfDay = 7 * 60,
            ),
        )
    }

    @Test fun morningSuppressedWhenDisabled() {
        assertFalse(
            ScheduledReportPolicy.shouldNotifyMorning(
                enabled = false, chargeOrRestPresent = true, lastNotifiedDay = null, reportDay = "2026-06-21",
                nowMinuteOfDay = 7 * 60,
            ),
        )
    }

    @Test fun morningSuppressedWhenAlreadyFiredToday() {
        assertFalse(
            ScheduledReportPolicy.shouldNotifyMorning(
                enabled = true, chargeOrRestPresent = true, lastNotifiedDay = "2026-06-21", reportDay = "2026-06-21",
                nowMinuteOfDay = 7 * 60,
            ),
        )
    }

    @Test fun morningSuppressedWhenNoScore() {
        assertFalse(
            ScheduledReportPolicy.shouldNotifyMorning(
                enabled = true, chargeOrRestPresent = false, lastNotifiedDay = null, reportDay = "2026-06-21",
                nowMinuteOfDay = 7 * 60,
            ),
        )
    }

    /** #567: after midnight a late-nighter's row still resolves to LAST night (reportDay stays that
     *  night's day) even though the calendar day has rolled. Keyed on reportDay (not the calendar day),
     *  the recap must NOT re-fire — it was already posted for that night. Guards the fix against a
     *  regression back to `LocalDate.now()`. */
    @Test fun morningDoesNotRefireAtMidnightWhenReportDayIsStillLastNight() {
        // Fired this morning for the 06-20 night; now it's just past midnight (calendar day 06-21) but the
        // resolved row is still the 06-20 night → reportDay = "2026-06-20", already notified → suppressed.
        assertFalse(
            ScheduledReportPolicy.shouldNotifyMorning(
                enabled = true, chargeOrRestPresent = true, lastNotifiedDay = "2026-06-20", reportDay = "2026-06-20",
                nowMinuteOfDay = 7 * 60,
            ),
        )
    }

    // MARK: - shouldNotifyWorkout (strictly-newer gate)

    @Test fun workoutFiresForANewerSession() {
        assertTrue(ScheduledReportPolicy.shouldNotifyWorkout(enabled = true, newestWorkoutTs = 2000L, lastWorkoutTs = 1000L))
    }

    @Test fun workoutSuppressedForSameSession() {
        assertFalse(ScheduledReportPolicy.shouldNotifyWorkout(enabled = true, newestWorkoutTs = 1000L, lastWorkoutTs = 1000L))
    }

    @Test fun workoutSuppressedForReSyncOfOlderBacklog() {
        assertFalse(ScheduledReportPolicy.shouldNotifyWorkout(enabled = true, newestWorkoutTs = 500L, lastWorkoutTs = 1000L))
    }

    @Test fun workoutSuppressedWhenDisabledOrNull() {
        assertFalse(ScheduledReportPolicy.shouldNotifyWorkout(enabled = false, newestWorkoutTs = 2000L, lastWorkoutTs = 1000L))
        assertFalse(ScheduledReportPolicy.shouldNotifyWorkout(enabled = true, newestWorkoutTs = null, lastWorkoutTs = 1000L))
    }

    @Test fun workoutFiresForTheVeryFirstSession() {
        // lastWorkoutTs == 0 means "none yet"; any real timestamp is newer.
        assertTrue(ScheduledReportPolicy.shouldNotifyWorkout(enabled = true, newestWorkoutTs = 1L, lastWorkoutTs = 0L))
    }

    // The morning message

    private fun night(day: String, sleep: Double? = 480.0, recovery: Double? = 70.0) =
        DailyMetric(deviceId = "strap", day = day, totalSleepMin = sleep, recovery = recovery)

    private val monday = LocalDate.parse("2026-06-22")
    private val twoWeeks = (0L..14L).map { night(monday.minusDays(it).toString()) }.reversed()

    @Test fun thereIsNoMessageBeforeTheNightIsIn() {
        assertNull(morningMessage(night("2026-06-22", sleep = null), 480.0, emptyList(), monday, twoWeeks))
    }

    @Test fun aNightWithoutRecoveryStillGetsAMessageAndNoAdvice() {
        val message = morningMessage(night("2026-06-22", recovery = null), 480.0, emptyList(), monday, twoWeeks)!!
        assertNull(message.recovery)
        assertNull(message.line)
    }

    @Test fun theMessageSaysTheSameAsToday() {
        val goals = listOf(HomeGoal.FITNESS)
        val message = morningMessage(night("2026-06-22"), 480.0, goals, monday, twoWeeks)!!
        assertEquals(homeLine(goals, sleepRead(480.0, 480.0), recoveryRead(70.0)!!, ActivityRead.NoGoal), message.line)
    }

    @Test fun lastWeekIsMentionedOnMondayOnly() {
        assertTrue(morningMessage(night("2026-06-22"), 480.0, emptyList(), monday, twoWeeks)!!.recap)
        assertFalse(morningMessage(night("2026-06-23"), 480.0, emptyList(), monday.plusDays(1), twoWeeks)!!.recap)
    }

    @Test fun aWeekWithTooFewNightsIsNotMentioned() {
        assertFalse(morningMessage(night("2026-06-22"), 480.0, emptyList(), monday, twoWeeks.takeLast(3))!!.recap)
    }
}
