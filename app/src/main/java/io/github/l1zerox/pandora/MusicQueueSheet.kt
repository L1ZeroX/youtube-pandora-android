package io.github.l1zerox.pandora

import android.content.res.Configuration
import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player

private data class QueueDraft(val snapshot: MusicQueueSnapshot, val order: List<String>)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MusicQueueSheet(player: Player?, transport: MusicPlayback, palette: MusicPalette,
    artwork: Bitmap?, onShuffle: ((String,MusicShuffleScope)->Unit)?, shuffleBusy: Boolean, onDismiss: ()->Unit) {
    var snapshot by remember(player) { mutableStateOf(musicQueueSnapshot(player)) }
    var draft by remember { mutableStateOf<QueueDraft?>(null) }
    var notice by remember { mutableStateOf("") }
    var shuffleUri by rememberSaveable { mutableStateOf<String?>(null) }
    var timer by rememberSaveable { mutableStateOf(false) }
    val timerStatus by PlaybackBetaRuntime.timer.collectAsStateWithLifecycle()
    val state=transport.state
    val shown=snapshot
    val current=shown.currentEntry
    val canReorder=remember(shown) { shown.canEdit }
    val indexByKey=remember(shown) {
        shown.upcoming.associateBy { if(canReorder) shown.entries[it].uri else "slot:$it" }
    }
    val originalOrder=remember(indexByKey) { indexByKey.keys.toList() }
    val order=draft?.takeIf { it.snapshot == shown }?.order ?: originalOrder
    fun applyOrder(expected: MusicQueueSnapshot, changed: List<String>) {
        val applied=player != null && applyMusicQueueOrder(player,expected,changed)
        snapshot=musicQueueSnapshot(player)
        notice=when {
            !applied -> "再生リストが変わりました。もう一度お試しください。"
            expected.shuffled -> "シャッフルをオフにしました。"
            else -> ""
        }
    }
    val moveItem: (String,String)->Unit = { from,to ->
        val preview=draft
        if(preview != null) {
            if(preview.snapshot == shown) draft=preview.copy(order=moveAlbumTrack(preview.order,from,to))
        } else if(canReorder) {
            val changed=moveAlbumTrack(originalOrder,from,to)
            if(changed != originalOrder) applyOrder(shown,changed)
        }
    }
    val reorder=rememberTrackReorderState(remember(indexByKey) { indexByKey.keys.toSet() },revision=shown,onMove=moveItem)
    val horizontal=LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val sheet=rememberModalBottomSheetState(skipPartiallyExpanded=true)
    DisposableEffect(player) {
        val listener=object: Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                if(events.containsAny(Player.EVENT_TIMELINE_CHANGED,Player.EVENT_MEDIA_ITEM_TRANSITION,
                        Player.EVENT_MEDIA_METADATA_CHANGED,Player.EVENT_SHUFFLE_MODE_ENABLED_CHANGED,
                        Player.EVENT_REPEAT_MODE_CHANGED,Player.EVENT_AVAILABLE_COMMANDS_CHANGED)) {
                    snapshot=musicQueueSnapshot(player)
                }
            }
        }
        player?.addListener(listener)
        snapshot=musicQueueSnapshot(player)
        onDispose { player?.removeListener(listener) }
    }
    LaunchedEffect(snapshot) {
        if(draft?.let { it.snapshot != snapshot } == true) {
            draft=null
            notice="再生リストが変わりました。もう一度お試しください。"
        }
    }
    ModalBottomSheet(onDismissRequest=onDismiss,sheetState=sheet,
        containerColor=MaterialTheme.colorScheme.surfaceContainerHigh,shape=RoundedCornerShape(topStart=24.dp,topEnd=24.dp)) {
        Column(Modifier.fillMaxWidth().fillMaxHeight(if(horizontal) .92f else .72f).padding(horizontal=16.dp)) {
            Column(Modifier.fillMaxWidth().padding(bottom=4.dp)) {
                Text("次に再生",style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                if(current != null) {
                    Text(current.album.ifBlank { "ライブラリー" },style=MaterialTheme.typography.bodySmall,
                        color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
                }
            }
            if(notice.isNotEmpty()) Text(notice,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            LazyColumn(Modifier.weight(1f).fillMaxWidth().testTag("music-queue-list"),
                state=reorder.list,contentPadding=PaddingValues(top=4.dp,bottom=6.dp)) {
                item {
                    if(current == null) Text("再生中の曲はありません。",Modifier.padding(vertical=16.dp))
                    else CurrentQueueTrack(current,state,artwork,palette,transport::toggle)
                }
                if(current != null) item {
                    HorizontalDivider()
                    Text(if(shown.repeatMode == Player.REPEAT_MODE_ONE) "1曲リピート中 · その後の曲" else "このあと再生",
                        Modifier.padding(top=12.dp,bottom=4.dp),style=MaterialTheme.typography.labelMedium,
                        color=MaterialTheme.colorScheme.onSurfaceVariant)
                    if(shown.upcoming.isEmpty()) Text("次に再生する曲はありません。",Modifier.padding(vertical=12.dp),
                        style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
                itemsIndexed(order,key={ _,key -> key }) { position,key ->
                    val index=indexByKey.getValue(key)
                    val entry=shown.entries[index]
                    val image by rememberLibraryArtwork(entry)
                    val active=reorder.dragging == key
                    Surface(Modifier.fillMaxWidth().trackReorderMotion(this,reorder,key),
                        shape=RoundedCornerShape(10.dp),color=if(active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                        shadowElevation=if(active) 6.dp else 0.dp) {
                        Row(Modifier.heightIn(min=58.dp),verticalAlignment=Alignment.CenterVertically) {
                            Row(Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                                .clickable(enabled=state.canSelect && draft == null) { transport.select(entry.uri,index) }
                                .padding(vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
                                QueueTrackArtwork(image,palette)
                                QueueTrackText(entry,Modifier.weight(1f).padding(start=12.dp))
                            }
                            if(canReorder) Box(Modifier.size(48.dp)
                                .trackReorderHandle(reorder,key,entry.title,order,position,longPress=false,onMove=moveItem,
                                    onStart={
                                        notice=""
                                        draft=QueueDraft(shown,originalOrder)
                                    },onDrop={
                                        val preview=draft
                                        draft=null
                                        if(preview != null && preview.order != originalOrder) applyOrder(preview.snapshot,preview.order)
                                    },onCancel={ draft=null }),
                                contentAlignment=Alignment.Center) {
                                Icon(painterResource(R.drawable.ic_queue_grip),null,Modifier.size(22.dp),
                                    tint=MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top=6.dp,bottom=8.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                QueueAction("シャッフル",R.drawable.ic_queue_shuffle,state.shuffle && !shuffleBusy,state.canShuffle && !shuffleBusy,
                    if(shuffleBusy) "変更中" else if(state.shuffle) "オン" else "オフ",palette,Modifier.weight(1f)) {
                    if(onShuffle == null) transport.shuffle() else current?.let { shuffleUri=it.uri }
                }
                val repeat=when(state.repeat) {
                    Player.REPEAT_MODE_ONE -> "1曲"
                    Player.REPEAT_MODE_ALL -> "全曲"
                    else -> "オフ"
                }
                QueueAction(if(state.repeat == Player.REPEAT_MODE_ONE) "1曲リピート" else "リピート",
                    R.drawable.ic_queue_repeat,state.repeat != Player.REPEAT_MODE_OFF,state.canRepeat,repeat,palette,
                    Modifier.weight(1f),transport::repeat)
                QueueAction("タイマー",R.drawable.ic_queue_timer,timerStatus.active,true,timerStatus.label,palette,Modifier.weight(1f)) {
                    timer=true
                }
            }
        }
    }
    shuffleUri?.let { expected ->
        MusicShuffleDialog(onChoose={ option -> shuffleUri=null; onShuffle?.invoke(expected,option) },onDismiss={shuffleUri=null})
    }
    if(timer) SleepTimerDialog { timer=false }
}

@Composable
private fun CurrentQueueTrack(entry: LibraryEntry, state: MusicPlaybackState, artwork: Bitmap?, palette: MusicPalette, onToggle: ()->Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical=8.dp),horizontalArrangement=Arrangement.spacedBy(12.dp),
        verticalAlignment=Alignment.CenterVertically) {
        QueueTrackArtwork(artwork.takeIf { state.uri == entry.uri },palette)
        QueueTrackText(entry,Modifier.weight(1f),palette.accent)
        FilledIconButton(onClick=onToggle,enabled=state.canPlay,shape=CircleShape,
            colors=IconButtonDefaults.filledIconButtonColors(containerColor=palette.accent,contentColor=palette.onAccent)) {
            Icon(painterResource(if(state.playing) R.drawable.ic_panel_pause else R.drawable.ic_panel_play),
                if(state.playing) "一時停止" else "再生")
        }
    }
}

@Composable
private fun QueueTrackArtwork(image: Bitmap?, palette: MusicPalette) {
    Box(Modifier.size(46.dp).clip(RoundedCornerShape(6.dp)).background(palette.bottom),contentAlignment=Alignment.Center) {
        if(image != null) Image(image.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
        else Text("♪",color=palette.accent,style=MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun QueueTrackText(entry: LibraryEntry, modifier: Modifier, titleColor: Color = MaterialTheme.colorScheme.onSurface) {
    Column(modifier) {
        Text(entry.title,color=titleColor,maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.titleSmall)
        if(entry.artist.isNotBlank()) Text(entry.artist,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,
            overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun QueueAction(label: String, @DrawableRes icon: Int, active: Boolean, enabled: Boolean, status: String,
    palette: MusicPalette, modifier: Modifier, onClick: ()->Unit) {
    FilledTonalButton(onClick=onClick,enabled=enabled,modifier=modifier.semantics { stateDescription=status },
        shape=RoundedCornerShape(12.dp),contentPadding=PaddingValues(horizontal=4.dp,vertical=8.dp),
        colors=ButtonDefaults.filledTonalButtonColors(
            containerColor=if(active) palette.accent else MaterialTheme.colorScheme.secondaryContainer,
            contentColor=if(active) palette.onAccent else MaterialTheme.colorScheme.onSecondaryContainer)) {
        Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(2.dp)) {
            Icon(painterResource(icon),null,Modifier.size(22.dp))
            Text(label,maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.labelSmall)
        }
    }
}
