# Gameday: NFL scoreboard for Android Auto

A custom car-screen companion for listening to NFL games (e.g. YouTube TV audio) while driving.
It shows score, clock, possession, down & distance, field position, and the last play on your
car's Android Auto screen (built for a Ford SYNC + Nothing Phone 3a).

| Live | Red zone / goal to go |
|---|---|
| ![live](app/src/test/snapshots/images/io.github.stinkyt.gameday_ScoreboardRenderTest_live1.png) | ![goal](app/src/test/snapshots/images/io.github.stinkyt.gameday_ScoreboardRenderTest_live3.png) |
| **Pregame** | **Final** |
| ![pre](app/src/test/snapshots/images/io.github.stinkyt.gameday_ScoreboardRenderTest_pregame.png) | ![final](app/src/test/snapshots/images/io.github.stinkyt.gameday_ScoreboardRenderTest_final.png) |

## Features

- **Custom-drawn scoreboard**: team colors, timeouts, possession football, a field graphic with the line of scrimmage (blue) and first-down line (yellow), and a red-zone highlight.
- **Favorite team**: Android Auto opens straight to their game. **Games** lists every game this week.
- **Broadcast delay** (0–120 s): YouTube TV runs behind live, so the scoreboard waits to match what you hear. Set it on the phone, or nudge it from the car with **−10s / +10s**.
- **Phone preview**: the phone app shows the same scoreboard the car will. Tap it to flip through games.

## Install

1. On the phone, open the [latest release](https://github.com/StinkyT/StinkyT.github.io/releases/latest) and download **Gameday.apk**. Allow your browser to install unknown apps when asked.
2. Open **Gameday** on the phone, then pick your favorite team and a delay.
3. Allow sideloaded apps in Android Auto (one time):
   - Open Android Auto settings (Settings → Connected devices → Connection preferences → Android Auto).
   - Scroll to **Version** and tap it about 10 times until developer mode unlocks.
   - ⋮ → **Developer settings** → turn on **Unknown sources**.
   - Back in Android Auto settings → **Customize launcher** → make sure **Gameday** is checked.
4. In the car: start the game on YouTube TV, then open **Gameday** from the Android Auto launcher.
   Audio keeps playing; Gameday takes over the screen.

Every push that changes `android-auto-app/` builds a new APK through GitHub Actions
(`.github/workflows/gameday-apk.yml`). New builds install over old ones because they share the same sideload key.

## How it works

- Android Auto only gives third-party apps fixed templates. Gameday registers as a **navigation** app,
  which is the one category that gets a raw drawing surface, and draws the scoreboard there instead of a map.
  This is why it's sideload-only (it can't go on the Play Store) and why a future Android Auto update could break it.
- Scores come from ESPN's public scoreboard feed (`site.api.espn.com`). It's free and needs no key, but it's unofficial and could change.
  The feed is polled every 5 s while games are live and every 60 s otherwise.
- `keystore/sideload.jks` is a throwaway signing key, committed so CI builds can update each other. It is not a Play Store key.

## Code map

| Path | What |
|---|---|
| `data/EspnClient.kt` | Fetch + parse ESPN JSON |
| `data/GameFeed.kt` | Polling and the delay buffer |
| `ui/ScoreboardRenderer.kt` | Draws the scoreboard (used by the car and the phone preview) |
| `car/` | Android Auto service, session, game list, scoreboard screen |
| `phone/MainActivity.kt` | Phone settings + preview |
| `app/src/test/…/ScoreboardRenderTest.kt` | Renders real game data to PNGs (`./gradlew recordPaparazziDebug`) |
