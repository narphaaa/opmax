# The name

The Android app is Opmax. The Mac and iPhone apps in this repository are still Opmax's, unchanged.

| | |
|---|---|
| App ID | `app.opmax`, never to change: phones would treat it as another app |
| Version | `versionName` in `build.gradle.kts`, with `OpmaxReleases.VERSION`. A test checks they match |
| Links | `OpmaxLinks.kt`: update check, About and Support |
| Test builds | "Opmax Debug", "Opmax Demo", "Opmax Test", each next to the real one |

## After taking changes from Opmax

    python3 Tools/rename_app.py

New text arrives saying Opmax. This changes what people read, in every language, and leaves the code alone.
`python3 Tools/test_rename_app.py` fails if any is left.

## What still says Opmax, on purpose

- The credit in Settings, About, `ATTRIBUTION.md`, `LICENSE` and `NOTICE`.
- Opmax's release notes, under ours in What's New.
- `.opmaxbak` backups, so an Opmax backup opens in Opmax and the other way round.
- Code names such as `com.opmax`, so Opmax's fixes still merge.

## Coming from Opmax

It is a separate app, so export a backup in Opmax and import it here. Health records Opmax shared with Health
Connect are skipped, or the same nights would count twice. Automatic backups can share a folder: each app
only clears its own.
