package io.github.stinkyt.fade.limits

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

/**
 * The full-screen card that stands between you and an app: either a countdown before it opens,
 * or the news that today's time is used up. Shown inside Fade and, over other apps, as an overlay.
 */
class GateView(context: Context) : LinearLayout(context) {
    private val title = TextView(context)
    private val detail = TextView(context)
    private val count = TextView(context)
    private val button = Button(context)
    private val handler = Handler(Looper.getMainLooper())
    private var remaining = 0
    private var onDone: (() -> Unit)? = null
    private val tick = object : Runnable {
        override fun run() {
            remaining--
            if (remaining <= 0) {
                val done = onDone
                onDone = null
                done?.invoke()
            } else {
                count.text = remaining.toString()
                handler.postDelayed(this, 1_000)
            }
        }
    }

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_VERTICAL
        setBackgroundColor(0xFF0B0B0B.toInt())
        isClickable = true // swallow taps so nothing underneath can be used
        val pad = px(36)
        setPadding(pad, pad, pad, pad)

        addView(title.apply {
            textSize = 30f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
        })
        addView(detail.apply {
            textSize = 17f
            setTextColor(0xFFB8B8B8.toInt())
            setLineSpacing(0f, 1.15f)
            setPadding(0, px(12), 0, 0)
        })
        addView(count.apply {
            textSize = 96f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-thin", Typeface.NORMAL)
            includeFontPadding = false
            setPadding(0, px(28), 0, px(20))
        })
        addView(button.apply {
            isAllCaps = false
            textSize = 16f
        }, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { topMargin = px(8) })
    }

    /** Counts down [seconds], then calls [onDone]. [onCancel] runs if the user backs out. */
    fun showPause(appLabel: String, seconds: Int, opensToday: Int, onDone: () -> Unit, onCancel: () -> Unit) {
        stop()
        title.text = appLabel
        detail.text = when (opensToday) {
            0 -> "Opening in a moment. Still want it?"
            1 -> "Opened once already today. The wait grows each time."
            else -> "Opened $opensToday times today. The wait grows each time."
        }
        remaining = seconds
        count.text = seconds.toString()
        count.visibility = VISIBLE
        button.text = "Never mind"
        button.setOnClickListener { stop(); onCancel() }
        this.onDone = onDone
        handler.postDelayed(tick, 1_000)
    }

    /** Says the app is done for today. */
    fun showBlocked(appLabel: String, reason: String, onClose: () -> Unit) {
        stop()
        title.text = appLabel
        detail.text = "$reason\nIt opens again after 4 AM."
        count.visibility = GONE
        button.text = "Go home"
        button.setOnClickListener { onClose() }
    }

    /** Cancels any countdown without calling back. */
    fun stop() {
        handler.removeCallbacks(tick)
        onDone = null
    }

    private fun px(dp: Int) = (dp * resources.displayMetrics.density + 0.5f).toInt()
}
