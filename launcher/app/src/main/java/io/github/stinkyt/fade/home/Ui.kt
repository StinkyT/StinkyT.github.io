package io.github.stinkyt.fade.home

import android.app.Activity
import android.app.AlertDialog
import android.content.Context
import android.text.InputType
import android.widget.EditText
import android.widget.FrameLayout
import android.graphics.Color
import android.util.TypedValue
import android.view.View
import android.widget.TextView

internal fun View.dp(v: Int): Int = (v * resources.displayMetrics.density + 0.5f).toInt()

/** White text with a soft shadow so it stays readable on any wallpaper. */
internal fun TextView.overWallpaper() {
    setTextColor(Color.WHITE)
    setShadowLayer(8f, 0f, 1f, 0xB0000000.toInt())
}

internal fun Context.rippleBackground(): Int {
    val tv = TypedValue()
    theme.resolveAttribute(android.R.attr.selectableItemBackground, tv, true)
    return tv.resourceId
}

/** Asks for a folder name; [onDone] gets it only if it isn't blank. */
fun Activity.askFolderName(title: String, current: String, onDone: (String) -> Unit) {
    val input = EditText(this).apply {
        setText(current)
        setSelection(current.length)
        hint = "Folder name"
        isSingleLine = true
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
    }
    val box = FrameLayout(this).apply {
        val pad = (24 * resources.displayMetrics.density).toInt()
        setPadding(pad, pad / 2, pad, 0)
        addView(input)
    }
    AlertDialog.Builder(this)
        .setTitle(title)
        .setView(box)
        .setPositiveButton("Save") { _, _ ->
            val name = input.text.toString().trim()
            if (name.isNotEmpty()) onDone(name)
        }
        .setNegativeButton("Cancel", null)
        .show()
    input.requestFocus()
}
