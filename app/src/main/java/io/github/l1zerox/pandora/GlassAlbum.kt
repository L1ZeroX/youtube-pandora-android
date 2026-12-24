package io.github.l1zerox.pandora

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun GlassAlbum(style:GlassStyle,album:MusicAlbum,bitmap:Bitmap?,palette:LibraryPalette,
    backdrop:LibraryBackdrop,details:Boolean,onPlay:()->Unit,onOpen:()->Unit) {
    val compact=details || style==GlassStyle.SMOKE
    val pearl=style==GlassStyle.PEARL
    val grid=style==GlassStyle.PRISM
    val color=MaterialTheme.colorScheme.onSurface
    val radius=if(compact) 14 else style.radius
    val play:@Composable ()->Unit={
        IconButton(onClick=onPlay,enabled=album.tracks.isNotEmpty(),
            modifier=Modifier.semantics { contentDescription="${album.name}を再生" }) {
            val ink=if(grid) Color.White else color
            Box(Modifier.size(36.dp).background(if(grid) Color.Black.copy(alpha=.64f) else ink.copy(alpha=.12f),CircleShape),
                contentAlignment=Alignment.Center) { LibraryPlayGlyph(false,ink,false) }
        }
    }
    val cover:@Composable (Modifier)->Unit={ size ->
        Box(size.clip(if(pearl) CircleShape else RoundedCornerShape(if(compact) 8.dp else 13.dp))
            .background(palette.surface),contentAlignment=Alignment.Center) {
            if(bitmap!=null) Image(bitmap.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
            else Mark(DownloadIcon.Music,26,palette.content)
        }
    }
    val caption:@Composable (Modifier)->Unit={ modifier ->
        Column(modifier,verticalArrangement=Arrangement.spacedBy(3.dp)) {
            Text(album.name,maxLines=if(compact || grid) 1 else 2,overflow=TextOverflow.Ellipsis,
                fontSize=if(grid) 14.sp else 16.sp,lineHeight=21.sp,fontWeight=FontWeight.Bold)
            Text(listOf(album.artist.takeUnless { compact || grid }.orEmpty(),"${album.tracks.size}曲")
                .filter(String::isNotBlank).joinToString(" · "),maxLines=1,overflow=TextOverflow.Ellipsis,
                fontSize=12.sp,lineHeight=17.sp,color=color.copy(alpha=.88f))
        }
    }
    Surface(onClick=onOpen,modifier=Modifier.fillMaxWidth().glassPane(radius,palette.surface,backdrop.transparency),
        shape=RoundedCornerShape(radius.dp),color=Color.Transparent,contentColor=color) {
        if(grid) Column(Modifier.padding(8.dp)) {
            Box {
                cover(Modifier.fillMaxWidth().aspectRatio(1f))
                Box(Modifier.align(Alignment.BottomEnd)) { play() }
            }
            caption(Modifier.padding(start=4.dp,end=4.dp,top=8.dp,bottom=3.dp))
        } else Row(Modifier.padding(if(compact) 8.dp else 12.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            cover(Modifier.size(if(compact) 48.dp else if(pearl) 76.dp else 66.dp))
            caption(Modifier.weight(1f))
            play()
        }
    }
}
