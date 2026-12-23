package io.github.stinkyt.fade

import io.github.stinkyt.fade.data.AppInfo
import io.github.stinkyt.fade.data.AppSearch
import io.github.stinkyt.fade.data.HomeItem
import io.github.stinkyt.fade.data.HomeModel
import io.github.stinkyt.fade.fade.FadeConfig
import io.github.stinkyt.fade.fade.FadeEngine
import io.github.stinkyt.fade.fade.FadeState
import io.github.stinkyt.fade.fade.FadeText
import io.github.stinkyt.fade.fade.GrayMode
import io.github.stinkyt.fade.fade.Veil
import io.github.stinkyt.fade.fade.Manual
import io.github.stinkyt.fade.fade.ManualDue
import io.github.stinkyt.fade.update.Updater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeModelTest {
    private fun app(label: String, pkg: String = label.lowercase().replace(" ", "")) =
        AppInfo(label, null, null, "com.$pkg/.Main")

    @Test
    fun pinFolderMoveAndRoundTrip() {
        val m = HomeModel()
        m.pin("a/.A"); m.pin("b/.B"); m.pin("a/.A")
        assertEquals(2, m.items.size)
        val media = m.addFolder("  Media ")
        assertEquals("Media", media.name)
        m.addToFolder(media.id, "c/.C"); m.addToFolder(media.id, "d/.D"); m.addToFolder(media.id, "c/.C")
        m.move(2, -1)                                   // folder up one
        m.move(0, -1)                                   // already first: no-op
        m.hidden.add("z/.Z")

        val back = HomeModel.fromJson(m.toJson())
        assertEquals(listOf(HomeItem.App("a/.A"), HomeItem.Folder("f1", "Media", mutableListOf("c/.C", "d/.D")),
            HomeItem.App("b/.B")), back.items)
        assertEquals(setOf("z/.Z"), back.hidden)
        assertTrue(back.isPinned("b/.B"))

        back.removeFromFolder("f1", "c/.C")
        assertEquals(listOf("d/.D"), back.folder("f1")!!.apps)
        assertEquals("f2", back.addFolder("Work").id)
        back.deleteFolder("f1")
        assertNull(back.folder("f1"))
    }

    @Test
    fun uninstallForgetsTheAppEverywhereButKeepsWorkCopy() {
        val m = HomeModel()
        m.pin("com.x/.Main"); m.pin("com.x/.Main#10"); m.pin("com.xy/.Main")
        val f = m.addFolder("F"); m.addToFolder(f.id, "com.x/.Other"); m.hidden.add("com.x/.Main")
        m.forget { it.startsWith("com.x/") && it.substringAfter('#', "") == "" }
        assertEquals(listOf(HomeItem.App("com.x/.Main#10"), HomeItem.App("com.xy/.Main"), f), m.items)
        assertTrue(f.apps.isEmpty())
        assertTrue(m.hidden.isEmpty())
    }

    @Test
    fun bulkFolderEditMovesAppsAndLeavesUnlistedOnesAlone() {
        val m = HomeModel()
        m.pin("a/.A"); m.pin("b/.B")
        val media = m.addFolder("Media"); val work = m.addFolder("Work")
        m.addToFolder(media.id, "c/.C"); m.addToFolder(media.id, "gone/.G")   // gone = not offered in the checklist
        m.addToFolder(work.id, "d/.D"); m.addToFolder(work.id, "e/.E")
        val shown = setOf("a/.A", "b/.B", "c/.C", "d/.D", "e/.E", "f/.F")

        // Tick a (pinned), d (in Work) and f (nowhere); untick c.
        m.setFolderApps(media.id, setOf("a/.A", "d/.D", "f/.F"), shown)
        assertEquals(listOf("gone/.G", "a/.A", "d/.D", "f/.F"), media.apps)
        assertEquals(listOf("e/.E"), work.apps)
        assertFalse(m.isPinned("a/.A"))
        assertTrue(m.isPinned("b/.B"))
        assertEquals("Media", m.placeOf("d/.D"))
        assertNull(m.placeOf("c/.C"))

        // Saving again with the same ticks changes nothing.
        m.setFolderApps(media.id, setOf("a/.A", "d/.D", "f/.F"), shown)
        assertEquals(listOf("gone/.G", "a/.A", "d/.D", "f/.F"), media.apps)
    }

    @Test
    fun bulkPinAndHide() {
        val m = HomeModel()
        m.pin("a/.A"); m.pin("old/.O")
        val f = m.addFolder("F"); m.addToFolder(f.id, "b/.B")
        val shown = setOf("a/.A", "b/.B", "c/.C")
        m.setPinned(setOf("b/.B", "c/.C"), shown)
        // a unpinned, old (not offered) kept, folder row keeps its place, b moved out of the folder.
        assertEquals(listOf(HomeItem.App("old/.O"), f, HomeItem.App("b/.B"), HomeItem.App("c/.C")), m.items)
        assertTrue(f.apps.isEmpty())

        m.hidden.add("old/.O")
        m.setHidden(setOf("a/.A"), shown)
        assertEquals(setOf("old/.O", "a/.A"), m.hidden)
        m.setHidden(emptySet(), shown)
        assertEquals(setOf("old/.O"), m.hidden)
        assertEquals("Home, hidden", m.placeOf("old/.O"))
    }

    @Test
    fun badSavedDataStartsClean() {
        assertTrue(HomeModel.fromJson("{not json").items.isEmpty())
        assertTrue(HomeModel.fromJson(null).items.isEmpty())
    }

    @Test
    fun searchRanksPrefixThenWordThenContains() {
        val apps = listOf("Amazon Maps", "Camera", "Google Maps", "Maps", "Messages", "Roadmap").map { app(it) }
        assertEquals(listOf("Maps", "Amazon Maps", "Google Maps", "Roadmap"), AppSearch.filter(apps, " ma ").map { it.label }
            .let { r -> r.filter { it != "Camera" } })
        assertEquals(listOf("Maps", "Amazon Maps", "Google Maps", "Roadmap"), AppSearch.filter(apps, "map").map { it.label })
        assertEquals(apps, AppSearch.filter(apps, "  "))
        assertTrue(AppSearch.filter(apps, "zzz").isEmpty())
    }

    @Test
    fun statusLine() {
        val min = 60_000L
        val e = FadeEngine(FadeConfig(true, 20 * min, 10 * min, 90 * min), FadeState())
        var t = 1_800_000_000_000L
        e.onScreenOn(t)
        assertEquals("Color · 20 min left · 1 hr 30 min today", FadeText.status(e, GrayMode.AUTO))
        assertEquals("Color · 20 min left · 1 hr 30 min today", FadeText.status(e, GrayMode.MANUAL))
        repeat(21 * 4) { t += 15_000; e.tick(t) }
        assertEquals("Gray · screen off for 10 min brings color back", FadeText.status(e, GrayMode.AUTO))
        // Without the permission, the line asks for the switch to be flipped by hand.
        assertEquals("Color time is up · tap to switch to gray", FadeText.status(e, GrayMode.MANUAL, Manual.due(true, false, false)))
        assertEquals("Gray · screen off for 10 min brings color back", FadeText.status(e, GrayMode.MANUAL, Manual.due(true, true, true)))
        assertEquals("Washed out · screen off for 10 min brings color back", FadeText.status(e, GrayMode.VEIL))
        // The veil starts at 60% of its strength and is at full strength ten minutes later.
        assertEquals(min, e.overMs)
        assertEquals(0.30f, Veil.alphaFor(0.5f, 0), 0.001f)
        assertEquals(0.40f, Veil.alphaFor(0.5f, 5 * min), 0.001f)
        assertEquals(0.50f, Veil.alphaFor(0.5f, Long.MAX_VALUE), 0.001f)
        e.setPaused(true, t)
        assertEquals("Color timer paused for Android Auto", FadeText.status(e, GrayMode.AUTO))
        e.setPaused(false, t)
        e.state.dayUsedMs = 90 * min
        assertEquals("Gray until 4 AM · today's color is used up", FadeText.status(e, GrayMode.AUTO))
        e.config = e.config.copy(enabled = false)
        assertEquals("Color timer off", FadeText.status(e, GrayMode.AUTO))
        assertFalse(e.isGray)
    }

    @Test
    fun manualSwitchReminders() {
        assertEquals(ManualDue.TO_GRAY, Manual.due(wantGray = true, isGray = false, wentGrayForFade = false))
        assertEquals(ManualDue.NONE, Manual.due(wantGray = true, isGray = true, wentGrayForFade = true))
        assertEquals(ManualDue.TO_COLOR, Manual.due(wantGray = false, isGray = true, wentGrayForFade = true))
        // Gray for the user's own reasons (not because Fade asked): leave it alone.
        assertEquals(ManualDue.NONE, Manual.due(wantGray = false, isGray = true, wentGrayForFade = false))
        assertEquals(ManualDue.NONE, Manual.due(wantGray = false, isGray = false, wentGrayForFade = false))
        val min = 60_000L
        val e = FadeEngine(FadeConfig(true, 20 * min, 10 * min, 0), FadeState())
        e.onScreenOn(1_800_000_000_000L)
        assertEquals("Break done · tap to switch color back on", FadeText.status(e, GrayMode.MANUAL, ManualDue.TO_COLOR))
    }

    @Test
    fun updaterPicksNewestFadeReleaseAndIgnoresOtherApps() {
        val json = """[
          {"tag_name":"gameday-v0.1.9","name":"Gameday 0.1.9","assets":[{"name":"Gameday.apk","browser_download_url":"https://x/g9"}]},
          {"tag_name":"fade-v0.1.3","name":"Fade 0.1.3","assets":[{"name":"notes.txt","browser_download_url":"https://x/n"},{"name":"Fade.apk","browser_download_url":"https://x/f3"}]},
          {"tag_name":"fade-v0.1.4","name":"Fade 0.1.4","draft":true,"assets":[{"name":"Fade.apk","browser_download_url":"https://x/f4"}]},
          {"tag_name":"fade-v0.1.2","name":"Fade 0.1.2","assets":[{"name":"Fade.apk","browser_download_url":"https://x/f2"}]}
        ]"""
        assertEquals(Updater.Release(3, "Fade 0.1.3", "https://x/f3"), Updater.newest(json))
        assertNull(Updater.newest("""[{"tag_name":"gameday-v0.1.9","assets":[{"name":"Gameday.apk","browser_download_url":"u"}]}]"""))
    }
}
