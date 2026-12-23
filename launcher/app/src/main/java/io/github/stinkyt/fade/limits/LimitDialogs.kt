package io.github.stinkyt.fade.limits

import android.app.Activity
import android.app.AlertDialog
import android.widget.Toast
import io.github.stinkyt.fade.data.Store

/** The "how many minutes a day?" dialogs, shared by the home screen and settings. */
object LimitDialogs {
    val MINUTES = listOf(5, 10, 15, 20, 30, 45, 60, 90, 120, 180)

    /**
     * Asks for a daily limit. [current] is the limit now (null = none); [spent] means it's already
     * used up today. In strict mode a spent limit can't be raised or removed until tomorrow.
     */
    fun choose(activity: Activity, title: String, current: Int?, spent: Boolean, onPick: (Int?) -> Unit) {
        val strict = Store.strict(activity)
        val options = ArrayList<Pair<String, Int?>>()
        for (m in MINUTES) options.add("${m} min a day" to m)
        if (current != null) options.add("No limit" to null)
        val checked = options.indexOfFirst { it.second == current }
        AlertDialog.Builder(activity)
            .setTitle(title)
            .setSingleChoiceItems(options.map { it.first }.toTypedArray(), checked) { dialog, which ->
                val picked = options[which].second
                val loosens = current != null && (picked == null || picked > current)
                if (strict && spent && loosens) {
                    Toast.makeText(activity, "Used up for today. You can loosen it after 4 AM.", Toast.LENGTH_LONG).show()
                } else {
                    onPick(picked)
                }
                dialog.dismiss()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    fun forApp(activity: Activity, pkg: String, label: String, onChanged: () -> Unit) {
        val book = Limits.book
        choose(activity, "Daily limit for $label", book.appLimits[pkg], book.appSpent(pkg)) { minutes ->
            if (minutes == null) book.appLimits.remove(pkg) else book.appLimits[pkg] = minutes
            Limits.changed()
            onChanged()
        }
    }

    fun forFolder(activity: Activity, id: String, name: String, onChanged: () -> Unit) {
        val book = Limits.book
        choose(activity, "Daily limit for the $name folder", book.folderLimits[id],
            book.folderSpent(id, Limits.folders()[id])) { minutes ->
            if (minutes == null) book.folderLimits.remove(id) else book.folderLimits[id] = minutes
            Limits.changed()
            onChanged()
        }
    }

    /** "12 of 30 min today" */
    fun progress(usedMs: Long, limitMinutes: Int): String =
        "${(usedMs / LimitBook.MIN).coerceAtMost(limitMinutes.toLong())} of $limitMinutes min today"
}
