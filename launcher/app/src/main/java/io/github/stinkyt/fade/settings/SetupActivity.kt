package io.github.stinkyt.fade.settings

import android.Manifest
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import io.github.stinkyt.fade.fade.FadeRuntime
import io.github.stinkyt.fade.fade.FadeService
import io.github.stinkyt.fade.fade.Grayscale

/**
 * Walks through the two ways to get the screen gray: flipping Android's switch by hand when
 * Fade says so, or a one-time grant (done on the phone) that lets Fade flip it automatically.
 */
class SetupActivity : PageActivity() {
    private var hadPermission = false
    private val listener: () -> Unit = { if (Grayscale.hasPermission(this) != hadPermission) build() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        FadeService.start(this)
    }

    override fun onResume() {
        super.onResume()
        FadeRuntime.addListener(listener)
        build()
    }

    override fun onPause() {
        super.onPause()
        FadeRuntime.removeListener(listener)
    }

    private fun build() {
        clearPage()
        hadPermission = Grayscale.hasPermission(this)
        content.addView(text("Gray switch setup", 26f, bold = true))

        if (hadPermission) {
            content.addView(text("✓ Automatic. Fade can turn the screen gray and back by itself.", 16f), spaced(14))
            button("Preview gray for 5 seconds") { FadeRuntime.preview() }
            para("You can turn Wireless debugging off again. The permission stays until Fade is uninstalled.")
            button("Done") { finish() }
            return
        }

        para("Android won't let an app turn the whole screen gray on its own. " +
            "Start with A, which works right away. Do B when you have ten minutes and Fade takes over the switch.")
        para("Want something with no setup? Go back and turn on the wash-out veil instead: " +
            "a gray haze that needs just one toggle.")
        manualPath()
        automaticPath()
    }

    // --- A: flip it yourself ---

    private fun manualPath() {
        header("A. Flip it yourself")
        para("Fade tells you when your color time is up and when your break has earned it back. You flip the switch.")

        step(1, false, "Pick Grayscale as the correction mode",
            "Open color correction, choose Grayscale, and leave the main switch off for now. " +
                "That main switch is the one you'll flip.")
        button("Open color correction") { Grayscale.openSwitch(this) }

        step(2, false, "Put the switch one swipe away (optional)",
            "Pull down Quick Settings, tap the pencil, and drag the Color correction tile in. " +
                "Then gray is two taps from anywhere.")

        val notify = getSystemService(NotificationManager::class.java).areNotificationsEnabled()
        step(3, notify, "Let Fade remind you",
            if (notify) "Notifications are on. You'll get a silent pop-up when it's time to switch."
            else "Allow notifications so Fade can pop up a silent reminder when it's time to switch. " +
                "Without it, the reminder only shows on the home screen.")
        if (!notify) {
            button("Allow notifications") {
                if (Build.VERSION.SDK_INT >= 33 &&
                    shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS).not() &&
                    !askedNotifications) {
                    askedNotifications = true
                    requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 2)
                } else {
                    openNotificationSettings()
                }
            }
        }
        para("The same switch also lives in Developer options as Simulate color space → Monochromacy.")
    }

    // --- B: one-time grant on the phone ---

    private fun automaticPath() {
        header("B. Make it automatic")
        para("One command, run once on the phone itself over Wireless debugging. No computer needed.")

        val dev = Settings.Global.getInt(contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
        step(1, dev, "Turn on Developer options",
            if (dev) "Developer options are on."
            else "Open About phone, find Build number, and tap it 7 times. If you don't see it, look under " +
                "Software information or tap the Nothing OS box first.")
        if (!dev) button("Open About phone") { open(Settings.ACTION_DEVICE_INFO_SETTINGS) }

        step(2, false, "Turn on Wireless debugging",
            "In Developer options (Settings → System), turn on Wireless debugging. The phone needs to be on Wi-Fi.")
        button("Open Developer options") { open(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS) }

        step(3, false, "Install an ADB shell app and pair it",
            "LADB is one that runs on the phone. Follow its pairing steps: it asks for the code shown under " +
                "Wireless debugging → Pair device with pairing code. Keep that pairing screen open while you " +
                "enter the code, in split screen if the app asks for it.")

        step(4, false, "Run this command in that app", "Copy it, paste it into the shell, and press Enter.")
        command(Grayscale.shellCommand(this))

        step(5, false, "Come back here", "This page changes to \"Automatic\" once the permission is in.")
        button("Check now") {
            build()
            if (!Grayscale.hasPermission(this)) Toast.makeText(this, "Not granted yet", Toast.LENGTH_SHORT).show()
        }

        header("Or from a computer")
        para("With USB debugging on and the phone plugged in:")
        command(Grayscale.adbCommand(this))
    }

    // --- Pieces ---

    private var askedNotifications = false

    private fun step(number: Int, done: Boolean, title: String, detail: String) {
        content.addView(text("${if (done) "✓" else "$number."}  $title", 17f, bold = true), spaced(18))
        content.addView(text(detail, 14f, dim = true), spaced(4))
    }

    private fun command(cmd: String) {
        content.addView(text(cmd, 13f).apply {
            typeface = Typeface.MONOSPACE
            setTextIsSelectable(true)
            setBackgroundColor(0xFF1C1C1C.toInt())
            setPadding(dp(12), dp(12), dp(12), dp(12))
        }, spaced(8))
        button("Copy command") {
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("command", cmd))
            Toast.makeText(this, "Copied", Toast.LENGTH_SHORT).show()
        }
    }

    private fun open(action: String) {
        try {
            startActivity(Intent(action))
        } catch (e: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (e2: Exception) {
            }
        }
    }

    private fun openNotificationSettings() {
        try {
            startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, packageName))
        } catch (e: Exception) {
            open(Settings.ACTION_SETTINGS)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        build()
    }
}
