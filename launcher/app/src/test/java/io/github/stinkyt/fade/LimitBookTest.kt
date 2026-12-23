package io.github.stinkyt.fade

import io.github.stinkyt.fade.limits.FolderApps
import io.github.stinkyt.fade.limits.LimitBook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LimitBookTest {
    private val min = 60_000L
    private val folders = mapOf("f1" to FolderApps("Social", setOf("insta", "tok")))

    @Test
    fun appLimitBlocksOnceSpentAndResetsNextDay() {
        val b = LimitBook()
        b.rollDay("2026-12-23")
        b.appLimits["insta"] = 30
        b.addUsage("insta", 29 * min)
        assertNull(b.blocked("insta", folders))
        b.addUsage("insta", 1 * min)
        assertEquals("Today's 30 minutes are used up.", b.blocked("insta", folders))
        assertTrue(b.appSpent("insta"))
        assertNull(b.blocked("maps", folders))
        b.rollDay("2026-12-23")                       // same day: nothing changes
        assertTrue(b.appSpent("insta"))
        b.rollDay("2026-12-24")
        assertNull(b.blocked("insta", folders))
        assertEquals(30, b.appLimits["insta"])        // the limit itself stays
    }

    @Test
    fun folderLimitIsSharedByItsApps() {
        val b = LimitBook()
        b.folderLimits["f1"] = 45
        b.addUsage("insta", 25 * min)
        b.addUsage("tok", 19 * min)
        b.addUsage("maps", 300 * min)                 // not in the folder: doesn't count
        assertNull(b.blocked("tok", folders))
        assertFalse(b.folderSpent("f1", folders["f1"]))
        b.addUsage("tok", 1 * min)
        assertEquals("Today's 45 minutes for the Social folder are used up.", b.blocked("insta", folders))
        assertEquals("Today's 45 minutes for the Social folder are used up.", b.blocked("tok", folders))
        assertNull(b.blocked("maps", folders))
        // A limit on a folder that has since been deleted is ignored, then pruned.
        assertNull(b.blocked("insta", emptyMap()))
        b.pruneFolders(emptySet())
        assertTrue(b.folderLimits.isEmpty())
    }

    @Test
    fun pauseGrowsWithEachOpenAndIsCapped() {
        val b = LimitBook(pauseSeconds = 15)
        assertEquals(0, b.pauseDelay("insta"))
        b.pauseApps.add("insta")
        assertEquals(15, b.pauseDelay("insta"))
        b.recordOpen("insta"); b.recordOpen("insta")
        assertEquals(25, b.pauseDelay("insta"))
        repeat(40) { b.recordOpen("insta") }
        assertEquals(90, b.pauseDelay("insta"))
        b.rollDay("next")
        assertEquals(15, b.pauseDelay("insta"))
    }

    @Test
    fun savesAndLoads() {
        val b = LimitBook(pauseSeconds = 20)
        b.rollDay("2026-12-23")
        b.appLimits["insta"] = 30; b.folderLimits["f1"] = 45; b.pauseApps.add("tok")
        b.addUsage("insta", 123_456); b.recordOpen("tok")
        val c = LimitBook.fromJson(b.toJson())
        assertEquals(mapOf("insta" to 30), c.appLimits)
        assertEquals(mapOf("f1" to 45), c.folderLimits)
        assertEquals(setOf("tok"), c.pauseApps)
        assertEquals(20, c.pauseSeconds)
        assertEquals("2026-12-23", c.dayKey)
        assertEquals(123_456L, c.used("insta"))
        assertEquals(25, c.pauseDelay("tok"))
        assertTrue(c.isWatching)
        assertFalse(LimitBook.fromJson("{oops").isWatching)
    }
}
