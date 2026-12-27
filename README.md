# Patro

A small offline Nepali (Bikram Sambat) and English calendar for Android 8.0 and later.
Kotlin and standard Android Views, with no third-party runtime libraries, ads or analytics.

- Month view with BS and AD days, tithi, holidays and events, BS 2000–2090
- BS ↔ AD conversion ("Go to date")
- A silent notification with today's BS date in Nepali and English letters, and the BS day
  number in Nepali digits as its status bar icon
- Your own events, hidden events and tithi corrections
- Extra data from HTTPS URLs or files
- Nepali and English, light and dark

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

```sh
adb install -r app/build/outputs/apk/release/app-release.apk
```

Or copy the APK to the phone and open it; Android asks you to allow installs from that app.

On Xiaomi, Oppo, Vivo and Realme phones, allow "Autostart" for Patro and remove its battery
restriction if the date doesn't change at midnight or after a restart.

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
4. Raise `versionCode` in `app/build.gradle.kts`, run the tests, and build and install the release.

The same file also works without rebuilding: add it in the app under Settings → Data sources,
from a file or an HTTPS URL. A source file may also be a list of year objects.

## How data is combined

For each event ID and each tithi, the highest layer wins: your edits, then your sources from top
to bottom, then the built-in data. A downloaded file is checked completely before it replaces the
saved copy; if anything is wrong, the old copy stays and Settings shows the error.
