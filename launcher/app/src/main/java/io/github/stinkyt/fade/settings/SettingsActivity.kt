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
import io.github.stinkyt.fade.fade.Dimmer
import io.github.stinkyt.fade.fade.FadeRuntime
import io.github.stinkyt.fade.fade.FadeService
import io.github.stinkyt.fade.fade.FadeText
import io.github.stinkyt.fade.fade.Grayscale
import io.github.stinkyt.fade.fade.ManualDue
import io.github.stinkyt.fade.fade.Veil
import io.github.stinkyt.fade.home.askFolderName
import io.github.stinkyt.fade.limits.Blocker
import io.github.stinkyt.fade.limits.LimitDialogs
import io.github.stinkyt.fade.limits.Limits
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
        // A permission may have been switched on while we were away.
        FadeRuntime.reloadConfig()
        Limits.recheck()
        build()
    }

    override fun onPause() {
        super.onPause()
        FadeRuntime.removeListener(listener)
    }

    private fun build() {
        clearPage()
        hintShown = false
        wasGray = FadeRuntime.engine.isGray
        hadPermission = Grayscale.hasPermission(this)
        shownDue = FadeRuntime.manualDue

        content.addView(text("Fade", 30f, bold = true))
        content.addView(text("Version ${version()}", 13f, dim = true))

        homeSection()
        layoutSection()
        timerSection()
        effectsSection()
        limitsSection()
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
        toggle("Strict: no loosening while gray or once a limit is used up", Store.strict(this), !locked) {
            Store.setStrict(this, it)
        }
    }

    // --- What happens when time is up ---

    private fun effectsSection() {
        header("When color time is up")
        val locked = wasGray && Store.strict(this)

        if (hadPermission) {
            para("✓ Real grayscale: Fade turns the whole screen black-and-white by itself.")
        } else {
            para("Real grayscale needs a one-time grant. Until then Fade reminds you to flip the switch by hand, " +
                "or you can use the wash-out veil below, which needs no setup beyond one toggle.")
            button("Set up real grayscale") { startActivity(Intent(this, SetupActivity::class.java)) }

            val canVeil = Veil.canShow(this)
            toggle("Wash-out veil", Store.veilEnabled(this), !locked) {
                Store.setVeilEnabled(this, it)
                FadeRuntime.reloadConfig()
                if (it && !Veil.canShow(this)) openAppSetting(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
                build()
            }
            para("A gray haze over everything that drains color and contrast. It starts lighter and reaches " +
                "full strength after ten more minutes. Not true black-and-white, and it doesn't cover the " +
                "status bar or keyboard.")
            if (Store.veilEnabled(this)) {
                if (!canVeil) {
                    para("Needs: Display over other apps.")
                    button("Allow display over other apps") { openAppSetting(Settings.ACTION_MANAGE_OVERLAY_PERMISSION) }
                }
                stepper("Veil strength", VEIL_STEPS, Store.veilStrength(this), !locked,
                    "Higher is duller and harder to read.", { "$it%" }) {
                    Store.setVeilStrength(this, it)
                }
            }
        }
        if (hadPermission || (Store.veilEnabled(this) && Veil.canShow(this))) {
            button("Preview for 5 seconds") { FadeRuntime.preview() }
        }

        toggle("Dim the screen and sleep after 15 seconds", Store.dimEnabled(this), !locked) {
            Store.setDimEnabled(this, it)
            FadeRuntime.reloadConfig()
            if (it && !Dimmer.canWrite(this)) openAppSetting(Settings.ACTION_MANAGE_WRITE_SETTINGS)
            build()
        }
        para("Brightness drops to minimum when time is up and comes back with color. You can still drag it up by hand.")
        if (Store.dimEnabled(this) && !Dimmer.canWrite(this)) {
            para("Needs: Modify system settings.")
            button("Allow modifying system settings") { openAppSetting(Settings.ACTION_MANAGE_WRITE_SETTINGS) }
        }
        if ((Store.veilEnabled(this) && !hadPermission && !Veil.canShow(this)) ||
            (Store.dimEnabled(this) && !Dimmer.canWrite(this))) restrictedHint()
    }

    // --- App limits and pauses ---

    private fun limitsSection() {
        val book = Limits.book
        val folders = Limits.folders()
        book.pruneFolders(folders.keys)
        header("App limits")
        para("Give an app, or a whole folder, a number of minutes a day. When they're gone a \"used up\" screen " +
            "covers the app until 4 AM. Not counted while connected to Android Auto.")

        val watch = Limits.canWatch()
        val overlay = Blocker.canShow(this)
        if (!watch) {
            para("Needs: Usage access, so Fade can see which app is open.")
            button("Allow usage access") { openAppSetting(Settings.ACTION_USAGE_ACCESS_SETTINGS) }
        }
        if (!overlay) {
            para("Needs: Display over other apps, to cover an app that's out of time.")
            button("Allow display over other apps") { openAppSetting(Settings.ACTION_MANAGE_OVERLAY_PERMISSION) }
        }
        if (!watch || !overlay) restrictedHint()

        for ((pkg, minutes) in book.appLimits.toSortedMap(compareBy { Limits.label(it).lowercase() })) {
            val label = Limits.label(pkg)
            button("$label · ${LimitDialogs.progress(book.used(pkg), minutes)}") {
                LimitDialogs.forApp(this, pkg, label) { build() }
            }
        }
        for ((id, minutes) in book.folderLimits) {
            val folder = folders[id] ?: continue
            button("Folder: ${folder.name} · ${LimitDialogs.progress(book.folderUsed(folder), minutes)}") {
                LimitDialogs.forFolder(this, id, folder.name) { build() }
            }
        }
        button("Limit apps…") { pickLimitApps() }
        if (folders.isNotEmpty()) {
            button("Limit a folder…") {
                val ids = folders.keys.toList()
                AlertDialog.Builder(this)
                    .setTitle("Which folder?")
                    .setItems(ids.map { folders[it]!!.name }.toTypedArray()) { _, which ->
                        LimitDialogs.forFolder(this, ids[which], folders[ids[which]]!!.name) { build() }
                    }
                    .show()
            }
        }

        header("Pause before opening")
        para("Chosen apps make you wait before they open, 5 seconds longer each time you open them that day. " +
            "Works from Fade with no permission; with the two above it also catches opens from notifications and recents.")
        button("Apps that make you wait… (${book.pauseApps.size})") { pickPauseApps() }
        stepper("Starting wait", PAUSE_STEPS, book.pauseSeconds, true, "The first open of the day waits this long.",
            { "$it sec" }) {
            book.pauseSeconds = it
            Limits.changed()
        }
    }

    /** One checklist entry per installed app (not per launcher icon), keyed by package. */
    private fun packageEntries(note: (String) -> String?): List<AppPickerView.Entry> =
        Apps.load(this).distinctBy { it.packageName }.map { AppPickerView.Entry(it.packageName, it.label, note(it.packageName)) }

    private fun pickLimitApps() {
        val book = Limits.book
        thread {
            val entries = packageEntries { pkg -> book.appLimits[pkg]?.let { "$it min" } }
            runOnUiThread {
                if (isDestroyed || isFinishing) return@runOnUiThread
                val before = book.appLimits.keys.toSet()
                val picker = AppPickerView(this, entries, before)
                AlertDialog.Builder(this)
                    .setTitle("Apps with a daily limit")
                    .setView(picker)
                    .setPositiveButton("Next") { _, _ ->
                        val shown = entries.map { it.key }.toSet()
                        val strict = Store.strict(this)
                        // Unticked apps lose their limit, except ones already spent today in strict mode.
                        val kept = before.filter { it in shown && it !in picker.checked && strict && book.appSpent(it) }
                        before.filter { it in shown && it !in picker.checked && it !in kept }.forEach { book.appLimits.remove(it) }
                        val added = picker.checked.filter { it !in before }
                        if (kept.isNotEmpty()) {
                            Toast.makeText(this, "Kept ${kept.size} that are used up for today.", Toast.LENGTH_LONG).show()
                        }
                        if (added.isEmpty()) {
                            Limits.changed()
                            build()
                        } else {
                            val what = if (added.size == 1) Limits.label(added[0]) else "${added.size} apps (each)"
                            LimitDialogs.choose(this, "Daily limit for $what", null, false) { minutes ->
                                if (minutes != null) added.forEach { book.appLimits[it] = minutes }
                                Limits.changed()
                                build()
                            }
                            Limits.changed()
                            build()
                        }
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }
    }

    private fun pickPauseApps() {
        val book = Limits.book
        thread {
            val entries = packageEntries { null }
            runOnUiThread {
                if (isDestroyed || isFinishing) return@runOnUiThread
                val picker = AppPickerView(this, entries, book.pauseApps.toSet())
                AlertDialog.Builder(this)
                    .setTitle("Apps that make you wait")
                    .setView(picker)
                    .setPositiveButton("Save") { _, _ ->
                        val shown = entries.map { it.key }.toSet()
                        book.pauseApps.removeAll { it in shown && it !in picker.checked }
                        book.pauseApps.addAll(picker.checked)
                        Limits.changed()
                        build()
                    }
                    .setNegativeButton("Cancel", null)
                    .show()
            }
        }
    }

    /** Opens one of Android's per-app permission screens for Fade. */
    private fun openAppSetting(action: String) {
        val uri = android.net.Uri.parse("package:$packageName")
        try {
            startActivity(Intent(action, uri))
        } catch (e: Exception) {
            try {
                startActivity(Intent(action))
            } catch (e2: Exception) {
                Toast.makeText(this, "Couldn't open that setting", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private var hintShown = false

    /** Sideloaded apps sometimes get these switches greyed out; say how to unlock them, once per page. */
    private fun restrictedHint() {
        if (hintShown) return
        hintShown = true
        para("If a switch is greyed out, open Fade's App info, tap ⋮ in the corner and choose \"Allow restricted settings\".")
        button("Open Fade's App info") { openAppSetting(Settings.ACTION_APPLICATION_DETAILS_SETTINGS) }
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
    private fun stepper(
        label: String, steps: List<Int>, current: Int, enabled: Boolean, help: String,
        format: (Int) -> String = { if (it == 0) "Off" else FadeText.duration(it) },
        onChange: (Int) -> Unit,
    ) {
        var index = steps.indexOfFirst { it >= current }.let { if (it < 0) steps.lastIndex else it }
        if (current == 0 && steps.first() == 0) index = 0
        val value = TextView(this).apply {
            textSize = 17f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            minWidth = dp(96)
        }
        fun show() {
            value.text = format(steps[index])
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
        val VEIL_STEPS = listOf(30, 40, 50, 60, 70)
        val PAUSE_STEPS = listOf(5, 10, 15, 20, 30, 45, 60)
        val DAILY_STEPS = listOf(0, 30, 45, 60, 75, 90, 120, 150, 180, 240, 300, 360)
    }
}
