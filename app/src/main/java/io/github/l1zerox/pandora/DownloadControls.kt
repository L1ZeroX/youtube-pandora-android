package io.github.l1zerox.pandora

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Small, matching line icons without packaging a full icon library. */
internal enum class DownloadIcon(path: String) {
    Back("M20 12H4m7-7-7 7 7 7"),
    Refresh("M20 10a8 8 0 1 0 0 5M20 4v6h-6"),
    Bubble("M21 11a9 9 0 1 0-16 5.7L4 21l4.5-1.7A9 9 0 0 0 21 11Z M9 11h.1 M12 11h.1 M15 11h.1"),
    Settings("M3 6h5m4 0h9M3 12h11m4 0h3M3 18h3m4 0h11 M12 6a2 2 0 1 1-4 0a2 2 0 1 1 4 0 M18 12a2 2 0 1 1-4 0a2 2 0 1 1 4 0 M10 18a2 2 0 1 1-4 0a2 2 0 1 1 4 0"),
    Library("M3 5v14 M8 5v14 M12 6l5-1 4 13-5 1z"),
    Link("M9.5 14.5l5-5 M10 7l2.5-2.5a5 5 0 0 1 7 7L17 14 M14 17l-2.5 2.5a5 5 0 0 1-7-7L7 10"),
    Paste("M8 5H6a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7a2 2 0 0 0-2-2h-2 M9 3h6l1 4H8z M9 14h6 M12 11v6"),
    Check("M4 12.5l5 5L20 6.5"),
    Next("M4 12h16 M14 6l6 6-6 6"),
    Close("M6 6l12 12 M6 18L18 6"),
    Video("M5 5h14q2 0 2 2v10q0 2-2 2H5q-2 0-2-2V7q0-2 2-2Z M10 9l5 3-5 3Z"),
    Music("M9 17V6l11-2v11 M9 17a3 3 0 1 1-6 0a3 3 0 1 1 6 0 M20 15a3 3 0 1 1-6 0a3 3 0 1 1 6 0"),
    Quality("M5 4h14q2 0 2 2v9q0 2-2 2H5q-2 0-2-2V6q0-2 2-2Z M8 21h8 M12 17v4"),
    Range("M5 5v14 M19 5v14 M2 12h3 M10 12h4 M19 12h3 M8 9v6 M16 9v6"),
    Rate("M4 7l8-4 8 4-8 4Z M4 12l8 4 8-4 M4 17l8 4 8-4"),
    Down("M6 9l6 6 6-6"),
    Right("M9 6l6 6-6 6"),
    Download("M12 3v12 M7 10l5 5 5-5 M4 15v3q0 2 2 2h12q2 0 2-2v-3"),
    More("M5 12h.6 M11.7 12h.6 M18.4 12h.6"),
    Folder("M3 7q0-2 2-2h5l2 2h7q2 0 2 2v8q0 2-2 2H5q-2 0-2-2Z M4 11h16");

    val vector: ImageVector by lazy {
        ImageVector.Builder(name,24.dp,24.dp,24f,24f)
            .addPath(pathData=PathParser().parsePathString(path).toNodes(),stroke=SolidColor(Color.Black),
                strokeLineWidth=if(this == More) 3f else 1.8f,strokeLineCap=StrokeCap.Round,strokeLineJoin=StrokeJoin.Round)
            .build()
    }
}

@Composable
internal fun Mark(icon: DownloadIcon, size: Int = 20, tint: Color = LocalContentColor.current) {
    Icon(icon.vector,contentDescription=null,modifier=Modifier.size(size.dp),tint=tint)
}

@Composable
internal fun accentInk(): Color {
    val colors=MaterialTheme.colorScheme
    return if(colors.surface.luminance() < .5f) lerp(colors.primary,Color.White,.57f) else colors.primary
}

@Composable
internal fun ChoiceStrip(labels: List<String>, selected: Int, enabled: Boolean = true,
    icons: List<DownloadIcon> = emptyList(), onPick: (Int)->Unit) {
    val colors=MaterialTheme.colorScheme
    val position=selectionPosition(selected,labels.size)
    val settled=position.atTarget(selected)
    Row(Modifier.fillMaxWidth().selectableGroup().background(colors.onSurface.copy(alpha=.075f),
        RoundedCornerShape(16.dp)).padding(4.dp)
        .selectionTrack(position,labels.size,settled,12.dp,colors.primary,colors.onPrimary)) {
        labels.forEachIndexed { index, label ->
            val active=index == selected
            val shape=RoundedCornerShape(12.dp)
            Row(Modifier.weight(1f).clip(shape)
                .selectable(active,enabled,Role.RadioButton) { onPick(index) }
                .heightIn(min=42.dp).padding(vertical=6.dp),
                horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically) {
                val ink=if(active && settled) colors.onPrimary else colors.onSurfaceVariant
                icons.getOrNull(index)?.let { Mark(it,18,ink); Spacer(Modifier.width(6.dp)) }
                Text(label,color=ink,fontWeight=if(active) FontWeight.Bold else FontWeight.Medium,
                    fontSize=14.sp,lineHeight=18.sp)
            }
        }
    }
}
