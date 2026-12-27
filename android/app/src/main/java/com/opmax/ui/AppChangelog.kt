package com.opmax.ui

import androidx.annotation.StringRes
import com.opmax.R

/** What's New, the same words as the iPhone app and CHANGELOG.md. Written by Tools/appchangelog-gen.py. */
object AppChangelog {

    /** Bump with `versionName`; a test checks they match. What's New opens once for each new one. */
    const val CURRENT_VERSION = "1.0.5"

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
            version = "1.0.5",
            titleRes = R.string.l10n_app_changelog_opmax_gets_to_know_you_7c28bce5,
            date = "December 2026",
            items = listOf(
                "What helps you: Tap what you did yesterday. See what lifts your recovery and what hurts it.",
                "A Today that changes: In the evening it says when to be asleep by.",
                "Last week on one page: Every Monday, ready to share.",
                "New widgets: On your home screen, in your theme.",
                "Short Settings: One list, each thing on its own page.",
                "Your language: Setup, Today and Body in all nine.",
                "Faster: Opens quicker, scrolls smoother, and less than half the download.",
            ),
        ),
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
}
