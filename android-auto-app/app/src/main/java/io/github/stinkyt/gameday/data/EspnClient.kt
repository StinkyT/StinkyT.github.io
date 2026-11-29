package io.github.stinkyt.gameday.data

import android.graphics.Color
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Reads ESPN's public (unofficial, keyless) NFL scoreboard feed.
 * It can change without notice; parsing is defensive so a missing field never crashes the car UI.
 */
object EspnClient {
    private const val URL_SCOREBOARD =
        "https://site.api.espn.com/apis/site/v2/sports/football/nfl/scoreboard"

    fun fetch(): List<Game> {
        val conn = URL(URL_SCOREBOARD).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 8000
        conn.setRequestProperty("Accept", "application/json")
        try {
            if (conn.responseCode != 200) error("HTTP ${conn.responseCode}")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            return parse(body)
        } finally {
            conn.disconnect()
        }
    }

    fun parse(body: String): List<Game> {
        val events = JSONObject(body).optJSONArray("events") ?: return emptyList()
        val games = ArrayList<Game>()
        for (i in 0 until events.length()) {
            runCatching { parseEvent(events.getJSONObject(i)) }.getOrNull()?.let(games::add)
        }
        return games
    }

    private fun parseEvent(e: JSONObject): Game? {
        val comp = e.optJSONArray("competitions")?.optJSONObject(0) ?: return null
        val status = comp.optJSONObject("status") ?: e.optJSONObject("status") ?: return null
        val type = status.optJSONObject("type")
        val state = when (type?.optString("state")) {
            "in" -> GameState.LIVE
            "post" -> GameState.FINAL
            else -> GameState.PRE
        }
        val sit = comp.optJSONObject("situation")

        var home: Team? = null
        var away: Team? = null
        val competitors = comp.optJSONArray("competitors") ?: return null
        for (i in 0 until competitors.length()) {
            val c = competitors.getJSONObject(i)
            val isHome = c.optString("homeAway") == "home"
            val timeouts = sit?.let {
                val key = if (isHome) "homeTimeouts" else "awayTimeouts"
                if (it.has(key)) it.optInt(key) else null
            }
            val team = parseTeam(c, timeouts)
            if (isHome) home = team else away = team
        }
        if (home == null || away == null) return null

        val situation = if (state == GameState.LIVE && sit != null && sit.has("yardLine")) {
            Situation(
                downDistance = sit.optString("shortDownDistanceText", ""),
                ballSpot = sit.optString("possessionText", ""),
                yardLine = sit.optInt("yardLine", 50).coerceIn(0, 100),
                distance = sit.optInt("distance", 0),
                possessionTeamId = sit.optString("possession").ifBlank { null },
                isRedZone = sit.optBoolean("isRedZone", false),
            )
        } else null

        val lastPlay = sit?.optJSONObject("lastPlay")?.takeIf { state == GameState.LIVE }?.let { p ->
            val text = p.optString("text").trim()
            if (text.isBlank()) null else Play(
                id = p.optString("id"),
                type = p.optJSONObject("type")?.optString("text").orEmpty(),
                text = text,
                yards = p.optInt("statYardage", 0),
                scoreValue = p.optInt("scoreValue", 0),
                teamId = p.optJSONObject("team")?.optString("id")?.ifBlank { null },
            )
        }

        return Game(
            id = e.optString("id"),
            state = state,
            away = away,
            home = home,
            clock = status.optString("displayClock", ""),
            period = status.optInt("period", 0),
            shortDetail = type?.optString("shortDetail").orEmpty(),
            situation = situation,
            lastPlay = lastPlay,
        )
    }

    private fun parseTeam(c: JSONObject, timeouts: Int?): Team {
        val t = c.optJSONObject("team") ?: JSONObject()
        val records = c.optJSONArray("records")
        return Team(
            id = t.optString("id", c.optString("id")),
            abbr = t.optString("abbreviation", "???"),
            name = t.optString("shortDisplayName", t.optString("displayName", "")),
            color = parseColor(t.optString("color"), Color.DKGRAY),
            altColor = parseColor(t.optString("alternateColor"), Color.GRAY),
            score = c.optString("score", "0").ifBlank { "0" },
            record = records?.optJSONObject(0)?.optString("summary").orEmpty(),
            timeouts = timeouts,
        )
    }

    private fun parseColor(hex: String?, fallback: Int): Int =
        runCatching { Color.parseColor("#" + hex!!.trim().removePrefix("#")) }.getOrDefault(fallback)
}
