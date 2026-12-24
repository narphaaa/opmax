package com.noop.ui

/**
 * Opmax's own versions, newest first. [AppChangelog] stays as Noop's, so its releases can still be merged
 * in, and What's New shows both.
 */
object OpmaxReleases {
    /** Bump with `versionName`. What's New opens once for each new one. */
    const val VERSION = "1.0.1"

    val releases = listOf(
        AppChangelog.Release(
            version = "1.0.1",
            title = "Moving from NOOP",
            date = "December 2026",
            items = listOf(
                "Setup now takes a NOOP backup as well as a WHOOP export.",
                "Importing a backup keeps everything your strap has synced since the backup was made.",
                "The app restarts itself after an import.",
                "A new font, and a PDF report that no longer cuts off the last numbers.",
            ),
        ),
        AppChangelog.Release(
            version = "1.0.0",
            title = "Opmax",
            date = "December 2026",
            items = listOf(
                "A new name, a new look and a simpler Today, built on NOOP by ryanbr and contributors.",
                "Four themes, light and dark, with an app icon to match each one.",
                "Syncing picks itself up after a dropped connection, Bluetooth being switched off or the phone restarting.",
                "It tells you when another app is using your strap, before the two split your nights between them.",
                "Coming from NOOP? Export a backup there and import it here. Everything comes with you.",
            ),
        ),
    )
}
