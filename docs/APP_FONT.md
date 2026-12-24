# The app's font (Android)

The app uses [Geist](https://github.com/vercel/geist-font) for headings, text, numbers, chart labels and the PDF report.
Home-screen widgets and notifications use the phone's own font, because Android draws those.

To change it:

1. Replace `android/app/src/main/res/font/geist.ttf` with a variable font (one file holding every weight).
2. Point `appFont` in `ui/Theme.kt` at the new file.
3. Swap the licence in `assets/licenses` and the entry in `NOTICE`.
4. Run `python3 Tools/test_app_font.py`.

The test checks that the font has every letter our languages use, equal-width digits so live numbers don't jiggle,
and a licence that ships with the app. Chinese and a few symbols fall back to the phone's font.
