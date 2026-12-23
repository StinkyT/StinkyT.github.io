package io.github.stinkyt.fade.fade

import kotlin.math.ceil

/** Words for the color timer. Pure, so it's unit-tested. */
object FadeText {
    /**
     * @param automatic Fade may flip the gray switch itself
     * @param due what the user has to flip by hand, when it may not
     */
    fun status(e: FadeEngine, automatic: Boolean, due: ManualDue = ManualDue.NONE): String = when {
        !e.config.enabled -> "Color timer off"
        e.paused -> "Color timer paused for Android Auto"
        !automatic && due == ManualDue.TO_GRAY -> "Color time is up · tap to switch to gray"
        !automatic && due == ManualDue.TO_COLOR -> "Break done · tap to switch color back on"
        e.reason == GrayReason.DAILY -> "Gray until 4 AM · today's color is used up"
        e.reason == GrayReason.SESSION ->
            "Gray · screen off for ${duration((e.config.breakMs / 60_000).toInt())} brings color back"
        else -> {
            val left = e.msUntilGray() ?: 0
            val day = e.dayLeftMs
            val base = "Color · ${duration(ceil(left / 60_000.0).toInt())} left"
            if (day != null && day > left) "$base · ${duration(ceil(day / 60_000.0).toInt())} today" else base
        }
    }

    fun duration(minutes: Int): String = when {
        minutes < 60 -> "$minutes min"
        minutes % 60 == 0 -> "${minutes / 60} hr"
        else -> "${minutes / 60} hr ${minutes % 60} min"
    }
}
