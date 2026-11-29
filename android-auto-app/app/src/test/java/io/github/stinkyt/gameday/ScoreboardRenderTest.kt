package io.github.stinkyt.gameday

import android.widget.FrameLayout
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import com.android.resources.ScreenOrientation
import io.github.stinkyt.gameday.data.EspnClient
import io.github.stinkyt.gameday.data.Game
import io.github.stinkyt.gameday.data.GameState
import io.github.stinkyt.gameday.phone.ScoreboardPreviewView
import io.github.stinkyt.gameday.ui.ScoreboardRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * Parses a real ESPN scoreboard snapshot (Week 13, 2026) and renders games at a Ford SYNC-like
 * 800x480 screen. Run `./gradlew recordPaparazziDebug` to write PNGs to app/src/test/snapshots/.
 */
class ScoreboardRenderTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 800,
            screenHeight = 480,
            xdpi = 160,
            ydpi = 160,
            density = Density.MEDIUM,
            orientation = ScreenOrientation.LANDSCAPE,
            softButtons = false,
        ),
        showSystemUi = false,
    )

    private val games: List<Game> by lazy {
        EspnClient.parse(javaClass.classLoader!!.getResource("scoreboard_live.json")!!.readText())
    }

    @Test
    fun parsesYardLineConsistently() {
        assertTrue(games.isNotEmpty())
        games.filter { it.state == GameState.LIVE }.forEach { g ->
            val sit = g.situation ?: return@forEach
            // "<HOME> n" -> yardLine n; "<AWAY> n" -> 100 - n (ESPN measures from the home goal line).
            val parts = sit.ballSpot.split(" ")
            val n = parts.getOrNull(1)?.toIntOrNull() ?: return@forEach
            val expected = if (parts[0] == g.home.abbr) n else 100 - n
            assertEquals("${g.away.abbr}@${g.home.abbr} ${sit.ballSpot}", expected, sit.yardLine)
        }
    }

    @Test fun live1() = snap(games.filter { it.state == GameState.LIVE }[0])
    @Test fun live2() = snap(games.filter { it.state == GameState.LIVE }[1])
    @Test fun live3() = snap(games.filter { it.state == GameState.LIVE }[4])
    @Test fun pregame() = snap(games.first { it.state == GameState.PRE })
    @Test fun final() = snap(games.first { it.state == GameState.FINAL })
    @Test fun noGame() = snap(null, "No BUF game this week · tap Games", synced = false)

    /** Big-play banners on the full scoreboard, using real Week 13 plays. */
    @Test fun bannerTouchdown() = snapBanner("Passing Touchdown", "(Shotgun) J.Love pass short right to C.Watson for 6 yards, TOUCHDOWN. T.Smack extra point is GOOD.", 6, offenseHome = false)
    @Test fun bannerInterception() = snapBanner("Pass Interception Return", "(Shotgun) J.Love pass deep left intended for C.Watson INTERCEPTED by K.Curl at LA 13. K.Curl ran ob at LA 38 for 25 yards (T.Kraft).", 25, offenseHome = false)

    private fun snapBanner(type: String, text: String, yards: Int, offenseHome: Boolean) {
        val base = games.filter { it.state == GameState.LIVE }[0]
        val offense = if (offenseHome) base.home else base.away
        val play = io.github.stinkyt.gameday.data.Play("x", type, text, yards, 0, offense.id)
        val game = base.copy(lastPlay = play)
        val hl = io.github.stinkyt.gameday.data.PlayText.highlight(play, game)
        val view = ScoreboardPreviewView(paparazzi.context).apply {
            this.game = game
            highlight = hl
            footer = ScoreboardRenderer.Footer(40, true, null)
        }
        val card = android.widget.ImageView(paparazzi.context).apply {
            setImageBitmap(io.github.stinkyt.gameday.ui.CardRenderer(300).render(game, hl))
        }
        paparazzi.snapshot(android.widget.LinearLayout(paparazzi.context).apply {
            addView(view, android.widget.LinearLayout.LayoutParams(560, 336))
            addView(card, android.widget.LinearLayout.LayoutParams(220, 220).apply { setMargins(10, 0, 0, 0) })
        })
    }

    /** The square album art used in the split-view media card. */
    @Test
    fun mediaCard() {
        val renderer = io.github.stinkyt.gameday.ui.CardRenderer(300)
        val live = games.filter { it.state == GameState.LIVE }
        val row = android.widget.LinearLayout(paparazzi.context)
        listOf(live[0], live[4], games.first { it.state == GameState.PRE }, games.first { it.state == GameState.FINAL }).forEach { g ->
            row.addView(android.widget.ImageView(paparazzi.context).apply { setImageBitmap(renderer.render(g)) },
                android.widget.LinearLayout.LayoutParams(195, 195).apply { setMargins(4, 4, 4, 4) })
        }
        paparazzi.snapshot(row)
    }

    private fun snap(game: Game?, message: String? = null, synced: Boolean = true) {
        val view = ScoreboardPreviewView(paparazzi.context).apply {
            this.game = game
            this.message = message
            footer = ScoreboardRenderer.Footer(40, synced, null)
        }
        paparazzi.snapshot(FrameLayout(paparazzi.context).apply { addView(view) })
    }
}
