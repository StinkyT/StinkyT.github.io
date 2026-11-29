package io.github.stinkyt.gameday.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.graphics.ColorUtils
import io.github.stinkyt.gameday.data.Game
import io.github.stinkyt.gameday.data.GameState
import io.github.stinkyt.gameday.data.Highlight
import io.github.stinkyt.gameday.data.Team

/**
 * "Album art" for Android Auto's split-view media card.
 *
 * Android Auto crops the square art to the card's portrait shape (losing ~15% per side) and lays
 * the title, subtitle and play button over the bottom half. So everything important sits in a
 * safe zone: the middle 70% of the width, between 13% and 52% of the height.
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
        val left = s * 0.15f
        val right = s * 0.85f
        val cx = s / 2
        canvas.drawColor(Color.BLACK)
        if (game == null) {
            text(canvas, "GAMEDAY", cx, s * 0.36f, s * 0.10f, Color.WHITE, mono, Paint.Align.CENTER)
            return
        }

        val away = ScoreboardRenderer.displayColor(game.away)
        val home = ScoreboardRenderer.displayColor(game.home)

        // Faint team-color wash behind the bottom half so the overlaid text sits on color, not void.
        fill.shader = LinearGradient(0f, s * 0.55f, 0f, s, ColorUtils.setAlphaComponent(away, 0),
            ColorUtils.setAlphaComponent(ColorUtils.blendARGB(away, home, 0.5f), 70), Shader.TileMode.CLAMP)
        canvas.drawRect(0f, s * 0.55f, s, s, fill)
        fill.shader = null

        // Row 1 (13–23%): status, or the highlight pill.
        if (highlight != null) {
            val team = listOf(game.home, game.away).firstOrNull { it.id == highlight.teamId }
            val bg = team?.let { ScoreboardRenderer.displayColor(it) } ?: RED
            fill.color = bg
            rect.set(left, s * 0.13f, right, s * 0.235f)
            canvas.drawRoundRect(rect, s * 0.03f, s * 0.03f, fill)
            val fg = if (ColorUtils.calculateLuminance(bg) > 0.45) Color.BLACK else Color.WHITE
            text(canvas, listOfNotNull(highlight.label, team?.abbr).joinToString(" "), cx, s * 0.205f,
                fit(listOfNotNull(highlight.label, team?.abbr).joinToString(" "), right - left - s * 0.04f, s * 0.07f, sans),
                fg, sans, Paint.Align.CENTER)
        } else {
            text(canvas, status(game), cx, s * 0.21f, s * 0.075f,
                if (game.state == GameState.LIVE) RED else GRAY, mono, Paint.Align.CENTER)
        }

        // Row 2 (25–43%): two team columns: abbr + color bar on top, score below.
        drawTeam(canvas, game, game.away, left + (cx - left) / 2, s)
        drawTeam(canvas, game, game.home, cx + (right - cx) / 2, s)

        // Row 3 (45–52%): field strip.
        board.drawField(canvas, game, away, home, left, s * 0.455f, right - left, s * 0.065f, s * 0.45f)
    }

    private fun drawTeam(canvas: Canvas, game: Game, team: Team, cx: Float, s: Float) {
        val color = ScoreboardRenderer.displayColor(team)
        text(canvas, team.abbr, cx, s * 0.29f, s * 0.065f, Color.WHITE, sans, Paint.Align.CENTER)
        fill.color = color
        rect.set(cx - s * 0.07f, s * 0.305f, cx + s * 0.07f, s * 0.318f)
        canvas.drawRoundRect(rect, s * 0.01f, s * 0.01f, fill)
        if (game.possession?.id == team.id) {
            text.typeface = sans
            text.textSize = s * 0.065f
            board.drawFootball(canvas, cx + text.measureText(team.abbr) / 2 + s * 0.04f, s * 0.268f, s * 0.022f)
        }
        val big = if (game.state == GameState.PRE) team.record.ifBlank { "–" } else team.score
        val size = if (game.state == GameState.PRE) s * 0.07f else s * 0.12f
        text(canvas, big, cx, s * 0.43f, size, if (game.state == GameState.PRE) GRAY else Color.WHITE, mono, Paint.Align.CENTER)
    }

    private fun status(game: Game): String = when (game.state) {
        GameState.PRE -> board.kickoffTime(game.shortDetail)
        GameState.FINAL -> "FINAL"
        GameState.LIVE -> {
            val d = game.shortDetail.lowercase()
            when {
                "halftime" in d -> "HALF"
                "end of" in d -> "END ${board.periodLabel(game.period)}"
                else -> "${board.periodLabel(game.period)} ${game.clock}"
            }
        }
    }

    private fun fit(s: String, maxW: Float, size: Float, tf: Typeface): Float {
        text.typeface = tf
        text.textSize = size
        val w = text.measureText(s)
        return if (w <= maxW) size else size * maxW / w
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
