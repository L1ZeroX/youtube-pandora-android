package io.github.l1zerox.pandora

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal fun Modifier.musicButtonFace(effect: MusicButtonEffect, colors: ButtonGradient, value: () -> Float) =
    clip(CircleShape).drawWithCache {
        val r = size.minDimension / 2f
        if (r <= 0f || effect == MusicButtonEffect.OFF) return@drawWithCache onDrawBehind { drawCircle(colors.base) }

        val center = Offset(size.width / 2f, size.height / 2f)
        fun point(x: Float, y: Float) = center + Offset(x * r, y * r)
        val base = colors.base
        val pearl = colors.light
        val tint = colors.second
        val shadow = lerp(base, Color(0xFF121622), .69f)
        val mid = lerp(base, shadow, .5f)
        val clear = pearl.copy(alpha = 0f)
        val coating = Brush.radialGradient(
            0f to pearl, .55f to base, .84f to lerp(base, tint, .25f), 1f to mid,
            center = point(-.32f, -.45f), radius = 1.7f * r
        )
        // The light source stays put as the material moves underneath it.
        val bevel = Brush.linearGradient(
            0f to pearl, .22f to pearl.copy(alpha = .53f), .5f to shadow.copy(alpha = .5f),
            .84f to shadow, 1f to pearl.copy(alpha = .38f),
            start = point(-.7f, -.7f), end = point(.7f, .7f)
        )
        val lip = Stroke(width = .035f * r)
        val drawMaterial: DrawScope.(Float) -> Unit = when (effect) {
            MusicButtonEffect.AURORA -> {
                val ribbon = Path().apply {
                    moveTo(-1.4f*r, 1.5f*r)
                    cubicTo(.1f*r, 2.3f*r, .5f*r, -.1f*r, 1.55f*r, .48f*r)
                    cubicTo(2.2f*r, .9f*r, 2.6f*r, .35f*r, 3.4f*r, -.1f*r)
                    lineTo(3.4f*r, 1.2f*r)
                    cubicTo(2.2f*r, 1.5f*r, 1.8f*r, .22f*r, .97f*r, 1.48f*r)
                    cubicTo(.25f*r, 2.52f*r, -.1f*r, 2.42f*r, -1.4f*r, 2.3f*r)
                    close()
                }
                val halo = Stroke(width = .12f * r)
                val silk = Brush.linearGradient(
                    0f to tint.copy(alpha = .12f), .35f to tint, .53f to pearl.copy(alpha = .81f),
                    .76f to tint.copy(alpha = .40f), 1f to clear, start = point(-1f, .6f), end = point(1f, -.6f)
                )
                val lens = Brush.radialGradient(
                    listOf(pearl.copy(alpha = .58f), clear), center = point(-.36f, -.80f), radius = r * .74f
                )
                val draw: DrawScope.(Float) -> Unit = { phase ->
                    val angle = phase * (2.0 * PI)
                    drawCircle(coating)
                    translate((sin(angle) * .32 * r).toFloat(), (cos(angle) * .20 * r).toFloat()) {
                        drawPath(ribbon, silk, alpha = .16f, style = halo)
                        drawPath(ribbon, silk, alpha = .80f)
                    }
                    rotate(-32f, center) {
                        translate((cos(angle) * -.29 * r).toFloat(), (.42f + .13f * sin(angle).toFloat()) * r) {
                            drawPath(ribbon, silk, alpha = .55f)
                        }
                    }
                    drawCircle(lens)
                }
                draw
            }
            MusicButtonEffect.RING -> {
                val metal = Brush.sweepGradient(
                    0f to mid, .09f to tint, .18f to pearl, .20f to Color.White,
                    .25f to base, .39f to shadow, .49f to mid, .62f to tint,
                    .69f to pearl, .73f to base, .85f to shadow, 1f to mid, center = center
                )
                val groove = Stroke(width = .018f * r)
                val draw: DrawScope.(Float) -> Unit = { phase ->
                    rotate(phase * 360f, center) { drawCircle(metal) }
                    drawCircle(shadow.copy(alpha = .53f), .88f * r, style = groove)
                    drawCircle(bevel, .76f * r)
                    drawCircle(coating, .72f * r)
                }
                draw
            }
            MusicButtonEffect.PRISM -> {
                fun facet(a: Offset, b: Offset, c: Offset, d: Offset) = Path().apply {
                    moveTo(a.x, a.y); lineTo(b.x, b.y); lineTo(c.x, c.y); lineTo(d.x, d.y); close()
                }
                val left = facet(point(-1.2f,-1.2f), point(.36f,-1.2f), point(-.46f,.58f), point(-1.2f,1.2f))
                val lower = facet(point(-1.2f,1.2f), point(-.46f,.58f), point(1.2f,-.32f), point(1.2f,1.2f))
                val leftPlane = Brush.linearGradient(
                    listOf(pearl, lerp(base, tint, .45f), base),
                    start = point(-.82f,-.55f), end = point(.15f,.58f)
                )
                val lowerPlane = Brush.linearGradient(
                    listOf(mid, lerp(tint, base, .6f), pearl),
                    start = point(.65f,1f), end = point(-.80f,.04f)
                )
                val beam = Brush.linearGradient(
                    0f to clear, .33f to clear, .45f to pearl.copy(alpha = .78f),
                    .48f to pearl, .52f to tint.copy(alpha = .80f), .66f to clear, 1f to clear,
                    start = point(-.8f,-.28f), end = point(.8f,.28f)
                )
                val extent = Size(r * 9f, r * 6f)
                val origin = point(-4.5f,-3f)
                fun DrawScope.reflection(offset: Float) = translate(left = offset) { drawRect(beam, origin, extent) }
                val draw: DrawScope.(Float) -> Unit = { phase ->
                    val travel = (phase - .5f) * 4.8f * r
                    drawCircle(coating)
                    reflection(travel)
                    clipPath(left) {
                        drawCircle(leftPlane)
                        reflection(travel * .91f + .26f*r)
                    }
                    clipPath(lower) {
                        drawCircle(lowerPlane)
                        reflection(travel * 1.03f - .29f*r)
                    }
                }
                draw
            }
            MusicButtonEffect.BASS -> {
                val surround = Brush.radialGradient(
                    0f to shadow, .72f to shadow, .81f to mid, .88f to base,
                    .95f to mid, 1f to shadow, center = center, radius = r
                )
                val cone = Brush.linearGradient(
                    listOf(mid, tint, pearl), start = point(-.56f,-.6f), end = point(.61f,.56f)
                )
                val dome = Brush.radialGradient(
                    listOf(pearl, base, lerp(base, tint, .55f)), center = point(-.12f,-.20f), radius = .76f*r
                )
                val draw: DrawScope.(Float) -> Unit = { level ->
                    drawCircle(surround)
                    drawCircle(cone, (.72f + .10f * level) * r)
                    val cap = (.48f + .14f * level) * r
                    drawCircle(shadow, cap + .023f*r)
                    translate(top = -.065f * r * level) { drawCircle(dome, cap) }
                }
                draw
            }
            MusicButtonEffect.OFF -> error("Flat face drawn separately")
        }
        onDrawBehind {
            drawMaterial(value().coerceIn(0f, 1f))
            drawCircle(bevel, radius = r - lip.width/2f, style = lip)
        }
    }
