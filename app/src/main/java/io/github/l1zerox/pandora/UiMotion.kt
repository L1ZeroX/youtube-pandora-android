package io.github.l1zerox.pandora

import android.animation.ValueAnimator
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection

internal val LocalUiMotion=compositionLocalOf { false }

@Composable
internal fun uiMotionEnabled(motion: Boolean): Boolean {
    val scale=rememberCoroutineScope().coroutineContext[MotionDurationScale]
    return BuildConfig.BETA && motion && (scale?.scaleFactor?.let { it>0f } ?: ValueAnimator.areAnimatorsEnabled())
}

@Composable
internal fun PandoraUiTheme(colors: ColorScheme, motion: Boolean, content: @Composable ()->Unit) {
    CompositionLocalProvider(LocalUiMotion provides uiMotionEnabled(motion)) {
        MaterialTheme(colorScheme=colors,content=content)
    }
}

@Composable
internal fun Modifier.disclosureArrow(expanded: Boolean): Modifier {
    val target=if(expanded) 180f else 0f
    val angle=if(LocalUiMotion.current) animateFloatAsState(target,tween(200),label="disclosure")
        else rememberUpdatedState(target)
    return graphicsLayer { rotationZ=angle.value }
}

// Reference: https://motion-primitives.com/docs/animated-background (Segmented Control).
// One background moves beneath stationary, individually selectable labels. Input never waits for it.
@Composable
internal fun selectionPosition(selected: Int, count: Int): State<Float> {
    val target=selected.toFloat()
    return if(LocalUiMotion.current && selected in 0 until count) {
        val timing=if(LocalGlass.current==null) tween<Float>(240,easing=FastOutSlowInEasing)
            else spring(dampingRatio=1f,stiffness=490f)
        animateFloatAsState(target,timing,label="selection")
    } else rememberUpdatedState(target)
}

@Composable
internal fun State<Float>.atTarget(selected: Int): Boolean {
    val settled by remember(this,selected) { derivedStateOf { value == selected.toFloat() } }
    return settled
}

/** Keep text readable at the moving edge, including on white themes and custom wallpapers. */
internal fun Modifier.selectionTrack(position: State<Float>, count: Int, settled: Boolean,
    radius: Dp, accent: Color, selectedInk: Color) = drawWithCache {
    val w=size.width/count.coerceAtLeast(1)
    val bounds=Rect(Offset.Zero,size)
    val cell=Size(w,size.height)
    val corners=CornerRadius(radius.toPx())
    val paint=if(settled) null else Paint()
    onDrawWithContent {
        val index=position.value
        if(index !in 0f..(count-1).toFloat()) {
            drawContent()
            return@onDrawWithContent
        }
        val offset=Offset(w*if(layoutDirection==LayoutDirection.Rtl) count-1-index else index,0f)
        drawRoundRect(accent,offset,cell,corners)
        if(paint == null) {
            drawContent()
        } else {
            // Isolate just this row for the transition. Tint only the painted glyphs and icons.
            val canvas=drawContext.canvas
            canvas.saveLayer(bounds,paint)
            try {
                drawContent()
                drawRoundRect(selectedInk,offset,cell,corners,blendMode=BlendMode.SrcAtop)
            } finally { canvas.restore() }
        }
    }
}
