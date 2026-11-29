package io.github.stinkyt.gameday.alerts

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.stinkyt.gameday.R
import io.github.stinkyt.gameday.data.GameFeed
import io.github.stinkyt.gameday.data.GameState
import io.github.stinkyt.gameday.phone.MainActivity
import io.github.stinkyt.gameday.ui.GameText

/**
 * Keeps big-play alerts running in the background (e.g. while you're in Maps without the
 * Gameday card). Stops itself 15 minutes after the followed game ends.
 */
class AlertService : Service() {
    private val main = Handler(Looper.getMainLooper())
    private var finalSince = 0L
    private val onFeed: () -> Unit = { refresh() }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (!running) {
            running = true
            ensureChannel()
            ServiceCompat.startForeground(this, ONGOING_ID, ongoing("Starting…"), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            AlertWatcher.acquire(this)
            GameFeed.acquire(this, onFeed)
        }
        return START_STICKY
    }

    override fun onDestroy() {
        if (running) {
            running = false
            GameFeed.release(onFeed)
            AlertWatcher.release()
        }
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun refresh() {
        val game = GameFeed.followedGame(this)
        val text = game?.let { "${GameText.scoreLine(it)} · ${GameText.detailLine(it)}" } ?: "Waiting for a game"
        getSystemService(NotificationManager::class.java).notify(ONGOING_ID, ongoing(text))
        if (game?.state == GameState.FINAL) {
            if (finalSince == 0L) finalSince = System.currentTimeMillis()
            if (System.currentTimeMillis() - finalSince > 15 * 60_000L) stopSelf()
        } else finalSince = 0L
    }

    private fun ongoing(text: String) = NotificationCompat.Builder(this, CHANNEL)
        .setSmallIcon(R.drawable.ic_launcher)
        .setContentTitle("Game alerts on")
        .setContentText(text)
        .setOngoing(true)
        .setSilent(true)
        .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
        .addAction(0, "Stop", PendingIntent.getService(this, 1, Intent(this, AlertService::class.java).setAction(ACTION_STOP), PendingIntent.FLAG_IMMUTABLE))
        .build()

    private fun ensureChannel() {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Game alerts status", NotificationManager.IMPORTANCE_MIN)
        )
    }

    companion object {
        private const val CHANNEL = "alerts_status"
        private const val ONGOING_ID = 1
        private const val ACTION_STOP = "stop"

        @Volatile var running = false
            private set

        fun start(ctx: Context) = runCatching {
            ContextCompat.startForegroundService(ctx, Intent(ctx, AlertService::class.java))
        }.isSuccess

        fun stop(ctx: Context) = ctx.startService(Intent(ctx, AlertService::class.java).setAction(ACTION_STOP))
    }
}
