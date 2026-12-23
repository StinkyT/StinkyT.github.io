package io.github.stinkyt.fade.limits

import org.json.JSONObject

/** A folder as the limits see it: its name and the packages in it. */
data class FolderApps(val name: String, val packages: Set<String>)

/**
 * Daily app limits and "pause before opening", plus today's running totals.
 * Apps are identified by package name. Pure data and rules, no Android.
 */
class LimitBook(
    /** package -> minutes allowed per day */
    val appLimits: MutableMap<String, Int> = mutableMapOf(),
    /** folder id -> minutes per day shared by every app in the folder */
    val folderLimits: MutableMap<String, Int> = mutableMapOf(),
    /** packages that make you wait before they open */
    val pauseApps: MutableSet<String> = mutableSetOf(),
    var pauseSeconds: Int = 15,
    var dayKey: String = "",
    val usedMs: MutableMap<String, Long> = mutableMapOf(),
    val opens: MutableMap<String, Int> = mutableMapOf(),
) {
    val hasLimits: Boolean get() = appLimits.isNotEmpty() || folderLimits.isNotEmpty()
    val isWatching: Boolean get() = hasLimits || pauseApps.isNotEmpty()

    /** Starts a fresh day's totals when the day changes. */
    fun rollDay(key: String) {
        if (key != dayKey) {
            dayKey = key
            usedMs.clear()
            opens.clear()
        }
    }

    fun addUsage(pkg: String, ms: Long) {
        if (ms > 0) usedMs[pkg] = (usedMs[pkg] ?: 0) + ms
    }

    fun used(pkg: String): Long = usedMs[pkg] ?: 0
    fun folderUsed(folder: FolderApps): Long = folder.packages.sumOf { used(it) }

    fun appSpent(pkg: String): Boolean = appLimits[pkg]?.let { used(pkg) >= it * MIN } ?: false
    fun folderSpent(id: String, folder: FolderApps?): Boolean {
        val limit = folderLimits[id] ?: return false
        return folder != null && folderUsed(folder) >= limit * MIN
    }

    /** Why [pkg] can't be used any more today, or null if it can. */
    fun blocked(pkg: String, folders: Map<String, FolderApps>): String? {
        appLimits[pkg]?.let { if (used(pkg) >= it * MIN) return "Today's ${minutes(it)} are used up." }
        for ((id, limit) in folderLimits) {
            val folder = folders[id] ?: continue
            if (pkg in folder.packages && folderUsed(folder) >= limit * MIN) {
                return "Today's ${minutes(limit)} for the ${folder.name} folder are used up."
            }
        }
        return null
    }

    /** Seconds to wait before [pkg] opens: the base, plus 5 for every time it was opened today. */
    fun pauseDelay(pkg: String): Int =
        if (pkg in pauseApps) (pauseSeconds + STEP_SECONDS * (opens[pkg] ?: 0)).coerceAtMost(MAX_PAUSE_SECONDS) else 0

    fun recordOpen(pkg: String) {
        opens[pkg] = (opens[pkg] ?: 0) + 1
    }

    /** Forgets limits for folders that no longer exist. */
    fun pruneFolders(existing: Set<String>) {
        folderLimits.keys.retainAll(existing)
    }

    fun toJson(): String = JSONObject().apply {
        put("appLimits", JSONObject(appLimits as Map<*, *>))
        put("folderLimits", JSONObject(folderLimits as Map<*, *>))
        put("pauseApps", org.json.JSONArray(pauseApps.sorted()))
        put("pauseSeconds", pauseSeconds)
        put("dayKey", dayKey)
        put("usedMs", JSONObject(usedMs as Map<*, *>))
        put("opens", JSONObject(opens as Map<*, *>))
    }.toString()

    companion object {
        const val MIN = 60_000L
        const val STEP_SECONDS = 5
        const val MAX_PAUSE_SECONDS = 90

        fun minutes(m: Int): String = if (m == 1) "1 minute" else "$m minutes"

        fun fromJson(json: String?): LimitBook {
            val book = LimitBook()
            if (json.isNullOrEmpty()) return book
            try {
                val root = JSONObject(json)
                root.optJSONObject("appLimits")?.let { o -> o.keys().forEach { book.appLimits[it] = o.getInt(it) } }
                root.optJSONObject("folderLimits")?.let { o -> o.keys().forEach { book.folderLimits[it] = o.getInt(it) } }
                root.optJSONArray("pauseApps")?.let { a -> for (i in 0 until a.length()) book.pauseApps.add(a.getString(i)) }
                book.pauseSeconds = root.optInt("pauseSeconds", 15)
                book.dayKey = root.optString("dayKey", "")
                root.optJSONObject("usedMs")?.let { o -> o.keys().forEach { book.usedMs[it] = o.getLong(it) } }
                root.optJSONObject("opens")?.let { o -> o.keys().forEach { book.opens[it] = o.getInt(it) } }
            } catch (e: Exception) {
                return LimitBook()
            }
            return book
        }
    }
}
