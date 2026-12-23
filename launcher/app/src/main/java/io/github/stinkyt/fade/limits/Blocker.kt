package io.github.stinkyt.fade.limits

import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.provider.Settings
import android.view.WindowManager

/** Puts a [GateView] over whatever app is in front. Needs "Display over other apps". */
object Blocker {
    enum class Kind { PAUSE, LIMIT }

    private var view: GateView? = null
    var pkg: String? = null
        private set
    var kind: Kind? = null
        private set

    fun canShow(ctx: Context) = Settings.canDrawOverlays(ctx)

    fun showLimit(ctx: Context, pkg: String, label: String, reason: String) {
        if (this.pkg == pkg && kind == Kind.LIMIT) return
        val gate = attach(ctx) ?: return
        this.pkg = pkg
        kind = Kind.LIMIT
        gate.showBlocked(label, reason) { goHome(ctx) }
    }

    fun showPause(ctx: Context, pkg: String, label: String, seconds: Int, opensToday: Int, onDone: () -> Unit) {
        if (this.pkg == pkg && kind == Kind.PAUSE) return
        val gate = attach(ctx) ?: return
        this.pkg = pkg
        kind = Kind.PAUSE
        gate.showPause(label, seconds, opensToday, onDone = { hide(ctx); onDone() }, onCancel = { goHome(ctx) })
    }

    fun hide(ctx: Context) {
        val v = view ?: return
        v.stop()
        try {
            ctx.applicationContext.getSystemService(WindowManager::class.java).removeView(v)
        } catch (e: Exception) {
        }
        view = null
        pkg = null
        kind = null
    }

    private fun attach(ctx: Context): GateView? {
        view?.let { return it }
        val app = ctx.applicationContext
        if (!canShow(app)) return null
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.OPAQUE,
        ).apply { title = "Fade gate" }
        val gate = GateView(app)
        return try {
            app.getSystemService(WindowManager::class.java).addView(gate, lp)
            view = gate
            gate
        } catch (e: Exception) {
            null
        }
    }

    /** Sends the user to the home screen. The card comes down once the app is no longer in front. */
    private fun goHome(ctx: Context) {
        try {
            ctx.applicationContext.startActivity(Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_HOME)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
        }
    }
}
