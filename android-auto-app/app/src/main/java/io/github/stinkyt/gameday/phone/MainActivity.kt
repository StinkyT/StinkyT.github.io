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
import io.github.stinkyt.gameday.data.GameFeed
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
        root.addView(text("Live NFL scoreboard for Android Auto", 14f, GRAY).padTop(4))

        // Preview
        root.addView(header("CAR SCREEN PREVIEW"))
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
        root.addView(text("Android Auto opens straight to this team's game.", 13f, GRAY))
        val names = listOf("None (show game list)") + NFL_TEAMS.map { "${it.first}  ·  ${it.second}" }
        val spinner = Spinner(this).apply {
            adapter = ArrayAdapter(context, android.R.layout.simple_spinner_dropdown_item, names)
            val fav = Prefs.favoriteTeam(context)
            setSelection(NFL_TEAMS.indexOfFirst { it.first == fav } + 1)
            background = rounded(CARD, BORDER)
            setPadding(dp(8), dp(8), dp(8), dp(8))
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                    (v as? TextView)?.setTextColor(Color.WHITE)
                    Prefs.setFavoriteTeam(context, if (pos == 0) null else NFL_TEAMS[pos - 1].first)
                    browseIndex = -1
                    updatePreview()
                }
                override fun onNothingSelected(p: AdapterView<*>?) = Unit
            }
        }
        root.addView(spinner, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) })

        // Delay
        root.addView(header("BROADCAST DELAY"))
        root.addView(text("YouTube TV runs behind live. Delay the scoreboard so it doesn't spoil plays before you hear them. You can also nudge this from the car screen (−10s / +10s).", 13f, GRAY))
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
        root.addView(text("Gameday also appears in Android Auto as a media app. Open that one, pick a game, and its card sits beside Google Maps:", 13f, GRAY))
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

        // Setup
        root.addView(header("ONE-TIME SETUP IN ANDROID AUTO"))
        root.addView(
            text(
                "1. Settings → Apps → Android Auto → Additional settings in the app (or open Android Auto settings).\n" +
                    "2. Scroll to the bottom and tap \"Version\" 10 times to unlock developer mode.\n" +
                    "3. ⋮ menu → Developer settings → turn ON \"Unknown sources\".\n" +
                    "4. Settings → Customize launcher → make sure both Gameday icons are checked.\n" +
                    "5. In the car: start YouTube TV, then open Gameday.\n" +
                    "   • Full-screen scoreboard: the Gameday icon that opens straight to the board.\n" +
                    "   • Beside Maps: the Gameday icon that opens a list of games; pick one and go back to Maps.",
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
        val fav = Prefs.favoriteTeam(this)
        val game = when {
            browseIndex >= 0 && games.isNotEmpty() -> games[browseIndex % games.size]
            fav != null -> GameFeed.gameFor(fav) ?: games.firstOrNull()
            else -> games.firstOrNull()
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
        cardDetail.text = game?.let { GameText.detailLine(it, highlight) } ?: preview.message
        val key = "${cardTitle.text}|${cardDetail.text}|${game?.situation}|$highlight"
        if (key != lastCardKey) {
            lastCardKey = key
            cardArt.setImageBitmap(cardRenderer.render(game, highlight))
        }
        val access = YouTubeTvRemote.hasAccess(this)
        accessStatus.text = if (access) "✓ Card controls YouTube TV" else "✗ Card can't control YouTube TV yet"
        accessStatus.setTextColor(if (access) Color.rgb(80, 200, 120) else GRAY)
        accessButton.visibility = if (access) View.GONE else View.VISIBLE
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
