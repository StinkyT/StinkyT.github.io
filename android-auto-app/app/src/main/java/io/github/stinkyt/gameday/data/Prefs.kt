package io.github.stinkyt.gameday.data

import android.content.Context

object Prefs {
    private const val FILE = "gameday"
    const val MAX_DELAY = 120

    fun favoriteTeam(ctx: Context): String? =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("favorite", null)

    fun setFavoriteTeam(ctx: Context, abbr: String?) =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString("favorite", abbr).apply()

    /** What the Android Auto media card follows: "team:BUF" or "event:<espn id>". */
    fun cardTarget(ctx: Context): String? =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getString("cardTarget", null)

    fun setCardTarget(ctx: Context, target: String?) =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString("cardTarget", target).apply()

    fun delaySeconds(ctx: Context): Int =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).getInt("delay", 40)

    fun setDelaySeconds(ctx: Context, seconds: Int) =
        ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putInt("delay", seconds.coerceIn(0, MAX_DELAY)).apply()
}

/** ESPN abbreviations. */
val NFL_TEAMS = listOf(
    "ARI" to "Arizona Cardinals", "ATL" to "Atlanta Falcons", "BAL" to "Baltimore Ravens",
    "BUF" to "Buffalo Bills", "CAR" to "Carolina Panthers", "CHI" to "Chicago Bears",
    "CIN" to "Cincinnati Bengals", "CLE" to "Cleveland Browns", "DAL" to "Dallas Cowboys",
    "DEN" to "Denver Broncos", "DET" to "Detroit Lions", "GB" to "Green Bay Packers",
    "HOU" to "Houston Texans", "IND" to "Indianapolis Colts", "JAX" to "Jacksonville Jaguars",
    "KC" to "Kansas City Chiefs", "LV" to "Las Vegas Raiders", "LAC" to "Los Angeles Chargers",
    "LAR" to "Los Angeles Rams", "MIA" to "Miami Dolphins", "MIN" to "Minnesota Vikings",
    "NE" to "New England Patriots", "NO" to "New Orleans Saints", "NYG" to "New York Giants",
    "NYJ" to "New York Jets", "PHI" to "Philadelphia Eagles", "PIT" to "Pittsburgh Steelers",
    "SF" to "San Francisco 49ers", "SEA" to "Seattle Seahawks", "TB" to "Tampa Bay Buccaneers",
    "TEN" to "Tennessee Titans", "WSH" to "Washington Commanders",
)
