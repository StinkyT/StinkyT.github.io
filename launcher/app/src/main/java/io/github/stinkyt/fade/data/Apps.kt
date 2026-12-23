package io.github.stinkyt.fade.data

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserHandle
import android.os.UserManager

/** A launchable app. [user] is null in tests; on a phone it tells personal and work profile apart. */
data class AppInfo(
    val label: String,
    val component: ComponentName?,
    val user: UserHandle?,
    val key: String,
    val isWork: Boolean = false,
) {
    val packageName: String get() = key.substringBefore('/')
}

object Apps {
    /** Every app with a launcher icon, across profiles, sorted by name. */
    fun load(ctx: Context): List<AppInfo> {
        val launcher = ctx.getSystemService(LauncherApps::class.java)
        val users = ctx.getSystemService(UserManager::class.java)
        val me = Process.myUserHandle()
        val out = ArrayList<AppInfo>()
        for (user in users.userProfiles) {
            val serial = users.getSerialNumberForUser(user)
            val list = try { launcher.getActivityList(null, user) } catch (e: Exception) { emptyList() }
            for (a in list) {
                if (a.componentName.packageName == ctx.packageName) continue
                out.add(AppInfo(
                    label = a.label?.toString()?.trim().orEmpty().ifEmpty { a.componentName.packageName },
                    component = a.componentName,
                    user = user,
                    key = keyOf(a.componentName, serial),
                    isWork = user != me,
                ))
            }
        }
        return out.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }

    /** "package/class" for the main profile, with "#<serial>" appended for other profiles. */
    fun keyOf(component: ComponentName, userSerial: Long): String =
        component.flattenToString() + if (userSerial == 0L) "" else "#$userSerial"

    fun launch(ctx: Context, app: AppInfo): Boolean = try {
        ctx.getSystemService(LauncherApps::class.java).startMainActivity(app.component, app.user, null, null)
        true
    } catch (e: Exception) {
        false
    }

    fun openInfo(ctx: Context, app: AppInfo) {
        try {
            ctx.getSystemService(LauncherApps::class.java).startAppDetailsActivity(app.component, app.user, null, null)
        } catch (e: Exception) {
        }
    }
}

object AppSearch {
    /**
     * Matches for [query], best first: names starting with it, then names with a word starting
     * with it, then names containing it. A blank query returns everything.
     */
    fun filter(apps: List<AppInfo>, query: String): List<AppInfo> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return apps
        fun rank(a: AppInfo): Int {
            val l = a.label.lowercase()
            return when {
                l.startsWith(q) -> 0
                l.split(' ', '-', '.', '_').any { it.startsWith(q) } -> 1
                l.contains(q) -> 2
                else -> 3
            }
        }
        return apps.map { it to rank(it) }.filter { it.second < 3 }.sortedBy { it.second }.map { it.first }
    }
}
