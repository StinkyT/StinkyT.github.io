package io.github.stinkyt.fade.fade

import android.content.Context
import android.graphics.PixelFormat
import android.hardware.input.InputManager
import android.os.Build
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager

/**
 * The stand-in for real grayscale: a see-through gray sheet over the whole screen that washes
 * the color and contrast out of whatever is underneath. Needs "Display over other apps".
 * Taps pass straight through it.
 */
object Veil {
    private const val COLOR = 0xFF7C7C7C.toInt()
    private var view: View? = null
    private var shownAlpha = 0f

    fun canShow(ctx: Context) = Settings.canDrawOverlays(ctx)

    /**
     * How strong the sheet is. [strength] is the user's setting (0-1) and [overMs] is how far past
     * the limit they are: it starts at 60% of full strength and reaches full after ten more minutes.
     */
    fun alphaFor(strength: Float, overMs: Long): Float {
        val ramp = 0.6f + 0.4f * (overMs.coerceIn(0, RAMP_MS).toFloat() / RAMP_MS)
        return (strength * ramp).coerceIn(0f, 1f)
    }

    /** Shows the sheet at [alpha] (0 removes it). */
    fun set(ctx: Context, alpha: Float) {
        val app = ctx.applicationContext
        val wm = app.getSystemService(WindowManager::class.java)
        if (alpha <= 0.01f || !canShow(app)) {
            view?.let { try { wm.removeView(it) } catch (e: Exception) { } }
            view = null
            shownAlpha = 0f
            return
        }
        // Android stops taps reaching the app underneath if a see-through overlay is too solid.
        val a = alpha.coerceAtMost(maxAlpha(app))
        val existing = view
        if (existing != null) {
            if (kotlin.math.abs(a - shownAlpha) < 0.01f) return
            val lp = existing.layoutParams as WindowManager.LayoutParams
            lp.alpha = a
            try { wm.updateViewLayout(existing, lp) } catch (e: Exception) { }
            shownAlpha = a
            return
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            this.alpha = a
            gravity = Gravity.TOP or Gravity.START
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            fitInsetsTypes = 0
            title = "Fade veil"
        }
        val v = View(app).apply { setBackgroundColor(COLOR) }
        try {
            wm.addView(v, lp)
            view = v
            shownAlpha = a
        } catch (e: Exception) {
            view = null
        }
    }

    private fun maxAlpha(ctx: Context): Float {
        val system = if (Build.VERSION.SDK_INT >= 31) {
            try {
                ctx.getSystemService(InputManager::class.java).maximumObscuringOpacityForTouch
            } catch (e: Exception) {
                0.8f
            }
        } else 0.8f
        return (system - 0.02f).coerceIn(0.1f, 0.78f)
    }

    const val RAMP_MS = 10 * 60_000L
}
