package io.github.stinkyt.fade.fade

import kotlin.math.ceil

/** Words for the color timer. Pure, so it's unit-tested. */
object FadeText {
    /**
     * @param mode how the phone gets dulled when time is up
     * @param due in [GrayMode.MANUAL], what the user has to flip by hand
     */
    fun status(e: FadeEngine, mode: GrayMode, due: ManualDue = ManualDue.NONE): String {
        val word = if (mode == GrayMode.VEIL) "Washed out" else "Gray"
        return when {
            !e.config.enabled -> "Color timer off"
            e.paused -> "Color timer paused for Android Auto"
            mode == GrayMode.MANUAL && due == ManualDue.TO_GRAY -> "Color time is up · tap to switch to gray"
            mode == GrayMode.MANUAL && due == ManualDue.TO_COLOR -> "Break done · tap to switch color back on"
            e.reason == GrayReason.DAILY -> "$word until 4 AM · today's color is used up"
            e.reason == GrayReason.SESSION ->
                "$word · screen off for ${duration((e.config.breakMs / 60_000).toInt())} brings color back"
            else -> {
                val left = e.msUntilGray() ?: 0
                val day = e.dayLeftMs
                val base = "Color · ${duration(ceil(left / 60_000.0).toInt())} left"
                if (day != null && day > left) "$base · ${duration(ceil(day / 60_000.0).toInt())} today" else base
            }
        }
    }

    fun duration(minutes: Int): String = when {
        minutes < 60 -> "$minutes min"
        minutes % 60 == 0 -> "${minutes / 60} hr"
        else -> "${minutes / 60} hr ${minutes % 60} min"
    }
}
