package io.github.stinkyt.gameday

import io.github.stinkyt.gameday.data.Game
import io.github.stinkyt.gameday.data.GameState
import io.github.stinkyt.gameday.data.Play
import io.github.stinkyt.gameday.data.PlayText
import io.github.stinkyt.gameday.data.Team
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Runs the play rewriter over ~900 real plays from Week 13, 2026. */
class PlayTextTest {
    private val team1 = Team("1", "GB", "Packers", 0, 0, "0", "", 3)
    private val team2 = Team("2", "LAR", "Rams", 0, 0, "0", "", 3)
    private val game = Game("g", GameState.LIVE, team1, team2, "1:00", 1, "", null)

    private fun play(type: String, text: String, yards: Int = 0) = Play("p", type, text, yards, 0, "1")

    private val samples: List<Play> by lazy {
        val arr = JSONArray(javaClass.classLoader!!.getResource("plays_sample.json")!!.readText())
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Play("$i", o.getString("type"), o.getString("text"), o.optInt("yards"), o.optInt("scoreValue"), "1")
        }
    }

    @Test
    fun knownPlays() {
        assertEquals("McCarthy → Nabers, 56 yds to IND 11",
            PlayText.short(play("Pass Reception", "(Shotgun) J.McCarthy pass short left to M.Nabers to IND 11 for 56 yards (C.Taylor-Britt).")))
        assertEquals("Love → Watson, 6-yd TD",
            PlayText.short(play("Passing Touchdown", "(Shotgun) J.Love pass short right to C.Watson for 6 yards, TOUCHDOWN. T.Smack extra point is GOOD, Center-M.Orzech, Holder-D.Whelan.")))
        assertEquals("Williams 7-yd TD run",
            PlayText.short(play("Rushing Touchdown", "K.Williams up the middle for 7 yards, TOUCHDOWN. B.McManus extra point is GOOD, Center-J.Cardona, Holder-E.Evans.")))
        assertEquals("Love picked off by Curl at LA 13",
            PlayText.short(play("Pass Interception Return", "(Shotgun) J.Love pass deep left intended for C.Watson INTERCEPTED by K.Curl at LA 13. K.Curl ran ob at LA 38 for 25 yards (T.Kraft).")))
        assertEquals("Stafford sacked by Parsons, -8 yds",
            PlayText.short(play("Sack", "(Shotgun) M.Stafford sacked at LA 22 for -8 yards (M.Parsons).")))
        assertEquals("Aubrey 40-yd FG no good, wide left",
            PlayText.short(play("Field Goal Missed", "B.Aubrey 40 yard field goal is No Good, Wide Left, Center-T.Sieg, Holder-B.Anger.")))
        assertEquals("Perine 1-yd run to CIN 6",
            PlayText.short(play("Rush", " S.Perine left tackle to CIN 6 for 1 yard (A.Jennings; K.Elliss).")))
        assertEquals("Wright no gain to MIA 28",
            PlayText.short(play("Rush", " (Shotgun) J.Wright up the middle to MIA 28 for no gain (W.McDonald).")))
        assertEquals("Goff → St.\u00A0Brown, 31 yds to CHI 40",
            PlayText.short(play("Pass Reception", "(Shotgun) J.Goff pass deep left to A.St. Brown to CHI 40 for 31 yards (J.Brisker).")))
        assertEquals("Ward incomplete to Dike",
            PlayText.short(play("Pass Incompletion", " (No Huddle, Shotgun) C.Ward pass incomplete short right to C.Dike.")))
    }

    @Test
    fun highlights() {
        val td = PlayText.highlight(play("Passing Touchdown", "J.Love pass short right to C.Watson for 6 yards, TOUCHDOWN.", 6), game)!!
        assertEquals("TOUCHDOWN", td.label); assertEquals("1", td.teamId)
        val pick = PlayText.highlight(play("Pass Interception Return", "J.Love pass deep left intended for C.Watson INTERCEPTED by K.Curl at LA 13."), game)!!
        assertEquals("INTERCEPTION", pick.label); assertEquals("2", pick.teamId) // good for the defense
        assertEquals("BIG PLAY", PlayText.highlight(play("Pass Reception", "x", 56), game)!!.label)
        assertNull(PlayText.highlight(play("Rush", "x", 4), game))
        assertNull(PlayText.highlight(play("Penalty", "x", 37), game))
    }

    @Test
    fun realPlaysStayShort() {
        val out = StringBuilder()
        var fallbacks = 0
        samples.forEach { p ->
            val s = PlayText.short(p)
            val h = PlayText.highlight(p, game)
            assertTrue("too long: $s", s.length <= 80)
            out.append("${p.type.padEnd(28)} ${if (h != null) "[${h.label}] " else ""}$s\n    <- ${p.text.trim().take(140)}\n")
            if (s == p.text.trim().take(80)) fallbacks++
        }
        File("build/play-text-report.txt").writeText(out.toString())
        println("plays=${samples.size} fallbacks=$fallbacks")
    }
}
