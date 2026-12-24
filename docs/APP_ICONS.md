# App icons (Android)

A sun over two hills, the same picture as on Today. One per theme, light and dark, so eight.

| | Green | Plum | Blue | Black and gold |
|---|---|---|---|---|
| Light | `IconDefault` | `IconPlum` | `IconNavy` | `IconGold` |
| Dark | `IconGreenDark` | `IconPlumDark` | `IconBlueDark` | `IconGoldDark` |

Settings, Look, App icon. It matches the theme until one is picked by hand. On Automatic it stays light
rather than changing twice a day, except black and gold, which is black.

## Changing the picture

Edit the colours or shapes in `Tools/make_hill_icons.py` and run it. It writes every `ic_hill_*` and
`ic_launcher*` file. `AppIconTest` fails if the colours drift from the themes in `Look.kt`.

## Things that bite

- **Never rename an alias.** Phones remember which icon was on by name. Rename that one and the app
  disappears from the home screen. Blue is still called `IconNavy` for this reason.
- **Android closes the open screen when the icon changes.** So it changes two seconds after leaving the
  app, not if you come straight back, and not while a file or photo picker is open. The strap connection
  is not touched.
- **Notifications open `MainActivity`, not the icon.** One that was already showing would otherwise point
  at an icon that is switched off, and do nothing.

Tried on Android 14 with the Pixel home screen, where the icon keeps its place. Other home screens may
move it.
