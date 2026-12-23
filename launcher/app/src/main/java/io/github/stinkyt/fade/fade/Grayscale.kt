package io.github.stinkyt.fade.fade

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import io.github.stinkyt.fade.data.Store

/**
 * Turns the whole phone black-and-white using Android's own color-correction setting
 * (the same switch as Settings > Accessibility > Color correction > Grayscale).
 * Writing it needs WRITE_SECURE_SETTINGS, which can only be granted once over ADB.
 */
object Grayscale {
    const val ENABLED = "accessibility_display_daltonizer_enabled"
    private const val MODE = "accessibility_display_daltonizer"
    private const val MODE_GRAY = 0

    fun adbCommand(ctx: Context) =
        "adb shell pm grant ${ctx.packageName} android.permission.WRITE_SECURE_SETTINGS"

    fun hasPermission(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) == PackageManager.PERMISSION_GRANTED

    fun isGrayNow(ctx: Context): Boolean {
        val cr = ctx.contentResolver
        return Settings.Secure.getInt(cr, ENABLED, 0) == 1 && Settings.Secure.getInt(cr, MODE, -1) == MODE_GRAY
    }

    /** The same grant typed into a shell that is already on the phone. */
    fun shellCommand(ctx: Context) = "pm grant ${ctx.packageName} android.permission.WRITE_SECURE_SETTINGS"

    /** Opens Android's color-correction screen, where the user can flip gray on or off by hand. */
    fun openSwitch(ctx: Context) {
        val flags = Intent.FLAG_ACTIVITY_NEW_TASK
        try {
            ctx.startActivity(Intent("com.android.settings.ACCESSIBILITY_COLOR_SPACE_SETTINGS").addFlags(flags))
        } catch (e: Exception) {
            try {
                ctx.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(flags))
            } catch (e2: Exception) {
            }
        }
    }

    /**
     * The user went gray by hand and Fade has since been given the permission: take over,
     * so Fade turns color back on when the break is done.
     */
    fun adoptManual(ctx: Context) {
        if (!Store.manualGray(ctx)) return
        if (isGrayNow(ctx) && !Store.grayByUs(ctx)) Store.setGrayByUs(ctx, true, 0, MODE_GRAY)
        Store.setManualGray(ctx, false)
    }

    /** Makes the screen match [gray]. Returns false if the permission is missing. */
    fun set(ctx: Context, gray: Boolean): Boolean {
        if (!hasPermission(ctx)) return false
        val cr = ctx.contentResolver
        return try {
            if (gray) {
                if (!isGrayNow(ctx)) {
                    if (!Store.grayByUs(ctx)) {
                        // Remember the user's own color-correction choice so it comes back afterwards.
                        Store.setGrayByUs(ctx, true,
                            Settings.Secure.getInt(cr, ENABLED, 0), Settings.Secure.getInt(cr, MODE, -1))
                    }
                    Settings.Secure.putInt(cr, MODE, MODE_GRAY)
                    Settings.Secure.putInt(cr, ENABLED, 1)
                }
            } else if (Store.grayByUs(ctx)) {
                val prevMode = Store.prevDaltonMode(ctx)
                val prevEnabled = if (prevMode == MODE_GRAY) 0 else Store.prevDaltonEnabled(ctx)
                Settings.Secure.putInt(cr, ENABLED, prevEnabled)
                if (prevMode != MODE_GRAY) Settings.Secure.putInt(cr, MODE, prevMode)
                Store.setGrayByUs(ctx, false)
            }
            true
        } catch (e: SecurityException) {
            false
        }
    }
}
