package io.github.stinkyt.gameday.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import androidx.core.graphics.ColorUtils
import io.github.stinkyt.gameday.data.Game
import io.github.stinkyt.gameday.data.GameState
import io.github.stinkyt.gameday.data.Highlight
import io.github.stinkyt.gameday.data.PlayText
import io.github.stinkyt.gameday.data.Team

/**
 * Draws a glanceable scoreboard into any rect. Used for both the car surface and the phone preview.
 * Layout (top to bottom): teams + scores + clock, down & distance, field graphic, last play, footer.
 */
class ScoreboardRenderer {

    data class Footer(val delaySeconds: Int, val synced: Boolean, val error: String?)

    private val mono = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
    private val sans = Typeface.create("sans-serif-condensed", Typeface.BOLD)
    private val sansRegular = Typeface.create("sans-serif", Typeface.NORMAL)

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val text = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val path = Path()

    fun draw(canvas: Canvas, area: Rect, game: Game?, footer: Footer, message: String? = null, highlight: Highlight? = null) {
        canvas.drawColor(BG)
        if (area.width() <= 0 || area.height() <= 0) return

        val w = area.width().toFloat()
        // Keep a sane aspect: on very tall areas, don't let text explode.
        val h = minOf(area.height().toFloat(), w * 0.62f)
        val left = area.left.toFloat()
        val top = area.top + (area.height() - h) / 2f
        val pad = h * 0.04f

        if (game == null) {
            centerText(canvas, message ?: "No game", left + w / 2, top + h * 0.45f, h * 0.08f, WHITE, sans)
            drawFooter(canvas, left, top, w, h, pad, footer)
            return
        }

        val away = displayColor(game.away)
        val home = displayColor(game.home)

        // ---- Header: teams, scores, clock ----
        val headerH = h * 0.40f
        val blockW = w * 0.37f
        drawTeam(canvas, game, game.away, away, left + pad, top + pad, blockW - pad, headerH - pad, isHome = false)
        drawTeam(canvas, game, game.home, home, left + w - blockW, top + pad, blockW - pad, headerH - pad, isHome = true)
        drawClock(canvas, game, left + w / 2, top + pad, headerH - pad, h)

        // ---- Down & distance ----
        val downTop = top + headerH
        val downH = h * 0.12f
        val sit = game.situation
        when {
            sit != null && sit.downDistance.isNotBlank() -> {
                val color = if (sit.isRedZone) RED else WHITE
                val label = if (sit.ballSpot.isNotBlank()) "${sit.downDistance}  ·  ${sit.ballSpot}" else sit.downDistance
                centerText(canvas, label, left + w / 2, downTop + downH * 0.72f, h * 0.085f, color, sans)
            }
            game.state == GameState.LIVE ->
                centerText(canvas, game.shortDetail.uppercase(), left + w / 2, downTop + downH * 0.72f, h * 0.075f, GRAY, sans)
            game.state == GameState.PRE ->
                centerText(canvas, kickoffDay(game.shortDetail), left + w / 2, downTop + downH * 0.72f, h * 0.06f, GRAY, sans)
            else -> Unit
        }

        // ---- Field ----
        val fieldTop = downTop + downH + pad * 0.5f
        val fieldH = h * 0.19f
        drawField(canvas, game, away, home, left + pad, fieldTop, w - pad * 2, fieldH, h)

        // ---- Highlight banner, or the last play ----
        val playTop = fieldTop + fieldH + pad * 0.8f
        if (highlight != null) {
            drawBanner(canvas, game, highlight, left + pad, playTop, w - pad * 2, h * 0.15f, h)
        } else game.lastPlay?.let { PlayText.short(it) }?.let { play ->
            text.typeface = sansRegular
            text.textSize = h * 0.05f
            text.color = GRAY
            val width = (w - pad * 2).toInt()
            val layout = StaticLayout.Builder.obtain(play, 0, play.length, text, width)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setMaxLines(2)
                .setEllipsize(TextUtils.TruncateAt.END)
                .build()
            canvas.save()
            canvas.translate(left + pad, playTop)
            layout.draw(canvas)
            canvas.restore()
        }

        drawFooter(canvas, left, top, w, h, pad, footer)
    }

    private fun drawTeam(
        canvas: Canvas, game: Game, team: Team, color: Int,
        x: Float, y: Float, bw: Float, bh: Float, isHome: Boolean,
    ) {
        val barW = bh * 0.07f
        val barX = if (isHome) x + bw - barW else x
        fill.color = color
        rect.set(barX, y, barX + barW, y + bh)
        canvas.drawRoundRect(rect, barW / 2, barW / 2, fill)

        val inner = bh * 0.12f
        val abbrSize = bh * 0.30f
        val scoreSize = bh * 0.70f
        val showScore = game.state != GameState.PRE

        // Abbreviation + record/timeouts on the outside edge, score on the inside edge.
        text.typeface = sans
        text.textSize = abbrSize
        text.color = WHITE
        text.textAlign = if (isHome) Paint.Align.RIGHT else Paint.Align.LEFT
        val abbrX = if (isHome) barX - inner else barX + barW + inner
        val abbrBase = y + bh * 0.40f
        canvas.drawText(team.abbr, abbrX, abbrBase, text)

        // Possession football next to the abbreviation.
        if (game.possession?.id == team.id) {
            val abbrW = text.measureText(team.abbr)
            val fx = if (isHome) abbrX - abbrW - abbrSize * 0.55f else abbrX + abbrW + abbrSize * 0.55f
            drawFootball(canvas, fx, abbrBase - abbrSize * 0.33f, abbrSize * 0.36f)
        }

        // Timeouts (live) or record.
        val subY = y + bh * 0.62f
        if (game.state == GameState.LIVE && team.timeouts != null) {
            val tw = bh * 0.13f
            val th = bh * 0.05f
            val gap = tw * 0.35f
            for (i in 0 until 3) {
                fill.color = if (i < team.timeouts) YELLOW else DIM
                val tx = if (isHome) abbrX - (i + 1) * tw - i * gap else abbrX + i * (tw + gap)
                rect.set(tx, subY - th, tx + tw, subY)
                canvas.drawRoundRect(rect, th / 2, th / 2, fill)
            }
        } else if (team.record.isNotBlank()) {
            text.typeface = sansRegular
            text.textSize = bh * 0.14f
            text.color = GRAY
            canvas.drawText(team.record, abbrX, subY, text)
        }

        if (showScore) {
            text.typeface = mono
            text.textSize = scoreSize
            text.color = WHITE
            text.textAlign = if (isHome) Paint.Align.LEFT else Paint.Align.RIGHT
            val scoreX = if (isHome) x else x + bw
            canvas.drawText(team.score, scoreX, y + bh * 0.80f, text)
        }
        text.textAlign = Paint.Align.LEFT
    }

    private fun drawClock(canvas: Canvas, game: Game, cx: Float, y: Float, bh: Float, h: Float) {
        val (label, clock) = when (game.state) {
            GameState.PRE -> "KICKOFF" to kickoffTime(game.shortDetail)
            GameState.FINAL -> (if (game.period > 4) "FINAL/OT" else "FINAL") to ""
            GameState.LIVE -> {
                val d = game.shortDetail.lowercase()
                when {
                    "halftime" in d -> "HALF" to ""
                    "end of" in d -> "END" to periodLabel(game.period)
                    else -> periodLabel(game.period) to game.clock
                }
            }
        }
        centerText(canvas, label, cx, y + bh * 0.32f, h * 0.06f, if (game.state == GameState.LIVE) RED else GRAY, sans)
        if (clock.isNotBlank()) {
            val size = if (game.state == GameState.PRE) h * 0.075f else h * 0.12f
            centerText(canvas, clock, cx, y + bh * 0.72f, size, WHITE, mono)
        }
    }

    fun drawField(canvas: Canvas, game: Game, away: Int, home: Int, x: Float, y: Float, fw: Float, fh: Float, h: Float) {
        val r = fh * 0.12f
        rect.set(x, y, x + fw, y + fh)
        fill.color = FIELD
        canvas.drawRoundRect(rect, r, r, fill)

        val ez = fw * (10f / 120f)
        val playX = x + ez
        val playW = fw - ez * 2

        // End zones in team colors: away defends the left, home defends the right.
        canvas.save()
        canvas.clipRect(x, y, x + ez, y + fh)
        fill.color = ColorUtils.setAlphaComponent(away, 200)
        canvas.drawRoundRect(rect, r, r, fill)
        canvas.restore()
        canvas.save()
        canvas.clipRect(x + fw - ez, y, x + fw, y + fh)
        fill.color = ColorUtils.setAlphaComponent(home, 200)
        canvas.drawRoundRect(rect, r, r, fill)
        canvas.restore()

        // End zone labels, rotated.
        text.typeface = sans
        text.textSize = minOf(fh * 0.28f, ez * 0.55f)
        text.color = WHITE
        text.textAlign = Paint.Align.CENTER
        drawRotated(canvas, game.away.abbr, x + ez / 2, y + fh / 2, -90f)
        drawRotated(canvas, game.home.abbr, x + fw - ez / 2, y + fh / 2, 90f)

        // Yard lines.
        for (yd in 0..100 step 5) {
            val lx = playX + playW * yd / 100f
            stroke.color = if (yd % 10 == 0) LINE else LINE_FAINT
            stroke.strokeWidth = if (yd == 0 || yd == 100 || yd == 50) h * 0.006f else h * 0.003f
            canvas.drawLine(lx, y, lx, y + fh, stroke)
        }
        text.textSize = fh * 0.16f
        text.color = LINE
        text.typeface = mono
        for (yd in 10..90 step 10) {
            if (fh < 60f) break // too small to read (media card); lines alone are enough
            val label = (if (yd <= 50) yd else 100 - yd).toString()
            val lx = playX + playW * yd / 100f
            val half = text.measureText(label) / 2 + fh * 0.03f
            fill.color = FIELD
            canvas.drawRect(lx - half, y + fh * 0.04f, lx + half, y + fh * 0.26f, fill)
            canvas.drawText(label, lx, y + fh * 0.22f, text)
        }
        text.textAlign = Paint.Align.LEFT

        val sit = game.situation ?: return
        val possession = game.possession
        // ESPN yardLine = yards from home goal line. Home goal is on the right.
        val ballYd = (100 - sit.yardLine).toFloat()
        val dir = if (possession?.id == game.home.id) -1 else 1 // home drives left, away drives right
        val ballX = playX + playW * ballYd / 100f

        // First-down line (skip on goal-to-go).
        val fdYd = ballYd + dir * sit.distance
        if (possession != null && sit.distance > 0 && fdYd > 0f && fdYd < 100f) {
            val fx = playX + playW * fdYd / 100f
            stroke.color = YELLOW
            stroke.strokeWidth = h * 0.009f
            canvas.drawLine(fx, y + fh * 0.06f, fx, y + fh * 0.94f, stroke)
        }
        // Line of scrimmage.
        stroke.color = BLUE
        stroke.strokeWidth = h * 0.009f
        canvas.drawLine(ballX, y + fh * 0.06f, ballX, y + fh * 0.94f, stroke)

        // Ball + direction arrow.
        val by = y + fh * 0.62f
        drawFootball(canvas, ballX, by, fh * 0.17f)
        if (possession != null) {
            val ax = ballX + dir * fh * 0.42f
            val s = fh * 0.10f
            path.reset()
            path.moveTo(ax + dir * s, by)
            path.lineTo(ax - dir * s * 0.6f, by - s)
            path.lineTo(ax - dir * s * 0.6f, by + s)
            path.close()
            fill.color = displayColor(possession)
            canvas.drawPath(path, fill)
        }
    }

    /** Colored banner for big plays: "TOUCHDOWN  Love → Watson, 6-yd TD". */
    private fun drawBanner(canvas: Canvas, game: Game, hl: Highlight, x: Float, y: Float, bw: Float, bh: Float, h: Float) {
        val team = when (hl.teamId) {
            game.home.id -> game.home
            game.away.id -> game.away
            else -> null
        }
        val bg = team?.let { displayColor(it) } ?: RED
        val fg = if (ColorUtils.calculateLuminance(bg) > 0.45) Color.BLACK else WHITE
        fill.color = bg
        rect.set(x, y, x + bw, y + bh)
        canvas.drawRoundRect(rect, bh * 0.2f, bh * 0.2f, fill)

        val inner = bh * 0.3f
        val base = y + bh * 0.66f
        val label = listOfNotNull(hl.label, team?.abbr).joinToString(" ")
        text.typeface = sans
        text.textSize = h * 0.065f
        text.color = fg
        text.textAlign = Paint.Align.LEFT
        canvas.drawText(label, x + inner, base, text)
        val labelW = text.measureText(label)

        text.typeface = sansRegular
        text.textSize = h * 0.055f
        val avail = bw - inner * 3 - labelW
        val detail = TextUtils.ellipsize(hl.detail, text, avail, TextUtils.TruncateAt.END).toString()
        canvas.drawText(detail, x + inner * 2 + labelW, base, text)
    }

    private fun drawFooter(canvas: Canvas, left: Float, top: Float, w: Float, h: Float, pad: Float, f: Footer) {
        text.typeface = mono
        text.textSize = h * 0.038f
        text.textAlign = Paint.Align.RIGHT
        val label = when {
            f.error != null -> "OFFLINE · ${f.error}".take(40)
            f.delaySeconds == 0 -> "LIVE · NO DELAY"
            !f.synced -> "SYNCING · DELAY ${f.delaySeconds}s"
            else -> "DELAY ${f.delaySeconds}s"
        }
        text.color = if (f.error != null) RED else DIM_TEXT
        canvas.drawText(label, left + w - pad, top + h - pad * 0.6f, text)
        text.textAlign = Paint.Align.LEFT
    }

    fun drawFootball(canvas: Canvas, cx: Float, cy: Float, r: Float) {
        rect.set(cx - r, cy - r * 0.62f, cx + r, cy + r * 0.62f)
        fill.color = BALL
        canvas.drawOval(rect, fill)
        stroke.color = WHITE
        stroke.strokeWidth = r * 0.14f
        canvas.drawLine(cx - r * 0.4f, cy, cx + r * 0.4f, cy, stroke)
    }

    private fun drawRotated(canvas: Canvas, s: String, cx: Float, cy: Float, deg: Float) {
        canvas.save()
        canvas.rotate(deg, cx, cy)
        canvas.drawText(s, cx, cy + text.textSize * 0.35f, text)
        canvas.restore()
    }

    private fun centerText(canvas: Canvas, s: String, cx: Float, baseline: Float, size: Float, color: Int, tf: Typeface) {
        text.typeface = tf
        text.textSize = size
        text.color = color
        text.textAlign = Paint.Align.CENTER
        canvas.drawText(s, cx, baseline, text)
        text.textAlign = Paint.Align.LEFT
    }

    fun periodLabel(p: Int) = when {
        p <= 0 -> ""
        p <= 4 -> "Q$p"
        p == 5 -> "OT"
        else -> "${p - 4}OT"
    }

    /** "11/29 - 4:05 PM EST" -> "11/29" */
    fun kickoffDay(detail: String): String =
        Regex("""\d{1,2}/\d{1,2}""").find(detail)?.value ?: ""

    /** "11/29 - 4:05 PM EST" -> "4:05 PM" */
    fun kickoffTime(detail: String): String =
        Regex("""\d{1,2}:\d{2}\s?[AP]M""").find(detail)?.value ?: detail

    companion object {
        private val BG = Color.BLACK
        private val WHITE = Color.WHITE
        private val GRAY = Color.rgb(170, 170, 170)
        private val DIM = Color.rgb(60, 60, 60)
        private val DIM_TEXT = Color.rgb(110, 110, 110)
        private val RED = Color.rgb(215, 25, 33)
        private val YELLOW = Color.rgb(255, 212, 0)
        private val BLUE = Color.rgb(74, 163, 255)
        private val FIELD = Color.rgb(22, 52, 30)
        private val LINE = Color.argb(150, 255, 255, 255)
        private val LINE_FAINT = Color.argb(60, 255, 255, 255)
        private val BALL = Color.rgb(139, 74, 36)

        /** A team color that reads on black: falls back to the alt color, then lightens. */
        fun displayColor(t: Team): Int {
            val l1 = ColorUtils.calculateLuminance(t.color)
            if (l1 >= 0.06) return t.color
            val l2 = ColorUtils.calculateLuminance(t.altColor)
            if (l2 >= 0.06) return t.altColor
            return ColorUtils.blendARGB(t.color, Color.WHITE, 0.35f)
        }
    }
}
