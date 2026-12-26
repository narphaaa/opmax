<p align="center">
  <img src="docs/assets/logo.svg" alt="" width="96">
</p>

<h1 align="center">Opmax</h1>

<p align="center">
  Your WHOOP strap, without the subscription.<br>
  Everything stays on your phone.
</p>

<p align="center">
  <img src="docs/assets/screens.png" alt="Today, Body, Heart, Sleep and Recovery in the black and gold theme" width="100%">
</p>

Opmax reads your strap over Bluetooth and works out your recovery, sleep and activity on the phone. There is
no account, no server and no tracking. The app is free.

It is not made by or connected to WHOOP, and it is not a medical device.

## What it does

- **Today** shows how ready you are and why, in one screen
- **Sleep** with stages, and how it compares with your last few weeks
- **Heart rate** live and through the day, with heart variability, breathing, blood oxygen and skin temperature
- **Workouts** with a live heart rate zone
- **History** you can drag through, and a PDF to show someone
- Four themes in light and dark, with an app icon to match
- Brings in your history from a WHOOP export, Apple Health, Health Connect or a backup from another app

## Straps

| | |
|---|---|
| WHOOP 4.0 | works |
| WHOOP 5.0 and MG | works, with a few readings still being figured out: see the [protocol notes](docs/PROTOCOL_WHOOP5.md) |

Only one app can use a strap at a time, so close the WHOOP app or any other strap app first.

## Install

Android 8 or newer.

1. Download `opmax.apk` from [Releases](https://github.com/narphaaa/opmax/releases). There isn't one yet, so
   for now you have to build it.
2. Open it on your phone and allow the install.
3. Follow the setup. It takes about a minute, then wear the strap overnight.

The iPhone, Mac and Watch code is in this repo too, but it doesn't have the new design yet and there are no
downloads for it.

## Build it

```
git clone https://github.com/narphaaa/opmax.git
cd opmax/android
./gradlew :app:assembleFullDebug
```

You need JDK 17 and the Android SDK. `:app:assembleDemoDebug` makes a version with made-up data that never
touches a strap. More in [docs/ANDROID.md](docs/ANDROID.md) and [docs/BUILD.md](docs/BUILD.md).

## Your data

It sits in a database on your phone and goes nowhere unless you send it. The few things that can use the
internet are off until you turn them on, and [every one is listed](docs/PRIVACY_SECURITY.md#11-network-paths-canonical-inventory).
Backups aren't encrypted, so keep them somewhere private.

## Something wrong?

[Open an issue](https://github.com/narphaaa/opmax/issues) and add the strap log from Settings.

## Credits and licence

Opmax is built on [Noop](https://github.com/ryanbr/noop) by ryanbr and contributors, and most of the code is
theirs. The strap protocol comes from [my-whoop](https://github.com/johnmiddleton12/my-whoop) and
[goose](https://github.com/b-nnett/goose). Everyone is in [ATTRIBUTION.md](ATTRIBUTION.md).

The source is open to read, change and share, but not to sell: [PolyForm Noncommercial 1.0.0](LICENSE).

> Required Notice: Copyright 2026 NoopApp
