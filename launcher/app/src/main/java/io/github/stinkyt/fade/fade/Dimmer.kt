package io.github.stinkyt.fade.fade

import android.content.Context
import android.provider.Settings
import io.github.stinkyt.fade.data.Store

/**
 * The "dull phone" effect: brightness down to minimum and the screen sleeping after 15 seconds
 * while color time is used up. Needs "Modify system settings". It sets these once when the
 * time runs out and puts back what was there before when color returns.
 */
object Dimmer {
    private const val SHORT_TIMEOUT_MS = 15_000
    private const val LOW_BRIGHTNESS = 1

    fun canWrite(ctx: Context) = Settings.System.canWrite(ctx)

    fun set(ctx: Context, on: Boolean) {
        if (on == Store.dimByUs(ctx)) return
        if (!canWrite(ctx)) {
            // Permission taken away while dimmed: nothing to restore with, so just forget it.
            if (!on) Store.setDimByUs(ctx, false)
            return
        }
        val cr = ctx.contentResolver
        try {
            if (on) {
                Store.setDimByUs(ctx, true,
                    Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS, 128),
                    Settings.System.getInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE,
                        Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC),
                    Settings.System.getInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, 60_000))
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE,
                    Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL)
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, LOW_BRIGHTNESS)
                Settings.System.putInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, SHORT_TIMEOUT_MS)
            } else {
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS, Store.prevBrightness(ctx))
                Settings.System.putInt(cr, Settings.System.SCREEN_BRIGHTNESS_MODE, Store.prevBrightnessMode(ctx))
                Settings.System.putInt(cr, Settings.System.SCREEN_OFF_TIMEOUT, Store.prevTimeout(ctx))
                Store.setDimByUs(ctx, false)
            }
        } catch (e: Exception) {
            if (!on) Store.setDimByUs(ctx, false)
        }
    }
}
