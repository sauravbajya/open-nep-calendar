# Patro

A small offline Nepali (Bikram Sambat) and English calendar for Android 8.0 and later.
Kotlin and standard Android Views, with no third-party runtime libraries, ads or analytics.

- Month view with BS and AD days, tithi, holidays and events, BS 2000–2090
- BS ↔ AD conversion ("Go to date")
- A silent notification with today's BS date in Nepali and English letters, and the BS day
  number in Nepali digits as its status bar icon
- Your own events, hidden events and tithi corrections
- Extra data from HTTPS URLs or files
- Nepali and English
- Light, dark, like the system, or automatic by the time of day (light from 6 AM to 6 PM)
- Ten themes, each with a light and a dark version: Classic, Big day, Moon, Season,
  Gruvbox, Catppuccin, Material You (your wallpaper's colours from Android 12), Osaka Jade, Retro and 8-bit
- Updates itself from this repo's releases, after asking you

Where the calendar data comes from, and what is still unconfirmed, is in
[DATA_SOURCES.md](DATA_SOURCES.md).

## Build

You need JDK 21 and the Android SDK (platform 37, build-tools 37). Point `local.properties`
at the SDK (`sdk.dir=/path/to/Sdk`) or set `ANDROID_HOME`.

```sh
./gradlew testDebugUnitTest     # tests
./gradlew assembleDebug         # app/build/outputs/apk/debug/app-debug.apk
./gradlew assembleRelease       # app/build/outputs/apk/release/
```

If Gradle downloads time out on a network with broken IPv6, set
`GRADLE_OPTS=-Djava.net.preferIPv4Stack=true`.

### Signing

Release builds are signed when `keystore.properties` exists in the project root. It is
ignored by git, as is any `*.jks` file:

```properties
storeFile=/absolute/path/to/patro-release.jks
storePassword=...
keyAlias=patro
keyPassword=...
```

To create a key:

```sh
keytool -genkeypair -keystore patro-release.jks -storetype PKCS12 -alias patro \
  -keyalg RSA -keysize 4096 -validity 12000
```

**Back up both the `.jks` file and the passwords**, somewhere other than this computer: for
example, the file in encrypted storage and the password in a password manager. Android only
installs an update signed with the same key. If the key is lost, the app has to be uninstalled
first, which deletes your edits (export them in Settings beforehand).

## Install

Download the APK from the [latest release](https://github.com/sauravbajya/open-nep-calendar/releases/latest)
and open it on the phone. Android asks you to allow installs from the app you opened it with.
Or, from a computer:

```sh
adb install -r app/build/outputs/apk/release/app-release.apk
```

On Xiaomi, Oppo, Vivo and Realme phones, allow "Autostart" for Patro and remove its battery
restriction if the date doesn't change at midnight or after a restart.

## Updates

⋮ → Updates has "Check for updates", a daily automatic check (on by default) and "Update over
Wi-Fi only" (on by default). The automatic check only shows a notification; nothing is downloaded
or installed until you tap it. The check downloads one small file from GitHub and sends nothing
about you or your calendar. With "Wi-Fi only" on, automatic checks wait for an unmetered network
and a download over mobile data asks first.

To publish a version, raise `versionCode` and `versionName` in `app/build.gradle.kts`, commit,
push, and run:

```sh
tools/release.sh "What changed"
```

It runs the tests, builds the signed APK and creates the GitHub release with the APK and the
`update.json` the app looks for. It needs `keystore.properties` and a signed-in `gh`.

## Yearly data update

Each BS year has one file, `data/assets/years/<year>.json`:

```json
{
  "schemaVersion": 1,
  "year": 2084,
  "status": "official",
  "source": "where this data came from",
  "monthDays": [],
  "events": [
    { "id": "nava-barsha", "date": "2084-01-01", "nameNe": "नयाँ वर्ष", "nameEn": "Nepali New Year", "holiday": true }
  ],
  "tithi": {}
}
```

| Field | Meaning |
|---|---|
| `status` | `official`, `provisional` or `unofficial`. Anything but `official` is shown as provisional. |
| `monthDays` | 12 month lengths, or empty to use the built-in table. |
| `events[].id` | Stable ID. Keep it the same every year; higher layers use it to change or hide the event. |
| `events[].hidden` | `true` hides the event with this ID from lower layers. |
| `events[].noteNe`, `noteEn` | Optional notes. |
| `tithi` | Optional corrections: 1–15 Shukla Paksha (15 = Purnima), 16–30 Krishna Paksha (30 = Aunsi). Days left out are calculated. |

When the government publishes the holidays for a new year in Nepal Rajpatra (for 2083 that was
2082-11-18):

1. Check the month lengths against the published panchang. If they differ, edit
   `data/bs-month-days.csv`, set the year's status to `verified`, and run `python3 tools/gen_table.py`.
2. Add `data/assets/years/<year>.json`. Don't guess dates that aren't published; leave them out.
3. Record the sources and any conflicts in `DATA_SOURCES.md`.
4. Publish a new version (see Updates).

The same file also works without rebuilding: add it in the app under Settings → Data sources,
from a file or an HTTPS URL. A source file may also be a list of year objects.

## Themes

`Look` in `ui/Skin.kt` lists the themes and their styles; the colours are in `res/values/looks.xml`.
`ui/CellArt.kt` draws the day cells, `ui/DayCard.kt` the details, and `MainActivity.header` the top.
`Ui.raise` gives cards their shadows when "Shadows and depth" is on in Settings (off by default), and `Tray` paints the date notification in the theme's colours.

Debug builds are a separate app (`np.bajra.patro.debug`), so they install next to the released one.

### Fonts

Subsets of these fonts are in `app/src/main/res/font`, under the
[SIL Open Font License 1.1](data/assets/OFL.txt): Anek Devanagari (The Anek Project Authors),
Baloo 2 (The Baloo 2 Project Authors), Khand (Indian Type Foundry), Devanagari Pixel
(Shankar Sivarajan) and VT323 (The VT323 Project Authors).

## How data is combined

For each event ID and each tithi, the highest layer wins: your edits, then your sources from top
to bottom, then the built-in data. A downloaded file is checked completely before it replaces the
saved copy; if anything is wrong, the old copy stays and Settings shows the error.
