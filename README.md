# Unlit
Unlit is a sleep/app tracker that helps you figure out your habbits, where your phone's battery life and a couple more features that will help you organize your life.

An Android app about the time you spend **away** from your phone.

- **Today**: time away vs on the phone, pickups, longest time away, first pickup and what you opened.
- **Timeline**: a 24 h bar of every pickup and put-down. Drag to inspect any moment; hold to get two bars and select a period.
- **History**: daily phone time over 7 days, 30 days or any range, with a day-by-day strip of when you used it.
- **Apps**: most used apps for today, 7 days, 30 days or any range, with estimated battery per app.
- **Battery**: battery level through the day, with phone use and charging marked.
- **Night report**: your phone-free night, last put-down, night pickups, first pickup and late scrolling. Optional morning notification.
- **Insights**: weekly summary in plain words and the first app you open after a pickup.
- **Settings**: accent colour, four dark backgrounds, night report time, precise battery tracking.
- **Secret**: tap *Version* 7 times in Settings for an opt-in friends leaderboard.

European formats throughout: 24 h clock, day-month dates, "2 h 45" durations.

## How it works

Android's `UsageStatsManager` logs when the screen turns on and off, when the phone is unlocked
and which app is in front. Unlit reads that log (after you allow **Usage access**) and turns it into
pickups and put-downs. A screen that only lit up for a notification is not counted as a pickup.

Normal apps can't read real battery use per app, so Unlit samples the battery level
(every 15 minutes, or every 1% change with *precise battery tracking* on) and credits the drop
during each app's time on screen to that app. These numbers are estimates and say so.

All data stays on the phone. The only exception is the opt-in leaderboard (see `backend/`).

## Build and run

Needs Android Studio (Ladybug or newer) and a phone with Android 9 or newer.

1. Open this folder in Android Studio and let Gradle sync.
2. Plug in your phone with USB debugging on, then press **Run**.

Or from a terminal: `./gradlew assembleDebug` (Windows: `gradlew.bat assembleDebug`).
The APK lands in `app/build/outputs/apk/debug/`.

## Builds on GitHub

- Every push to `main` runs **Build check** (Actions tab) and keeps a test APK, *Unlit-debug-apk*, on the run page.
  It installs as a separate app, "Unlit (debug)".
- To publish a release: set `versionName` in `app/build.gradle.kts`, then push a tag with the same number,
  for example `v0.1.0`. **Build APK** signs it with your key and publishes it on the Releases page.
  It can also be started by hand with **Run workflow**.

Repository secrets it uses (Settings > Secrets and variables > Actions):
`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`, and optionally
`SUPABASE_URL`, `SUPABASE_ANON_KEY` for the friends leaderboard.

## Project layout

```
app/src/main/java/com/unlit/app/
  data/        usage log reader, battery estimates, local database, settings
  tracking/    background battery sampling, night report notification
  net/         friends leaderboard client
  ui/          theme, shared components and one file per screen
backend/       Supabase table for the leaderboard
```

Fonts: Geist and Geist Mono (as in Unutma), under the SIL Open Font License (see `licenses/`).
