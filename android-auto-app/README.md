# Gameday: NFL scores for Android Auto

A companion for listening to NFL games (e.g. YouTube TV audio) while driving with Google Maps.
Built for a Ford SYNC + Nothing Phone 3a.

## What it does

- **Split-view card next to Maps**: Gameday is an Android Auto media app. Its card shows the score as the title, down & distance and the clock as the subtitle, and a mini scoreboard (status, teams, possession, field position) as the card art. The art is laid out for Android Auto's crop and text overlay. Play/pause on the card controls YouTube TV.

  ![split view card mock](app/src/test/snapshots/images/io.github.stinkyt.gameday_ScoreboardRenderTest_splitViewCardMock.png)
- **Board (one screen)**: a separate Android Auto entry with the delay and −10s / +10s buttons in the header, the followed game (with the mini scoreboard) on top, and every other game below. Tap a game to follow it; the card and pop-ups switch to it too. While driving, Android Auto limits the list to about 6 rows.
- **Big-play pop-ups**: scores and turnovers in the game you're following pop up over Maps like a text message, e.g. `TOUCHDOWN SEA · Walker 12-yd TD run · SEA 7 – 3 SF`. Gameday sends them silently, but Android Auto may still play its own message chime. They run while the Gameday card is open, or all game with **Start background alerts** in the phone app.
- **Highlight on the card**: for about 30 s after a big play, the card subtitle and art show it.
- **Broadcast delay** (0–120 s): YouTube TV runs behind live, so everything waits to match what you hear.
- **Following**: the game you last picked in the car, else your favorite team's game.
- **In-app updates**: the phone app checks GitHub Releases and installs new builds in one tap.

## Install

1. First install: download **Gameday.apk** from the [latest release](https://github.com/StinkyT/StinkyT.github.io/releases/latest) and install it (from the phone once Android's 24-hour unverified-app wait is done, or `adb install Gameday.apk` from a computer).
   After that, use **Install update** in the app.
2. In the phone app: pick a favorite team, set the delay, tap **Grant notification access** (lets the card control YouTube TV), and allow notifications.
3. Android Auto settings (one time):
   - Tap **Version** about 10 times → ⋮ → **Developer settings** → **Unknown sources** on.
   - Force-stop Android Auto (Settings → Apps → Android Auto), then **Customize launcher** → check both Gameday entries.
   - Make sure message notifications are on in Android Auto's notification settings.
4. In the car: start YouTube TV, open Gameday, pick a game, then go back to Maps.
   Use **Send test pop-up** in the phone app to check that pop-ups work.

Every push that changes `android-auto-app/` builds a release through GitHub Actions (`.github/workflows/gameday-apk.yml`).

## How it works

- Media card: a `MediaBrowserService` publishes the score as "now playing" metadata. Gameday plays no audio itself.
- Pop-ups: Android Auto shows `MessagingStyle` notifications (with reply/mark-read actions) from apps that declare `notification` support.
  The channel has no sound or vibration.
- Scores come from ESPN's public scoreboard feed (`site.api.espn.com`). It's free and needs no key, but it's unofficial.
- `keystore/sideload.jks` is a throwaway signing key, committed so builds can update each other. It is not a Play Store key.

## Code map

| Path | What |
|---|---|
| `data/EspnClient.kt` | Fetch + parse ESPN JSON |
| `data/GameFeed.kt` | Polling, the delay buffer, the followed game |
| `data/Plays.kt` | Play rewriter, big-play detection, 30 s highlight timer |
| `car/` | Board screen (one-screen list view) |
| `media/` | Media card service + YouTube TV play/pause remote |
| `alerts/` | Big-play pop-ups and the background alerts service |
| `update/Updater.kt` | GitHub Releases check + installer |
| `ui/CardRenderer.kt` | Card art |
| `ui/ScoreboardRenderer.kt` | Full scoreboard (phone preview) and the field graphic |
| `phone/MainActivity.kt` | Phone settings, preview, alerts, updates |
| `app/src/test/…` | Play-text tests against ~900 real plays; Paparazzi renders (`./gradlew recordPaparazziDebug`) |
