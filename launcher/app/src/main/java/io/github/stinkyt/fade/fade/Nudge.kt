package io.github.stinkyt.fade.fade

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Bundle
import io.github.stinkyt.fade.R

/** The "flip the gray switch" reminder, used until Fade is allowed to flip it itself. */
object Nudge {
    private const val CHANNEL = "nudge"
    private const val ID = 2

    fun post(ctx: Context, due: ManualDue) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Time to switch", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            })
        val open = PendingIntent.getActivity(ctx, 1, Intent(ctx, SwitchActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE)
        val toGray = due == ManualDue.TO_GRAY
        nm.notify(ID, Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat)
            .setContentTitle(if (toGray) "Color time is up" else "Break done")
            .setContentText(if (toGray) "Tap to switch the screen to gray." else "Tap to switch color back on.")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build())
    }

    fun clear(ctx: Context) {
        ctx.getSystemService(NotificationManager::class.java).cancel(ID)
    }
}

/** Opens Android's gray switch and gets out of the way. */
class SwitchActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Grayscale.openSwitch(this)
        finish()
    }
}
