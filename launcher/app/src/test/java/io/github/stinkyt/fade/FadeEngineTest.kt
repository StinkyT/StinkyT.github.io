package io.github.stinkyt.fade

import io.github.stinkyt.fade.fade.FadeConfig
import io.github.stinkyt.fade.fade.FadeEngine
import io.github.stinkyt.fade.fade.FadeState
import io.github.stinkyt.fade.fade.GrayReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class FadeEngineTest {
    private val zone = ZoneId.of("America/New_York")
    private val min = 60_000L
    private fun at(h: Int, m: Int = 0, day: Int = 10) =
        ZonedDateTime.of(2026, 12, day, h, m, 0, 0, zone).toInstant().toEpochMilli()

    private fun engine(session: Long = 20, brk: Long = 10, daily: Long = 60, enabled: Boolean = true) =
        FadeEngine(FadeConfig(enabled, session * min, brk * min, daily * min), FadeState(), zone)

    /** Uses the phone for [minutes], ticking every 15 s like the real runtime. */
    private fun FadeEngine.use(from: Long, minutes: Long): Long {
        var t = from
        val end = from + minutes * min
        while (t < end) { t += 15_000; tick(t) }
        return end
    }

    @Test
    fun goesGrayAfterSessionLimit() {
        val e = engine()
        var t = at(12); e.onScreenOn(t)
        t = e.use(t, 19)
        assertFalse(e.isGray)
        assertEquals(1 * min, e.msUntilGray())
        t = e.use(t, 1)
        assertEquals(GrayReason.SESSION, e.reason)
        assertNull(e.msUntilGray())
    }

    @Test
    fun shortScreenOffDoesNotResetSession() {
        val e = engine()
        var t = at(12); e.onScreenOn(t)
        t = e.use(t, 15); e.onScreenOff(t)
        t += 3 * min; e.onScreenOn(t)          // 3 min pocket break: too short
        t = e.use(t, 5)
        assertEquals(GrayReason.SESSION, e.reason)
    }

    @Test
    fun breakBringsColorBack() {
        val e = engine()
        var t = at(12); e.onScreenOn(t)
        t = e.use(t, 25); e.onScreenOff(t)
        assertTrue(e.isGray)
        t += 10 * min; e.onScreenOn(t)
        assertFalse(e.isGray)
        assertEquals(20 * min, e.msUntilGray())
    }

    @Test
    fun dailyBudgetCountsOnlyColorTimeAndBreaksDontRefillIt() {
        val e = engine(session = 20, daily = 60)
        var t = at(12)
        // Three full color sessions (the gray overtime in each doesn't count) = 60 min of color.
        repeat(3) {
            e.onScreenOn(t); t = e.use(t, 30); e.onScreenOff(t); t += 15 * min
        }
        e.onScreenOn(t)
        assertEquals(GrayReason.DAILY, e.reason)
        assertEquals(60 * min, e.state.dayUsedMs)
        e.onScreenOff(t); t += 60 * min; e.onScreenOn(t) // a long break doesn't help
        assertEquals(GrayReason.DAILY, e.reason)
    }

    @Test
    fun dayResetsAtFourAm() {
        val e = engine(session = 20, daily = 30)
        var t = at(23); e.onScreenOn(t); t = e.use(t, 20); e.onScreenOff(t)
        t = at(23, 40); e.onScreenOn(t); t = e.use(t, 10); e.onScreenOff(t)
        t = at(1, 0, day = 11); e.onScreenOn(t)
        assertEquals(GrayReason.DAILY, e.reason)       // 1 AM is still "yesterday"
        e.onScreenOff(t)
        t = at(4, 1, day = 11); e.onScreenOn(t)
        assertFalse(e.isGray)
        assertEquals(0L, e.state.dayUsedMs)
    }

    @Test
    fun androidAutoPausesCountingAndKeepsColor() {
        val e = engine()
        var t = at(12); e.onScreenOn(t)
        t = e.use(t, 25)
        assertTrue(e.isGray)
        e.setPaused(true, t)
        assertFalse(e.isGray)
        val dayBefore = e.state.dayUsedMs
        t = e.use(t, 30)
        assertEquals(dayBefore, e.state.dayUsedMs)
        e.setPaused(false, t)                          // 30 min drive counts as a break
        assertFalse(e.isGray)
        assertEquals(20 * min, e.msUntilGray())
    }

    @Test
    fun disabledNeverCountsOrGrays() {
        val e = engine(enabled = false)
        var t = at(12); e.onScreenOn(t)
        t = e.use(t, 120)
        assertFalse(e.isGray)
        assertEquals(0L, e.state.dayUsedMs)
    }

    @Test
    fun noDailyLimitWhenBudgetIsZero() {
        val e = engine(session = 20, daily = 0)
        var t = at(8)
        repeat(12) { e.onScreenOn(t); t = e.use(t, 19); e.onScreenOff(t); t += 10 * min }
        e.onScreenOn(t)
        assertFalse(e.isGray)
        assertNull(e.dayLeftMs)
    }
}
