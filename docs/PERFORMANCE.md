# Speed and size

Measured on the same emulator, demo data, middle of six runs. "Work" is the app's own work. Waiting for the
graphics chip is left out, because an emulator's is slow in ways a phone's isn't.

| | 1.0.4 way | Just installed | After the first night |
| --- | --- | --- | --- |
| Download | 22.4 MB | 8.9 MB | 8.9 MB |
| Work to open | 184 ms | 142 ms | 114 ms |
| Longest hitch on the first scroll | 11.7 ms | 6.4 ms | 3.1 ms |

A 120 Hz phone shows a new picture every 8 ms, so anything longer than that can be seen as a stutter.

## What does it

- **R8** (`isMinifyEnabled`, `isShrinkResources` in `app/build.gradle.kts`) takes out code nobody calls. Names are
  kept, so a crash report still says where it happened.
- **The baseline profile** (`app/src/main/baseline-prof.txt`) lists what runs when the app opens and when you move
  between the main screens. Android compiles that the first night instead of working it out over days.
- **Permissions are only asked for when one is missing.** Asking for what is already allowed opened Android's
  permission screen for a blink on every start.

## The crash that comes with R8

R8 was off before this because the app closed right after the terms screen, without a trace. This is why:

```
java.lang.IllegalStateException: CompositionLocal LocalLifecycleOwner not present
```

The lifecycle library looks for one Compose function by its name. R8 can't see that and removes it. One rule in
`app/proguard-rules.pro` keeps it. Anything else found by name at runtime needs a rule there too.

## After changing a library or those rules

Build an optimised demo, which installs beside the real app:

```bash
cd android
./gradlew :app:assembleDemoRelease -PstagingRelease
```

Install it, go through setup once by hand (that is where it used to crash), then:

```bash
python3 Tools/android/walk.py  app.opmax.demo.staging   # opens every screen, says if one crashes
python3 Tools/android/speed.py app.opmax.demo.staging   # needs adb root
```

`walk.py <package> 1/3` does a third of the screens, so the parts can be run one after another. Compare speed with
the build before yours on the same emulator. One number alone says nothing.

After adding a main screen, record the profile again with `Tools/android/baseline_profile.py`. It says at the top
what it needs.
