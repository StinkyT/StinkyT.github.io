package io.github.stinkyt.gameday.ui

import io.github.stinkyt.gameday.data.Game
import io.github.stinkyt.gameday.data.GameState
import io.github.stinkyt.gameday.data.Highlight

/** Plain-text versions of the scoreboard, for the media card and lists. */
object GameText {
    private val labels = ScoreboardRenderer()

    /** "BUF 21 – 17 KC" or "NE @ LAC" */
    fun scoreLine(g: Game): String = when (g.state) {
        GameState.PRE -> "${g.away.abbr} @ ${g.home.abbr}"
        else -> "${g.away.abbr} ${g.away.score} – ${g.home.score} ${g.home.abbr}"
    }

    /**
     * Media card subtitle. Android Auto truncates it, so the play situation comes first
     * (the clock is also in the card art): "2nd & 3 · SF 27 · Q2 15:00".
     */
    fun cardSubtitle(g: Game, highlight: Highlight? = null): String {
        if (highlight != null) return "${highlight.label} · ${highlight.detail}"
        val sit = g.situation
        val status = detailLine(g).substringBefore(" · ")
        return if (sit != null && sit.downDistance.isNotBlank()) {
            listOf(sit.downDistance, sit.ballSpot, status).filter { it.isNotBlank() }.joinToString(" · ")
        } else status
    }

    /** "Q3 4:12 · 3rd & 6 at KC 35", "Halftime", "Final", "Kickoff 4:05 PM".
     *  While a big play is fresh: "TOUCHDOWN · Love → Watson, 6-yd TD". */
    fun detailLine(g: Game, highlight: Highlight? = null): String {
        if (highlight != null) return "${highlight.label} · ${highlight.detail}"
        val status = when (g.state) {
            GameState.PRE -> "Kickoff ${labels.kickoffTime(g.shortDetail)}"
            GameState.FINAL -> if (g.period > 4) "Final/OT" else "Final"
            GameState.LIVE -> {
                val d = g.shortDetail.lowercase()
                when {
                    "halftime" in d -> "Halftime"
                    "end of" in d -> g.shortDetail
                    else -> "${labels.periodLabel(g.period)} ${g.clock}".trim()
                }
            }
        }
        val sit = g.situation
        return if (sit != null && sit.downDistance.isNotBlank()) {
            val spot = if (sit.ballSpot.isNotBlank()) " at ${sit.ballSpot}" else ""
            "$status · ${sit.downDistance}$spot"
        } else status
    }
}
