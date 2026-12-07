package io.github.l1zerox.pandora

import android.content.Context
import android.graphics.Color
import android.util.AttributeSet
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import android.widget.TextView
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.PlayerView
import kotlin.math.abs
import kotlin.math.roundToInt

@androidx.annotation.OptIn(UnstableApi::class)
internal class VideoPlayerView(context: Context, attrs: AttributeSet?) : PlayerView(context, attrs) {
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var feedback: TextView? = null
    private val taps = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        private var direction = 0
        private var secondX = 0f
        private var secondY = 0f

        override fun onDown(e: MotionEvent) = true

        override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
            if (isAttachedToWindow && useController) performClick()
            return true
        }

        override fun onDoubleTap(e: MotionEvent): Boolean {
            direction = side(e.x)
            return true
        }

        override fun onDoubleTapEvent(e: MotionEvent): Boolean {
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    secondX = e.x
                    secondY = e.y
                    if (side(e.x) != direction) direction = 0
                }
                MotionEvent.ACTION_MOVE -> if (abs(e.x - secondX) > touchSlop || abs(e.y - secondY) > touchSlop) direction = 0
                MotionEvent.ACTION_UP -> if (direction != 0 && side(e.x) == direction) skip(direction)
            }
            return true
        }
    })

    // Child controls receive touches first. Confirmed taps and accessibility clicks both use PlayerView.performClick().
    @android.annotation.SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!useController) return super.onTouchEvent(event)
        taps.onTouchEvent(event)
        return true
    }

    private fun side(x: Float) = when {
        x < width / 3f -> -1
        x > width * (2f / 3f) -> 1
        else -> 0
    }

    private fun skip(direction: Int) {
        val active = player ?: return
        if (!useController || active.isPlayingAd || !active.isCurrentMediaItemSeekable ||
            !active.isCommandAvailable(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM)) return
        val duration = active.duration
        val position = active.currentPosition
        val target = (position + direction * 10_000L).coerceIn(0L, if (duration >= 0) duration else Long.MAX_VALUE)
        if (target == position) return
        active.seekTo(target)
        val label = when (target) {
            0L -> "先頭"
            duration -> "末尾"
            else -> if (direction > 0) "+10秒" else "−10秒"
        }
        val overlay = overlayFrameLayout ?: return
        val text = feedback ?: TextView(context).apply {
            textSize = 16f
            setTextColor(Color.WHITE)
            setShadowLayer(4f, 0f, 1f, Color.BLACK)
            importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
            overlay.addView(this)
            feedback = this
        }
        val margin = (resources.displayMetrics.density * 24).roundToInt()
        val atEnd = (direction > 0) != (overlay.layoutDirection == LAYOUT_DIRECTION_RTL)
        text.layoutParams = FrameLayout.LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT,
            Gravity.CENTER_VERTICAL or if (atEnd) Gravity.END else Gravity.START).apply { setMargins(margin, 0, margin, 0) }
        text.animate().cancel()
        text.text = label
        text.alpha = 1f
        text.animate().alpha(0f).setStartDelay(450).setDuration(180).start()
    }

    fun clearSeekFeedback() {
        feedback?.animate()?.cancel()
        feedback?.alpha = 0f
    }
}
