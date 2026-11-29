package io.github.stinkyt.gameday.data

import android.os.SystemClock

/** One play from ESPN's feed. */
data class Play(
    val id: String,
    /** ESPN play type, e.g. "Passing Touchdown", "Sack", "Rush" */
    val type: String,
    /** ESPN's full description */
    val text: String,
    val yards: Int,
    val scoreValue: Int,
    /** Team on offense for the play */
    val teamId: String?,
)

data class Highlight(
    /** "TOUCHDOWN", "INTERCEPTION", "BIG PLAY"... */
    val label: String,
    /** "Love → Watson, 6-yd TD" */
    val detail: String,
    /** Team the highlight is good for (drives the banner color) */
    val teamId: String?,
    /** ESPN play id, so each play alerts once */
    val playId: String = "",
) {
    /** Scores and turnovers: the plays worth a pop-up message in the car. */
    val isScoreOrTurnover: Boolean
        get() = label in setOf(
            "TOUCHDOWN", "PICK-SIX", "FUMBLE RETURN TD", "BLOCKED KICK TD", "FIELD GOAL", "SAFETY",
            "INTERCEPTION", "FUMBLE LOST", "FG BLOCKED", "BLOCKED PUNT",
        )
}

/** Turns ESPN's verbose play text into short car-friendly lines, and spots highlight plays. */
object PlayText {
    private const val BIG_PLAY_YARDS = 20
    private const val SPOT = """(?:[A-Z]{2,3} -?\d{1,2}|50)"""
    /** How ESPN joins a ball carrier to where he ended up. */
    private const val TO = """(?:to|pushed ob at|ran ob at|at)"""

    /** Big plays only; null for routine plays. */
    fun highlight(play: Play, game: Game): Highlight? {
        val t = play.type.lowercase()
        val offense = play.teamId
        val defense = when (offense) {
            game.home.id -> game.away.id
            game.away.id -> game.home.id
            else -> null
        }
        val label = when {
            "interception" in t && "touchdown" in t -> "PICK-SIX"
            "fumble" in t && "touchdown" in t -> "FUMBLE RETURN TD"
            "blocked" in t && "touchdown" in t -> "BLOCKED KICK TD"
            "touchdown" in t -> "TOUCHDOWN"
            t == "field goal good" -> "FIELD GOAL"
            "field goal" in t && "block" in t -> "FG BLOCKED"
            t == "field goal missed" -> "FG NO GOOD"
            "interception" in t -> "INTERCEPTION"
            "fumble recovery (opponent)" in t || "opp fumble recovery" in t -> "FUMBLE LOST"
            "safety" in t -> "SAFETY"
            "blocked punt" in t -> "BLOCKED PUNT"
            "sack" in t -> "SACK"
            (t == "rush" || t == "pass reception") && play.yards >= BIG_PLAY_YARDS -> "BIG PLAY"
            else -> return null
        }
        // Defensive plays are good news for the defense.
        val good = when (label) {
            "PICK-SIX", "FUMBLE RETURN TD", "INTERCEPTION", "FUMBLE LOST", "SACK", "SAFETY", "FG BLOCKED", "BLOCKED PUNT", "BLOCKED KICK TD" -> defense
            "FG NO GOOD" -> defense
            else -> offense
        }
        return Highlight(label, short(play), good, play.id)
    }

    /** Short one-line version of any play. */
    fun short(play: Play): String {
        val raw = play.text
        val text = clean(raw)
        val t = play.type.lowercase()
        // A flag thrown on a play that still counted.
        val flag = if ("PENALTY" in raw.uppercase() && t != "penalty" && "No Play" !in raw) " (flag)" else ""

        // Penalties: "PENALTY on GB-B.Cisse, Defensive Pass Interference, 37 yards"
        if (t == "penalty") {
            Regex("""PENALTY on ([A-Z]{2,3})(?:-(\S+?))?, ([^,]+), (\d+) yards?""", RegexOption.IGNORE_CASE).find(raw)?.let { m ->
                val (team, who, foul, yd) = m.destructured
                val player = if (who.isNotBlank()) " ${name(who)}" else ""
                return "Flag on $team$player: $foul, $yd yds"
            }
        }

        // Field goals: "B.McManus 43 yard field goal is GOOD"
        Regex("""^(\S+) (\d+) yard field goal is (GOOD|No Good)(?:, (Wide Left|Wide Right|Short|Hit \w+))?""", RegexOption.IGNORE_CASE)
            .find(text)?.let { m ->
                val (k, yd, res, why) = m.destructured
                return if (res.equals("good", true)) "${name(k)} $yd-yd FG is good"
                else "${name(k)} $yd-yd FG no good" + (if (why.isNotBlank()) ", ${why.lowercase()}" else "")
            }

        // Interceptions: "J.Love pass deep left intended for C.Watson INTERCEPTED by K.Curl at LA 13."
        Regex("""^(\S+) pass .*?INTERCEPTED by (\S+) at ($SPOT)""").find(text)?.let { m ->
            val (qb, def, spot) = m.destructured
            val tail = if ("touchdown" in t) ", returned for a TD" else " at $spot"
            return "${name(qb)} picked off by ${name(def)}$tail"
        }

        // Fumbles lost: "...FUMBLES (N.Landman), RECOVERED by LA-Q.Lake at LA 45."
        if ("opponent" in t || "opp fumble" in t) {
            Regex("""^(\S+) .*?FUMBLES.*?RECOVERED by ([A-Z]{2,3})-(\S+) at ($SPOT)""").find(text)?.let { m ->
                val (who, team, rec, spot) = m.destructured
                return "${name(who)} fumbles, $team's ${name(rec)} recovers at $spot"
            }
        }

        // Passing TD: "J.Love pass short right to C.Watson for 6 yards, TOUCHDOWN."
        Regex("""^(\S+) pass (?:[a-z]+ ){0,3}to (\S+?) for (\d+) yards?, TOUCHDOWN""").find(text)?.let { m ->
            val (qb, wr, yd) = m.destructured
            return "${name(qb)} → ${name(wr)}, $yd-yd TD"
        }

        // Rushing TD: "K.Williams up the middle for 7 yards, TOUCHDOWN."
        Regex("""^(\S+) (?:[a-z]+ ){1,4}?(?:$TO $SPOT )?for (\d+) yards?, TOUCHDOWN""").find(text)?.let { m ->
            val (rb, yd) = m.destructured
            return "${name(rb)} $yd-yd TD run"
        }

        // Sacks: "M.Stafford sacked at LA 22 for -8 yards (M.Parsons)."
        Regex("""^(\S+) sacked (?:ob )?at ($SPOT) for (-?\d+) yards?(?: \(([^;),]+))?""").find(stripFormation(raw.replace(Regex("""^.*?reported in as eligible\.\s*"""), "")))?.let { m ->
            val (qb, _, yd, by) = m.destructured
            val sacker = if (by.isNotBlank()) " by ${name(by.trim())}" else ""
            return "${name(qb)} sacked$sacker, $yd yds"
        }

        // Completions: "J.McCarthy pass short left to M.Nabers to IND 11 for 56 yards"
        Regex("""^(\S+) pass (?:[a-z]+ ){0,3}to (\S+?)(?: $TO ($SPOT))? for (-?\d+) yards?""").find(text)?.let { m ->
            val (qb, wr, spot, yd) = m.destructured
            return "${name(qb)} → ${name(wr)}, ${yds(yd)}" + (if (spot.isNotBlank()) " to $spot" else "") + flag
        }
        Regex("""^(\S+) pass (?:[a-z]+ ){0,3}to (\S+?)(?: $TO ($SPOT))? for no gain""").find(text)?.let { m ->
            val (qb, wr, _) = m.destructured
            return "${name(qb)} → ${name(wr)}, no gain"
        }

        // Incompletions: "C.Ward pass incomplete short right to C.Dike."
        Regex("""^(\S+) pass incomplete(?: [a-z]+){0,2}(?: (?:to|intended for) (\S+?))?\.?(?:\s|$)""").find(text)?.let { m ->
            val (qb, wr) = m.destructured
            return "${name(qb)} incomplete" + (if (wr.isNotBlank()) " to ${name(wr.trimEnd('.'))}" else "")
        }

        // Punts: "D.Whelan punts 53 yards to LA 18"
        Regex("""^(\S+) punt is BLOCKED by (\S+?),""").find(text)?.let { m ->
            val (_, by) = m.destructured
            return "Punt blocked by ${name(by)}" + (if ("TOUCHDOWN" in text) ", returned for a TD" else "")
        }
        Regex("""^(\S+) punts (\d+) yards? to end zone""").find(text)?.let { m ->
            val (p, yd) = m.destructured
            return "${name(p)} punts $yd yds, touchback"
        }
        Regex("""^(\S+) punts (\d+) yards? to ($SPOT)""").find(text)?.let { m ->
            val (p, yd, spot) = m.destructured
            return "${name(p)} punts $yd yds to $spot"
        }

        // Kickoffs: "J.Karty kicks 54 yards from LA 35 to GB 11. B.Melton to GB 23 for 12 yards"
        if (t == "kickoff") {
            if ("touchback" in text.lowercase()) return "Kickoff, touchback"
            Regex("""kicks \d+ yards? from $SPOT to (?:$SPOT|end zone)\S*\. (\S+) $TO ($SPOT)""").find(text)?.let { m ->
                val (ret, spot) = m.destructured
                return "${name(ret)} returns kickoff to $spot"
            }
            Regex("""kicks \d+ yards? from $SPOT to ($SPOT)""").find(text)?.let { m ->
                return "Kickoff to ${m.groupValues[1]}"
            }
        }

        // Runs: "S.Perine left tackle to CIN 6 for 1 yard" / "J.Wright up the middle to MIA 28 for no gain"
        Regex("""^(\S+) (?:[a-z]+ ){1,4}?(?:$TO ($SPOT) )?for (-?\d+ yards?|no gain)""").find(text)?.let { m ->
            val (rb, spot, yd) = m.destructured
            val gain = if (yd == "no gain") "no gain" else "${yd.substringBefore(" ")}-yd run"
            return "${name(rb)} $gain" + (if (spot.isNotBlank()) " to $spot" else "") + flag
        }

        // Fallback: cleaned ESPN text, first sentence, initials dropped.
        return dropInitials(text.substringBefore(". ").trim().trimEnd('.')).take(80)
    }

    /** Removes "(Shotgun)", tacklers in parentheses, kick details and replay notes. */
    private fun clean(raw: String): String {
        var s = raw.replace(Regex("""^.*?reported in as eligible\.\s*"""), "")
        s = stripFormation(s)
        // Keep "A.St. Brown" as one token (non-breaking space) so name patterns don't split it.
        s = s.replace(Regex("""(?<=\.)St\. (?=[A-Z])"""), "St.\u00A0")
        // ESPN glues sentences together: "to X.Smith.PENALTY on ..."
        s = s.replace(Regex("""(?<=[a-z\])])\.(?=[A-Z][A-Za-z]{3,})"""), ". ")
        s = s.replace(Regex("""\s*\([^)]*\)"""), "")
        s = s.replace(Regex("""\s+"""), " ").trim()
        return s
    }

    private fun stripFormation(raw: String) =
        raw.trim().replace(Regex("""^(\([^)]*\)\s*)+"""), "")

    private fun yds(n: String) = if (n == "1" || n == "-1") "$n yd" else "$n yds"

    /** "J.McCarthy" -> "McCarthy", "A.St. Brown" -> "St. Brown" */
    private fun name(s: String) = dropInitials(s.trim().trimEnd('.', ','))

    private fun dropInitials(s: String) = s.replace(Regex("""\b[A-Z][a-z]?\.(?=[A-Z])"""), "")
}

/**
 * Remembers each game's latest highlight so the banner stays up ~30 s, even after the
 * extra point and kickoff replace it as ESPN's "last play". Shared by the car screen,
 * media card and phone preview (all in one process).
 */
object HighlightTracker {
    private const val SHOW_MS = 30_000L

    private class Entry(var lastPlayId: String?, var highlight: Highlight?, var shownAt: Long)

    private val games = HashMap<String, Entry>()

    fun current(game: Game): Highlight? {
        val now = SystemClock.elapsedRealtime()
        val play = game.lastPlay
        val e = games.getOrPut(game.id) { Entry(null, null, 0) }
        if (play != null && play.id != e.lastPlayId) {
            e.lastPlayId = play.id
            PlayText.highlight(play, game)?.let {
                e.highlight = it
                e.shownAt = now
            }
        }
        return e.highlight?.takeIf { now - e.shownAt < SHOW_MS }
    }
}
