# Fade

A minimalist Android home screen: your apps as a plain text list over your own wallpaper,
plus a color timer that turns the whole phone black-and-white when you've been on it too long.

## What it does

- **Home**: clock, date, and a short list of the apps and folders you pin. No icons.
- **All apps**: swipe up for every app, A to Z, with search. Type a few letters and press Go to open the top match.
- **Folders**: text rows that expand in place. Create them and tick many apps at once in
  Fade settings → Apps and folders, or long-press any app in the list and choose "Add to folder…".
- **Wallpaper**: your normal system wallpaper shows through. An adjustable darkening keeps the text readable.
- **Color timer**
  - *Per sitting*: after 20 minutes of use without a real break, the phone goes gray.
  - *Break*: color returns once the screen has been off for 10 minutes. Shorter gaps count as the same sitting.
  - *Per day*: all color time counts against a daily budget (90 minutes). When it's gone, the phone stays gray until 4 AM.
  - Paused while the phone is connected to Android Auto.
  - All three numbers are adjustable in Fade settings. By default they're locked while the phone is gray.

- **When time is up** (pick what suits you in Fade settings)
  - *Real grayscale*: needs the one-time grant below; otherwise Fade reminds you to flip the switch by hand.
  - *Wash-out veil*: a gray haze over the whole screen that drains color and contrast. One toggle
    ("Display over other apps"), no ADB. Not true black-and-white.
  - *Dim*: brightness to minimum and a 15-second screen timeout until color returns ("Modify system settings").
- **App limits**: minutes per day for an app or a whole folder. When spent, a "used up" screen covers
  the app until 4 AM. Needs "Usage access" and "Display over other apps".
- **Pause before opening**: chosen apps make you wait, 5 seconds longer with each open that day.
  Works from Fade with no permission; with the two above it also catches opens from elsewhere.

If one of those permission switches is greyed out (Android does this to sideloaded apps), open
Fade's App info, tap ⋮ and choose "Allow restricted settings".

Gestures: swipe up for apps, swipe down for notifications, long-press an app for options,
long-press empty space (or tap the color line under the date) for settings, tap the clock for alarms.

## Install

1. On the phone, open the newest **Fade** release at
   <https://github.com/StinkyT/StinkyT.github.io/releases> and download `Fade.apk`, or from a PC:
   `adb install -r Fade.apk`
2. Open **Fade settings** from your app list and tap **Make Fade my home screen**.
3. Set up the gray switch: Fade settings → **Set up the gray switch** walks you through it. Android
   won't let an app turn the whole screen gray on its own, so there are two ways:

   - **A. Flip it yourself (works right away).** Fade shows a silent reminder when your color time
     is up and when your break has earned it back; you flip Android's Color correction switch
     (set to Grayscale), ideally from a Quick Settings tile.
   - **B. Make it automatic (one time).** Turn on Developer options and Wireless debugging, then run
     one command from an ADB shell app on the phone such as LADB:

     ```
     pm grant io.github.stinkyt.fade android.permission.WRITE_SECURE_SETTINGS
     ```

     Or from a computer with the phone plugged in: put `adb shell` in front of the same line.
     After that Fade flips gray and color by itself.

Later updates install from inside the app: Fade settings → Updates.

## Getting out

- Switch launchers any time: Fade settings → Home screen, or Android Settings → Apps → Default apps → Home app.
- If the phone is ever stuck gray (for example after uninstalling Fade while gray):
  Android Settings → Accessibility → Color correction → off.
- To take the grayscale ability away: `adb shell pm revoke io.github.stinkyt.fade android.permission.WRITE_SECURE_SETTINGS`

## How it works

- `fade/FadeEngine.kt`: the timer rules (sittings, breaks, daily budget). Plain Kotlin, unit-tested.
- `fade/FadeRuntime.kt`: listens for screen on/off, ticks the engine, and flips grayscale.
- `fade/Grayscale.kt`: writes Android's color-correction setting (grayscale mode) and restores what was there before.
- `fade/Manual.kt`, `fade/Nudge.kt`: the flip-it-yourself reminders used until the permission is granted.
- `fade/Veil.kt`, `fade/Dimmer.kt`: the wash-out overlay and the brightness/timeout effect.
- `limits/`: daily limits and pauses (`LimitBook` rules, `Foreground` app detection, `Limits` runtime, `GateView`/`Blocker` screens).
- `fade/FadeService.kt`: a small foreground service so the timer keeps running behind other apps.
- `data/`: installed apps (`Apps.kt`), the pinned list and folders (`HomeModel.kt`), saved settings (`Store.kt`).
- `home/`: the home screen (`HomeActivity`, `HomeView`), the app list (`DrawerView`), swipe detection.
- `settings/SetupActivity.kt`: the gray-switch walkthrough.
- `settings/SettingsActivity.kt`: home-screen setup, folders and bulk app checklists (`AppPickerView`), timer numbers, wallpaper darkening, updates.
- `update/Updater.kt`: finds the newest `fade-v…` GitHub release and hands the APK to Android's installer.

## Build

`./gradlew testDebugUnitTest assembleRelease` (JDK 17, Android SDK 35). GitHub Actions does this on every
push to `launcher/` and publishes a release. The APK is signed with a throwaway sideload key kept in
`keystore/` so each build can install over the last one; it is not a Play Store key.
