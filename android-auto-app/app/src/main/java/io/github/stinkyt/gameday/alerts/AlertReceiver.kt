package io.github.stinkyt.gameday.alerts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat

/** Handles the car's "mark as read" / "reply" on big-play messages (replies are ignored). */
class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val gameId = intent.getStringExtra(AlertWatcher.EXTRA_GAME) ?: return
        NotificationManagerCompat.from(context).cancel(gameId.hashCode())
        AlertWatcher.clear(gameId)
    }

    companion object {
        const val ACTION_READ = "io.github.stinkyt.gameday.READ"
        const val ACTION_REPLY = "io.github.stinkyt.gameday.REPLY"
    }
}
