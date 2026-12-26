# The name

| | |
|---|---|
| App ID | `app.opmax`, on Android and Apple. Never change it: phones would treat it as another app |
| Code | `com.opmax` in Kotlin, `Opmax…` types in both |
| Version | `versionName` in `build.gradle.kts` and `AppChangelog.CURRENT_VERSION`. A test checks they match. Apple's is in `project.yml` |
| Links | `OpmaxLinks.kt`: update check, About and Support |
| Test builds | "Opmax Debug", "Opmax Demo", "Opmax Test", each next to the real one |
| Backups | `.opmaxbak` |

## Where the old name is still in the code

Opmax is built on another app, and "noop" is left in the places where changing it would break something:

- **Labels inside saved data.** Scores the app works out are stored under an ID ending in `-noop`, settings under
  keys like `noop.onboarded`, and Health Connect records under `noop-sleep-…`. They are in people's databases and in
  every backup, so a rename would lose history. Nobody sees them in the app.
- **`.noopbak`**, which 1.0.0 and 1.0.1 wrote and the original app still does. Those files open like any other.
- **`com.noop.whoop`**, the original app's ID. What it shared with Health Connect is skipped, or the same nights
  would count twice for someone who moved.
- **`NOOP-Push-Accept-Version`**, a header people's own servers look for.
- **The licence and credits**, which the licence says must stay.

New code should say Opmax. A new saved label should too.
