package io.github.stinkyt.gameday.car

import android.graphics.Canvas
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.Template
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import io.github.stinkyt.gameday.data.Game
import io.github.stinkyt.gameday.data.GameFeed
import io.github.stinkyt.gameday.data.HighlightTracker
import io.github.stinkyt.gameday.data.Prefs
import io.github.stinkyt.gameday.ui.ScoreboardRenderer

/**
 * Full-screen custom scoreboard. Registered as a navigation app, Android Auto hands us the
 * raw "map" surface; we draw the scoreboard there instead of a map.
 */
class ScoreboardScreen(
    carContext: CarContext,
    private val carSurface: CarSurface,
    private val target: Target,
) : Screen(carContext) {

    sealed interface Target {
        data class Event(val id: String) : Target
        data class TeamGame(val abbr: String) : Target
    }

    private val renderer = ScoreboardRenderer()
    private val main = Handler(Looper.getMainLooper())
    private val painter: (Canvas, Rect) -> Unit = ::draw
    private val onFeed: () -> Unit = { carSurface.paint() }

    // Redraw every second so the delayed view advances smoothly between polls.
    private val tick = object : Runnable {
        override fun run() {
            carSurface.paint()
            main.postDelayed(this, 1000)
        }
    }

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                GameFeed.acquire(carContext, onFeed)
                carSurface.painter = painter
                main.post(tick)
            }

            override fun onStop(owner: LifecycleOwner) {
                main.removeCallbacks(tick)
                GameFeed.release(onFeed)
                if (carSurface.painter === painter) carSurface.painter = null
            }
        })
    }

    override fun onGetTemplate(): Template {
        val strip = ActionStrip.Builder()
            .addAction(
                Action.Builder().setTitle("Games").setOnClickListener {
                    if (screenManager.stackSize > 1) screenManager.pop()
                    else screenManager.push(GameListScreen(carContext, carSurface))
                }.build()
            )
            .addAction(Action.Builder().setTitle("−10s").setOnClickListener { nudgeDelay(-10) }.build())
            .addAction(Action.Builder().setTitle("+10s").setOnClickListener { nudgeDelay(10) }.build())
            .build()
        return NavigationTemplate.Builder().setActionStrip(strip).build()
    }

    private fun nudgeDelay(delta: Int) {
        Prefs.setDelaySeconds(carContext, Prefs.delaySeconds(carContext) + delta)
        CarToast.makeText(carContext, "Delay ${Prefs.delaySeconds(carContext)}s", CarToast.LENGTH_SHORT).show()
        carSurface.paint()
    }

    private fun currentGame(): Game? = when (target) {
        is Target.Event -> GameFeed.delayedGames().firstOrNull { it.id == target.id }
        is Target.TeamGame -> GameFeed.gameFor(target.abbr)
    }

    private fun draw(canvas: Canvas, area: Rect) {
        val game = currentGame()
        val message = when {
            !GameFeed.hasData() -> "Loading scores…"
            game == null && target is Target.TeamGame -> "No ${target.abbr} game this week · tap Games"
            game == null -> "Game not found"
            else -> null
        }
        val footer = ScoreboardRenderer.Footer(
            delaySeconds = Prefs.delaySeconds(carContext),
            synced = GameFeed.isSynced(),
            error = GameFeed.lastError,
        )
        renderer.draw(canvas, area, game, footer, message, game?.let(HighlightTracker::current))
    }
}
