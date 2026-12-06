# Health History Importer

An Android app that copies your health history from an export file into
[Health Connect](https://developer.android.com/health-and-fitness/guides/health-connect),
so other apps on your phone can see it.

## Privacy

Everything stays on your phone. The app has **no INTERNET permission**, contains no
ads, analytics or tracking, and keeps no copies of your data. It reads only the files or
folder you pick, and reads Health Connect only to avoid duplicates and to remove its own
entries when you ask. The full privacy policy is shown in the app (menu › Privacy policy).

## Supported exports

| Source | Files | Health Connect data |
| --- | --- | --- |
| Samsung Health "Download personal data" folder | `…pedometer_day_summary…csv`, `…exercise…csv`, `…sleep…csv`, `…weight…csv` | Steps (one record per day), exercise sessions, sleep sessions, weight |
| Period Tracker and Calendar by SimpleInnovation (Play Store `com.lbrc.PeriodCalendar`), backup unzipped | `cyclesData_device.json`, `dayEntries_device.json` | Menstruation periods (confirmed cycles only), menstruation flow |

Notes:
- Entries that already exist are not written again, so importing twice is safe.
- On the last 30 days, entries are skipped where another app already has data for the same time.
- The menu offers "Remove duplicates on recent days" and "Remove everything this app imported".

## Disclaimer

This app writes into your health records. It is provided "as is", without warranty of any kind
(see [LICENSE](LICENSE)). It is not a medical app and gives no medical advice.
**Back up your Health Connect data before importing**, and check the preview carefully. You can
remove everything this app imported from its menu, but you use it at your own risk.

This project is not affiliated with or endorsed by Samsung, Google or SimpleInnovation.

## Install (no developer tools needed)

1. **Back up your Health Connect data first.**
2. On your phone, open the [Releases page](https://github.com/Najuu/health-history-importer/releases) and download the `.apk` file.
3. Open the file and allow installing from this source when Android asks (browser or file manager).
4. Samsung phones: if "Auto Blocker" stops the install, turn it off temporarily (Settings › Security and privacy › Auto Blocker) and **turn it back on afterwards**.
5. Open "Health History Importer" and follow the steps. It needs Android 9+ and Health Connect.

## Build

Requirements: Android Studio (or JDK 17+) and the Android SDK.

```bash
export JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home"
./gradlew testDebugUnitTest assembleDebug
```

## Install

Enable USB debugging on the phone, connect it, then:

```bash
./gradlew installDebug
```

Health Connect must be installed (built into Android 14+, from the Play Store on Android 9–13).

## Trademarks

Samsung Health is a trademark of Samsung Electronics; Period Tracker and Calendar belongs to SimpleInnovation. Health Connect and Android are
trademarks of Google LLC. This project is not affiliated with or endorsed by them; the
names are used only to describe which files and services the app works with.

## License

[MIT](LICENSE)
