package io.github.stinkyt.fade.settings

import android.app.AlertDialog
import android.app.role.RoleManager
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import io.github.stinkyt.fade.data.Apps
import io.github.stinkyt.fade.data.HomeItem
import io.github.stinkyt.fade.data.HomeModel
import io.github.stinkyt.fade.data.Store
import io.github.stinkyt.fade.fade.FadeRuntime
import io.github.stinkyt.fade.fade.FadeService
import io.github.stinkyt.fade.fade.FadeText
import io.github.stinkyt.fade.fade.Grayscale
import io.github.stinkyt.fade.fade.ManualDue
import io.github.stinkyt.fade.home.askFolderName
import io.github.stinkyt.fade.update.Updater
import kotlin.concurrent.thread

/** Fade's settings: home-screen setup, the color timer, looks, hidden apps and updates. */
class SettingsActivity : PageActivity() {
    private var wasGray = false
    private var hadPermission = false
    private var shownDue = ManualDue.NONE
    private var release: Updater.Release? = null
    private var updateStatus = "Tap to check for a newer version."
    private var timerStatus: TextView? = null

    private val listener: () -> Unit = {
        // Rebuild only when something structural changed, so sliders don't jump mid-drag.
        if (FadeRuntime.engine.isGray != wasGray || Grayscale.hasPermission(this) != hadPermission ||
            FadeRuntime.manualDue != shownDue) build()
        else timerStatus?.text = FadeRuntime.statusText()
    }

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
        wasGray = FadeRuntime.engine.isGray
        hadPermission = Grayscale.hasPermission(this)
        shownDue = FadeRuntime.manualDue

        content.addView(text("Fade", 30f, bold = true))
        content.addView(text("Version ${version()}", 13f, dim = true))

        homeSection()
        layoutSection()
        timerSection()
        lookSection()
        updateSection()

        header("Gestures")
        para("Swipe up: all apps and search\nSwipe down: notifications\nLong-press an app: pin, folder, hide, uninstall\n" +
            "Long-press a pinned app or folder: move, rename, remove\nLong-press empty space, or tap the color line: these settings\n" +
            "Tap the clock: alarms")
    }

    // --- Home screen ---

    private fun homeSection() {
        header("Home screen")
        val roles = getSystemService(RoleManager::class.java)
        if (roles.isRoleHeld(RoleManager.ROLE_HOME)) {
            para("Fade is your home screen.")
            button("Switch back to another home app") { openHomeSettings() }
        } else {
            para("Fade isn't your home screen yet.")
            button("Make Fade my home screen") {
                try {
                    @Suppress("DEPRECATION")
                    startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME), 1)
                } catch (e: Exception) {
                    openHomeSettings()
                }
            }
        }
    }

    private fun openHomeSettings() {
        try {
            startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
        } catch (e: Exception) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    // --- Color timer ---

    private fun timerSection() {
        header("Color timer")
        timerStatus = text(FadeRuntime.statusText(), 16f).also { content.addView(it) }
        if (FadeRuntime.manualDue != ManualDue.NONE) {
            button("Open the gray switch") { Grayscale.openSwitch(this) }
        }

        if (!hadPermission) {
            para("Fade can't flip the gray switch by itself yet, so it tells you when to flip it by hand. " +
                "A one-time setup on the phone makes it automatic.")
            button("Set up the gray switch") { startActivity(Intent(this, SetupActivity::class.java)) }
        }

        val locked = wasGray && Store.strict(this)
        if (locked) {
            para("The phone is gray, so these are locked. They unlock when color comes back.")
        }

        toggle("Fade to gray", Store.fadeEnabled(this), !locked) {
            Store.setFadeEnabled(this, it)
            FadeRuntime.reloadConfig()
        }
        stepper("Color per sitting", SESSION_STEPS, Store.sessionMinutes(this), !locked,
            "Use the phone this long without a real break and it goes gray.") {
            Store.setSessionMinutes(this, it)
        }
        stepper("Break that brings color back", BREAK_STEPS, Store.breakMinutes(this), !locked,
            "The screen has to stay off this long. Shorter gaps count as the same sitting.") {
            Store.setBreakMinutes(this, it)
        }
        stepper("Color per day", DAILY_STEPS, Store.dailyMinutes(this), !locked,
            "Total color time across all sittings. When it runs out, gray until 4 AM.") {
            Store.setDailyMinutes(this, it)
        }
        toggle("Pause while connected to Android Auto", Store.pauseInCar(this), !locked) {
            Store.setPauseInCar(this, it)
            FadeRuntime.reloadConfig()
        }
        toggle("Lock these settings while gray", Store.strict(this), !locked) {
            Store.setStrict(this, it)
        }
        if (hadPermission) {
            button("Preview gray for 5 seconds") { FadeRuntime.preview() }
        }
    }

    // --- Look ---

    private fun lookSection() {
        header("Look")
        button("Change wallpaper") {
            try {
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Wallpaper"))
            } catch (e: Exception) {
                Toast.makeText(this, "No wallpaper picker found", Toast.LENGTH_SHORT).show()
            }
        }
        val label = text("Darken wallpaper: ${Store.dim(this)}%", 16f)
        content.addView(label, spaced(14))
        content.addView(SeekBar(this).apply {
            max = 90
            progress = Store.dim(this@SettingsActivity)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar?, value: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    Store.setDim(this@SettingsActivity, value)
                    label.text = "Darken wallpaper: $value%"
                }
                override fun onStartTrackingTouch(bar: SeekBar?) {}
                override fun onStopTrackingTouch(bar: SeekBar?) {}
            })
        }, spaced(6))
        para("Makes the text easier to read on a bright wallpaper.")
        toggle("Open the keyboard with the app list", Store.autoKeyboard(this), true) {
            Store.setAutoKeyboard(this, it)
        }
    }

    // --- Apps and folders ---

    private fun layoutSection() {
        val model = Store.loadHome(this)
        header("Apps and folders")
        para("Tick many apps at once. Adding an app to a folder or to home moves it there from wherever it was.")

        val pinned = model.items.count { it is HomeItem.App }
        button("Pinned to home… ($pinned)") {
            pick("Pinned to home",
                { m -> m.items.filterIsInstance<HomeItem.App>().map { it.key }.toSet() },
                { m, checked, shown -> m.setPinned(checked, shown) })
        }
        for (folder in model.folders) {
            val n = folder.apps.size
            button("Folder: ${folder.name} · $n ${if (n == 1) "app" else "apps"}") { folderMenu(folder.id, folder.name) }
        }
        button("New folder…") {
            askFolderName("New folder", "") { name ->
                val fresh = Store.loadHome(this)
                val created = fresh.addFolder(name)
                Store.saveHome(this, fresh)
                build()
                pickForFolder(created.id, created.name)
            }
        }
        button("Hidden from the app list… (${model.hidden.size})") {
            pick("Hidden from the app list", { m -> m.hidden.toSet() }, { m, checked, shown -> m.setHidden(checked, shown) })
        }
        para("Hidden apps still open from a folder or home. To reorder, long-press a row on the home screen.")
    }

    private fun folderMenu(id: String, name: String) {
        AlertDialog.Builder(this)
            .setTitle(name)
            .setItems(arrayOf("Choose apps…", "Rename", "Delete folder")) { _, which ->
                when (which) {
                    0 -> pickForFolder(id, name)
                    1 -> askFolderName("Rename folder", name) { newName ->
                        edit { it.folder(id)?.name = newName }
                    }
                    2 -> AlertDialog.Builder(this)
                        .setMessage("Delete the folder \"$name\"? The apps in it stay installed.")
                        .setPositiveButton("Delete") { _, _ -> edit { it.deleteFolder(id) } }
                        .setNegativeButton("Cancel", null)
                        .show()
                }
            }
            .show()
    }

    private fun pickForFolder(id: String, name: String) {
        pick("Apps in $name",
            { m -> m.folder(id)?.apps?.toSet() ?: emptySet() },
            { m, checked, shown -> m.setFolderApps(id, checked, shown) })
    }

    /** Reloads the saved layout first, so a change made on the home screen meanwhile isn't overwritten. */
    private fun edit(change: (HomeModel) -> Unit) {
        val fresh = Store.loadHome(this)
        change(fresh)
        Store.saveHome(this, fresh)
        build()
    }

    /** Opens the app checklist. [apply] gets the ticked keys and every key that was offered. */
    private fun pick(
        title: String,
        current: (HomeModel) -> Set<String>,
        apply: (HomeModel, Set<String>, Set<String>) -> Unit,
    ) {
        thread {
            val apps = Apps.load(this)
            runOnUiThread {
                if (isDestroyed || isFinishing) return@runOnUiThread
                val model = Store.loadHome(this)
                val entries = apps.map {
                    AppPickerView.Entry(it.key, if (it.isWork) "${it.label} (work)" else it.label, model.placeOf(it.key))
                }
                val picker = AppPickerView(this, entries, current(model))
                AlertDialog.Builder(this)
                    .setTitle(title)
                    .setView(picker)
                    .setPositiveButton("Save") { _, _ ->
                        val shown = entries.map { it.key }.toSet()
                        edit { apply(it, picker.checked, shown) }
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }
    }

    // --- Updates ---

    private fun updateSection() {
        header("Updates")
        para(updateStatus)
        val found = release
        if (found != null) {
            button("Install ${found.name}") {
                setUpdateStatus("Downloading…")
                thread {
                    try {
                        Updater.install(applicationContext, found)
                        runOnUiThread { setUpdateStatus("Downloaded. Android will ask to confirm the update.") }
                    } catch (e: Exception) {
                        runOnUiThread { setUpdateStatus("Download failed. Check your connection and try again.") }
                    }
                }
            }
        } else {
            button("Check for updates") {
                setUpdateStatus("Checking…")
                thread {
                    val latest = try { Updater.latest() } catch (e: Exception) { null }
                    runOnUiThread {
                        when {
                            latest == null -> setUpdateStatus("Couldn't reach GitHub, or no Fade release yet.")
                            latest.version > Updater.currentVersion(this) -> {
                                release = latest
                                setUpdateStatus("${latest.name} is available.")
                            }
                            else -> setUpdateStatus("You're on the newest version.")
                        }
                    }
                }
            }
        }
    }

    private fun setUpdateStatus(s: String) {
        updateStatus = s
        if (!isDestroyed) build()
    }

    private fun version(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
    } catch (e: Exception) {
        "?"
    }

    /** "Label   [-] 20 min [+]" moving through [steps]; 0 reads as "Off". */
    private fun stepper(label: String, steps: List<Int>, current: Int, enabled: Boolean, help: String, onChange: (Int) -> Unit) {
        var index = steps.indexOfFirst { it >= current }.let { if (it < 0) steps.lastIndex else it }
        if (current == 0 && steps.first() == 0) index = 0
        val value = TextView(this).apply {
            textSize = 17f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            minWidth = dp(96)
        }
        fun show() {
            value.text = if (steps[index] == 0) "Off" else FadeText.duration(steps[index])
        }
        fun step(delta: Int) {
            val next = (index + delta).coerceIn(0, steps.lastIndex)
            if (next == index) return
            index = next
            show()
            onChange(steps[index])
            FadeRuntime.reloadConfig()
        }
        show()
        content.addView(text(label, 16f), spaced(16))
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            alpha = if (enabled) 1f else 0.45f
        }
        fun stepButton(symbol: String, description: String, delta: Int) = Button(this).apply {
            text = symbol
            textSize = 20f
            contentDescription = "$description $label"
            isEnabled = enabled
            minimumWidth = dp(64)
            minWidth = dp(64)
            setOnClickListener { step(delta) }
        }
        row.addView(stepButton("−", "Less", -1))
        row.addView(value)
        row.addView(stepButton("+", "More", 1))
        content.addView(row, spaced(2))
        content.addView(text(help, 13f, dim = true), spaced(2))
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        build()
    }

    private companion object {
        val SESSION_STEPS = listOf(5, 10, 15, 20, 25, 30, 40, 45, 60, 90, 120)
        val BREAK_STEPS = listOf(2, 5, 10, 15, 20, 30, 45, 60)
        val DAILY_STEPS = listOf(0, 30, 45, 60, 75, 90, 120, 150, 180, 240, 300, 360)
    }
}
