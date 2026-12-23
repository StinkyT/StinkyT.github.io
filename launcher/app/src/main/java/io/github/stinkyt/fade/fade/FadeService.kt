package io.github.stinkyt.fade.fade

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import io.github.stinkyt.fade.R
import io.github.stinkyt.fade.settings.SettingsActivity

/** Keeps the app alive in the background so the color timer doesn't miss screen on/off. */
class FadeService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        FadeRuntime.start(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Color timer", NotificationManager.IMPORTANCE_MIN).apply {
                setShowBadge(false)
            })
        val open = PendingIntent.getActivity(this, 0, Intent(this, SettingsActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE)
        val n = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("Fade color timer is running")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(1, n)
            }
        } catch (e: Exception) {
            // Android can refuse this when it restarts us in the background. The timer still
            // runs, and the next visit to the home screen puts the service back in the foreground.
        }
        return START_STICKY
    }

    companion object {
        private const val CHANNEL = "timer"

        fun start(ctx: Context) {
            FadeRuntime.start(ctx)
            try {
                ctx.startForegroundService(Intent(ctx, FadeService::class.java))
            } catch (e: Exception) {
                // Not allowed from the background; the next time Home opens it will start.
            }
        }
    }
}

/** Restarts the timer after the phone boots or Fade is updated. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        FadeService.start(context)
    }
}
