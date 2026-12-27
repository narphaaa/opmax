package com.opmax.ui

import androidx.annotation.StringRes
import com.opmax.R
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.ui.graphics.vector.ImageVector

// MARK: - AppChangelog (ported byte-for-byte from Strand/System/AppChangelog.swift)
//
// Single source of truth for the in-app "What's New" sheet and the expectation-setting
// copy used in onboarding. Mirrored from the macOS `AppChangelog` enum so every surface
// — macOS, Android, the repo CHANGELOG.md — tells the exact same story.
//
// Icon mapping (SF Symbol → Material, all verified to resolve in material-icons-extended):
//   flask           → Icons.Outlined.Science        (independent / experimental)
//   checkmark.seal  → Icons.Outlined.VerifiedUser   (the supported path)
//   hourglass       → Icons.Outlined.HourglassEmpty (scores build over time)
//   lock.shield     → Icons.Outlined.Shield         (everything stays on-device)

object AppChangelog {

    /** Bump with `versionName`; a test checks they match. What's New opens once for each new one. */
    const val CURRENT_VERSION = "1.0.4"

    data class Release(
        val version: String,
        @StringRes val titleRes: Int,
        val date: String,
        val items: List<String>,
    ) {
        val title: String get() = uiString(titleRes)
    }

    /** Newest first. */
    val releases: List<Release> = listOf(
        Release(
            version = "1.0.4",
            titleRes = R.string.l10n_app_changelog_charts_that_explain_themselves_e64cebc9,
            date = "December 2026",
            items = listOf(
                "New Workouts and History pages.",
                "Every bar has its own number and day, and every line says what it is.",
                "Your week on Today shows the numbers, not just colours.",
            ),
        ),
        Release(
            version = "1.0.3",
            titleRes = R.string.l10n_app_changelog_no_more_ai_coach_c278d2a7,
            date = "December 2026",
            items = listOf(
                "The AI Coach is gone, along with its tab, widget and morning message.",
                "Updating deletes its chat, and any API key you saved for it, from your phone.",
                "Opmax no longer asks for the microphone.",
            ),
        ),
        Release(
            version = "1.0.2",
            titleRes = R.string.l10n_app_changelog_opmax_all_the_way_through_ba9259d5,
            date = "December 2026",
            items = listOf(
                "The new name is now everywhere, down to the code and the files the app saves.",
                "Backups are saved as .opmaxbak. Older backups still open.",
                "What's New only lists Opmax versions.",
            ),
        ),
        Release(
            version = "1.0.1",
            titleRes = R.string.l10n_onboarding_screen_bring_your_history_5b8775c9,
            date = "December 2026",
            items = listOf(
                "Setup now takes a backup as well as a WHOOP export.",
                "Importing a backup keeps everything your strap has synced since the backup was made.",
                "The app restarts itself after an import.",
                "A new font, and a PDF report that no longer cuts off the last numbers.",
            ),
        ),
        Release(
            version = "1.0.0",
            titleRes = R.string.app_name,
            date = "December 2026",
            items = listOf(
                "A new name, a new look and a simpler Today.",
                "Four themes, light and dark, with an app icon to match each one.",
                "Syncing picks itself up after a dropped connection, Bluetooth being switched off or the phone restarting.",
                "It tells you when another app is using your strap, before the two split your nights between them.",
                "Coming from another app? Export a backup there and import it here. Everything comes with you.",
            ),
        ),
    )

    /**
     * Expectation-setting points shown during onboarding and at the top of "What's New". This is the
     * “what is this and what should I expect” story, so people don't have to go read GitHub.
     */
    data class Expectation(
        val icon: ImageVector,
        val title: String,
        val body: String,
    )

    val expectations: List<Expectation> get() = listOf(
        Expectation(
            icon = Icons.Outlined.Science,
            title = uiString(R.string.l10n_app_changelog_independent_and_experimental_f9b65317),
            body = uiString(R.string.onboarding_expectation_independent_body),
        ),
        Expectation(
            icon = Icons.Outlined.VerifiedUser,
            title = uiString(R.string.l10n_app_changelog_whoop_4_0_is_the_supported_16893d9d),
            body = uiString(R.string.onboarding_expectation_whoop_support_body),
        ),
        Expectation(
            icon = Icons.Outlined.HourglassEmpty,
            title = uiString(R.string.l10n_app_changelog_your_scores_build_over_a_few_41388c54),
            body = uiString(R.string.onboarding_expectation_scores_body),
        ),
        Expectation(
            icon = Icons.Outlined.Shield,
            title = uiString(R.string.l10n_app_changelog_everything_stays_on_your_device_575125e9),
            body = uiString(R.string.onboarding_expectation_local_body),
        ),
    )
}
