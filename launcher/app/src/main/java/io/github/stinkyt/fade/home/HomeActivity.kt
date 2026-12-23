package io.github.stinkyt.fade.home

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.UserHandle
import android.os.UserManager
import android.provider.AlarmClock
import android.provider.Telephony
import android.telecom.TelecomManager
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.Toast
import io.github.stinkyt.fade.data.AppInfo
import io.github.stinkyt.fade.data.Apps
import io.github.stinkyt.fade.data.HomeItem
import io.github.stinkyt.fade.data.HomeModel
import io.github.stinkyt.fade.data.Store
import io.github.stinkyt.fade.fade.FadeRuntime
import io.github.stinkyt.fade.fade.FadeService
import io.github.stinkyt.fade.fade.Grayscale
import io.github.stinkyt.fade.fade.ManualDue
import io.github.stinkyt.fade.limits.Blocker
import io.github.stinkyt.fade.limits.GateView
import io.github.stinkyt.fade.limits.LimitDialogs
import io.github.stinkyt.fade.limits.Limits
import io.github.stinkyt.fade.settings.SettingsActivity
import java.util.concurrent.Executors

/** The home screen. Swipe up for all apps, swipe down for notifications, long-press for options. */
class HomeActivity : Activity() {
    private lateinit var root: SwipeLayout
    private lateinit var scrim: View
    private lateinit var home: HomeView
    private lateinit var drawer: DrawerView
    private lateinit var gate: GateView
    private var gateOpen = false
    private lateinit var model: HomeModel

    private var apps: List<AppInfo> = emptyList()
    private var byKey: Map<String, AppInfo> = emptyMap()
    private var drawerOpen = false
    private val loader = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private val statusListener: () -> Unit = { home.setStatus(FadeRuntime.statusText()) }

    private val packageCallback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) {
            val suffix = userSuffix(user)
            model.forget { it.startsWith("$packageName/") && it.substringAfter('#', "") == suffix }
            Store.saveHome(this@HomeActivity, model)
            loadApps()
        }
        override fun onPackageAdded(packageName: String, user: UserHandle) = loadApps()
        override fun onPackageChanged(packageName: String, user: UserHandle) = loadApps()
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = loadApps()
        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) = loadApps()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setDecorFitsSystemWindows(false)
        model = Store.loadHome(this)

        root = SwipeLayout(this)
        scrim = View(this)
        home = HomeView(this)
        drawer = DrawerView(this).apply { visibility = View.GONE }
        val fill = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        root.addView(scrim, fill)
        root.addView(home, FrameLayout.LayoutParams(fill))
        root.addView(drawer, FrameLayout.LayoutParams(fill))
        gate = GateView(this).apply { visibility = View.GONE }
        root.addView(gate, FrameLayout.LayoutParams(fill))
        setContentView(root)

        // Keep text clear of the status bar, the gesture bar and the keyboard.
        val homeTop = home.paddingTop
        root.setOnApplyWindowInsetsListener { _, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            val ime = insets.getInsets(WindowInsets.Type.ime())
            home.setPadding(home.paddingLeft, homeTop + bars.top, home.paddingRight, bars.bottom)
            drawer.setPadding(0, bars.top, 0, maxOf(bars.bottom, ime.bottom))
            gate.setPadding(gate.paddingLeft, gate.paddingLeft + bars.top, gate.paddingRight, gate.paddingLeft + bars.bottom)
            insets
        }

        root.onSwipeUp = { if (!gateOpen && !drawerOpen && home.atBottom()) openDrawer() }
        root.onSwipeDown = {
            if (gateOpen) {
                // The gate is up: no gestures behind it.
            } else if (drawerOpen) {
                if (drawer.atTop()) closeDrawer()
            } else if (home.atTop()) {
                openNotifications()
            }
        }

        home.onApp = { launch(it) }
        home.onAppLong = { app, folderId -> if (folderId == null) pinnedMenu(app) else folderAppMenu(app, folderId) }
        home.onFolderLong = { folderMenu(it) }
        home.onOpenDrawer = { openDrawer() }
        home.onStatusTap = {
            if (FadeRuntime.manualDue != ManualDue.NONE) Grayscale.openSwitch(this) else openSettings()
        }
        home.onEmptyLong = { openSettings() }
        home.onClockTap = {
            try {
                startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) {
            }
        }
        drawer.onApp = { launch(it) }
        drawer.onAppLong = { drawerMenu(it) }

        getSystemService(LauncherApps::class.java).registerCallback(packageCallback)
        loadApps()
    }

    override fun onStart() {
        super.onStart()
        FadeService.start(this)
        Limits.recheck()
        FadeRuntime.addListener(statusListener)
        statusListener()
    }

    override fun onResume() {
        super.onResume()
        // Settings may have changed the layout or the dimming.
        model = Store.loadHome(this)
        scrim.setBackgroundColor((Store.dim(this) * 255 / 100) shl 24)
        render()
    }

    override fun onStop() {
        super.onStop()
        FadeRuntime.removeListener(statusListener)
        closeGate()
        closeDrawer(animate = false)
        home.closeFolder()
    }

    override fun onDestroy() {
        super.onDestroy()
        getSystemService(LauncherApps::class.java).unregisterCallback(packageCallback)
        loader.shutdown()
    }

    /** Home pressed while already on home: back to the top. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        closeGate()
        closeDrawer()
        home.closeFolder()
        home.scrollToTop()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            gateOpen -> closeGate()
            drawerOpen -> closeDrawer()
            home.openFolderId != null -> home.closeFolder()
            // Otherwise stay put: there is nothing behind the home screen.
        }
    }

    // --- Apps ---

    private fun loadApps() {
        if (loader.isShutdown) return
        loader.execute {
            val loaded = Apps.load(this)
            main.post {
                if (isDestroyed) return@post
                apps = loaded
                byKey = loaded.associateBy { it.key }
                if (Store.isFirstRun(this) && loaded.isNotEmpty()) pinStarters()
                render()
            }
        }
    }

    /** First launch: start the home list with the phone and texting apps. */
    private fun pinStarters() {
        val starters = listOf(
            try { getSystemService(TelecomManager::class.java)?.defaultDialerPackage } catch (e: Exception) { null },
            try { Telephony.Sms.getDefaultSmsPackage(this) } catch (e: Exception) { null },
        )
        for (pkg in starters.filterNotNull().distinct()) {
            apps.firstOrNull { it.packageName == pkg && !it.isWork }?.let { model.pin(it.key) }
        }
        Store.saveHome(this, model)
    }

    private fun render() {
        home.render(model, byKey)
        drawer.setApps(apps.filter { it.key !in model.hidden })
    }

    private fun save() {
        Store.saveHome(this, model)
        render()
    }

    /** Opens an app, unless today's limit is spent, and after its pause if it has one. */
    private fun launch(app: AppInfo) {
        drawer.hideKeyboard()
        val pkg = app.packageName
        val reason = Limits.blocked(pkg)
        if (reason != null) {
            openGate()
            gate.showBlocked(app.label, reason) { closeGate() }
            return
        }
        val wait = Limits.pauseDelay(pkg)
        if (wait > 0) {
            openGate()
            gate.showPause(app.label, wait, Limits.book.opens[pkg] ?: 0,
                onDone = {
                    Limits.passed(pkg)
                    closeGate()
                    start(app)
                },
                onCancel = { closeGate() })
            return
        }
        start(app)
    }

    private fun start(app: AppInfo) {
        if (!Apps.launch(this, app)) Toast.makeText(this, "Couldn't open ${app.label}", Toast.LENGTH_SHORT).show()
    }

    private fun openGate() {
        gateOpen = true
        gate.visibility = View.VISIBLE
    }

    private fun closeGate() {
        if (!gateOpen) return
        gateOpen = false
        gate.stop()
        gate.visibility = View.GONE
    }

    private fun userSuffix(user: UserHandle): String {
        val serial = getSystemService(UserManager::class.java).getSerialNumberForUser(user)
        return if (serial == 0L) "" else serial.toString()
    }

    // --- Drawer ---

    private fun openDrawer() {
        if (drawerOpen) return
        drawerOpen = true
        drawer.reset()
        drawer.visibility = View.VISIBLE
        drawer.alpha = 0f
        drawer.translationY = root.height * 0.12f
        drawer.animate().alpha(1f).translationY(0f).setDuration(160).withEndAction(null).start()
        if (Store.autoKeyboard(this)) drawer.showKeyboard()
    }

    private fun closeDrawer(animate: Boolean = true) {
        if (!drawerOpen) return
        drawerOpen = false
        drawer.hideKeyboard()
        if (animate) {
            drawer.animate().alpha(0f).translationY(root.height * 0.12f).setDuration(140)
                .withEndAction { if (!drawerOpen) drawer.visibility = View.GONE }.start()
        } else {
            drawer.animate().cancel()
            drawer.visibility = View.GONE
        }
    }

    @SuppressLint("WrongConstant")
    private fun openNotifications() {
        try {
            val service = getSystemService("statusbar") ?: return
            service.javaClass.getMethod("expandNotificationsPanel").invoke(service)
        } catch (e: Exception) {
            // Not available on this phone; the normal pull-down from the top edge still works.
        }
    }

    private fun openSettings() {
        startActivity(Intent(this, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    // --- Long-press menus ---

    private fun menu(title: String, vararg options: Pair<String, () -> Unit>) {
        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(options.map { it.first }.toTypedArray()) { _, which -> options[which].second() }
            .show()
    }

    private fun drawerMenu(app: AppInfo) {
        drawer.hideKeyboard()
        val pinned = model.isPinned(app.key)
        menu(app.label,
            (if (pinned) "Unpin from home" else "Pin to home") to {
                if (pinned) model.unpin(app.key) else model.pin(app.key)
                save()
            },
            "Add to folder…" to { chooseFolder(app) },
            limitItem(app),
            pauseItem(app),
            "Hide from this list" to {
                model.hidden.add(app.key)
                save()
                Toast.makeText(this, "Hidden. Bring it back in Fade settings.", Toast.LENGTH_SHORT).show()
            },
            "App info" to { Apps.openInfo(this, app) },
            "Uninstall" to { uninstall(app) },
        )
    }

    private fun pinnedMenu(app: AppInfo) {
        val index = model.items.indexOfFirst { it is HomeItem.App && it.key == app.key }
        menu(app.label,
            "Move up" to { model.move(index, -1); save() },
            "Move down" to { model.move(index, 1); save() },
            "Unpin from home" to { model.unpin(app.key); save() },
            limitItem(app),
            pauseItem(app),
            "App info" to { Apps.openInfo(this, app) },
        )
    }

    private fun folderAppMenu(app: AppInfo, folderId: String) {
        menu(app.label,
            "Remove from folder" to { model.removeFromFolder(folderId, app.key); save() },
            limitItem(app),
            pauseItem(app),
            "App info" to { Apps.openInfo(this, app) },
        )
    }

    private fun folderMenu(folder: HomeItem.Folder) {
        val index = model.items.indexOf(folder)
        menu(folder.name,
            "Rename" to { askFolderName("Rename folder", folder.name) { folder.name = it; save() } },
            "Move up" to { model.move(index, -1); save() },
            "Move down" to { model.move(index, 1); save() },
            (Limits.book.folderLimits[folder.id]?.let { "Daily limit: $it min…" } ?: "Daily limit…") to {
                LimitDialogs.forFolder(this, folder.id, folder.name) { needsWatching() }
            },
            "Delete folder" to {
                AlertDialog.Builder(this)
                    .setMessage("Delete the folder \"${folder.name}\"? The apps in it stay installed.")
                    .setPositiveButton("Delete") { _, _ -> model.deleteFolder(folder.id); save() }
                    .setNegativeButton("Cancel", null)
                    .show()
            },
        )
    }

    private fun limitItem(app: AppInfo): Pair<String, () -> Unit> {
        val current = Limits.book.appLimits[app.packageName]
        return (if (current != null) "Daily limit: $current min…" else "Daily limit…") to {
            LimitDialogs.forApp(this, app.packageName, app.label) { needsWatching() }
        }
    }

    private fun pauseItem(app: AppInfo): Pair<String, () -> Unit> {
        val on = app.packageName in Limits.book.pauseApps
        return (if (on) "Pause before opening: on" else "Pause before opening: off") to {
            if (on) Limits.book.pauseApps.remove(app.packageName) else Limits.book.pauseApps.add(app.packageName)
            Limits.changed()
            Toast.makeText(this, if (on) "${app.label} opens straight away" else "${app.label} now makes you wait",
                Toast.LENGTH_SHORT).show()
        }
    }

    /** Limits only count time if Fade can see which app is open: point the user at the switch. */
    private fun needsWatching() {
        if (Limits.book.hasLimits && (!Limits.canWatch() || !Blocker.canShow(this))) {
            Toast.makeText(this, "Limits need two permissions. Open Fade settings → App limits.", Toast.LENGTH_LONG).show()
        }
    }

    private fun chooseFolder(app: AppInfo) {
        val folders = model.folders
        val names = folders.map { it.name } + "New folder…"
        AlertDialog.Builder(this)
            .setTitle("Add ${app.label} to")
            .setItems(names.toTypedArray()) { _, which ->
                if (which < folders.size) {
                    model.addToFolder(folders[which].id, app.key)
                    save()
                } else {
                    askFolderName("New folder", "") { name ->
                        model.addToFolder(model.addFolder(name).id, app.key)
                        save()
                    }
                }
            }
            .show()
    }

    private fun uninstall(app: AppInfo) {
        try {
            startActivity(Intent(Intent.ACTION_DELETE, Uri.parse("package:${app.packageName}"))
                .putExtra(Intent.EXTRA_USER, app.user)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            Apps.openInfo(this, app)
        }
    }
}
