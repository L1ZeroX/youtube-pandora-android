package io.github.l1zerox.pandora

import android.graphics.Bitmap
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.R as MediaUiR
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withContext

internal data class MusicPalette(val top: Color, val bottom: Color, val accent: Color, val onAccent: Color, val secondary: Color)
internal const val MUSIC_ARTWORK_DIM=.66f
internal fun musicPalette(source: Color?, artworkBackground: Boolean = false): MusicPalette {
    val original=(source ?: Color(0xFF4388FF)).copy(alpha=1f)
    val top=(0..20).asSequence().map { lerp(original,Color.Black,.45f+it*.0275f) }
        .first { libraryContrast(Color.White,it) >= 4.5f }
    val bottom=lerp(top,Color.Black,.88f)
    // The brightest possible artwork pixel after dimming bounds every backdrop color.
    val backgrounds=listOfNotNull(top,bottom,
        if(artworkBackground) Color.Black.copy(alpha=MUSIC_ARTWORK_DIM).compositeOver(Color.White) else null)
    val accent=(0..20).asSequence().map { lerp(original,Color.White,it/20f) }
        .first { color -> backgrounds.all { libraryContrast(color,it) >= 3f } }
    return MusicPalette(top,bottom,accent,libraryTextColor(accent),
        if(backgrounds.all { libraryContrast(Color.LightGray,it) >= 4.5f }) Color.LightGray else Color.White)
}

@Composable
internal fun MusicPlayerScreen(player: Player?, title: String, artwork: Bitmap?, source: Color?, error: String,
    onBack: ()->Unit, onStop: ()->Unit, onShuffle: ((String,MusicShuffleScope)->Unit)? = null, shuffleBusy: Boolean = false) {
    val transport=rememberMusicPlayback(player)
    val advancing by remember(transport) { derivedStateOf { transport.state.advancing } }
    val store=Store.state.collectAsStateWithLifecycle()
    val preferences by remember(store) { derivedStateOf { store.value.preferences } }
    val motion=uiMotionEnabled(preferences.uiMotion)
    val glow=motion && preferences.artworkGlow && artwork != null
    val palette=remember(source,artwork != null) { musicPalette(source,artworkBackground=artwork != null) }
    val backdropBounds=remember { mutableStateOf(Rect.Zero) }
    val labelArtwork by key(artwork) {
        produceState<Bitmap?>(null) {
            if(artwork != null) value=withContext(Dispatchers.Default) { blurThumbnail(artwork,maxEdge=72,passes=18) }
        }
    }
    val labelImage=remember(labelArtwork) { labelArtwork?.asImageBitmap() }
    var menu by remember { mutableStateOf(false) }
    var queue by rememberSaveable { mutableStateOf(false) }
    var timer by rememberSaveable { mutableStateOf(false) }
    var buttonEffects by rememberSaveable { mutableStateOf(false) }
    var addUri by rememberSaveable { mutableStateOf("") }
    var addTitle by rememberSaveable { mutableStateOf("") }
    val catalogRevision by LibraryRepository.revision.collectAsStateWithLifecycle()
    var playlistEntries by remember(catalogRevision) { mutableStateOf<List<LibraryEntry>?>(null) }
    val addCurrent = { addUri=transport.state.uri; addTitle=title }
    Box(Modifier.fillMaxSize().onGloballyPositioned {
        backdropBounds.value=Rect(it.positionInWindow(),it.size.toSize())
    }.background(Brush.verticalGradient(listOf(palette.top,lerp(palette.top,palette.bottom,.55f),palette.bottom)))) {
        if(artwork != null) key(artwork) { MusicArtworkBackdrop(artwork) }
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val wide=maxWidth > maxHeight
            val artSize=if(wide) minOf((maxHeight-144.dp).coerceAtLeast(96.dp),maxWidth*.42f)
                else minOf((maxWidth-48.dp).coerceAtLeast(160.dp),(maxHeight-350.dp).coerceAtLeast(180.dp),480.dp)
            Column(Modifier.fillMaxWidth().then(if(wide) Modifier.fillMaxHeight() else Modifier.verticalScroll(rememberScrollState()).heightIn(min=maxHeight))
                .padding(horizontal=24.dp,vertical=8.dp),
                horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.SpaceBetween) {
                Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically) {
                    IconButton(onClick=onBack,modifier=Modifier.semantics { contentDescription="ライブラリーに戻る" }) {
                        Text("⌄",fontSize=32.sp,color=Color.White)
                    }
                    Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally) {
                        Text("ライブラリーから再生中",fontSize=11.sp,color=palette.secondary)
                        Text("音楽",fontWeight=FontWeight.SemiBold,color=Color.White)
                    }
                    Box {
                        IconButton(onClick={menu=true},modifier=Modifier.semantics { contentDescription="再生メニュー" }) {
                            Text("⋮",fontSize=26.sp,color=Color.White)
                        }
                        DropdownMenu(expanded=menu,onDismissRequest={menu=false}) {
                            DropdownMenuItem(text={Text("再生リスト")},onClick={menu=false; queue=true})
                            DropdownMenuItem(text={Text("スリープタイマー")},onClick={menu=false; timer=true})
                            if(BuildConfig.BETA) DropdownMenuItem(
                                text={Column {
                                    Text("ジャケットの光")
                                    if(!motion) Text("アニメーションがオフです",style=MaterialTheme.typography.bodySmall)
                                }},
                                modifier=Modifier.semantics { toggleableState=ToggleableState(preferences.artworkGlow) },
                                trailingIcon={Switch(checked=preferences.artworkGlow,enabled=motion,onCheckedChange=null)},
                                enabled=motion,
                                onClick={Store.setArtworkGlow(!preferences.artworkGlow); menu=false})
                            DropdownMenuItem(text={Text("ボタンのエフェクト（実験）")},onClick={menu=false; buttonEffects=true})
                            DropdownMenuItem(text={Text("停止")},enabled=player != null,onClick={menu=false; onStop()})
                        }
                    }
                }
                if(wide) Row(Modifier.weight(1f).fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(24.dp)) {
                    // Keep both sides of the halo inside the vertical scroll clip.
                    Column(Modifier.width(artSize).verticalScroll(rememberScrollState())
                        .padding(vertical=if(glow) 16.dp else 0.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                        MusicArtwork(artwork,palette,Modifier.size(artSize),glow,advancing)
                        MusicAudioDetails(transport.state.uri,labelImage,backdropBounds,Modifier.padding(top=12.dp,bottom=8.dp))
                    }
                    Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                        MusicControls(title,error,transport,palette,onShuffle,shuffleBusy,addCurrent)
                        TextButton(onClick={queue=true},modifier=Modifier.align(Alignment.End)) { Text("再生リスト",color=palette.secondary) }
                    }
                } else {
                    Column(Modifier.padding(vertical=20.dp),horizontalAlignment=Alignment.CenterHorizontally,
                        verticalArrangement=Arrangement.spacedBy(12.dp)) {
                        MusicArtwork(artwork,palette,Modifier.size(artSize),glow,advancing)
                        MusicAudioDetails(transport.state.uri,labelImage,backdropBounds)
                    }
                    Column(Modifier.fillMaxWidth()) {
                        MusicControls(title,error,transport,palette,onShuffle,shuffleBusy,addCurrent)
                        Row(Modifier.fillMaxWidth().padding(top=12.dp),horizontalArrangement=Arrangement.End) {
                            TextButton(onClick={queue=true}) { Text("再生リスト",color=palette.secondary) }
                        }
                    }
                }
            }
        }
    }
    if(timer) SleepTimerDialog { timer=false }
    if(buttonEffects) {
        MusicButtonEffectsDialog(MusicButtonEffect.fromId(preferences.musicButtonEffect),palette.accent,
            onSelect={Store.musicButtonEffect(it); buttonEffects=false},onDismiss={buttonEffects=false})
    }
    if(queue) MusicQueueSheet(player,transport,palette,artwork,onShuffle,shuffleBusy) { queue=false }
    if(addUri.isNotBlank()) {
        val context=LocalContext.current
        val collections by LibraryExtras.state.collectAsStateWithLifecycle()
        val hasCovers=remember(collections.playlists) { collections.playlists.any { it.uris.isNotEmpty() } }
        LaunchedEffect(catalogRevision,hasCovers) {
            if(hasCovers && playlistEntries == null) try { playlistEntries=LibraryRepository.load(context) }
            catch(e: CancellationException) { throw e }
            catch(e: Exception) { AppLog.error("プレイリストの表紙",e) }
        }
        PlaylistSheet(playlistEntries.orEmpty(),onDismiss={addUri=""},uris=listOf(addUri),songTitle=addTitle,onAdded={
            addUri=""
            android.widget.Toast.makeText(context,"プレイリストに追加しました",android.widget.Toast.LENGTH_SHORT).show()
        })
    }
}

@Composable
private fun MusicArtworkBackdrop(artwork: Bitmap) {
    val blurred by produceState<Bitmap?>(null,artwork) {
        value=withContext(Dispatchers.Default) { blurThumbnail(artwork,maxEdge=96,passes=12) }
    }
    blurred?.let { image ->
        Image(image.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(
            Color.Black.copy(alpha=MUSIC_ARTWORK_DIM),Color.Black.copy(alpha=.72f),Color.Black.copy(alpha=.84f)))))
    }
}

@Composable
private fun MusicArtwork(artwork: Bitmap?, palette: MusicPalette, modifier: Modifier, glow: Boolean, advancing: Boolean) {
    val frame=if(glow) modifier.artworkGlow(palette.accent,advancing) else modifier
    Box(frame.clip(RoundedCornerShape(10.dp)).background(palette.bottom),contentAlignment=Alignment.Center) {
        if(artwork != null) Image(artwork.asImageBitmap(),"アルバムアート",Modifier.fillMaxSize(),contentScale=ContentScale.Fit)
        else Text("♪",fontSize=80.sp,color=palette.accent)
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MusicControls(title: String, error: String, transport: MusicPlayback, palette: MusicPalette,
    onShuffle: ((String,MusicShuffleScope)->Unit)?, shuffleBusy: Boolean, onAddSong: () -> Unit) {
    val state=transport.state
    val preferences by Store.state.collectAsStateWithLifecycle()
    val buttonEffect=MusicButtonEffect.fromId(preferences.preferences.musicButtonEffect)
    val buttonMotion=rememberButtonMotion(buttonEffect,state.advancing,state.uri)
    val buttonColors=remember(palette.accent) { buttonGradient(palette.accent) }
    var drag by remember(state.uri) { mutableStateOf<Float?>(null) }
    var shuffleUri by rememberSaveable { mutableStateOf<String?>(null) }
    shuffleUri?.let { expected -> MusicShuffleDialog(onChoose={option -> shuffleUri=null; onShuffle?.invoke(expected,option)},onDismiss={shuffleUri=null}) }
    val fraction=drag ?: playbackFraction(state.position,state.duration)
    LaunchedEffect(state.seekable) { if(!state.seekable) drag=null }
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title,fontSize=22.sp,fontWeight=FontWeight.Bold,color=Color.White,maxLines=2,overflow=TextOverflow.Ellipsis)
                Text(state.artist.ifBlank { "音楽 · ライブラリー" },fontSize=14.sp,color=palette.secondary,maxLines=1,overflow=TextOverflow.Ellipsis)
            }
            if(state.uri.isNotBlank()) AddSongButton(title,Color.White,onAddSong)
        }
        if(error.isNotBlank()) Text(error,color=Color.White,fontSize=13.sp,modifier=Modifier.padding(top=8.dp))
        PlaybackPositionSlider(mediaKey=state.uri,value=fraction,onValueChange={drag=it},
            onValueChangeFinished={drag?.let { transport.seek(state.uri,it) }; drag=null},enabled=state.seekable,
            color=palette.accent,description="音楽の再生位置",modifier=Modifier.fillMaxWidth().padding(top=12.dp),
            waveform=preferences.preferences.libraryPlayerWave,playing=state.advancing && drag == null,
            effect=PlaybackEffect.fromId(preferences.preferences.libraryPlayerEffect))
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            Text(durationText((if(drag != null) playbackPositionMs(state.duration,fraction) else state.position)/1000.0),fontSize=12.sp,color=palette.secondary)
            Text(if(state.duration > 0) durationText(state.duration/1000.0) else "--:--",fontSize=12.sp,color=palette.secondary)
        }
        Row(Modifier.fillMaxWidth().padding(top=16.dp),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
            MusicIconButton(MediaUiR.drawable.exo_icon_shuffle_on,"シャッフル",state.canShuffle && !shuffleBusy,
                if(state.shuffle) palette.accent else palette.secondary,
                { if(onShuffle == null) transport.shuffle() else shuffleUri=state.uri },
                if(shuffleBusy) "変更中" else if(state.shuffle) MusicShuffleScope.entries.firstOrNull { it.name == state.shuffleScope }?.label ?: "オン" else "オフ")
            MusicTransportButton(MediaUiR.drawable.exo_icon_previous,"前の曲",state.canPrevious,transport::previous,
                palette,buttonEffect,buttonColors,buttonMotion)
            MusicTransportButton(if(state.playing) MediaUiR.drawable.exo_icon_pause else MediaUiR.drawable.exo_icon_play,
                if(state.playing) "一時停止" else "再生",state.canPlay,transport::toggle,
                palette,buttonEffect,buttonColors,buttonMotion,primary=true)
            MusicTransportButton(MediaUiR.drawable.exo_icon_next,"次の曲",state.canNext,transport::next,
                palette,buttonEffect,buttonColors,buttonMotion)
            MusicIconButton(if(state.repeat == Player.REPEAT_MODE_ONE) MediaUiR.drawable.exo_icon_repeat_one else MediaUiR.drawable.exo_icon_repeat_all,
                "リピート",state.canRepeat,if(state.repeat != Player.REPEAT_MODE_OFF) palette.accent else palette.secondary,transport::repeat,
                when(state.repeat) { Player.REPEAT_MODE_ALL -> "全曲"; Player.REPEAT_MODE_ONE -> "1曲"; else -> "オフ" })
        }
    }
}

@Composable
internal fun MusicTransportButton(@DrawableRes icon: Int, label: String, enabled: Boolean, onClick: ()->Unit,
    palette: MusicPalette, effect: MusicButtonEffect, colors: ButtonGradient, motion: State<Float>, primary: Boolean = false) {
    val iconSize=if(primary) 38.dp else 28.dp
    if(!primary && (effect == MusicButtonEffect.OFF || !enabled)) {
        MusicIconButton(icon,label,enabled,palette.accent,onClick)
        return
    }
    val gradient=enabled && effect != MusicButtonEffect.OFF
    FilledIconButton(onClick=onClick,enabled=enabled,shape=CircleShape,modifier=Modifier.size(if(primary) 68.dp else 48.dp),
        colors=IconButtonDefaults.filledIconButtonColors(containerColor=if(primary) palette.accent else Color.Transparent,
            contentColor=if(gradient) Color.Black else palette.onAccent)) {
        Box(Modifier.size(if(primary) 68.dp else 38.dp)
            .then(if(gradient) Modifier.musicButtonFace(effect,colors) { motion.value } else Modifier),
            contentAlignment=Alignment.Center) { Icon(painterResource(icon),label,Modifier.size(iconSize)) }
    }
}

@Composable
private fun MusicIconButton(@DrawableRes icon: Int, label: String, enabled: Boolean, color: Color, onClick: ()->Unit, state: String? = null) {
    IconButton(onClick=onClick,enabled=enabled,modifier=Modifier.size(48.dp).semantics { if(state != null) stateDescription=state },
        colors=IconButtonDefaults.iconButtonColors(contentColor=color,disabledContentColor=color.copy(alpha=.35f))) {
        Icon(painterResource(icon),label,Modifier.size(28.dp))
    }
}
