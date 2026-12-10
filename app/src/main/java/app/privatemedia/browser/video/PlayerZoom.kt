package app.privatemedia.browser.video

import android.annotation.SuppressLint
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View

/**
 * Pinch-to-zoom for the full-screen player. The view must use a TextureView surface
 * (res/layout/view_player.xml); scaling a SurfaceView does not scale the decoded frames.
 */
class PlayerZoom(
    private val view: View,
    private val onScaleChanged: (Float) -> Unit,
) {
    private var scale = 1f
    private var dx = 0f
    private var dy = 0f
    private var lastFocus: Pair<Float, Float>? = null

    private val scaleDetector = ScaleGestureDetector(
        view.context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                setScale(scale * detector.scaleFactor)
                return true
            }
        },
    )

    private val tapDetector = GestureDetector(
        view.context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDoubleTap(e: MotionEvent): Boolean {
                if (scale > 1.01f) reset() else setScale(DOUBLE_TAP_SCALE)
                return true
            }
        },
    )

    @SuppressLint("ClickableViewAccessibility")
    fun attach() {
        view.setOnTouchListener { _, event -> onTouch(event) }
    }

    fun reset() = setScale(MIN)

    private fun setScale(target: Float) {
        scale = target.coerceIn(MIN, MAX)
        if (scale <= 1.01f) {
            scale = MIN
            dx = 0f
            dy = 0f
        }
        apply()
    }

    /** Returns false so PlayerView still gets single taps and can show its controls. */
    private fun onTouch(event: MotionEvent): Boolean {
        tapDetector.onTouchEvent(event)
        scaleDetector.onTouchEvent(event)
        when (event.actionMasked) {
            MotionEvent.ACTION_POINTER_DOWN -> lastFocus = focus(event)
            MotionEvent.ACTION_MOVE -> if (event.pointerCount >= 2) {
                val previous = lastFocus
                val current = focus(event)
                if (previous != null && scale > 1f) {
                    dx = clamp(dx + current.first - previous.first, view.width, scale)
                    dy = clamp(dy + current.second - previous.second, view.height, scale)
                    apply()
                }
                lastFocus = current
            }
            MotionEvent.ACTION_POINTER_UP,
            MotionEvent.ACTION_UP,
            MotionEvent.ACTION_CANCEL -> lastFocus = null
        }
        return false
    }

    private fun focus(event: MotionEvent): Pair<Float, Float> {
        val x = (event.getX(0) + event.getX(1)) / 2f
        val y = (event.getY(0) + event.getY(1)) / 2f
        return x to y
    }

    private fun clamp(value: Float, size: Int, scale: Float): Float {
        val limit = (size * (scale - 1f)) / 2f
        return value.coerceIn(-limit, limit)
    }

    private fun apply() {
        view.scaleX = scale
        view.scaleY = scale
        view.translationX = dx
        view.translationY = dy
        onScaleChanged(scale)
    }

    companion object {
        const val MIN = 1f
        const val MAX = 4f
        const val DOUBLE_TAP_SCALE = 2.5f
    }
}
