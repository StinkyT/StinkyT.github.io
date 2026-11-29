package io.github.stinkyt.gameday.data

enum class GameState { PRE, LIVE, FINAL }

data class Team(
    val id: String,
    val abbr: String,
    val name: String,
    val color: Int,
    val altColor: Int,
    val score: String,
    val record: String,
    val timeouts: Int?,
)

data class Situation(
    /** e.g. "3rd & 6" */
    val downDistance: String,
    /** e.g. "CIN 6" */
    val ballSpot: String,
    /** Yards from the HOME team's goal line (ESPN convention), 0..100 */
    val yardLine: Int,
    val distance: Int,
    val possessionTeamId: String?,
    val isRedZone: Boolean,
)

data class Game(
    val id: String,
    val state: GameState,
    val away: Team,
    val home: Team,
    /** "1:43" */
    val clock: String,
    val period: Int,
    /** "1:43 - 1st", "Final", "11/29 - 4:05 PM EST", "Halftime" */
    val shortDetail: String,
    val situation: Situation?,
    /** Most recent play (live games only) */
    val lastPlay: Play? = null,
) {
    fun involves(abbr: String) = away.abbr.equals(abbr, true) || home.abbr.equals(abbr, true)
    val possession: Team?
        get() = when (situation?.possessionTeamId) {
            null -> null
            home.id -> home
            away.id -> away
            else -> null
        }
}
