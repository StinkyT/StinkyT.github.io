package io.github.stinkyt.fade.limits

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process

/** Tells which app is on screen, using Android's "Usage access". */
class Foreground(ctx: Context) {
    private val usage = ctx.getSystemService(UsageStatsManager::class.java)
    private var last: String? = null
    private var readUpTo = 0L

    /** The package of the app in front right now, or null if not known yet. */
    fun current(now: Long): String? {
        // First call: look back far enough to find the app that's already open.
        val from = if (readUpTo == 0L) now - 2 * 60 * 60_000L else readUpTo - 1_000
        try {
            val events = usage.queryEvents(from, now + 1_000)
            val e = UsageEvents.Event()
            while (events.hasNextEvent()) {
                events.getNextEvent(e)
                if (e.eventType == UsageEvents.Event.ACTIVITY_RESUMED) last = e.packageName
            }
            readUpTo = now
        } catch (e: Exception) {
            return null
        }
        return last
    }

    companion object {
        fun hasAccess(ctx: Context): Boolean = try {
            val ops = ctx.getSystemService(AppOpsManager::class.java)
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName) ==
                AppOpsManager.MODE_ALLOWED
        } catch (e: Exception) {
            false
        }
    }
}
