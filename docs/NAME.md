# The name

The Android app is Opmax. The Mac and iPhone apps in this repository are still Noop's, unchanged.

| | |
|---|---|
| App ID | `app.opmax`, never to change: phones would treat it as another app |
| Version | `versionName` in `build.gradle.kts`, with `OpmaxReleases.VERSION`. A test checks they match |
| Links | `OpmaxLinks.kt`: update check, About and Support |
| Test builds | "Opmax Debug", "Opmax Demo", "Opmax Test", each next to the real one |

## After taking changes from Noop

    python3 Tools/rename_app.py

New text arrives saying NOOP. This changes what people read, in every language, and leaves the code alone.
`python3 Tools/test_rename_app.py` fails if any is left.

## What still says Noop, on purpose

- The credit in Settings, About, `ATTRIBUTION.md`, `LICENSE` and `NOTICE`.
- Noop's release notes, under ours in What's New.
- `.noopbak` backups, so a Noop backup opens in Opmax and the other way round.
- Code names such as `com.noop`, so Noop's fixes still merge.

## Coming from Noop

It is a separate app, so export a backup in Noop and import it here. Health records Noop shared with Health
Connect are skipped, or the same nights would count twice. Automatic backups can share a folder: each app
only clears its own.
