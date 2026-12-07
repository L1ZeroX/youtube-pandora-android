package io.github.l1zerox.pandora

import android.view.View
import android.content.res.ColorStateList
import android.graphics.BlendMode
import android.graphics.BlendModeColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import android.widget.ImageView
import android.widget.TextView
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.DefaultTimeBar
import androidx.media3.ui.PlayerView
import androidx.media3.ui.R as MediaUiR

/** One artwork-derived accent for both playback buttons and the seek bar. */
internal fun playbackAccent(source: Color?): Color {
    val original=(source ?: Color(0xFF4388FF)).copy(alpha=1f)
    return (0..20).asSequence().map { lerp(original,Color.White,it/20f) }
        .first { libraryContrast(it,Color(0xFF242424)) >= 3f }
}

@androidx.annotation.OptIn(UnstableApi::class)
internal fun stylePlaybackControls(view: PlayerView, source: Color?) {
    val seekColor=playbackAccent(source)
    for(id in listOf(MediaUiR.id.exo_controls_background, MediaUiR.id.exo_center_controls, MediaUiR.id.exo_bottom_bar))
        view.findViewById<View>(id)?.background = null
    val density = view.resources.displayMetrics.density
    if (Build.VERSION.SDK_INT >= 31) {
        val silhouette = RenderEffect.createColorFilterEffect(BlendModeColorFilter(0xDD000000.toInt(), BlendMode.SRC_IN))
        val shadow = RenderEffect.createBlurEffect(density * 1.6f, density * 1.6f, silhouette, Shader.TileMode.DECAL)
        val outlined = RenderEffect.createBlendModeEffect(shadow, RenderEffect.createOffsetEffect(0f, 0f), BlendMode.SRC_OVER)
        for (id in listOf(MediaUiR.id.exo_center_controls, MediaUiR.id.exo_basic_controls, MediaUiR.id.exo_minimal_controls))
            view.findViewById<View>(id)?.setRenderEffect(outlined)
    }
    for(id in listOf(MediaUiR.id.exo_play_pause,MediaUiR.id.exo_prev,MediaUiR.id.exo_next))
        view.findViewById<ImageView>(id)?.imageTintList=ColorStateList.valueOf(seekColor.toArgb())
    for(id in listOf(MediaUiR.id.exo_position,MediaUiR.id.exo_duration))
        view.findViewById<TextView>(id)?.apply {
            setTextColor(android.graphics.Color.WHITE)
            setShadowLayer(2f * density, 0f, density, android.graphics.Color.BLACK)
        }
    view.findViewById<DefaultTimeBar>(MediaUiR.id.exo_progress)?.apply {
        background=null
        setPlayedColor(seekColor.toArgb())
        setScrubberColor(seekColor.toArgb())
        setBufferedColor(seekColor.copy(alpha=.6f).toArgb())
        setUnplayedColor(seekColor.copy(alpha=.22f).toArgb())
    }
}
