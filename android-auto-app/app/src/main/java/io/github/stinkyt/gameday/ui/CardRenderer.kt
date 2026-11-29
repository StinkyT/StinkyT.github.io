package io.github.stinkyt.gameday.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import io.github.stinkyt.gameday.data.Game
import io.github.stinkyt.gameday.data.GameState
import io.github.stinkyt.gameday.data.Highlight
import io.github.stinkyt.gameday.data.Team

/**
 * Square mini scoreboard used as "album art" in Android Auto's media card (split view next to Maps).
 * Small enough to pass over Binder (~360 KB at 300 px).
 */
class CardRenderer(private val size: Int = 300) {
    private val board = ScoreboardRenderer()
    private val mono = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    private val sans = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()

    fun render(game: Game?, highlight: Highlight? = null): Bitmap {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        draw(Canvas(bmp), game, highlight)
        return bmp
    }

    fun draw(canvas: Canvas, game: Game?, highlight: Highlight? = null) {
        val s = size.toFloat()
        val pad = s * 0.06f
        canvas.drawColor(Color.BLACK)
        if (game == null) {
            text(canvas, "GAMEDAY", s / 2, s * 0.53f, s * 0.12f, Color.WHITE, mono, Paint.Align.CENTER)
            return
        }

        // Status row: "Q3 4:12" / "FINAL" / "4:05 PM"
        val status = when (game.state) {
            GameState.PRE -> board.kickoffTime(game.shortDetail)
            GameState.FINAL -> "FINAL"
            GameState.LIVE -> {
                val d = game.shortDetail.lowercase()
                when {
                    "halftime" in d -> "HALF"
                    "end of" in d -> "END ${board.periodLabel(game.period)}"
                    else -> "${board.periodLabel(game.period)}  ${game.clock}"
                }
            }
        }
        text(canvas, status, s / 2, pad + s * 0.10f, s * 0.11f,
            if (game.state == GameState.LIVE) RED else GRAY, mono, Paint.Align.CENTER)

        val rowH = s * 0.25f
        drawRow(canvas, game, game.away, pad, s * 0.18f, s - pad * 2, rowH)
        drawRow(canvas, game, game.home, pad, s * 0.18f + rowH, s - pad * 2, rowH)

        // Highlight label (in the team's color), else down & distance
        val sit = game.situation
        if (highlight != null) {
            val team = listOf(game.home, game.away).firstOrNull { it.id == highlight.teamId }
            val bg = team?.let { ScoreboardRenderer.displayColor(it) } ?: RED
            fill.color = bg
            rect.set(pad, s * 0.695f, s - pad, s * 0.80f)
            canvas.drawRoundRect(rect, s * 0.02f, s * 0.02f, fill)
            val fg = if (androidx.core.graphics.ColorUtils.calculateLuminance(bg) > 0.45) Color.BLACK else Color.WHITE
            text(canvas, listOfNotNull(highlight.label, team?.abbr).joinToString(" "), s / 2, s * 0.775f, s * 0.075f, fg, sans, Paint.Align.CENTER)
        } else if (sit != null && sit.downDistance.isNotBlank()) {
            text(canvas, "${sit.downDistance} · ${sit.ballSpot}", s / 2, s * 0.77f, s * 0.085f,
                if (sit.isRedZone) RED else Color.WHITE, sans, Paint.Align.CENTER)
        }

        // Mini field
        val fieldH = s * 0.14f
        board.drawField(
            canvas, game,
            ScoreboardRenderer.displayColor(game.away), ScoreboardRenderer.displayColor(game.home),
            pad, s - pad - fieldH, s - pad * 2, fieldH, s * 0.5f,
        )
    }

    private fun drawRow(canvas: Canvas, game: Game, team: Team, x: Float, y: Float, w: Float, h: Float) {
        val bar = h * 0.12f
        fill.color = ScoreboardRenderer.displayColor(team)
        rect.set(x, y + h * 0.15f, x + bar, y + h * 0.85f)
        canvas.drawRoundRect(rect, bar / 2, bar / 2, fill)

        val base = y + h * 0.75f
        text(canvas, team.abbr, x + bar * 2.2f, base, h * 0.55f, Color.WHITE, sans, Paint.Align.LEFT)
        if (game.possession?.id == team.id) {
            text.typeface = sans
            text.textSize = h * 0.55f
            val ax = x + bar * 2.2f + text.measureText(team.abbr) + h * 0.3f
            board.drawFootball(canvas, ax, base - h * 0.2f, h * 0.17f)
        }
        val right = if (game.state == GameState.PRE) team.record else team.score
        val size = if (game.state == GameState.PRE) h * 0.38f else h * 0.75f
        text(canvas, right, x + w, base + (if (game.state == GameState.PRE) 0f else h * 0.05f), size,
            if (game.state == GameState.PRE) GRAY else Color.WHITE, mono, Paint.Align.RIGHT)
    }

    private fun text(canvas: Canvas, s: String, x: Float, y: Float, size: Float, color: Int, tf: Typeface, align: Paint.Align) {
        text.typeface = tf
        text.textSize = size
        text.color = color
        text.textAlign = align
        canvas.drawText(s, x, y, text)
    }

    private companion object {
        val RED = Color.rgb(215, 25, 33)
        val GRAY = Color.rgb(170, 170, 170)
    }
}
