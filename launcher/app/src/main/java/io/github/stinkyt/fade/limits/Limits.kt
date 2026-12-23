package io.github.stinkyt.fade.limits

import android.content.Context
import android.os.Handler
import android.os.Looper
import io.github.stinkyt.fade.data.Store

/**
 * Runs app limits and pauses for the whole app process: watches which app is in front, adds up
 * today's time, and puts up the gate when an app is spent or needs its pause. Main thread only.
 */
object Limits {
    private const val POLL_MS = 2_000L
    private const val SAVE_EVERY_MS = 20_000L
    /** After a pause is sat through, the app stays open-able this long after you leave it. */
    private const val GRACE_MS = 30_000L

    private lateinit var app: Context
    private var started = false
    private val handler = Handler(Looper.getMainLooper())
    private val poll = Runnable { tick() }
    private var foreground: Foreground? = null
    private var screenOn = false
    private var suspended = false
    private var dayKeyOf: (Long) -> String = { "" }
    private var lastPoll = 0L
    private var lastPkg: String? = null
    private var lastSave = 0L
    private var approvedPkg: String? = null
    private var approvedUntil = 0L
    private var folders: Map<String, FolderApps> = emptyMap()
    private var foldersStamp = -1

    lateinit var book: LimitBook
        private set

    fun start(ctx: Context, dayKeyOf: (Long) -> String) {
        if (started) return
        started = true
        app = ctx.applicationContext
        this.dayKeyOf = dayKeyOf
        book = LimitBook.fromJson(Store.limitsJson(app))
        book.rollDay(dayKeyOf(System.currentTimeMillis()))
    }

    /** Call when the screen turns on or off, and when limits are paused (Android Auto). */
    fun setState(screenOn: Boolean, suspended: Boolean) {
        if (screenOn == this.screenOn && suspended == this.suspended) return
        this.screenOn = screenOn
        this.suspended = suspended
        reschedule()
    }

    /** Call after changing limits, pauses or a permission. */
    fun changed() {
        save()
        reschedule()
    }

    /** Call when a permission may have changed. */
    fun recheck() = reschedule()

    fun save() {
        if (!started) return
        Store.setLimitsJson(app, book.toJson())
        lastSave = System.currentTimeMillis()
    }

    fun canWatch(): Boolean = Foreground.hasAccess(app)

    /** Folders as package sets, re-read only when the home layout has changed. */
    fun folders(): Map<String, FolderApps> {
        if (foldersStamp != Store.homeStamp) {
            foldersStamp = Store.homeStamp
            folders = Store.loadHome(app).folders.associate { f ->
                f.id to FolderApps(f.name, f.apps.map { it.substringBefore('/') }.toSet())
            }
        }
        return folders
    }

    /** For opening an app from Fade itself: why it's blocked today, or null. */
    fun blocked(pkg: String): String? {
        if (suspended) return null
        book.rollDay(dayKeyOf(System.currentTimeMillis()))
        return book.blocked(pkg, folders())
    }

    /** Seconds to wait before opening [pkg] from Fade (0 = none). */
    fun pauseDelay(pkg: String): Int = if (suspended) 0 else book.pauseDelay(pkg)

    /** The user sat through the pause for [pkg]. */
    fun passed(pkg: String) {
        book.recordOpen(pkg)
        approvedPkg = pkg
        approvedUntil = System.currentTimeMillis() + GRACE_MS
        save()
    }

    private fun reschedule() {
        handler.removeCallbacks(poll)
        if (!started) return
        if (screenOn && !suspended && book.isWatching && canWatch()) {
            lastPoll = System.currentTimeMillis()
            handler.postDelayed(poll, POLL_MS)
        } else {
            Blocker.hide(app)
            lastPkg = null
        }
    }

    private fun tick() {
        val now = System.currentTimeMillis()
        book.rollDay(dayKeyOf(now))
        val fg = foreground ?: Foreground(app).also { foreground = it }
        val pkg = fg.current(now)
        // Only count the stretch if the same app was in front at both ends of it.
        val delta = (now - lastPoll).coerceIn(0, 10_000)
        if (pkg != null && pkg == lastPkg && pkg != app.packageName) book.addUsage(pkg, delta)
        lastPoll = now
        lastPkg = pkg
        decide(pkg, now)
        if (now - lastSave >= SAVE_EVERY_MS) save()
        handler.removeCallbacks(poll)
        handler.postDelayed(poll, POLL_MS)
    }

    private fun decide(pkg: String?, now: Long) {
        if (pkg == null || pkg == app.packageName || !Blocker.canShow(app)) {
            Blocker.hide(app)
            return
        }
        val reason = book.blocked(pkg, folders())
        if (reason != null) {
            Blocker.showLimit(app, pkg, label(pkg), reason)
            return
        }
        if (book.pauseDelay(pkg) > 0) {
            if (approvedPkg == pkg && approvedUntil >= now) {
                approvedUntil = now + GRACE_MS // still in the app: keep it open-able
                if (Blocker.pkg != null) Blocker.hide(app)
            } else {
                Blocker.showPause(app, pkg, label(pkg), book.pauseDelay(pkg), book.opens[pkg] ?: 0) { passed(pkg) }
            }
            return
        }
        Blocker.hide(app)
    }

    fun label(pkg: String): String = try {
        val pm = app.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) {
        pkg
    }
}
