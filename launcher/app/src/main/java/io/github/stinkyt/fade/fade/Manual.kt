package io.github.stinkyt.fade.fade

/** What the user needs to do by hand when Fade can't flip the gray switch itself. */
enum class ManualDue { NONE, TO_GRAY, TO_COLOR }

object Manual {
    /**
     * @param wantGray the timer says the phone should be gray
     * @param isGray the phone's gray switch is on right now
     * @param wentGrayForFade the user switched to gray after a Fade nudge (so Fade may ask to undo it)
     */
    fun due(wantGray: Boolean, isGray: Boolean, wentGrayForFade: Boolean): ManualDue = when {
        wantGray && !isGray -> ManualDue.TO_GRAY
        !wantGray && isGray && wentGrayForFade -> ManualDue.TO_COLOR
        else -> ManualDue.NONE
    }

    /** Time to wait before reminding again while the user keeps going in color. */
    const val RENUDGE_MS = 5 * 60_000L
}
