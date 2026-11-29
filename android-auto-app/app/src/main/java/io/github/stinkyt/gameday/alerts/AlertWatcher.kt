package io.github.stinkyt.gameday.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.Person
import androidx.core.app.RemoteInput
import androidx.core.content.ContextCompat
import io.github.stinkyt.gameday.R
import io.github.stinkyt.gameday.data.Game
import io.github.stinkyt.gameday.data.GameFeed
import io.github.stinkyt.gameday.data.Highlight
import io.github.stinkyt.gameday.data.HighlightTracker
import io.github.stinkyt.gameday.ui.GameText

/**
 * Watches the followed game (on the broadcast-delayed feed) and posts each score or turnover as a
 * text-style message. Android Auto shows messaging notifications as a pop-up over Maps.
 *
 * Runs while either the car's media card or the "Game alerts" service is active.
 */
object AlertWatcher {
    const val CHANNEL = "big_plays"
    const val EXTRA_GAME = "game"
    const val KEY_REPLY = "reply"

    private val main = Handler(Looper.getMainLooper())
    private lateinit var app: Context
    private var users = 0
    /** Per game: last play id already handled (seeded on first sight so old plays don't alert). */
    private val handled = HashMap<String, String>()
    private val history = HashMap<String, MutableList<NotificationCompat.MessagingStyle.Message>>()

    private val onFeed: () -> Unit = { check() }
    private val tick = object : Runnable {
        override fun run() {
            check()
            main.postDelayed(this, 2000)
        }
    }

    fun acquire(ctx: Context) {
        app = ctx.applicationContext
        if (users++ == 0) {
            ensureChannel(app)
            GameFeed.acquire(app, onFeed)
            main.post(tick)
        }
    }

    fun release() {
        if (--users <= 0) {
            users = 0
            main.removeCallbacks(tick)
            GameFeed.release(onFeed)
        }
    }

    private fun check() {
        val game = GameFeed.followedGame(app) ?: return
        val hl = HighlightTracker.current(game)
        val seen = handled[game.id]
        if (seen == null) {
            // First look at this game: don't alert for whatever already happened.
            handled[game.id] = hl?.playId ?: game.lastPlay?.id ?: ""
            return
        }
        if (hl == null || hl.playId == seen || !hl.isScoreOrTurnover) return
        handled[game.id] = hl.playId
        post(app, game, hl)
    }

    /** "TOUCHDOWN SEA · Walker 12-yd TD run · SEA 7 – 3 SF" */
    fun messageText(game: Game, hl: Highlight): String {
        val team = listOf(game.home, game.away).firstOrNull { it.id == hl.teamId }?.abbr
        return listOfNotNull(listOfNotNull(hl.label, team).joinToString(" "), hl.detail, GameText.scoreLine(game))
            .joinToString(" · ")
    }

    fun post(ctx: Context, game: Game, hl: Highlight) =
        postMessage(ctx, game.id, "${game.away.abbr} @ ${game.home.abbr}", messageText(game, hl))

    fun postMessage(ctx: Context, gameId: String, title: String, text: String) {
        if (ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        ensureChannel(ctx)
        val sender = Person.Builder().setName("Gameday").setKey("gameday").build()
        val me = Person.Builder().setName("Me").setKey("me").build()
        val messages = history.getOrPut(gameId) { mutableListOf() }
        messages += NotificationCompat.MessagingStyle.Message(text, System.currentTimeMillis(), sender)
        while (messages.size > 5) messages.removeAt(0)

        val style = NotificationCompat.MessagingStyle(me).setConversationTitle(title).setGroupConversation(false)
        messages.forEach { style.addMessage(it) }

        val id = gameId.hashCode()
        // Android Auto only shows messages that offer reply + mark-as-read actions.
        val reply = NotificationCompat.Action.Builder(
            R.drawable.ic_launcher, "Reply",
            receiverIntent(ctx, AlertReceiver.ACTION_REPLY, gameId, id, mutable = true),
        )
            .addRemoteInput(RemoteInput.Builder(KEY_REPLY).setLabel("Reply").build())
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_REPLY)
            .setShowsUserInterface(false)
            .build()
        val markRead = NotificationCompat.Action.Builder(
            R.drawable.ic_launcher, "Mark as read",
            receiverIntent(ctx, AlertReceiver.ACTION_READ, gameId, id, mutable = false),
        )
            .setSemanticAction(NotificationCompat.Action.SEMANTIC_ACTION_MARK_AS_READ)
            .setShowsUserInterface(false)
            .build()

        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher)
            .setStyle(style)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setSilent(false) // heads-up needs a "noisy" notification; the channel itself has no sound
            .addAction(reply)
            .addInvisibleAction(markRead)
            .setAutoCancel(true)
            .build()
        NotificationManagerCompat.from(ctx).notify(id, n)
    }

    fun clear(gameId: String) {
        history.remove(gameId)
    }

    private fun receiverIntent(ctx: Context, action: String, gameId: String, id: Int, mutable: Boolean): PendingIntent {
        val i = Intent(ctx, AlertReceiver::class.java).setAction(action).putExtra(EXTRA_GAME, gameId)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or
            (if (mutable) PendingIntent.FLAG_MUTABLE else PendingIntent.FLAG_IMMUTABLE)
        return PendingIntent.getBroadcast(ctx, id * 2 + (if (mutable) 1 else 0), i, flags)
    }

    /** High importance (pop-up) but no sound or vibration. */
    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) != null) return
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Big plays", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Scores and turnovers from the game you're following"
                setSound(null, null)
                enableVibration(false)
            }
        )
    }
}
