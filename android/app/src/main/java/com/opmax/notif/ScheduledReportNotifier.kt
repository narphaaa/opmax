package com.opmax.notif

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.opmax.R
import com.opmax.data.DailyMetric
import com.opmax.ui.ActivityRead
import com.opmax.ui.HomeGoal
import com.opmax.ui.HomeLine
import com.opmax.ui.OpmaxPrefs
import com.opmax.ui.appLaunchIntent
import com.opmax.ui.homeDuration
import com.opmax.ui.homeLine
import com.opmax.ui.lastMonday
import com.opmax.ui.lineText
import com.opmax.ui.percentText
import com.opmax.ui.recap
import com.opmax.ui.recoveryRead
import com.opmax.ui.sleepRead
import com.opmax.ui.uiString
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId

// MARK: - Scheduled report notifications (#517)
//
// Two opt-in, default-OFF system notifications, no AI involved:
//   1. A MORNING MESSAGE (sleep, recovery and what to do about it) once a fresh night has been processed.
//   2. A POST-WORKOUT SUMMARY (time, effort and heart rate) when a newly synced workout is first seen.
//
// Neither is alarm-precise: Opmax reads the strap over BLE and scores on a ~15-minute analytics pass, so a
// report lands when the next sync + pass completes — NOT the instant you wake or finish a session.
// Everything is on-device.
//
// The pure [ScheduledReportPolicy] and [morningMessage] are JVM-testable (the CallAlertPolicy idiom); the
// notifier wires them to a real channel + the persisted dedupe markers in OpmaxPrefs. Call sites:
//   - morning recap: the AppViewModel days collector, when a new local-day row with a banked night appears.
//   - post-workout: after loadWorkouts(), when the newest workout start-ts is newer than the last fired.
// Both gates survive process death, so the app-open and (future) background call sites can't double-post.

/** Pure, JVM-testable policy for the scheduled reports — no Android types, so the logic is pinned
 *  by ScheduledReportPolicyTest independently of the notification plumbing. */
object ScheduledReportPolicy {

    /**
     * Earliest local minute-of-day a "Good morning" may be posted. 05:00.
     *
     * The recap had no time in it at all: it fired the moment the night's row landed carrying a score, and
     * that moment is whenever the strap finished syncing, not whenever the wearer woke. A night banked at
     * 00:40 posted a "Good morning" at 00:40, to someone asleep (#2289).
     *
     * A floor rather than a window, deliberately. The recap is about LAST night, so there is no upper bound
     * worth enforcing: someone who opens the app at 16:00 having not synced all day should still get the
     * recap for the night they slept, rather than silence.
     */
    const val EARLIEST_MORNING_MINUTE = 5 * 60

    /** Fire the morning recap at most once per REPORTED NIGHT: only when enabled, a recap value exists, and
     *  we haven't already posted for [reportDay]. [reportDay] is the day of the banked night the recap is
     *  FOR (the resolved today-row's `day`), NOT the phone's calendar day — keying on the calendar day made
     *  it re-fire at midnight for anyone up late, since the row still resolves to last night's until a new
     *  night is banked (#567).
     *
     *  [nowMinuteOfDay] holds the recap until [earliestMinuteOfDay]. A suppressed recap posts on the next
     *  evaluation of this gate, and the once-per-night key is untouched while it waits, so deferring cannot
     *  produce a second copy.
     *
     *  What deferring CAN do is lose one, and the bound is worth knowing rather than discovering. This gate
     *  runs from `AppViewModel`'s `recentDays` collector, a Room-backed StateFlow with
     *  `WhileSubscribed(5_000)`: it re-evaluates on a database write or on re-subscription, NOT on a clock.
     *  A connected strap writes rows through the night, and backgrounding the app drops the subscription so
     *  reopening replays, which covers the ordinary paths. But a process that stays alive from 00:40 past
     *  the floor with no write in between never re-evaluates, and that day's recap does not arrive at all,
     *  where before it would have arrived at 00:40 to someone asleep.
     *
     *  That is the second cost of a floor, beside a late recap still calling itself "Good morning". Both
     *  are why this is a stopgap and the wake-based version is the real answer (#2289). */
    fun shouldNotifyMorning(
        enabled: Boolean,
        chargeOrRestPresent: Boolean,
        lastNotifiedDay: String?,
        reportDay: String,
        nowMinuteOfDay: Int,
        earliestMinuteOfDay: Int = EARLIEST_MORNING_MINUTE,
    ): Boolean = enabled &&
        chargeOrRestPresent &&
        lastNotifiedDay != reportDay &&
        nowMinuteOfDay >= earliestMinuteOfDay

    /** Fire the post-workout summary only for a workout STRICTLY newer than the last one summarised, so a
     *  re-sync of the same backlog never re-notifies. [lastWorkoutTs] is 0 before the first ever. */
    fun shouldNotifyWorkout(
        enabled: Boolean,
        newestWorkoutTs: Long?,
        lastWorkoutTs: Long,
    ): Boolean = enabled && newestWorkoutTs != null && newestWorkoutTs > lastWorkoutTs
}

object ScheduledReportNotifier {
    private const val CHANNEL_ID = "noop_scheduled_reports"
    // #297: distinct ids so a report never silently replaces another notifier's (tagless notify()).
    // Map: 4201 connection, 4202 illness, 4203 inactivity, 4204 smart alarm, 4205/4206/4207 battery.
    private const val MORNING_NOTIF_ID = 4208
    private const val WORKOUT_NOTIF_ID = 4209

    /**
     * Post the morning message if enabled and not already posted today. No-op on every path that fails the
     * policy, so the caller can fire it freely each time the days collector republishes.
     */
    @SuppressLint("MissingPermission") // guarded by areNotificationsEnabled() + runCatching
    internal fun onMorning(context: Context, reportDay: String, message: MorningMessage?) {
        // reportDay is the banked night's day (the resolved today-row's `day`), NOT LocalDate.now() — the
        // calendar day rolls at midnight while the row still resolves to last night's until a new night is
        // banked, which re-fired the recap at the start of a new day for late-nighters (#567).
        if (!ScheduledReportPolicy.shouldNotifyMorning(
                enabled = OpmaxPrefs.morningReportEnabled(context),
                chargeOrRestPresent = message != null,
                lastNotifiedDay = OpmaxPrefs.reportMorningDay(context),
                reportDay = reportDay,
                // The clock the floor compares against. Read here rather than inside the policy, so the policy
                // stays pure and the test can pin 00:40 and 07:00 without a fake clock.
                nowMinuteOfDay = java.time.LocalTime.now().let { it.hour * 60 + it.minute },
            )
        ) return
        if (message == null) return
        runCatching {
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
            ensureChannel(context)
            post(context, MORNING_NOTIF_ID, message.title(), message.body())
            // Mark fired only after a successful post, so a notifications-disabled night still notifies
            // once they're re-enabled while the same night's row is showing.
            OpmaxPrefs.setReportMorningDay(context, reportDay)
        }
    }

    /**
     * Post the post-workout summary for [newestWorkoutTs] if it's strictly newer than the last summarised.
     * The copy fields are pre-resolved by the caller (it owns the profile + Effort-scale + repo), so this
     * stays Android-only plumbing. No-op when disabled or the workout isn't new.
     */
    @SuppressLint("MissingPermission")
    fun onWorkout(
        context: Context,
        newestWorkoutTs: Long?,
        title: String,
        body: String,
    ) {
        if (!ScheduledReportPolicy.shouldNotifyWorkout(
                enabled = OpmaxPrefs.postWorkoutReportEnabled(context),
                newestWorkoutTs = newestWorkoutTs,
                lastWorkoutTs = OpmaxPrefs.reportLastWorkoutTs(context),
            )
        ) return
        runCatching {
            if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return
            ensureChannel(context)
            post(context, WORKOUT_NOTIF_ID, title, body)
            newestWorkoutTs?.let { OpmaxPrefs.setReportLastWorkoutTs(context, it) }
        }
    }

    /**
     * Seed the post-workout frontier to the current newest workout WITHOUT notifying — called once when the
     * user first enables the toggle, so turning it on doesn't immediately fire a summary for an old session
     * already in history. Only advances the marker forward.
     */
    fun seedWorkoutFrontier(context: Context, newestWorkoutTs: Long?) {
        if (newestWorkoutTs != null && newestWorkoutTs > OpmaxPrefs.reportLastWorkoutTs(context)) {
            OpmaxPrefs.setReportLastWorkoutTs(context, newestWorkoutTs)
        }
    }

    @SuppressLint("MissingPermission")
    private fun post(context: Context, id: Int, title: String, body: String) {
        val openApp = PendingIntent.getActivity(
            context, 3,
            appLaunchIntent(context),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_heart)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        NotificationManagerCompat.from(context).notify(id, n)
    }

    private fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val mgr = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            mgr.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID, uiString(R.string.message_channel),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply {
                    description = uiString(R.string.message_channel_detail)
                },
            )
        }
    }
}

/** The night in one line, and what to do about it. The same words Today opens with. */
internal data class MorningMessage(val sleepMin: Double, val recovery: Double?, val line: HomeLine?, val recap: Boolean) {
    fun title(): String = when (recovery) {
        null -> uiString(R.string.message_morning_sleep, homeDuration(sleepMin))
        else -> uiString(R.string.message_morning, homeDuration(sleepMin), percentText(recovery))
    }

    fun body(): String = listOfNotNull(
        uiString(line?.let { lineText(it) } ?: R.string.message_morning_waiting),
        if (recap) uiString(R.string.message_recap) else null,
    ).joinToString("\n")
}

/** Null until last night is in. On a Monday with enough nights behind it, it mentions the week too. */
internal fun morningMessage(row: DailyMetric, sleepGoal: Double, goals: List<HomeGoal>, today: LocalDate, days: List<DailyMetric>): MorningMessage? {
    val sleep = row.totalSleepMin ?: return null
    return MorningMessage(
        sleep,
        row.recovery,
        // Nothing has been done yet this early, so there is no activity to talk about.
        recoveryRead(row.recovery)?.let { homeLine(goals, sleepRead(sleep, sleepGoal), it, ActivityRead.NoGoal) },
        recap = today.dayOfWeek == DayOfWeek.MONDAY && recap(days, emptyList(), lastMonday(today), sleepGoal, ZoneId.systemDefault()) != null,
    )
}
