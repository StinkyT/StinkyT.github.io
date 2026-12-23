package io.github.stinkyt.fade.home

import android.content.Context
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
