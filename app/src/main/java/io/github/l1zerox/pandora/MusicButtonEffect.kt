package io.github.l1zerox.pandora

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlin.math.roundToInt

internal enum class MusicButtonEffect(val id: String, val label: String, val cycleMs: Int = 0) {
    OFF("off","オフ（単色）"), AURORA("aurora","オーロラ",7000), RING("ring","光のリング",4500),
    PRISM("prism","プリズム",3400), BASS("bass_pulse","ベースパルス");

    companion object {
        fun fromId(id: String) = entries.firstOrNull { it.id == id } ?: OFF
    }
}

/** All three transport controls read the same value in the draw phase. */
@Composable
internal fun rememberButtonMotion(effect: MusicButtonEffect, advancing: Boolean, uri: String): State<Float> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val motion = remember(effect,uri) { Animatable(if(effect == MusicButtonEffect.PRISM) .45f else 0f) }
    LaunchedEffect(effect,advancing,motion,lifecycle) {
        if(!advancing || effect == MusicButtonEffect.OFF) return@LaunchedEffect
        val durationScale = currentCoroutineContext()[MotionDurationScale]
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            snapshotFlow { (durationScale?.scaleFactor ?: 1f) > 0f }.collectLatest { allowed ->
                if(!allowed) return@collectLatest
                if(effect == MusicButtonEffect.BASS) {
                    BassRuntime.level.collectLatest { bass ->
                        val target = if(bass.isFinite()) bass.coerceIn(0f,1f) else 0f
                        motion.animateTo(target,tween(if(target > motion.value) 65 else 150,easing=LinearEasing))
                    }
                } else {
                    while(currentCoroutineContext().isActive) {
                        val remaining = (effect.cycleMs*(1f-motion.value)).roundToInt().coerceAtLeast(1)
                        motion.animateTo(1f,tween(remaining,easing=LinearEasing))
                        motion.snapTo(0f)
                    }
                }
            }
        }
    }
    return motion.asState()
}

internal data class ButtonGradient(val base: Color, val second: Color, val light: Color)

internal fun buttonGradient(accent: Color): ButtonGradient {
    // Keep a dark transport symbol readable throughout the cycle, including on neutral artwork.
    fun readable(color: Color) = (0..20).asSequence().map { lerp(color,Color.White,it/20f) }
        .first { libraryContrast(Color.Black,it) >= 7f }
    val base = readable(accent)
    val shifted = Color(accent.green,accent.blue,accent.red)
    return ButtonGradient(base,readable(lerp(shifted,Color.Black,.24f)),lerp(base,Color.White,.78f))
}

internal fun Modifier.musicButtonFace(effect: MusicButtonEffect, colors: ButtonGradient, value: () -> Float) =
    clip(CircleShape).drawWithCache {
        val w = size.width
        val h = size.height
        val radius = size.minDimension/2f
        val base = Brush.linearGradient(listOf(colors.base,lerp(colors.base,colors.second,.25f)))
        when(effect) {
            MusicButtonEffect.OFF -> onDrawBehind { drawCircle(colors.base) }
            MusicButtonEffect.AURORA -> {
                val mist = Brush.radialGradient(listOf(colors.second,colors.second.copy(alpha=0f)),Offset(w*.18f,h*.32f),w*.9f)
                val glow = Brush.radialGradient(listOf(colors.light,colors.light.copy(alpha=0f)),Offset(w*.81f,h*.68f),w*.68f)
                onDrawBehind {
                    val degrees = value()*360f
                    drawCircle(base)
                    rotate(degrees) { drawCircle(mist) }
                    rotate(-degrees) { drawCircle(glow) }
                }
            }
            MusicButtonEffect.RING -> {
                val rim = Brush.sweepGradient(listOf(colors.base,colors.second,colors.light,colors.second,colors.base))
                onDrawBehind {
                    rotate(value()*360f) { drawCircle(rim) }
                    drawCircle(base,radius*.84f)
                }
            }
            MusicButtonEffect.PRISM -> {
                val clear = colors.light.copy(alpha=0f)
                val sheen = Brush.linearGradient(0f to clear,.32f to clear,.46f to colors.light,
                    .52f to lerp(colors.second,colors.light,.45f),.66f to clear,1f to clear,
                    start=Offset(0f,h*.15f),end=Offset(w,h*.8f))
                val extent = Size(w*3,h*3)
                onDrawBehind {
                    drawCircle(base)
                    translate(left=(value()-.5f)*2.8f*w) { drawRect(sheen,Offset(-w,-h),extent) }
                }
            }
            MusicButtonEffect.BASS -> {
                val body = Brush.radialGradient(listOf(colors.base,colors.second),radius=radius*1.15f)
                val pulse = Brush.radialGradient(listOf(colors.light,colors.light.copy(alpha=0f)),radius=radius)
                onDrawBehind {
                    drawCircle(body)
                    val level = value()
                    scale(.28f+level*1.35f) { drawCircle(pulse,alpha=.3f+level*.7f) }
                }
            }
        }
    }

@Composable
internal fun MusicButtonEffectsDialog(selected: MusicButtonEffect, accent: Color, onSelect: (MusicButtonEffect)->Unit, onDismiss: ()->Unit) {
    val colors = remember(accent) { buttonGradient(accent) }
    AlertDialog(onDismissRequest=onDismiss,title={Text("ボタンのエフェクト")},text={
        Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
            Text("前の曲・再生／一時停止・次の曲に適用",style=MaterialTheme.typography.bodyMedium)
            MusicButtonEffect.entries.forEach { effect ->
                Row(Modifier.fillMaxWidth().heightIn(min=50.dp)
                    .selectable(selected=effect == selected,role=Role.RadioButton,onClick={onSelect(effect)}),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    if(effect == MusicButtonEffect.OFF) Surface(modifier=Modifier.size(26.dp),shape=CircleShape,color=accent) {}
                    else Box(Modifier.size(26.dp).musicButtonFace(effect,colors) { .5f })
                    Text(effect.label,Modifier.weight(1f))
                    RadioButton(selected=effect == selected,onClick=null)
                }
            }
        }
    },confirmButton={TextButton(onClick=onDismiss) { Text("閉じる") }})
}
