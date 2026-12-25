package com.opmax.ui

import android.content.Context
import com.opmax.analytics.DayCycleMode
import com.opmax.analytics.StrainScorer
import java.time.LocalDate
import java.time.ZoneId

// Score reads shared by the simple home screen and the detailed dashboard, so the two cannot disagree.

/** Every scored night's 0-100 sleep score by day key, imported nights winning over computed ones. */
internal suspend fun loadRestScoresByDay(viewModel: AppViewModel): Map<String, Double> = runCatching {
    viewModel.repo.resolvedSeries("sleep_performance", "my-whoop", "0000-00-00", "9999-99-99",
        strapDeviceId = viewModel.activeStrapId)
        .values.associate { it.first to it.second }
}.getOrDefault(emptyMap())

/** Today's effort so far from raw heart rate, or null until there is enough of it to score. */
internal suspend fun loadLiveTodayStrain(
    viewModel: AppViewModel,
    context: Context,
    profileStore: ProfileStore,
    selectedDay: LocalDate,
    dayCycleMode: DayCycleMode,
    onsetTs: Long?,
    restingHr: Int?,
): Double? {
    val now = System.currentTimeMillis() / 1000
    val start = activeDayCycleStart(
        mode = dayCycleMode,
        confirmedOrSyntheticOnset = onsetTs,
        calendarStart = selectedDay.atStartOfDay(ZoneId.systemDefault()).toEpochSecond(),
    )
    // #908: read the active strap ∪ canonical "my-whoop" union, NOT a hardcoded "my-whoop". A strap
    // re-added through the device manager banks its live HR under its own fresh id, so a pinned
    // "my-whoop" read returned nothing and Effort integrated to 0 off an empty series. Single-WHOOP
    // install resolves to "my-whoop" ⇒ one id ⇒ byte-identical read.
    val todayHr = runCatching { viewModel.repo.hrSamplesUnion(viewModel.activeStrapId, start, now) }
        .getOrDefault(emptyList())
    // effMaxHR resolution matches AnalyticsEngine: manual HR-max override first, else Tanaka from age.
    val effMaxHR = profileStore.hrMaxOverride.takeIf { it > 0 }?.toDouble()
        ?: if (profileStore.age > 0) StrainScorer.tanakaHRmax(profileStore.age.toDouble()) else null
    return StrainScorer.strain(
        hr = todayHr,
        maxHR = effMaxHR,
        restingHR = restingHr?.toDouble() ?: StrainScorer.defaultRestingHR,
        method = OpmaxPrefs.effortMethod(context),
        sex = profileStore.sex,
    )
}
