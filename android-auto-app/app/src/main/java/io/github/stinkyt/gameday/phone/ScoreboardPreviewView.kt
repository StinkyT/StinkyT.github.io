package io.github.stinkyt.gameday.phone

import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.view.View
import io.github.stinkyt.gameday.data.Game
import io.github.stinkyt.gameday.data.Highlight
import io.github.stinkyt.gameday.ui.ScoreboardRenderer

/** Draws the exact car scoreboard on the phone, at a car-screen aspect ratio (800x480). */
class ScoreboardPreviewView(context: Context) : View(context) {
    private val renderer = ScoreboardRenderer()
    private val area = Rect()

    var game: Game? = null
    var footer = ScoreboardRenderer.Footer(0, true, null)
    var message: String? = null
    var highlight: Highlight? = null

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(w, w * 480 / 800)
    }

    override fun onDraw(canvas: Canvas) {
        area.set(0, 0, width, height)
        renderer.draw(canvas, area, game, footer, message, highlight)
    }
}
