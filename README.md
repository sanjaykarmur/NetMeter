# NetMeter: Data usage history

**Know every byte. Track every app.**

NetMeter is an offline Android app (Kotlin, Jetpack Compose) that shows how much mobile data
and Wi-Fi each app has used. It reads the per-app history that Android itself keeps, so it can
show usage **from before NetMeter was installed**, as far back as your device still has records.

- Package: `com.matrix.netmeter` · minSdk 28 (Android 9) · targetSdk 36
- No ads, no account, no analytics. There is **no INTERNET permission**, so the app cannot
  send anything anywhere.
- Light and dark themes follow the system setting.

---

## Contents

1. [Features](#features)
2. [How the history is read (and what is never done)](#how-the-history-is-read)
3. [Building the APK](#building-the-apk)
4. [First run](#first-run)
5. [Permissions](#permissions)
6. [Architecture](#architecture)
7. [Known limitations](#known-limitations)
8. [Testing](#testing)
9. [Device test plan](#device-test-plan)
10. [Development phases](#development-phases)
11. [Licences](#licences)

---

## Features

**Dashboard**
- Three tabs: **ALL**, **MOBILE DATA** and **WIFI**. Each tab keeps its own list, search text
  and sort order.
- Date range: Today, Yesterday, Last 7 days, Last 30 days, All history, or a custom start and
  end date. The custom picker only offers days between the earliest available record and
  today, so you can't pick future dates or days with no data.
- "Historical data available from: *date*". This is the real earliest day that has records on
  this device, never an assumed retention period.
- A summary card shows the total, downloaded and uploaded amounts, mobile vs Wi-Fi,
  foreground vs background, and how many apps used data. Below it is a daily chart.
- Each app row shows the icon, name, total, downloaded, uploaded, foreground and background.
- Rows are grouped into sections:
  - **Installed** (user and system apps).
  - **Uninstalled** (removed apps).
  - **Unidentified** (user IDs no app owns).
- **Search** is instant and case-insensitive. It matches app names and package names, has a
  clear button, and shows a friendly message when nothing matches.
- **Sort:** highest usage first (default), lowest first, or name A–Z.
- Pull to refresh, or use the refresh button.

**App details**
- Shows the icon, name, package, UID and badges (system, shared UID, uninstalled, and so on).
- Totals for the selected period: mobile, Wi-Fi, downloaded, uploaded, foreground and
  background. When a value is not available, it says "Not available" and never 0.
- A usage history chart that can be filtered to all networks, mobile or Wi-Fi.
- "All available history" for the app, plus the date of its first record.
- An explanation for special records: removed apps, shared UIDs, Android OS (with its UID
  list), tethering, SDK Runtime, isolated processes and unknown UIDs.
- An "Open app info" shortcut.

**Analytics**
- Overall, mobile and Wi-Fi consumption charts.
- Mobile vs Wi-Fi.
- Daily breakdown of downloads and uploads.
- Download vs upload.
- Foreground vs background.
- Highest-consuming apps.
- Busiest day and daily average.

Days with no records are drawn hatched, and incomplete days are marked with a ring, so missing
data is never shown as zero. Tap a bar to see its exact values.

**Data & privacy (settings)**
- Usage Access status and a shortcut to manage it.
- When Android's per-app history starts on this device, the length of its recording blocks,
  and when the data was last read.
- NetMeter's own saved history: an on/off switch and a delete option.
- Privacy notes and how the data is read.
- Version and font licence.

## How the history is read

NetMeter's numbers come from one source: `NetworkStatsManager`. These are the same per-UID
records Android Settings uses for its data usage screens.

1. **Discover.** For each network (mobile, Wi-Fi), `querySummary(..., 0, now + 24h)` lists every
   UID and app state that has traffic in Android's history.
2. **Read history.** For each UID and state, `queryDetailsForUidTagState(..., TAG_NONE, state)`
   returns Android's stored blocks ("buckets").
   - `TAG_NONE` totals are used, so tagged sub-traffic is never counted twice.
   - Queries run 4 at a time.
3. **Split into days.** Each bucket is divided between local calendar days in proportion to
   time, which is how Android apportions its own totals. Integer rounding keeps the byte sum
   exact.
   - The bucket that is still being recorded is spread only over the time that has passed.
   - Buckets that lie in the future are skipped.
4. **Coverage.** The earliest bucket that contains traffic marks the start of the available
   history. That first day is marked *incomplete*, because Android may have deleted its earlier
   hours. Days before it are *unavailable*, not zero.
5. **Identify owners.** Each UID is mapped to the app that owns it:
   - **Installed packages**, including packages kept after an uninstall
     (`MATCH_UNINSTALLED_PACKAGES`).
   - **Shared UIDs.** These are shown as one combined entry, because Android cannot split
     traffic between apps that share a UID.
   - **System UIDs below 10000** are grouped as "Android OS", as Settings does.
   - **Special UIDs:**
     - Android's "Removed apps" aggregate (`UID_REMOVED`).
     - Tethering (`UID_TETHERING`).
     - SDK Runtime sandboxes.
     - Isolated processes.
   - **Unknown UIDs** are listed under "Unidentified". **An app name is never guessed.**
6. **Optional private archive** (on by default, can be turned off):
   - **What is saved.** Days that have fully settled (they ended at least 24 h ago, and every
     query for that network succeeded) are copied into a local Room database. App identities
     are saved alongside.
   - **Why.** Days that Android later deletes stay visible. An app uninstalled *after* NetMeter
     saw it keeps its name.
   - **No double counting.** Each (day, network) comes from exactly one source: the archive if
     that day was archived, otherwise Android's live data.
   - **When it runs.** A daily WorkManager job (battery-not-low constraint) and each app launch.

What NetMeter never does:
- It never fabricates, estimates or interpolates usage.
- It never fills gaps.
- It never attributes an unidentified UID to an app.
- It never claims a fixed retention period.
- It doesn't use root, ADB, privileged or signature permissions, device admin, a VPN, or
  packet capture.

The engine is covered by JVM unit tests (see [Testing](#testing)).

## Building the APK

### Requirements
- JDK 17 or newer.
- Android SDK with **Platform 36** and **Build-Tools 35+**. Android Studio installs these
  automatically.
- The Gradle wrapper (8.14.3) is included. AGP 8.13, Kotlin 2.2.

### Android Studio
1. **File › Open** and select this folder. Wait for the Gradle sync.
2. Select the `app` run configuration and press **Run** to install on a connected device.
3. For an APK: **Build › Generate App Bundles or APKs › Generate APKs** (debug), or
   **Build › Generate Signed App Bundle or APK** (release).

### Command line
```bash
# Point Gradle at your SDK once (Android Studio does this for you):
echo "sdk.dir=/path/to/Android/sdk" > local.properties

./gradlew assembleDebug
# -> app/build/outputs/apk/debug/app-debug.apk  (installable as-is)

./gradlew testDebugUnitTest lintDebug   # unit tests + lint
```

### Signed release APK
1. Create a keystore once:
   ```bash
   keytool -genkeypair -v -keystore netmeter-release.jks -alias netmeter \
           -keyalg RSA -keysize 4096 -validity 10000
   ```
2. Create `keystore.properties` in the project root. It is git-ignored, so never commit it.
   ```properties
   storeFile=netmeter-release.jks
   storePassword=your-store-password
   keyAlias=netmeter
   keyPassword=your-key-password
   ```
3. Build:
   ```bash
   ./gradlew assembleRelease
   # -> app/build/outputs/apk/release/app-release.apk  (minified with R8, resources shrunk)
   ```
   Without `keystore.properties`, the release build is produced unsigned
   (`app-release-unsigned.apk`). Sign it with `apksigner` before installing.

Install with `adb install app-release.apk`, or copy the APK to the phone and open it. ADB is only
a way to install; the app never needs it.

## First run

1. NetMeter explains what Usage Access is for and shows the steps.
2. **Open Settings** takes you to NetMeter's own Usage Access page where the device supports
   that (Android 10+), and to the Usage Access list otherwise. Turn on *Permit usage access*.
3. Come back. NetMeter re-checks automatically when it returns to the foreground, or you can
   tap *I've turned it on*.
4. If access is later revoked, NetMeter notices on the next resume and returns to the
   onboarding screen with a "revoked" notice. No stale numbers are shown as current.

## Permissions

| Permission | Why | Granted by |
|---|---|---|
| `PACKAGE_USAGE_STATS` | Lets `NetworkStatsManager` return per-app history. | The user, in Settings › Special app access › Usage access. |
| `QUERY_ALL_PACKAGES` | Lets NetMeter map UIDs to app names and icons. This includes services with no launcher icon and packages kept after an uninstall. | Install time (Android 11+). |
| `RECEIVE_BOOT_COMPLETED`, `WAKE_LOCK`, `ACCESS_NETWORK_STATE` | Merged in by WorkManager for the daily archive job. | Install time (normal permissions). |

`READ_PHONE_STATE` is **not** needed. A `null` subscriber ID selects all mobile networks,
including SIMs that are no longer inserted. `INTERNET` is deliberately absent.

**Google Play note:** `QUERY_ALL_PACKAGES` requires a permissions declaration on Play. Network
usage monitoring is a core purpose that needs broad package visibility. Usage Access must be
enabled by the user, and the app should explain it, which the onboarding does.

## Architecture

```
app/src/main/java/com/matrix/netmeter/
├── core/                 UsageCounters (fixed-stride LongArray), DayRange, DayMath
├── data/
│   ├── stats/            NetworkStatsGateway (+ Android implementation), LiveHistoryCollector, DayBinner
│   ├── apps/             AppResolver (UID → identity), AppIdentity, AppIconLoader
│   ├── dataset/          DatasetBuilder (live + archive merge), UsageDataset/Coverage, UsageQueries
│   ├── archive/          Room database, HistoryArchive, ArchivePlanner, ArchiveWorker (WorkManager)
│   ├── access/           Usage Access detection and settings intents
│   ├── Preferences.kt    sort order, archive switch, idle apps
│   └── UsageRepository.kt  single source of truth (StateFlow<LoadState>)
├── ui/
│   ├── theme/            Liquid Glass colours, Inter typography, light/dark
│   ├── components/       glass surfaces, segmented tabs, cards, app icon, notices
│   ├── charts/           Canvas charts: stacked bars, trend area, split bars, ranked bars
│   ├── dashboard/        tabs + pager, summary, search/sort, rows, range controls
│   ├── details/  analytics/  settings/  onboarding/  navigation/
│   ├── ScreenModels.kt   pure mapping from dataset to screen models
│   └── MainViewModel.kt
├── AppGraph.kt           manual dependency wiring
├── NetMeterApp.kt
└── MainActivity.kt
```

- **Reading.** Android is read on `Dispatchers.IO`, and the dataset is built on
  `Dispatchers.Default`. A mutex serializes refreshes. Results stay in memory and are refreshed
  on launch, on pull-to-refresh or the refresh button, and on return to the app when the data
  is more than 5 minutes old or the day or time zone has changed.
- **Errors.**
  - A `SecurityException` sends the app back to onboarding.
  - Any other failure is shown as a banner, together with the last good data.
  - A network whose summary query fails is marked *unreadable*, never zero.
  - If only some of its queries fail, it is marked *incomplete*.
- **Performance on Android 9.** The liquid background blurs with `RenderEffect` on Android 12+
  only. Older devices draw a static gradient with soft colour pools, and glass cards use
  translucent fills, so there is no runtime blur cost.

## Known limitations

These are set by Android or the device maker, not by NetMeter:

- **How far back history goes depends on the device.** AOSP's defaults keep per-app history
  for about 90 days, but manufacturers can change this, and some reset it after an OS update.
  NetMeter shows the real earliest date and never promises a period.
- **Apps uninstalled before NetMeter saw them cannot be named.** When an app is uninstalled,
  Android moves its history into one "Removed apps" record and drops the app's identity.
  NetMeter shows that combined record as it is. Android also stores it without a
  foreground/background split, so the split is shown as not available.
- **Apps uninstalled after NetMeter archived them** keep their name for the days NetMeter
  saved. For days Android still holds, the same bytes appear under "Removed apps" in Android's
  data. NetMeter takes each day from one source only, so nothing is counted twice.
- **Shared UIDs** (several packages under one Linux user ID) can't be split, and are shown as one
  entry.
- **Work profiles and other users** aren't visible. Usage Access only covers the current user.
- **Only mobile and Wi-Fi are shown.** Ethernet, Bluetooth PAN and USB networks aren't
  included. Traffic through a VPN is reported as Android attributes it, which varies between
  Android versions.
- **Freshness.** Android records traffic in blocks (often 2 hours) and polls the kernel
  periodically. Very recent traffic can appear a few minutes late. The block currently being
  recorded is spread over the time elapsed so far.
- **Foreground/background split.** Android records it from Android 7 onward. If a device never
  reports foreground traffic, NetMeter shows the split as "not reported by this device" instead
  of showing everything as background.
- **Time zones.** Days are computed in the current time zone. Archived days keep the boundaries
  of the zone they were saved in.
- **Background archive.** Aggressive battery managers on some OEMs (for example MIUI or
  EMUI/HarmonyOS) can delay WorkManager. The archive still updates each time NetMeter is
  opened.

## Testing

What was verified in the development environment:

- `./gradlew testDebugUnitTest`: **43 tests, all passing.**
  - **35 JVM unit tests** for the data engine:
    - Day binning: proportional splits, midnight-crossing buckets, conservation of bytes, the
      active bucket, and future buckets.
    - The collector: discovery, foreground/background/unspecified states, failure handling,
      and SecurityException propagation.
    - Merging live and archive data with no double counting.
    - Coverage and partial days.
    - Archive planning.
    - Queries: search, sort, ranges, binning, splits, and the foreground/background chart
      matching the split.
    - Byte formatting.
  - **8 Robolectric UI tests** (`app/src/test/.../ui/`). These run the real app (repository,
    resolver, Room archive, every screen) against a fake `NetworkStatsGateway`. That fake
    exists only in the tests and serves fixed buckets for a few made-up packages.
    - They cover the dashboard, sections, search with match and no-match, the MOBILE DATA
      tab, app details, analytics, settings, dark theme, and the access-revoked onboarding.
    - Each test saves screenshots to `app/build/ui-screenshots/` for visual review.
    - The first run downloads Robolectric's Android runtime from Maven Central.
- `./gradlew lintDebug`: no errors. The remaining warnings are dependency-version notices.
- `./gradlew assembleDebug assembleRelease`: both build. The release build is minified with R8
  (about 4 MB).

**Not done here:** the app has **not** been run on a physical device or an emulator. The
build environment had no hardware virtualization. The Robolectric tests exercise the UI and
data flow, but not the real `NetworkStatsManager` or the system Usage Access screen, or the
behaviour of specific OEM builds. The device test plan below still has to be carried out
before release.

## Device test plan

Run on at least one device per row. Pixel or other AOSP-like devices first, then OEM skins.

| Android | API | Suggested devices | Focus |
|---|---|---|---|
| 9 Pie | 28 | Samsung A-series, Xiaomi (MIUI 10/11) | minSdk; `checkOpNoThrow` path; no blur; performance of glass UI |
| 10 | 29 | Pixel 3/4, OnePlus | Usage Access deep link to NetMeter's own page |
| 11 | 30 | Pixel, Samsung One UI 3 | `QUERY_ALL_PACKAGES` visibility, package names |
| 12 / 12L | 31/32 | Pixel 6, Samsung | Blur background, Material You off (fixed palette) |
| 13 | 33 | Pixel 7, Samsung | SDK Runtime UIDs, themed (monochrome) icon |
| 14 | 34 | Pixel 8, Xiaomi HyperOS | Back navigation, OEM stats retention |
| 15 / 16 | 35/36 | Pixel 9 | Edge-to-edge enforcement, targetSdk 36 behaviour |

Test cases:
1. **Fresh install on a phone with months of use:**
   - The "available from" date is well before the install date.
   - Totals for the last 30 days match Settings › Network › Data usage within rounding.
   - Settings uses the same decimal units.
2. **Usage Access:**
   - Deny it: onboarding shows.
   - Grant it in Settings, then return: data loads without restarting.
   - Revoke it while the app is in the background: on return, onboarding shows the "revoked"
     notice.
3. **Mobile vs Wi-Fi:**
   - Download a known file on each network.
   - Check that the correct tab and app increase, with download larger than upload.
4. **Dual SIM / swapped SIM:** usage from a removed SIM still appears under Mobile.
5. **Foreground/background:**
   - Stream video in the foreground, then sync in the background.
   - Check the split on the app's details screen.
6. **Uninstall:**
   - Uninstall an app that has usage. Its history appears under "Removed apps", or under its
     own name if NetMeter archived those days.
   - Totals don't increase.
7. **Shared UID / system:**
   - Check the "Android OS" UID list.
   - Shared-UID entries list all their packages.
8. **Hotspot:** tether a laptop. The usage appears under "Hotspot & tethering".
9. **Date ranges:**
   - Try every preset and a custom range.
   - A range that starts before the history start shows the "earliest available" notice.
   - Future dates can't be picked.
10. **Search and sort:** per-tab independence, the clear button, and the "no results" message.
11. **Reboot:**
    - Data is still there after a reboot.
    - The daily archive job keeps running. Check **Settings › Days saved by NetMeter** the next
      day.
12. **Time zone change / midnight:** the app refreshes on resume, and "Today" moves to the new
    day.
13. **Dark/light:** switch the system theme while the app is open. All screens and charts stay
    readable.
14. **Performance:**
    - Scroll smoothly with more than 300 apps on an Android 9 device.
    - The first load shows progress.
15. **No network access:** confirm the installed APK has no INTERNET permission:
    `aapt2 dump permissions app-release.apk`.

## Development phases

1. **Toolchain and skeleton:** Gradle, the manifest with minimal permissions, theme and icons.
2. **History engine:** gateway, collector and day binner, with unit tests against fake Android
   data.
3. **Identification:** the UID resolver for packages, shared UIDs, system UIDs, special UIDs,
   SDK sandbox and isolated UIDs, plus archived names.
4. **Archive:** Room snapshots of settled days, the single-source merge rule, and the
   WorkManager job.
5. **UI:** the Liquid Glass theme, onboarding, dashboard tabs, search, sort, date ranges and
   charts.
6. **Screens:** app details, analytics and settings.
7. **Hardening:** lint, R8 release build, documentation. Real-device verification is still to
   do.

## Licences

- **Inter** typeface © The Inter Project Authors, under the SIL Open Font License 1.1. The
  full text ships in the app (`assets/licenses/inter_ofl.txt`, viewable in Settings › About).
- AndroidX and Kotlin libraries are licensed under Apache 2.0.
