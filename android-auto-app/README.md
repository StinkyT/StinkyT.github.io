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
- **Big-play banners**: touchdowns, field goals, turnovers, sacks, safeties and 20+ yard plays flash as a colored banner for about 30 seconds, e.g. `TOUCHDOWN GB · Love → Watson, 6-yd TD`. They show on the full scoreboard and in the split-view card (subtitle and art). Routine plays show as a short line like `McCarthy → Nabers, 56 yds to IND 11`. The rewriter is tested against about 900 real plays (`PlayTextTest`).

  ![touchdown banner](app/src/test/snapshots/images/io.github.stinkyt.gameday_ScoreboardRenderTest_bannerTouchdown.png)
- **Favorite team**: Android Auto opens straight to their game. **Games** lists every game this week.
- **Broadcast delay** (0–120 s): YouTube TV runs behind live, so the scoreboard waits to match what you hear. Set it on the phone, or nudge it from the car with **−10s / +10s**.
- **Split view next to Maps**: Gameday is also a media app. Its card beside Google Maps shows the score as the title, the clock and down & distance as the subtitle, and a mini scoreboard as the album art. Play/pause on the card controls YouTube TV.

  ![media card](app/src/test/snapshots/images/io.github.stinkyt.gameday_ScoreboardRenderTest_mediaCard.png)
- **Phone preview**: the phone app shows the same scoreboard the car will. Tap it to flip through games.

## Install

1. On the phone, open the [latest release](https://github.com/StinkyT/StinkyT.github.io/releases/latest) and download **Gameday.apk**. Allow your browser to install unknown apps when asked.
2. Open **Gameday** on the phone, then pick your favorite team and a delay.
3. Allow sideloaded apps in Android Auto (one time):
   - Open Android Auto settings (Settings → Connected devices → Connection preferences → Android Auto).
   - Scroll to **Version** and tap it about 10 times until developer mode unlocks.
   - ⋮ → **Developer settings** → turn on **Unknown sources**.
   - Back in Android Auto settings → **Customize launcher** → make sure both **Gameday** icons are checked.
4. For split view, give the card control of YouTube TV: in the Gameday phone app, tap **Grant notification access**.
   If the switch is greyed out, go to Settings → Apps → Gameday → ⋮ → **Allow restricted settings** first.
5. In the car, start the game on YouTube TV, then:
   - **Full screen**: open the Gameday icon that goes straight to the scoreboard.
   - **Beside Maps**: open the Gameday icon that shows a list of games, pick one, then switch back to Maps. The card stays in the split view.

Every push that changes `android-auto-app/` builds a new APK through GitHub Actions
(`.github/workflows/gameday-apk.yml`). New builds install over old ones because they share the same sideload key.

## How it works

- Android Auto only gives third-party apps fixed templates. Gameday registers as a **navigation** app,
  which is the one category that gets a raw drawing surface, and draws the scoreboard there instead of a map.
  This is why it's sideload-only (it can't go on the Play Store) and why a future Android Auto update could break it.
- Split view has room for only one navigation app (Maps), so the full-screen scoreboard can't sit beside it.
  Media mode is the way into split view. Gameday plays no audio itself; it only publishes the score as "now playing" info.
- Scores come from ESPN's public scoreboard feed (`site.api.espn.com`). It's free and needs no key, but it's unofficial and could change.
  The feed is polled every 5 s while games are live and every 60 s otherwise.
- `keystore/sideload.jks` is a throwaway signing key, committed so CI builds can update each other. It is not a Play Store key.

## Code map

| Path | What |
|---|---|
| `data/EspnClient.kt` | Fetch + parse ESPN JSON |
| `data/GameFeed.kt` | Polling and the delay buffer |
| `data/Plays.kt` | Play rewriter, big-play detection, 30 s banner timer |
| `ui/ScoreboardRenderer.kt` | Draws the scoreboard (used by the car and the phone preview) |
| `car/` | Android Auto full-screen mode: service, session, game list, scoreboard screen |
| `media/` | Split-view media-card mode + YouTube TV play/pause remote |
| `ui/CardRenderer.kt` | Square mini scoreboard for the media card |
| `phone/MainActivity.kt` | Phone settings + preview |
| `app/src/test/…/ScoreboardRenderTest.kt` | Renders real game data to PNGs (`./gradlew recordPaparazziDebug`) |
