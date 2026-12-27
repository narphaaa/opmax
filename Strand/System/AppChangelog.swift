import Foundation

/// Single source of truth for the in-app "What's New" screen and the expectation-setting copy used
/// in onboarding. Mirrored byte-for-byte by the Android `AppChangelog.kt` and the repo CHANGELOG.md
/// so every surface tells the same story.
enum AppChangelog {

    /// Bump this when you add a release below. The "What's New" sheet shows automatically when the
    /// stored last-seen version is behind this. (Decoupled from the bundle version on purpose.)
    static let currentVersion = "1.0.5"

    struct Release: Identifiable {
        let version: String
        let title: String
        let date: String
        let items: [String]
        var id: String { version }
    }

    /// Newest first.
    static let releases: [Release] = [
        Release(
            version: "1.0.5",
            title: "Opmax gets to know you",
            date: "December 2026",
            items: [
                "What helps you: Tap what you did yesterday. See what lifts your recovery and what hurts it.",
                "A Today that changes: In the evening it says when to be asleep by.",
                "Last week on one page: Every Monday, ready to share.",
                "New widgets: On your home screen, in your theme.",
                "Short Settings: One list, each thing on its own page.",
                "Your language: Setup, Today and Body in all nine.",
                "Faster: Opens quicker, scrolls smoother, and less than half the download.",
            ]
        ),
        Release(
            version: "1.0.4",
            title: "Charts that explain themselves",
            date: "December 2026",
            items: [
                "New Workouts and History pages.",
                "Every bar has its own number and day, and every line says what it is.",
                "Your week on Today shows the numbers, not just colours.",
            ]
        ),
        Release(
            version: "1.0.3",
            title: "No more AI Coach",
            date: "December 2026",
            items: [
                "The AI Coach is gone, along with its tab, widget and morning message.",
                "Updating deletes its chat, and any API key you saved for it, from your phone.",
                "Opmax no longer asks for the microphone.",
            ]
        ),
        Release(
            version: "1.0.2",
            title: "Opmax, all the way through",
            date: "December 2026",
            items: [
                "The new name is now everywhere, down to the code and the files the app saves.",
                "Backups are saved as .opmaxbak. Older backups still open.",
                "What's New only lists Opmax versions.",
            ]
        ),
        Release(
            version: "1.0.1",
            title: "Bring your history",
            date: "December 2026",
            items: [
                "Setup now takes a backup as well as a WHOOP export.",
                "Importing a backup keeps everything your strap has synced since the backup was made.",
                "The app restarts itself after an import.",
                "A new font, and a PDF report that no longer cuts off the last numbers.",
            ]
        ),
        Release(
            version: "1.0.0",
            title: "Opmax",
            date: "December 2026",
            items: [
                "A new name, a new look and a simpler Today.",
                "Four themes, light and dark, with an app icon to match each one.",
                "Syncing picks itself up after a dropped connection, Bluetooth being switched off or the phone restarting.",
                "It tells you when another app is using your strap, before the two split your nights between them.",
                "Coming from another app? Export a backup there and import it here. Everything comes with you.",
            ]
        ),
    ]

    /// Expectation-setting points shown during onboarding and at the top of "What's New". This is the
    /// “what is this and what should I expect” story, so people don't have to go read GitHub.
    struct Expectation: Identifiable {
        let icon: String      // SF Symbol
        let title: String
        let body: String
        var id: String { title }
    }

    static let expectations: [Expectation] = [
        Expectation(
            icon: "flask",
            title: String(localized: "Independent, and experimental"),
            body: String(localized: "Opmax is a personal, open project: not the WHOOP app, and not affiliated with WHOOP. It reads a strap you own, on your own device. Treat it as a capable work-in-progress rather than a finished product.")),
        Expectation(
            icon: "checkmark.seal",
            title: String(localized: "WHOOP 4.0 is the supported path"),
            body: String(localized: "WHOOP 4.0 is tested and works end to end. WHOOP 5.0/MG is newer: live heart rate works today, but deeper metrics (recovery, strain, sleep) for 5/MG are still being figured out. Opmax always tells you what's live versus still building.")),
        Expectation(
            icon: "hourglass",
            title: String(localized: "Your scores build over a few nights"),
            body: String(localized: "Live heart rate is instant. Recovery, strain and sleep sharpen as Opmax learns your baseline over your first nights of wear. Want your history now? Import your WHOOP export in Data Sources and it backfills in about a minute.")),
        Expectation(
            icon: "lock.shield",
            title: String(localized: "Everything stays on your device"),
            body: String(localized: "No account, no cloud, no sync. Opmax talks only to your strap and keeps everything local. Your data is yours alone.")),
    ]
}
