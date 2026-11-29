package io.github.stinkyt.gameday.media

import android.content.ComponentName
import android.content.Context
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import androidx.core.app.NotificationManagerCompat

/**
 * Required only so Android lets Gameday see other apps' media sessions (YouTube TV).
 * Gameday never reads notifications.
 */
class SessionAccessService : NotificationListenerService()

/** Forwards play/pause from the Android Auto media card to YouTube TV. */
object YouTubeTvRemote {
    const val YOUTUBE_TV = "com.google.android.apps.youtube.unplugged"

    fun hasAccess(ctx: Context): Boolean =
        ctx.packageName in NotificationManagerCompat.getEnabledListenerPackages(ctx)

    /** YouTube TV's session if active, else any other app's active media session. */
    fun controller(ctx: Context): MediaController? {
        if (!hasAccess(ctx)) return null
        val msm = ctx.getSystemService(MediaSessionManager::class.java) ?: return null
        val sessions = runCatching {
            msm.getActiveSessions(ComponentName(ctx, SessionAccessService::class.java))
        }.getOrNull().orEmpty().filter { it.packageName != ctx.packageName }
        return sessions.firstOrNull { it.packageName == YOUTUBE_TV } ?: sessions.firstOrNull()
    }

    fun isPlaying(ctx: Context): Boolean? =
        controller(ctx)?.playbackState?.state?.let { it == PlaybackState.STATE_PLAYING || it == PlaybackState.STATE_BUFFERING }

    fun play(ctx: Context) = controller(ctx)?.transportControls?.play()
    fun pause(ctx: Context) = controller(ctx)?.transportControls?.pause()
}
