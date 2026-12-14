# Tessera

A blunt memento mori in weeks, for Android. Every week of a life is one
tile — *tessera*, Latin for a single tile of a mosaic — 52 to a row, one row
per year, out to an assumed lifespan (default 90, so 4,680 tiles).

Inspired by an Instagram reel ("visualize your time") showing a printed
90-year life-in-weeks chart on a door, with the advice to hang it up, mark
each week, and ask what is important.

| This week | Your life |
| --- | --- |
| ![This week](docs/home.png) | ![The whole mosaic](docs/life.png) |

| The moment a week becomes yours | The same app at night |
| --- | --- |
| ![A finished watercolour tile](docs/wash.png) | ![Home in dark mode](docs/home-dark.png) |

## Screens

Three tabs, and one ritual that opens over them.

- **This week.** The week you are in, in human numbers: weeks lived, weeks
  to come if you reach the age you chose, and how much of that life is lived.
  A card appears when last week is still unmarked, with one action: place the
  tile. Below it, the year you are inside, 52 tiles, and every tile opens its
  week.
- **Reflect.** A full-screen ritual, opened from the unmarked-week card, the
  Sunday notification, or any week's sheet. Pick the word for how the week
  felt — each feeling is a pigment — and paint the week's tile with a wet
  brush. The washes mix where they meet while the paper is wet, the water
  gathers at the drying edge, and the sheet dries; cover the paper and the
  tile is yours to place. The painting is stored as the strokes, so the same
  wash is redrawn at every size: the year strip, the whole-life mosaic, and
  the widget.
- **Your life.** The whole mosaic on one screen, full bleed: every year a
  row, every week a tile, painted weeks included. Tap a row to open its
  year as a sheet; any week in that year opens its own sheet.
- **Settings.** Born, week start, horizon, Sunday reminder, the story of the
  name, and starting again. A short grouped list, not an essay.
- **Week sheet.** Every tile opens the same sheet: the week and its dates,
  the year at a glance, the feeling and line left on it, and the way back
  into the ritual.

## The look

Porcelain and ink, with the feeling's own pigment as the only strong colour.
Display is a regular serif; figures are light sans and tabular. Paper grain,
soft shadows and a floating dock carry the surface. The tile is the one
object that behaves like paper: watercolour density is stored as pigment
absorption and read back through Kubelka-Munk, so two feelings laid in the
same wet wash mix like paint instead of one covering the other. Light and
dark are both first-class, and the widget follows the launcher's theme.

## Widget

Glance widgets in two sizes:

- **Small (2 by 2).** Week number, the current tile, age, weeks left, and
  this year's 52 tiles as a vertical strip.
- **Medium (4 by 2).** Week number, date, age and progress above this
  year's 52 tiles, with the unmarked week called out.

Painted weeks show their painting in the widget's strip. The widget reads
the same on-device DataStore state as the app and refreshes daily, on every
change, and when the app opens.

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

## Release signing

The checked-in build configuration produces an **unsigned** release APK.
Signing is opt-in and never committed:

1. Create a keystore (or use an existing one) outside the repository:
   ```bash
   keytool -genkeypair -keystore tessera-release.jks -storetype PKCS12 \
     -alias tessera -keyalg RSA -keysize 4096 -validity 10950
   ```
2. Put a `signing.properties` next to the keystore, or anywhere, and point
   `TESSERA_SIGNING_PROPERTIES` at it:
   ```properties
   storeFile=tessera-release.jks
   storePassword=…
   keyAlias=tessera
   keyPassword=…
   ```
   A relative `storeFile` is resolved against the properties file. The
   simplest local workflow is a `signing.properties` at the repository root;
   both that file and any `*.jks` / `*.keystore` are gitignored.
3. Build:
   ```bash
   TESSERA_SIGNING_PROPERTIES=/path/to/tessera-keystore.properties \
     ./gradlew :app:assembleRelease
   ```
   Without a properties file the same task succeeds and writes an unsigned
   APK.

The signed `0.1.1` APK is attached to the
[releases](https://github.com/Davin07/tessera/releases) page. It is signed
with the certificate whose SHA-256 is
`05:B5:DA:F4:20:F0:9E:2A:4A:F9:DE:A0:34:E3:86:BF:4B:94:9E:AC:2D:1D:26:E2:69:AE:7D:64:3D:3B:AF:14`
(`apksigner verify --print-certs`). A phone that already has a
differently-signed build installed must uninstall it first; moving between
signatures cannot keep app data.

Package: `com.tessera.app` · minSdk 26 · Kotlin 2.0.20 · Compose · Glance 1.1.0

## License

[MIT](LICENSE) © 2026 Davin07
