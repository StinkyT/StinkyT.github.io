package io.github.stinkyt.gameday.phone

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Spinner
import android.widget.TextView
import io.github.stinkyt.gameday.alerts.AlertService
import io.github.stinkyt.gameday.alerts.AlertWatcher
import io.github.stinkyt.gameday.data.GameFeed
import io.github.stinkyt.gameday.update.Updater
import java.util.concurrent.Executors
import io.github.stinkyt.gameday.data.HighlightTracker
import io.github.stinkyt.gameday.data.NFL_TEAMS
import io.github.stinkyt.gameday.data.Prefs
import io.github.stinkyt.gameday.media.YouTubeTvRemote
import io.github.stinkyt.gameday.ui.CardRenderer
import io.github.stinkyt.gameday.ui.GameText
import io.github.stinkyt.gameday.ui.ScoreboardRenderer

class MainActivity : Activity() {

    private lateinit var preview: ScoreboardPreviewView
    private lateinit var delayLabel: TextView
    private lateinit var previewHint: TextView
    private lateinit var cardArt: ImageView
    private lateinit var cardTitle: TextView
    private lateinit var cardDetail: TextView
    private lateinit var accessStatus: TextView
    private lateinit var accessButton: Button
    private val cardRenderer = CardRenderer()
    private lateinit var alertsStatus: TextView
    private lateinit var alertsButton: Button
    private lateinit var updateStatus: TextView
    private lateinit var updateButton: Button
    private var latestRelease: Updater.Release? = null
    private val io = Executors.newSingleThreadExecutor()
    private var lastCardKey: String? = null
    private val main = Handler(Looper.getMainLooper())
    /** Index into the sorted game list when the user taps the preview to browse games. */
    private var browseIndex = -1

    private val onFeed: () -> Unit = { updatePreview() }
    private val tick = object : Runnable {
        override fun run() {
            updatePreview()
            main.postDelayed(this, 1000)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(32))
        }

        root.addView(text("GAMEDAY", 28f, Color.WHITE, mono = true))
        root.addView(text("Live NFL scores for Android Auto", 14f, GRAY).padTop(4))

        // Updates
        updateStatus = text("", 13f, GRAY, mono = true).padTop(10)
        root.addView(updateStatus)
        updateButton = Button(this).apply {
            text = "Check for updates"
            setOnClickListener { onUpdateClicked() }
        }
        root.addView(updateButton)

        // Preview
        root.addView(header("SCOREBOARD"))
        preview = ScoreboardPreviewView(this).apply {
            background = rounded(Color.BLACK, BORDER)
            clipToOutline = true
            setOnClickListener {
                val games = GameFeed.sorted()
                if (games.isNotEmpty()) browseIndex = (browseIndex + 1) % games.size
                updatePreview()
            }
        }
        root.addView(preview, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        previewHint = text("", 12f, GRAY).padTop(6)
        root.addView(previewHint)

        // Favorite team
        root.addView(header("FAVORITE TEAM"))
        root.addView(text("The car card and alerts follow this team's game unless you pick another game in the car.", 13f, GRAY))
        val names = listOf("None") + NFL_TEAMS.map { "${it.first}  ·  ${it.second}" }
        val spinner = Spinner(this).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, names)
            val fav = Prefs.favoriteTeam(context)
            setSelection(NFL_TEAMS.indexOfFirst { it.first == fav } + 1)
            background = rounded(CARD, BORDER)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    (v as? TextView)?.setTextColor(Color.WHITE)
                    val newFav = if (pos == 0) null else NFL_TEAMS[pos - 1].first
                    if (newFav != Prefs.favoriteTeam(context)) Prefs.setCardTarget(context, null) // follow the new favorite
                    Prefs.setFavoriteTeam(context, newFav)
                    browseIndex = -1
                    updatePreview()
                }
                override fun onNothingSelected(p: AdapterView<*>?) = Unit
            }
        }
        root.addView(spinner, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) })

        // Delay
        root.addView(header("BROADCAST DELAY"))
        root.addView(text("YouTube TV runs behind live. Delay the scoreboard so it doesn't spoil plays before you hear them. The card and alerts both use this delay.", 13f, GRAY))
        delayLabel = text("", 18f, Color.WHITE, mono = true).padTop(8)
        root.addView(delayLabel)
        val seek = SeekBar(this).apply {
            max = Prefs.MAX_DELAY
            progress = Prefs.delaySeconds(context)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar?, value: Int, fromUser: Boolean) {
                    if (fromUser) Prefs.setDelaySeconds(context, value)
                    updatePreview()
                }
                override fun onStartTrackingTouch(s: SeekBar?) = Unit
                override fun onStopTrackingTouch(s: SeekBar?) = Unit
            })
        }
        root.addView(seek, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(4) })

        // Split view
        root.addView(header("SPLIT VIEW (NEXT TO MAPS)"))
        root.addView(text("Open Gameday in Android Auto, pick a game, then go back to Maps. Its card sits beside the map:", 13f, GRAY))
        val cardRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = rounded(CARD, BORDER)
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        cardArt = ImageView(this)
        cardRow.addView(cardArt, LinearLayout.LayoutParams(dp(84), dp(84)))
        val cardText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        cardTitle = text("", 17f, Color.WHITE).apply { typeface = Typeface.DEFAULT_BOLD }
        cardDetail = text("", 13f, GRAY)
        cardText.addView(cardTitle)
        cardText.addView(cardDetail)
        cardRow.addView(cardText, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        root.addView(cardRow, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) })

        root.addView(text("Play/pause on the card controls YouTube TV. That needs notification access (Gameday only uses it to find YouTube TV's player and never reads your notifications).", 13f, GRAY).padTop(12))
        accessStatus = text("", 14f, Color.WHITE, mono = true).padTop(8)
        root.addView(accessStatus)
        accessButton = Button(this).apply {
            text = "Grant notification access"
            setOnClickListener {
                startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
        }
        root.addView(accessButton)
        root.addView(text("If the switch is greyed out (\"Restricted setting\"): Settings → Apps → Gameday → ⋮ → Allow restricted settings, then try again.", 12f, GRAY).padTop(4))

        // Alerts
        root.addView(header("BIG-PLAY POP-UPS"))
        root.addView(text("Scores and turnovers in the game you're following pop up in Android Auto like a text message (silent). They run automatically while the Gameday card is open; turn on background alerts to get them even when you haven't opened Gameday in the car.", 13f, GRAY))
        alertsStatus = text("", 14f, Color.WHITE, mono = true).padTop(8)
        root.addView(alertsStatus)
        alertsButton = Button(this).apply {
            setOnClickListener {
                if (AlertService.running) AlertService.stop(context) else AlertService.start(context)
                main.postDelayed({ updatePreview() }, 300)
            }
        }
        root.addView(alertsButton)
        root.addView(Button(this).apply {
            text = "Send test pop-up"
            setOnClickListener {
                AlertWatcher.postMessage(context, "test", "Gameday test",
                    "TOUCHDOWN SEA · Walker 12-yd TD run · SEA 7 – 3 SF")
            }
        })

        // Setup
        root.addView(header("ONE-TIME SETUP IN ANDROID AUTO"))
        root.addView(
            text(
                "1. Settings → Apps → Android Auto → Additional settings in the app (or open Android Auto settings).\n" +
                    "2. Scroll to the bottom and tap \"Version\" 10 times to unlock developer mode.\n" +
                    "3. ⋮ menu → Developer settings → turn ON \"Unknown sources\".\n" +
                    "4. Settings → Customize launcher → check both Gameday entries (the card and the Board).\n" +
                    "5. Android Auto settings → Notifications: show message notifications on.\n" +
                    "6. In the car: start YouTube TV.\n" +
                    "   • Board: one screen with your game, all games and the delay buttons. Tap a game to follow it.\n" +
                    "   • Card: open the Gameday media entry, then go back to Maps to keep the score beside the map.",
                14f, Color.WHITE,
            ).apply { setLineSpacing(dp(4).toFloat(), 1f) }
        )
        root.addView(text("Scores come from ESPN's public feed. It's unofficial and could change.", 12f, GRAY).padTop(12))

        setContentView(ScrollView(this).apply {
            setBackgroundColor(Color.BLACK)
            addView(root)
        })
    }

    override fun onStart() {
        super.onStart()
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 1)
        checkForUpdate()
        GameFeed.acquire(this, onFeed)
        main.post(tick)
    }

    override fun onStop() {
        super.onStop()
        main.removeCallbacks(tick)
        GameFeed.release(onFeed)
    }

    private fun updatePreview() {
        val delay = Prefs.delaySeconds(this)
        delayLabel.text = if (delay == 0) "0s · live" else "${delay}s behind live"

        val games = GameFeed.sorted()
        val game = when {
            browseIndex >= 0 && games.isNotEmpty() -> games[browseIndex % games.size]
            else -> GameFeed.followedGame(this)
        }
        val highlight = game?.let(HighlightTracker::current)
        preview.game = game
        preview.highlight = highlight
        preview.message = if (!GameFeed.hasData()) (GameFeed.lastError ?: "Loading scores…") else "No games this week"
        preview.footer = ScoreboardRenderer.Footer(delay, GameFeed.isSynced(), GameFeed.lastError)
        preview.invalidate()
        previewHint.text = if (games.isEmpty()) "" else "Tap the preview to flip through ${games.size} games."

        // Media card preview
        cardTitle.text = game?.let(GameText::scoreLine) ?: "Gameday"
        cardDetail.text = game?.let { GameText.cardSubtitle(it, highlight) } ?: preview.message
        val key = "${cardTitle.text}|${cardDetail.text}|${game?.situation}|$highlight"
        if (key != lastCardKey) {
            lastCardKey = key
            cardArt.setImageBitmap(cardRenderer.render(game, highlight))
        }
        val access = YouTubeTvRemote.hasAccess(this)
        accessStatus.text = if (access) "✓ Card controls YouTube TV" else "✗ Card can't control YouTube TV yet"
        accessStatus.setTextColor(if (access) Color.rgb(80, 200, 120) else GRAY)
        accessButton.visibility = if (access) View.GONE else View.VISIBLE

        val followed = GameFeed.followedGame(this)?.let(GameText::scoreLine) ?: "no game yet"
        alertsStatus.text = if (AlertService.running) "● Background alerts ON · $followed" else "○ Background alerts off · following $followed"
        alertsStatus.setTextColor(if (AlertService.running) Color.rgb(80, 200, 120) else GRAY)
        alertsButton.text = if (AlertService.running) "Stop background alerts" else "Start background alerts"
    }

    // ---- updates ----

    private fun checkForUpdate() {
        val current = Updater.currentVersion(this)
        updateStatus.text = "Version 0.1.$current · checking for updates…"
        io.execute {
            val latest = runCatching { Updater.latest() }.getOrNull()
            main.post {
                latestRelease = latest?.takeIf { it.version > current }
                updateStatus.text = when {
                    latest == null -> "Version 0.1.$current · couldn't check for updates"
                    latestRelease != null -> "Update available: ${latest.name}"
                    else -> "Version 0.1.$current · up to date"
                }
                updateStatus.setTextColor(if (latestRelease != null) Color.rgb(80, 200, 120) else GRAY)
                updateButton.text = if (latestRelease != null) "Install update" else "Check for updates"
            }
        }
    }

    private fun onUpdateClicked() {
        val release = latestRelease ?: return checkForUpdate()
        if (!packageManager.canRequestPackageInstalls()) {
            updateStatus.text = "Allow Gameday to install updates, then tap Install again."
            startActivity(android.content.Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                android.net.Uri.parse("package:$packageName")))
            return
        }
        updateStatus.text = "Downloading ${release.name}…"
        updateButton.isEnabled = false
        io.execute {
            val result = runCatching { Updater.install(this, release) }
            main.post {
                updateButton.isEnabled = true
                updateStatus.text = result.fold(
                    { "Installing… Android will ask you to confirm." },
                    { "Update failed: ${it.message}" },
                )
            }
        }
    }

    // ---- tiny view helpers ----

    private fun text(s: String, sp: Float, color: Int, mono: Boolean = false) = TextView(this).apply {
        text = s
        textSize = sp
        setTextColor(color)
        typeface = if (mono) Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) else Typeface.DEFAULT
    }

    private fun header(s: String) = text(s, 12f, RED, mono = true).apply {
        letterSpacing = 0.12f
        setPadding(0, dp(28), 0, dp(8))
        gravity = Gravity.START
    }

    private fun TextView.padTop(d: Int) = apply { setPadding(0, dp(d), 0, 0) }

    private fun rounded(fill: Int, stroke: Int) = GradientDrawable().apply {
        setColor(fill)
        cornerRadius = dp(12).toFloat()
        setStroke(dp(1), stroke)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    companion object {
        private val GRAY = Color.rgb(150, 150, 150)
        private val RED = Color.rgb(215, 25, 33)
        private val CARD = Color.rgb(18, 18, 18)
        private val BORDER = Color.rgb(45, 45, 45)
    }
}
