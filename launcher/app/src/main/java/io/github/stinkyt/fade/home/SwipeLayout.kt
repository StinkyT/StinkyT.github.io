package io.github.stinkyt.fade.home

import android.content.Context
import android.view.GestureDetector
import android.view.MotionEvent
import android.widget.FrameLayout
import kotlin.math.abs

/** A container that reports quick vertical swipes without getting in the way of its children. */
class SwipeLayout(context: Context) : FrameLayout(context) {
    var onSwipeUp: () -> Unit = {}
    var onSwipeDown: () -> Unit = {}

    private val detector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onFling(e1: MotionEvent?, e2: MotionEvent, velocityX: Float, velocityY: Float): Boolean {
            val start = e1 ?: return false
            val dy = e2.y - start.y
            val dx = e2.x - start.x
            if (abs(dy) < dp(70) || abs(dy) < abs(dx) * 1.5f || abs(velocityY) < dp(350)) return false
            if (dy < 0) onSwipeUp() else onSwipeDown()
            return true
        }
    }).apply { setIsLongpressEnabled(false) }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        detector.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }
}
