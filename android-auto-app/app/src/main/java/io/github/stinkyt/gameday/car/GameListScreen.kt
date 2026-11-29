package io.github.stinkyt.gameday.car

import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.Template
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import io.github.stinkyt.gameday.data.Game
import io.github.stinkyt.gameday.data.GameFeed
import io.github.stinkyt.gameday.data.GameState

class GameListScreen(carContext: CarContext, private val carSurface: CarSurface) : Screen(carContext) {

    private val onFeed: () -> Unit = { invalidate() }

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) = GameFeed.acquire(carContext, onFeed)
            override fun onStop(owner: LifecycleOwner) = GameFeed.release(onFeed)
        })
    }

    override fun onGetTemplate(): Template {
        val builder = ListTemplate.Builder()
            .setTitle("NFL Games")
            .setHeaderAction(Action.APP_ICON)

        if (!GameFeed.hasData()) {
            return builder.setLoading(true).build()
        }

        val limit = runCatching {
            carContext.getCarService(ConstraintManager::class.java)
                .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
        }.getOrDefault(6)

        val games = GameFeed.sorted().take(limit)
        val list = ItemList.Builder()
        if (games.isEmpty()) list.setNoItemsMessage(GameFeed.lastError ?: "No games this week")
        for (g in games) {
            list.addItem(
                Row.Builder()
                    .setTitle(title(g))
                    .addText(subtitle(g))
                    .setOnClickListener {
                        screenManager.push(ScoreboardScreen(carContext, carSurface, ScoreboardScreen.Target.Event(g.id)))
                    }
                    .setBrowsable(true)
                    .build()
            )
        }
        return builder.setSingleList(list.build()).build()
    }

    private fun title(g: Game) = when (g.state) {
        GameState.PRE -> "${g.away.abbr} @ ${g.home.abbr}"
        else -> "${g.away.abbr} ${g.away.score}  –  ${g.home.score} ${g.home.abbr}"
    }

    private fun subtitle(g: Game): String {
        val sit = g.situation
        return if (sit != null && sit.downDistance.isNotBlank()) "${g.shortDetail} · ${sit.downDistance} at ${sit.ballSpot}"
        else g.shortDetail
    }
}
