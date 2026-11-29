package io.github.stinkyt.gameday.media

import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.support.v4.media.MediaBrowserCompat.MediaItem
import android.support.v4.media.MediaDescriptionCompat
import android.support.v4.media.MediaMetadataCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import androidx.media.MediaBrowserServiceCompat
import io.github.stinkyt.gameday.data.Game
import io.github.stinkyt.gameday.data.GameFeed
import io.github.stinkyt.gameday.data.HighlightTracker
import io.github.stinkyt.gameday.data.PlayText
import io.github.stinkyt.gameday.data.Prefs
import io.github.stinkyt.gameday.ui.CardRenderer
import io.github.stinkyt.gameday.ui.GameText

/**
 * "Media app" mode for Android Auto's split view: the media card next to Maps shows the score as
 * the track title, game status as the artist line, and a mini scoreboard as album art.
 * Gameday plays no audio itself; play/pause is forwarded to YouTube TV.
 */
class GamedayMediaService : MediaBrowserServiceCompat() {

    private lateinit var session: MediaSessionCompat
    private val main = Handler(Looper.getMainLooper())
    private val card = CardRenderer()
    private var lastKey: String? = null
    private var lastGameIds: List<String> = emptyList()
    /** Used when YouTube TV can't be reached (no notification access). */
    private var playingFallback = true

    private val onFeed: () -> Unit = { update() }
    private val tick = object : Runnable {
        override fun run() {
            update()
            main.postDelayed(this, 2000)
        }
    }

    override fun onCreate() {
        super.onCreate()
        session = MediaSessionCompat(this, "Gameday").apply {
            setCallback(callback)
            isActive = true
        }
        sessionToken = session.sessionToken
        GameFeed.acquire(this, onFeed)
        main.post(tick)
    }

    override fun onDestroy() {
        main.removeCallbacks(tick)
        GameFeed.release(onFeed)
        session.release()
        super.onDestroy()
    }

    override fun onGetRoot(clientPackageName: String, clientUid: Int, rootHints: Bundle?) =
        BrowserRoot(ROOT, null)

    override fun onLoadChildren(parentId: String, result: Result<MutableList<MediaItem>>) {
        if (parentId != ROOT) return result.sendResult(mutableListOf())
        val items = mutableListOf<MediaItem>()
        Prefs.favoriteTeam(this)?.let { fav ->
            val g = GameFeed.gameFor(fav)
            items += playable("team:$fav", "Follow $fav", g?.let(GameText::scoreLine) ?: "No game this week")
        }
        GameFeed.sorted().forEach { g ->
            items += playable("event:${g.id}", GameText.scoreLine(g), GameText.detailLine(g))
        }
        result.sendResult(items)
    }

    private fun playable(id: String, title: String, subtitle: String) = MediaItem(
        MediaDescriptionCompat.Builder().setMediaId(id).setTitle(title).setSubtitle(subtitle).build(),
        MediaItem.FLAG_PLAYABLE,
    )

    private val callback = object : MediaSessionCompat.Callback() {
        override fun onPlayFromMediaId(mediaId: String?, extras: Bundle?) {
            if (mediaId != null) Prefs.setCardTarget(this@GamedayMediaService, mediaId)
            onPlay()
        }

        override fun onPlay() {
            playingFallback = true
            YouTubeTvRemote.play(this@GamedayMediaService)
            main.postDelayed({ update(force = true) }, 400)
            update(force = true)
        }

        override fun onPause() {
            playingFallback = false
            YouTubeTvRemote.pause(this@GamedayMediaService)
            main.postDelayed({ update(force = true) }, 400)
            update(force = true)
        }
    }

    private fun currentGame(): Game? {
        val target = Prefs.cardTarget(this)
        return when {
            target?.startsWith("event:") == true ->
                GameFeed.delayedGames().firstOrNull { it.id == target.removePrefix("event:") }
            target?.startsWith("team:") == true -> GameFeed.gameFor(target.removePrefix("team:"))
            else -> null
        } ?: Prefs.favoriteTeam(this)?.let { GameFeed.gameFor(it) }
            ?: GameFeed.sorted().firstOrNull()
    }

    private fun update(force: Boolean = false) {
        val game = currentGame()
        val title = game?.let(GameText::scoreLine) ?: if (GameFeed.hasData()) "No games" else "Loading scores…"
        val highlight = game?.let(HighlightTracker::current)
        val detail = game?.let { GameText.detailLine(it, highlight) } ?: (GameFeed.lastError ?: "Gameday")
        val playing = YouTubeTvRemote.isPlaying(this) ?: playingFallback
        val key = "$title|$detail|${game?.situation}|$highlight|$playing"

        if (force || key != lastKey) {
            lastKey = key
            val art = card.render(game, highlight)
            session.setMetadata(
                MediaMetadataCompat.Builder()
                    .putString(MediaMetadataCompat.METADATA_KEY_MEDIA_ID, game?.id ?: "none")
                    .putString(MediaMetadataCompat.METADATA_KEY_TITLE, title)
                    .putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_TITLE, title)
                    .putString(MediaMetadataCompat.METADATA_KEY_ARTIST, detail)
                    .putString(MediaMetadataCompat.METADATA_KEY_DISPLAY_SUBTITLE, detail)
                    .putString(MediaMetadataCompat.METADATA_KEY_ALBUM, game?.lastPlay?.let(PlayText::short) ?: "Gameday")
                    .putBitmap(MediaMetadataCompat.METADATA_KEY_ALBUM_ART, art)
                    .putBitmap(MediaMetadataCompat.METADATA_KEY_DISPLAY_ICON, art)
                    .build()
            )
            session.setPlaybackState(
                PlaybackStateCompat.Builder()
                    .setActions(
                        PlaybackStateCompat.ACTION_PLAY or PlaybackStateCompat.ACTION_PAUSE or
                            PlaybackStateCompat.ACTION_PLAY_PAUSE or PlaybackStateCompat.ACTION_PLAY_FROM_MEDIA_ID
                    )
                    .setState(
                        if (playing) PlaybackStateCompat.STATE_PLAYING else PlaybackStateCompat.STATE_PAUSED,
                        PlaybackStateCompat.PLAYBACK_POSITION_UNKNOWN, if (playing) 1f else 0f,
                    )
                    .build()
            )
        }

        // Refresh the browse list when the set of games changes.
        val ids = GameFeed.sorted().map { "${it.id}:${it.state}" }
        if (ids != lastGameIds) {
            lastGameIds = ids
            notifyChildrenChanged(ROOT)
        }
    }

    private companion object {
        const val ROOT = "root"
    }
}
