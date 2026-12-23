package io.github.stinkyt.fade.data

import android.content.Context
import android.content.SharedPreferences
import io.github.stinkyt.fade.fade.FadeConfig
import io.github.stinkyt.fade.fade.FadeState

/** Everything Fade remembers, in one SharedPreferences file. */
object Store {
    const val MIN = 60_000L

    private fun prefs(ctx: Context): SharedPreferences =
        ctx.applicationContext.getSharedPreferences("fade", Context.MODE_PRIVATE)

    // --- Home layout ---
    fun loadHome(ctx: Context): HomeModel = HomeModel.fromJson(prefs(ctx).getString("home", null))
    fun saveHome(ctx: Context, model: HomeModel) = prefs(ctx).edit().putString("home", model.toJson()).apply()
    fun isFirstRun(ctx: Context) = !prefs(ctx).contains("home")

    // --- Look ---
    /** Darkening over the wallpaper, 0-90 percent, so the text stays readable. */
    fun dim(ctx: Context) = prefs(ctx).getInt("dim", 35)
    fun setDim(ctx: Context, v: Int) = prefs(ctx).edit().putInt("dim", v.coerceIn(0, 90)).apply()
    fun autoKeyboard(ctx: Context) = prefs(ctx).getBoolean("autoKeyboard", true)
    fun setAutoKeyboard(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("autoKeyboard", v).apply()

    // --- Color timer settings (minutes) ---
    fun fadeEnabled(ctx: Context) = prefs(ctx).getBoolean("fadeEnabled", true)
    fun sessionMinutes(ctx: Context) = prefs(ctx).getInt("sessionMin", 20)
    fun breakMinutes(ctx: Context) = prefs(ctx).getInt("breakMin", 10)
    /** 0 = no daily limit. */
    fun dailyMinutes(ctx: Context) = prefs(ctx).getInt("dailyMin", 90)
    fun pauseInCar(ctx: Context) = prefs(ctx).getBoolean("pauseInCar", true)
    /** Strict: the timer settings can't be changed while the phone is gray. */
    fun strict(ctx: Context) = prefs(ctx).getBoolean("strict", true)
    fun setStrict(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("strict", v).apply()

    fun setFadeEnabled(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("fadeEnabled", v).apply()
    fun setSessionMinutes(ctx: Context, v: Int) = prefs(ctx).edit().putInt("sessionMin", v).apply()
    fun setBreakMinutes(ctx: Context, v: Int) = prefs(ctx).edit().putInt("breakMin", v).apply()
    fun setDailyMinutes(ctx: Context, v: Int) = prefs(ctx).edit().putInt("dailyMin", v).apply()
    fun setPauseInCar(ctx: Context, v: Boolean) = prefs(ctx).edit().putBoolean("pauseInCar", v).apply()

    fun fadeConfig(ctx: Context) = FadeConfig(
        enabled = fadeEnabled(ctx),
        sessionLimitMs = sessionMinutes(ctx) * MIN,
        breakMs = breakMinutes(ctx) * MIN,
        dailyBudgetMs = dailyMinutes(ctx) * MIN,
    )

    // --- Color timer progress ---
    fun loadFadeState(ctx: Context): FadeState = prefs(ctx).let {
        FadeState(
            sessionUsedMs = it.getLong("sessionUsed", 0),
            dayUsedMs = it.getLong("dayUsed", 0),
            dayKey = it.getString("dayKey", "") ?: "",
            lastOffAt = it.getLong("lastOffAt", 0),
        )
    }

    fun saveFadeState(ctx: Context, s: FadeState, now: Long) = prefs(ctx).edit()
        .putLong("sessionUsed", s.sessionUsedMs)
        .putLong("dayUsed", s.dayUsedMs)
        .putString("dayKey", s.dayKey)
        .putLong("lastOffAt", s.lastOffAt)
        .putLong("lastSeenAt", now)
        .apply()

    fun lastSeenAt(ctx: Context) = prefs(ctx).getLong("lastSeenAt", 0)

    // --- What the phone's color-correction setting was before Fade turned it gray ---
    fun grayByUs(ctx: Context) = prefs(ctx).getBoolean("grayByUs", false)
    fun prevDaltonEnabled(ctx: Context) = prefs(ctx).getInt("prevDaltonEnabled", 0)
    fun prevDaltonMode(ctx: Context) = prefs(ctx).getInt("prevDaltonMode", -1)
    fun setGrayByUs(ctx: Context, v: Boolean, prevEnabled: Int = 0, prevMode: Int = -1) = prefs(ctx).edit().apply {
        putBoolean("grayByUs", v)
        if (v) {
            putInt("prevDaltonEnabled", prevEnabled)
            putInt("prevDaltonMode", prevMode)
        }
    }.apply()

    /** True once the user has switched to gray by hand because Fade asked. */
    fun manualGray(ctx: Context) = prefs(ctx).getBoolean("manualGray", false)
    fun setManualGray(ctx: Context, v: Boolean) {
        if (manualGray(ctx) != v) prefs(ctx).edit().putBoolean("manualGray", v).apply()
    }
}
