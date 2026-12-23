package io.github.stinkyt.fade.fade

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import androidx.car.app.connection.CarConnection
import io.github.stinkyt.fade.data.Store
import io.github.stinkyt.fade.limits.Limits
import java.util.concurrent.CopyOnWriteArraySet

/**
 * Runs the color timer for the whole app process: watches the screen turning on and off,
 * feeds [FadeEngine], and flips the phone between color and gray. Main thread only.
 */
object FadeRuntime {
    private const val TICK_MS = 15_000L

    private lateinit var app: Context
    private var started = false
    private val handler = Handler(Looper.getMainLooper())
    private val listeners = CopyOnWriteArraySet<() -> Unit>()
    private val tick = Runnable { update() }
    private var previewUntil = 0L
    private var carConnected = false
    private var lastNudgeAt = 0L
    private var nudged = ManualDue.NONE

    /** How the phone is being dulled at the moment. */
    var mode = GrayMode.MANUAL
        private set

    /** What the user needs to flip by hand right now (only when Fade lacks the permission). */
    var manualDue = ManualDue.NONE
        private set

    lateinit var engine: FadeEngine
        private set

    fun start(ctx: Context) {
        if (started) return
        started = true
        app = ctx.applicationContext
        engine = FadeEngine(Store.fadeConfig(app), Store.loadFadeState(app))
        Limits.start(app) { engine.dayKey(it) }

        val now = System.currentTimeMillis()
        val lastSeen = Store.lastSeenAt(app)
        val state = engine.state
        if (app.getSystemService(PowerManager::class.java).isInteractive) {
            // We're starting with the screen already on. Count the gap as a break only if the
            // screen was off when we last ran, or the phone has been restarted since.
            val rebooted = lastSeen > 0 && SystemClock.elapsedRealtime() < now - lastSeen
            val wasOff = state.lastOffAt > 0 && state.lastOffAt >= lastSeen
            if (rebooted && lastSeen > state.lastOffAt) state.lastOffAt = lastSeen
            engine.onScreenOn(now, checkBreak = rebooted || wasOff)
        } else if (lastSeen > state.lastOffAt) {
            state.lastOffAt = lastSeen
        }

        app.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                val t = System.currentTimeMillis()
                when (intent.action) {
                    Intent.ACTION_SCREEN_ON -> engine.onScreenOn(t)
                    Intent.ACTION_SCREEN_OFF -> engine.onScreenOff(t)
                }
                update()
            }
        }, IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        })

        // Notice straight away when the gray switch is flipped by hand.
        app.contentResolver.registerContentObserver(
            Settings.Secure.getUriFor(Grayscale.ENABLED), false,
            object : ContentObserver(handler) {
                override fun onChange(selfChange: Boolean) = update()
            })

        try {
            CarConnection(app).type.observeForever { type ->
                carConnected = type == CarConnection.CONNECTION_TYPE_PROJECTION
                update()
            }
        } catch (e: Exception) {
            // No Android Auto on this phone: nothing to pause for.
        }
        update()
    }

    /** Call after changing a setting. */
    fun reloadConfig() {
        if (!started) return
        engine.config = Store.fadeConfig(app)
        update()
    }

    /** Shows the gray (or the wash-out veil) for a few seconds so the user can see it works. */
    fun preview(ms: Long = 5_000) {
        previewUntil = System.currentTimeMillis() + ms
        update()
    }

    fun addListener(l: () -> Unit) = listeners.add(l)
    fun removeListener(l: () -> Unit) = listeners.remove(l)

    fun statusText(): String = FadeText.status(engine, mode, manualDue)

    private fun setDue(due: ManualDue, now: Long) {
        manualDue = due
        if (due == ManualDue.NONE) {
            if (nudged != ManualDue.NONE) Nudge.clear(app)
            nudged = ManualDue.NONE
            lastNudgeAt = 0
        } else if (engine.screenOn && (due != nudged || now - lastNudgeAt >= Manual.RENUDGE_MS)) {
            // A new reminder, or the user has carried on in color for a while: remind again.
            if (due != nudged || due == ManualDue.TO_GRAY) Nudge.post(app, due)
            nudged = due
            lastNudgeAt = now
        }
    }

    private fun update() {
        handler.removeCallbacks(tick)
        val now = System.currentTimeMillis()
        engine.setPaused(carConnected && Store.pauseInCar(app), now)
        engine.tick(now)
        Store.saveFadeState(app, engine.state, now)
        val gray = engine.isGray
        val previewing = now < previewUntil
        mode = when {
            Grayscale.hasPermission(app) -> GrayMode.AUTO
            Store.veilEnabled(app) && Veil.canShow(app) -> GrayMode.VEIL
            else -> GrayMode.MANUAL
        }
        when (mode) {
            GrayMode.AUTO -> {
                Grayscale.adoptManual(app)
                Grayscale.set(app, gray || previewing)
                Veil.set(app, 0f)
                setDue(ManualDue.NONE, now)
            }
            GrayMode.VEIL -> {
                val strength = Store.veilStrength(app) / 100f
                Veil.set(app, when {
                    previewing -> strength
                    gray -> Veil.alphaFor(strength, engine.overMs)
                    else -> 0f
                })
                setDue(ManualDue.NONE, now)
            }
            GrayMode.MANUAL -> {
                // Nothing Fade can do itself: work out what the user should flip, and remind them.
                Veil.set(app, 0f)
                val isGray = Grayscale.isGrayNow(app)
                if (gray && isGray) Store.setManualGray(app, true)
                if (!gray && !isGray) Store.setManualGray(app, false)
                setDue(Manual.due(gray, isGray, Store.manualGray(app)), now)
            }
        }
        Dimmer.set(app, gray && Store.dimEnabled(app))
        Limits.setState(engine.screenOn, engine.paused)
        listeners.forEach { it() }
        if (engine.screenOn) {
            var next = TICK_MS
            engine.msUntilGray()?.let { next = minOf(next, it + 50) }
            if (previewUntil > now) next = minOf(next, previewUntil - now + 50)
            handler.postDelayed(tick, next.coerceAtLeast(250))
        }
    }
}
