package io.github.stinkyt.gameday.car

import androidx.car.app.CarContext
import androidx.car.app.CarToast
import androidx.car.app.Screen
import androidx.car.app.constraints.ConstraintManager
import androidx.car.app.model.Action
import androidx.car.app.model.ActionStrip
import androidx.car.app.model.CarIcon
import androidx.car.app.model.ItemList
import androidx.car.app.model.ListTemplate
import androidx.car.app.model.Row
import androidx.car.app.model.SectionedItemList
import androidx.car.app.model.Template
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import io.github.stinkyt.gameday.alerts.AlertWatcher
import io.github.stinkyt.gameday.data.Game
import io.github.stinkyt.gameday.data.GameFeed
import io.github.stinkyt.gameday.data.HighlightTracker
import io.github.stinkyt.gameday.data.Prefs
import io.github.stinkyt.gameday.ui.CardRenderer
import io.github.stinkyt.gameday.ui.GameText

/**
 * One screen: header with the delay and −10s / +10s, the followed game (with the mini scoreboard
 * art) at the top, every other game below. Tapping a game follows it (card + pop-ups switch too).
 */
class BoardScreen(carContext: CarContext) : Screen(carContext) {

    private val art = CardRenderer(240)
    private var lastKey: String? = null
    private val onFeed: () -> Unit = { refreshIfChanged() }

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) {
                GameFeed.acquire(carContext, onFeed)
                AlertWatcher.acquire(carContext) // pop-ups keep working after you switch back to Maps
            }

            override fun onDestroy(owner: LifecycleOwner) {
                GameFeed.release(onFeed)
                AlertWatcher.release()
            }
        })
    }

    /** Only redraw when something visible changed, to stay inside Android Auto's refresh limits. */
    private fun refreshIfChanged() {
        val followed = GameFeed.followedGame(carContext)
        val key = buildString {
            append(Prefs.delaySeconds(carContext)).append('|')
            followed?.let { append(GameText.scoreLine(it)).append(GameText.cardSubtitle(it, HighlightTracker.current(it))) }
            GameFeed.sorted().forEach { append('|').append(GameText.scoreLine(it)).append(GameText.detailLine(it)) }
        }
        if (key != lastKey) {
            lastKey = key
            invalidate()
        }
    }

    override fun onGetTemplate(): Template {
        val delay = Prefs.delaySeconds(carContext)
        val builder = ListTemplate.Builder()
            .setTitle("Gameday · Delay ${delay}s")
            .setHeaderAction(Action.APP_ICON)
            .setActionStrip(
                ActionStrip.Builder()
                    .addAction(Action.Builder().setTitle("−10s").setOnClickListener { nudge(-10) }.build())
                    .addAction(Action.Builder().setTitle("+10s").setOnClickListener { nudge(10) }.build())
                    .build()
            )

        if (!GameFeed.hasData()) return builder.setLoading(true).build()

        val limit = runCatching {
            carContext.getCarService(ConstraintManager::class.java)
                .getContentLimit(ConstraintManager.CONTENT_LIMIT_TYPE_LIST)
        }.getOrDefault(6)

        val followed = GameFeed.followedGame(carContext)
        if (followed == null) {
            val empty = ItemList.Builder().setNoItemsMessage(GameFeed.lastError ?: "No games this week").build()
            return builder.setSingleList(empty).build()
        }

        val top = ItemList.Builder().addItem(followedRow(followed)).build()
        val others = ItemList.Builder()
        GameFeed.sorted().filter { it.id != followed.id }.take((limit - 1).coerceAtLeast(0)).forEach { g ->
            others.addItem(
                Row.Builder()
                    .setTitle(GameText.scoreLine(g))
                    .addText(GameText.detailLine(g))
                    .setOnClickListener { follow(g) }
                    .build()
            )
        }
        builder.addSectionedList(SectionedItemList.create(top, "Following"))
        val otherList = others.build()
        if (otherList.items.isNotEmpty()) builder.addSectionedList(SectionedItemList.create(otherList, "Other games"))
        return builder.build()
    }

    private fun followedRow(g: Game): Row {
        val hl = HighlightTracker.current(g)
        val icon = CarIcon.Builder(IconCompat.createWithBitmap(art.render(g, hl))).build()
        return Row.Builder()
            .setTitle(GameText.scoreLine(g))
            .addText(GameText.cardSubtitle(g, hl))
            .setImage(icon, Row.IMAGE_TYPE_LARGE)
            .build()
    }

    private fun follow(g: Game) {
        Prefs.setCardTarget(carContext, "event:${g.id}")
        CarToast.makeText(carContext, "Following ${g.away.abbr} @ ${g.home.abbr}", CarToast.LENGTH_SHORT).show()
        refreshIfChanged()
    }

    private fun nudge(delta: Int) {
        Prefs.setDelaySeconds(carContext, Prefs.delaySeconds(carContext) + delta)
        refreshIfChanged()
    }
}
