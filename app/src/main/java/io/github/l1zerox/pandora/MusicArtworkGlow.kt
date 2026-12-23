package io.github.l1zerox.pandora

import android.graphics.Matrix
import android.graphics.BlendMode
import android.graphics.Paint
import android.graphics.SweepGradient
import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState

internal const val ARTWORK_CYCLE_MS = 8000

// Visual reference: https://motion-primitives.com/docs/border-trail
// Draw two soft trails behind the artwork. Never tint or resize the cover itself.
@Composable
internal fun Modifier.artworkGlow(accent: Color, advancing: Boolean): Modifier {
    var visible by remember { mutableStateOf(false) }
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val placed = onGloballyPositioned { visible = !it.boundsInWindow().isEmpty }
    if (!visible || !lifecycle.isAtLeast(Lifecycle.State.RESUMED)) return placed

    val opacity = animateFloatAsState(if (advancing) 1f else 0f, tween(320), label = "artwork light")
    val faded by remember(opacity) { derivedStateOf { opacity.value == 0f } }
    if (!advancing && faded) return placed
    val turn = rememberInfiniteTransition(label = "artwork orbit").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(ARTWORK_CYCLE_MS, easing = LinearEasing)),
        label = "artwork angle"
    )
    return placed.drawWithCache {
        val mid = size.width / 2f
        val radius = 10.dp.toPx()
        val transform = Matrix()
        val colors = buttonGradient(accent)
        val a = accent.copy(alpha = 1f)
        val b = colors.second
        val positions = floatArrayOf(0f,.08f,.27f,.32f,.345f,.358f,.385f,.46f,.54f,.73f,.82f,.86f,.875f,.91f,1f)
        fun sweep(light: Boolean): SweepGradient {
            val peak = if (light) .92f else .22f
            return SweepGradient(mid,mid,intArrayOf(
                a.copy(alpha=.09f).toArgb(),a.copy(alpha=.17f).toArgb(),a.toArgb(),
                lerp(a,colors.light,.4f).toArgb(),lerp(a,Color.White,peak).toArgb(),
                a.copy(alpha=.85f).toArgb(),a.copy(alpha=.23f).toArgb(),b.copy(alpha=.09f).toArgb(),
                b.copy(alpha=.14f).toArgb(),b.copy(alpha=.75f).toArgb(),b.toArgb(),
                lerp(b,Color.White,peak).toArgb(),b.copy(alpha=.86f).toArgb(),b.copy(alpha=.12f).toArgb(),
                a.copy(alpha=.09f).toArgb()
            ),positions)
        }
        val glow = sweep(false)
        val rim = sweep(true)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG).apply {
            style = Paint.Style.STROKE
            blendMode = BlendMode.PLUS
        }
        val widths = floatArrayOf(32f,26f,21f,17f,13f,10f,7f,4.5f,2.7f)
        val alpha = intArrayOf(4,7,10,14,17,24,34,46,155)
        for (i in widths.indices) widths[i] *= density
        onDrawBehind {
            val strength = opacity.value
            if (strength <= 0f) return@onDrawBehind
            transform.setRotate(turn.value * 360f,mid,mid)
            glow.setLocalMatrix(transform)
            rim.setLocalMatrix(transform)
            val canvas = drawContext.canvas.nativeCanvas
            for (i in widths.indices) {
                paint.shader = if (i == widths.lastIndex) rim else glow
                paint.strokeWidth = widths[i]
                paint.alpha = (alpha[i] * strength).toInt()
                canvas.drawRoundRect(0f,0f,size.width,size.height,radius,radius,paint)
            }
        }
    }
}
