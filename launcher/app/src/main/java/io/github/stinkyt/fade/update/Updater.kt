package io.github.stinkyt.fade.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

/**
 * Checks GitHub Releases for a newer Fade build and installs it on the phone
 * (Android shows its own "Update this app?" confirmation).
 */
object Updater {
    // The repo also publishes other apps, so look through recent releases for Fade's tag.
    private const val RELEASES = "https://api.github.com/repos/StinkyT/StinkyT.github.io/releases?per_page=30"
    private const val TAG_PREFIX = "fade-v"

    data class Release(val version: Int, val name: String, val apkUrl: String)

    fun currentVersion(ctx: Context): Int =
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).longVersionCode.toInt()

    /** Blocking; call off the main thread. */
    fun latest(): Release? {
        val conn = URL(RELEASES).openConnection() as HttpURLConnection
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.connectTimeout = 10_000
        conn.readTimeout = 10_000
        try {
            if (conn.responseCode != 200) return null
            return newest(conn.inputStream.bufferedReader().use { it.readText() })
        } finally {
            conn.disconnect()
        }
    }

    /** Picks the highest-numbered Fade release with an APK out of GitHub's release list. */
    fun newest(releasesJson: String): Release? {
        val list = JSONArray(releasesJson)
        var best: Release? = null
        for (i in 0 until list.length()) {
            val json = list.getJSONObject(i)
            val tag = json.optString("tag_name")
            if (!tag.startsWith(TAG_PREFIX) || json.optBoolean("draft")) continue
            // Tags look like "fade-v0.1.7"; the last number is the build (= versionCode).
            val version = tag.substringAfterLast('.').toIntOrNull() ?: continue
            val assets = json.optJSONArray("assets") ?: continue
            for (j in 0 until assets.length()) {
                val a = assets.getJSONObject(j)
                if (a.optString("name").endsWith(".apk") && version > (best?.version ?: -1)) {
                    best = Release(version, json.optString("name"), a.optString("browser_download_url"))
                }
            }
        }
        return best
    }

    /** Blocking download + hands the APK to Android's installer. */
    fun install(ctx: Context, release: Release) {
        val installer = ctx.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(ctx.packageName)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val sessionId = installer.createSession(params)
        installer.openSession(sessionId).use { session ->
            val conn = URL(release.apkUrl).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = true
            try {
                conn.inputStream.use { input ->
                    session.openWrite("fade.apk", 0, -1).use { out ->
                        input.copyTo(out)
                        session.fsync(out)
                    }
                }
            } finally {
                conn.disconnect()
            }
            val intent = Intent(ctx, InstallResultReceiver::class.java)
            val pi = PendingIntent.getBroadcast(ctx, sessionId, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE)
            session.commit(pi.intentSender)
        }
    }
}

/** Shows Android's confirmation screen when the installer asks for it. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val confirm = (if (Build.VERSION.SDK_INT >= 33)
                intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
            else intent.getParcelableExtra(Intent.EXTRA_INTENT)) ?: return
            context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
