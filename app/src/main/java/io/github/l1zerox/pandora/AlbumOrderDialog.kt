package io.github.l1zerox.pandora

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

@Composable
internal fun AlbumOrderDialog(album: MusicAlbum, onSave: (List<String>?)->Unit, onDismiss: ()->Unit) {
    var order by rememberSaveable(album.id) { mutableStateOf<List<String>>(album.tracks.map { it.uri }) }
    var reset by rememberSaveable(album.id) { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val tracks=orderedAlbumTracks(album.tracks,order)
    Dialog(onDismissRequest=onDismiss,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxWidth(.94f).fillMaxHeight(.88f),shape=RoundedCornerShape(24.dp),tonalElevation=6.dp) {
            Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text("アルバムの曲順",style=MaterialTheme.typography.titleLarge)
                Text(album.name,maxLines=1,overflow=TextOverflow.Ellipsis)
                Text("右の≡を長押しして上下に移動。端まで動かすとスクロールします。",fontSize=12.sp)
                AlbumTrackReorderList(tracks,album.id,Modifier.weight(1f),onMove={source,target ->
                    order=moveAlbumTrack(tracks.map { it.uri },source,target); reset=false
                })
                if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error,fontSize=12.sp)
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                    TextButton(onClick={order=albumTracks(album.tracks).map { it.uri }; reset=true}) { Text("元の曲順") }
                    Row {
                        TextButton(onClick=onDismiss) { Text("キャンセル") }
                        TextButton(enabled=tracks.isNotEmpty(),onClick={
                            runCatching { onSave(if(reset) null else tracks.map { it.uri }) }
                                .onFailure { error=it.message ?: "曲順を保存できませんでした。" }
                        }) { Text("保存") }
                    }
                }
            }
        }
    }
}

/** Only the handle owns the long-press gesture. Reordering stays local until the user saves. */
@Composable
internal fun AlbumTrackReorderList(tracks: List<LibraryEntry>, album: String, modifier: Modifier = Modifier,
    onMove: (String,String)->Unit) {
    val order=remember(tracks) { tracks.map { it.uri } }
    val reorder=rememberTrackReorderState(remember(order) { order.toSet() },onMove=onMove)
    LazyColumn(modifier.fillMaxWidth().testTag("album-order-list"),state=reorder.list,
        verticalArrangement=Arrangement.spacedBy(6.dp),contentPadding=PaddingValues(vertical=8.dp)) {
        itemsIndexed(tracks,key={_,entry -> entry.uri}) { index,entry ->
            val active=reorder.dragging == entry.uri
            val image by rememberLibraryArtwork(entry,album)
            Surface(modifier=Modifier.fillMaxWidth().height(76.dp)
                .trackReorderMotion(this,reorder,entry.uri).testTag("album-order-row:${entry.uri}"),
                shape=RoundedCornerShape(12.dp),tonalElevation=if(active) 12.dp else 2.dp,
                shadowElevation=if(active) 8.dp else 0.dp,
                border=if(active) BorderStroke(2.dp,MaterialTheme.colorScheme.primary) else null) {
                Row(Modifier.padding(horizontal=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text("${index+1}",Modifier.width(24.dp),fontSize=12.sp)
                    Box(Modifier.size(44.dp),contentAlignment=Alignment.Center) {
                        image?.let { Image(it.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop) }
                            ?: Text("♪",style=MaterialTheme.typography.headlineSmall)
                    }
                    Column(Modifier.weight(1f)) {
                        Text(entry.title,maxLines=2,overflow=TextOverflow.Ellipsis,fontSize=14.sp)
                        if(entry.artist.isNotBlank()) Text(entry.artist,maxLines=1,overflow=TextOverflow.Ellipsis,fontSize=11.sp)
                    }
                    Box(Modifier.width(48.dp).fillMaxHeight().testTag("album-order-handle:${entry.uri}")
                        .trackReorderHandle(reorder,entry.uri,entry.title,order,index,longPress=true,onMove=onMove),
                        contentAlignment=Alignment.Center) { Text("≡",fontSize=28.sp) }
                }
            }
        }
    }
}
