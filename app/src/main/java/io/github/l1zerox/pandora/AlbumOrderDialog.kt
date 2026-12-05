package io.github.l1zerox.pandora

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import kotlinx.coroutines.isActive
import kotlin.math.abs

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
internal fun AlbumTrackReorderList(tracks: List<LibraryEntry>, album: String?, modifier: Modifier = Modifier,
    onMove: (String,String)->Unit) {
    val list=rememberLazyListState()
    val haptic=LocalHapticFeedback.current
    val edge=with(LocalDensity.current) { 56.dp.toPx() }
    val step=with(LocalDensity.current) { 14.dp.toPx() }
    val move by rememberUpdatedState(onMove)
    var dragging by remember { mutableStateOf<String?>(null) }
    var top by remember { mutableFloatStateOf(0f) }
    var grip by remember { mutableFloatStateOf(0f) }
    var rowHeight by remember { mutableIntStateOf(0) }
    var expectedIndex by remember { mutableIntStateOf(-1) }
    fun moveOver() {
        val uri=dragging ?: return
        val visible=list.layoutInfo.visibleItemsInfo
        // Wait for the preceding reorder to reach layout before considering another crossing.
        if(visible.firstOrNull { it.key == uri }?.index != expectedIndex) return
        val target=albumDragTarget(uri,top,rowHeight,visible.map { AlbumDragSlot(it.key as String,it.index,it.offset,it.size) }) ?: return
        val first=list.firstVisibleItemIndex; val offset=list.firstVisibleItemScrollOffset
        expectedIndex=target.index
        move(uri,target.uri)
        list.requestScrollToItem(first,offset)
    }
    LaunchedEffect(tracks.map { it.uri }) {
        if(dragging != null && tracks.none { it.uri == dragging }) dragging=null
    }
    LaunchedEffect(dragging) {
        if(dragging == null) return@LaunchedEffect
        while(isActive) {
            withFrameNanos { }
            val info=list.layoutInfo
            val amount=albumDragEdgeScroll(top+grip,info.viewportStartOffset,info.viewportEndOffset,edge,step)
            if(amount != 0f) { list.scrollBy(amount); moveOver() }
        }
    }
    LazyColumn(modifier.fillMaxWidth().testTag("album-order-list"),state=list,
        verticalArrangement=Arrangement.spacedBy(6.dp),contentPadding=PaddingValues(vertical=8.dp)) {
        itemsIndexed(tracks,key={_,entry -> entry.uri}) { index,entry ->
            val active=dragging == entry.uri
            val offset=if(active) top-(list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == entry.uri }?.offset ?: top.toInt()) else 0f
            val animated by animateFloatAsState(offset,animationSpec=if(active) snap() else tween(160),label="album-row-drop")
            val image by rememberLibraryArtwork(entry,album)
            Surface(modifier=Modifier.fillMaxWidth().height(76.dp)
                .animateItem(fadeInSpec=null,fadeOutSpec=null,placementSpec=if(active) null else tween(180))
                .zIndex(if(active || abs(animated) > .5f) 1f else 0f)
                .graphicsLayer { translationY=animated }.testTag("album-order-row:${entry.uri}"),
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
                        .semantics {
                            contentDescription="${entry.title}の曲順を変更"
                            stateDescription="${index+1} / ${tracks.size}"
                            customActions=listOfNotNull(
                                tracks.getOrNull(index-1)?.let { previous -> CustomAccessibilityAction("上へ移動") { move(entry.uri,previous.uri); true } },
                                tracks.getOrNull(index+1)?.let { next -> CustomAccessibilityAction("下へ移動") { move(entry.uri,next.uri); true } })
                        }
                        .pointerInput(entry.uri) {
                            detectDragGesturesAfterLongPress(onDragStart={point ->
                                if(dragging == null) list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == entry.uri }?.let { item ->
                                    dragging=entry.uri; top=item.offset.toFloat(); grip=point.y; rowHeight=item.size; expectedIndex=item.index
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                }
                            },onDragEnd={if(dragging == entry.uri) dragging=null},onDragCancel={if(dragging == entry.uri) dragging=null}) { change,amount ->
                                if(dragging == entry.uri) { change.consume(); top+=amount.y; moveOver() }
                            }
                        },contentAlignment=Alignment.Center) { Text("≡",fontSize=28.sp) }
                }
            }
        }
    }
}
