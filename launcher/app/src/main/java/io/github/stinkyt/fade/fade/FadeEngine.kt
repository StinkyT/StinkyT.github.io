package io.github.stinkyt.fade.fade

import java.time.Instant
import java.time.ZoneId

/** Limits in milliseconds. A daily budget of 0 means "no daily limit". */
data class FadeConfig(
    val enabled: Boolean,
    val sessionLimitMs: Long,
    val breakMs: Long,
    val dailyBudgetMs: Long,
)

class FadeState(
    /** Screen-on time since the last real break. */
    var sessionUsedMs: Long = 0,
    /** Screen-on time spent in color today. */
    var dayUsedMs: Long = 0,
    var dayKey: String = "",
    /** Wall-clock time the screen last turned off (0 = unknown). */
    var lastOffAt: Long = 0,
)

enum class GrayReason { NONE, SESSION, DAILY }

/**
 * Decides when the phone should be gray. Pure logic, no Android, so it can be unit-tested.
 *
 * - A session is continuous use: screen-offs shorter than the break length don't end it.
 * - After [FadeConfig.sessionLimitMs] of session time the phone goes gray until a break.
 * - Color time also counts against a daily budget; once spent, gray until the day resets (4 AM).
 * - While paused (Android Auto connected) nothing counts and the phone stays in color.
 */
class FadeEngine(
    var config: FadeConfig,
    val state: FadeState,
    private val zone: ZoneId = ZoneId.systemDefault(),
) {
    var screenOn = false
        private set
    var paused = false
        private set
    private var lastTick = 0L
    private var pausedAt = 0L

    /** [checkBreak] is false when we start up with the screen already on and can't know the gap. */
    fun onScreenOn(now: Long, checkBreak: Boolean = true) {
        rollDay(now)
        if (checkBreak && state.lastOffAt > 0 && now - state.lastOffAt >= config.breakMs) {
            state.sessionUsedMs = 0
        }
        screenOn = true
        lastTick = now
    }

    fun onScreenOff(now: Long) {
        tick(now)
        screenOn = false
        state.lastOffAt = now
    }

    /** Call regularly while the screen is on. */
    fun tick(now: Long) {
        rollDay(now)
        if (screenOn && !paused && config.enabled) {
            // Clamp so a stalled process can't dump a huge gap into the counters.
            val delta = (now - lastTick).coerceIn(0, MAX_STEP_MS)
            val wasGray = isGray
            state.sessionUsedMs += delta
            if (!wasGray) state.dayUsedMs += delta
        }
        lastTick = now
    }

    fun setPaused(value: Boolean, now: Long) {
        if (value == paused) return
        tick(now)
        if (value) {
            pausedAt = now
        } else if (now - pausedAt >= config.breakMs) {
            state.sessionUsedMs = 0 // a long drive counts as a break
        }
        paused = value
        lastTick = now
    }

    val reason: GrayReason
        get() = when {
            !config.enabled || paused -> GrayReason.NONE
            config.dailyBudgetMs > 0 && state.dayUsedMs >= config.dailyBudgetMs -> GrayReason.DAILY
            state.sessionUsedMs >= config.sessionLimitMs -> GrayReason.SESSION
            else -> GrayReason.NONE
        }

    val isGray: Boolean get() = reason != GrayReason.NONE

    /** How long the user has kept going since the phone should have gone gray. */
    val overMs: Long
        get() = when (reason) {
            GrayReason.NONE -> 0
            GrayReason.DAILY -> Long.MAX_VALUE
            GrayReason.SESSION -> state.sessionUsedMs - config.sessionLimitMs
        }

    val sessionLeftMs: Long get() = (config.sessionLimitMs - state.sessionUsedMs).coerceAtLeast(0)

    /** null when there is no daily limit. */
    val dayLeftMs: Long?
        get() = if (config.dailyBudgetMs > 0) (config.dailyBudgetMs - state.dayUsedMs).coerceAtLeast(0) else null

    /** Time of use left before the phone goes gray; null if already gray, paused or off. */
    fun msUntilGray(): Long? {
        if (!config.enabled || paused || isGray) return null
        return minOf(sessionLeftMs, dayLeftMs ?: Long.MAX_VALUE)
    }

    private fun rollDay(now: Long) {
        val key = dayKey(now)
        if (key != state.dayKey) {
            state.dayKey = key
            state.dayUsedMs = 0
        }
    }

    /** Days run 4 AM to 4 AM so a late night doesn't hand you a fresh budget at midnight. */
    fun dayKey(now: Long): String =
        Instant.ofEpochMilli(now).atZone(zone).minusHours(DAY_START_HOUR).toLocalDate().toString()

    companion object {
        const val DAY_START_HOUR = 4L
        const val MAX_STEP_MS = 60_000L
    }
}
