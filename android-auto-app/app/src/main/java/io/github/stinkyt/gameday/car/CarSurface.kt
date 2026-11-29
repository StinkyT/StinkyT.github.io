package io.github.stinkyt.gameday.car

import android.graphics.Canvas
import android.graphics.Rect
import android.view.Surface
import androidx.car.app.SurfaceCallback
import androidx.car.app.SurfaceContainer

/**
 * Holds the car's drawing surface for the whole session. Android Auto has a single surface
 * callback per app, so screens take turns being the active [painter] instead of registering their own.
 */
class CarSurface : SurfaceCallback {
    private var surface: Surface? = null
    private var size = Rect()
    private var visible: Rect? = null

    /** The screen currently on top; called to draw into the car surface. */
    var painter: ((Canvas, Rect) -> Unit)? = null
        set(value) {
            field = value
            paint()
        }

    fun paint() {
        val p = painter ?: return
        val s = surface?.takeIf { it.isValid } ?: return
        val canvas = runCatching { s.lockHardwareCanvas() }.getOrNull() ?: return
        try {
            p(canvas, visible?.takeIf { !it.isEmpty } ?: size)
        } finally {
            s.unlockCanvasAndPost(canvas)
        }
    }

    override fun onSurfaceAvailable(container: SurfaceContainer) {
        surface = container.surface
        size = Rect(0, 0, container.width, container.height)
        paint()
    }

    override fun onVisibleAreaChanged(visibleArea: Rect) {
        visible = Rect(visibleArea)
        paint()
    }

    override fun onSurfaceDestroyed(container: SurfaceContainer) {
        surface = null
    }
}
