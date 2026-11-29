package io.github.stinkyt.gameday.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors

/**
 * Polls ESPN and keeps a short history so the UI can show data "as of N seconds ago",
 * matching the delay of the YouTube TV broadcast you're listening to.
 *
 * Shared by the car screen and the phone preview; polling runs while anyone holds a reference.
 */
object GameFeed {
    private const val LIVE_POLL_MS = 5_000L
    private const val IDLE_POLL_MS = 60_000L

    private class Snapshot(val at: Long, val games: List<Game>)

    private val main = Handler(Looper.getMainLooper())
    private val io = Executors.newSingleThreadExecutor()
    private val history = ArrayDeque<Snapshot>()
    private val listeners = CopyOnWriteArraySet<() -> Unit>()
    private var users = 0
    private var inFlight = false
    private lateinit var appContext: Context

    /** Last fetch error, or null if the most recent fetch worked. */
    @Volatile var lastError: String? = null
        private set

    fun acquire(ctx: Context, listener: () -> Unit) {
        appContext = ctx.applicationContext
        listeners += listener
        if (users++ == 0) main.post(poll)
    }

    fun release(listener: () -> Unit) {
        listeners -= listener
        if (--users <= 0) {
            users = 0
            main.removeCallbacks(poll)
        }
    }

    fun refreshNow() {
        main.removeCallbacks(poll)
        main.post(poll)
    }

    /** Games as they were [Prefs.delaySeconds] ago (or the oldest we have, while the buffer fills). */
    fun delayedGames(): List<Game> {
        val delayMs = Prefs.delaySeconds(appContext) * 1000L
        val cutoff = SystemClock.elapsedRealtime() - delayMs
        return (history.lastOrNull { it.at <= cutoff } ?: history.firstOrNull())?.games.orEmpty()
    }

    /** Whether the delay buffer has caught up (false for the first N seconds after launch). */
    fun isSynced(): Boolean {
        val first = history.firstOrNull() ?: return false
        return SystemClock.elapsedRealtime() - first.at >= Prefs.delaySeconds(appContext) * 1000L
    }

    fun hasData() = history.isNotEmpty()

    private val poll: Runnable = object : Runnable {
        override fun run() {
            if (inFlight) return
            inFlight = true
            io.execute {
                val result = runCatching { EspnClient.fetch() }
                main.post {
                    inFlight = false
                    result.onSuccess { games ->
                        lastError = null
                        val now = SystemClock.elapsedRealtime()
                        history.addLast(Snapshot(now, games))
                        // Keep one snapshot older than the max delay so the delayed view always resolves.
                        val keepAfter = now - (Prefs.MAX_DELAY + 10) * 1000L
                        while (history.size > 1 && history[1].at < keepAfter) history.removeFirst()
                    }.onFailure { lastError = it.message ?: "Network error" }
                    listeners.forEach { it() }
                    if (users > 0) {
                        val anyLive = history.lastOrNull()?.games?.any { it.state == GameState.LIVE } == true
                        main.postDelayed(this, if (anyLive) LIVE_POLL_MS else IDLE_POLL_MS)
                    }
                }
            }
        }
    }

    /** Best game for a team: live first, then upcoming, then final. */
    fun gameFor(abbr: String, games: List<Game> = delayedGames()): Game? =
        games.filter { it.involves(abbr) }
            .minByOrNull { when (it.state) { GameState.LIVE -> 0; GameState.PRE -> 1; GameState.FINAL -> 2 } }

    /**
     * The game the user is following: the one last picked in the car's media list,
     * else the favorite team's, else the first live game.
     */
    fun followedGame(ctx: Context, games: List<Game> = delayedGames()): Game? {
        val target = Prefs.cardTarget(ctx)
        return when {
            target?.startsWith("event:") == true -> games.firstOrNull { it.id == target.removePrefix("event:") }
            target?.startsWith("team:") == true -> gameFor(target.removePrefix("team:"), games)
            else -> null
        } ?: Prefs.favoriteTeam(ctx)?.let { gameFor(it, games) }
            ?: sorted(games).firstOrNull()
    }

    fun sorted(games: List<Game> = delayedGames()): List<Game> =
        games.sortedBy { when (it.state) { GameState.LIVE -> 0; GameState.PRE -> 1; GameState.FINAL -> 2 } }
}
