package io.github.stinkyt.fade.settings

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.view.WindowInsets
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/** A plain scrolling page of text, buttons and switches, shared by Fade's settings screens. */
abstract class PageActivity : Activity() {
    protected lateinit var content: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val scroll = ScrollView(this).apply { addView(content) }
        scroll.setOnApplyWindowInsetsListener { v, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            v.setPadding(0, bars.top, 0, bars.bottom)
            insets
        }
        setContentView(scroll)
    }

    /** Empties the page ready to be filled again. */
    protected fun clearPage() {
        content.removeAllViews()
        content.setPadding(dp(22), dp(18), dp(22), dp(40))
    }

    protected fun dp(v: Int) = (v * resources.displayMetrics.density + 0.5f).toInt()

    protected fun spaced(topDp: Int) = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(topDp) }

    protected fun text(s: String, size: Float, bold: Boolean = false, dim: Boolean = false) = TextView(this).apply {
        text = s
        textSize = size
        setTextColor(if (dim) 0xFFA8A8A8.toInt() else Color.WHITE)
        if (bold) typeface = Typeface.DEFAULT_BOLD
        setLineSpacing(0f, 1.15f)
    }

    protected fun header(s: String) {
        content.addView(text(s.uppercase(), 13f, bold = true).apply {
            letterSpacing = 0.08f
            setTextColor(0xFFA8A8A8.toInt())
        }, spaced(30))
    }

    protected fun para(s: String) {
        content.addView(text(s, 14f, dim = true), spaced(6))
    }

    protected fun button(label: String, onClick: () -> Unit) {
        content.addView(Button(this).apply {
            text = label
            isAllCaps = false
            setOnClickListener { onClick() }
        }, spaced(8))
    }

    protected fun toggle(label: String, value: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
        content.addView(Switch(this).apply {
            text = label
            textSize = 16f
            setTextColor(Color.WHITE)
            isChecked = value
            isEnabled = enabled
            alpha = if (enabled) 1f else 0.45f
            minHeight = dp(48)
            setOnCheckedChangeListener { _, on -> onChange(on) }
        }, spaced(8))
    }
}
