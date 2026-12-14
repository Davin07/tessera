# Tessera

A blunt memento mori in weeks, for Android. Every week of a life is one
tile — *tessera*, Latin for a single tile of a mosaic — 52 to a row, one row
per year, out to an assumed lifespan (default 90, so 4,680 tiles).

Inspired by an Instagram reel ("visualize your time") showing a printed
90-year life-in-weeks chart on a door, with the advice to hang it up, mark
each week, and ask what is important.

## Screens

Three tabs, and one ritual that opens over them.

- **This week.** The week you are in, in human numbers: weeks lived, weeks
  to come if you reach the age you chose, and how much of that life is lived.
  A card appears when last week is still unmarked, with one action: place the
  tile. Below it, the year you are inside, 52 tiles, and every tile opens its
  week.
- **Reflect.** A full-screen ritual, opened from the unmarked-week card, the
  Sunday notification, or any week's sheet. Choose a crayon and colour the
  finished tile in by hand, stroke by stroke, until the paper is covered;
  then pick the word for how it felt and leave one line. Place the tile, and
  it keeps its colour in every grid.
- **Your life.** The whole mosaic on one screen, full bleed: every year a
  row, every week a tile, coloured tiles included. Tap a row to open its
  year as a sheet; any week in that year opens its own sheet.
- **Settings.** Born, week start, horizon, Sunday reminder, the story of the
  name, and starting again. A short grouped list, not an essay.
- **Week sheet.** Every tile opens the same sheet: the week and its dates,
  the year at a glance, the mood and line left on it, and the way back into
  the ritual.

## The look

Porcelain and ink, one copper accent, a serif that is allowed to be quiet.
Display is regular serif; figures are light sans and tabular. Paper grain,
soft shadows and a floating dock carry the surface; light and dark are both
first-class. The icon is the ritual in one mark: a copper tile, coloured in.

## Widget

Glance widgets in two sizes:

- **Small (2 by 2).** Week number, the current tile, age, weeks left, and
  this year's 52 tiles as a vertical strip.
- **Medium (4 by 2).** Week number, date, age and progress above this
  year's 52 tiles, with the unmarked week called out.

The widget reads the same on-device DataStore state as the app and refreshes
daily and on every change.

## The name

*Tessera* (Latin): a small tile of stone or glass, set one by one into a
mosaic; also a token kept as a pledge. A mosaic is made one tile at a time;
a life, one week at a time.

*Memento mori* — remember that you must die. Not as a threat: as a reminder
to spend the tiles well.

## Assumptions, stated plainly

- The lifespan is an assumption for the size of the mosaic, **not a
  prediction**. The UI says "if you reach 90", never "you have N weeks left"
  as fact.
- A tile is one calendar week, starting Sunday or Monday as you choose. The
  week you were born in is tile one, even if it is partial. Rows are 52
  weeks (364 days), so they drift a few days against birthdays over a
  lifetime — the same simplification as the printed chart.
- Everything is stored only on the phone (DataStore). No account, no
  network, no analytics.

## Build

Requires JDK 17+ and Android SDK 34 (platforms + build-tools).

```bash
./gradlew :app:testDebugUnitTest :app:assembleDebug
```

The debug APK lands at `app/build/outputs/apk/debug/app-debug.apk`.
Install with `adb install -r app-debug.apk`, or open the project in Android
Studio and run it.

Package: `com.tessera.app` · minSdk 26 · Kotlin 2.0.20 · Compose · Glance 1.1.0
