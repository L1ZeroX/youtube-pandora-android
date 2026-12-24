package io.github.l1zerox.pandora

import android.graphics.Bitmap
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.delay

@Composable
internal fun DownloadScreen(
    state: ScreenState, wallpaper: Bitmap?, text: String, errors: Int,
    onText: (String)->Unit, onPaste: ()->Boolean, onFetch: ()->Unit,
    onBubble: ()->Unit, onSettings: ()->Unit, onLibrary: ()->Unit,
    onRange: ()->Unit, onFolder: ()->Unit, onPreview: (Video)->Unit,
    onLogs: ()->Unit, onDownload: (Boolean)->Unit, onControl: (String)->Unit
) {
    val p=state.preferences
    val colors=MaterialTheme.colorScheme
    val selected=remember(state.videos) { state.videos.count { it.selected && it.status != "完了" } }
    val queued=state.videos.isNotEmpty()
    val transferring=queued && state.busy && state.operation=="DOWNLOAD"
    var showOptions by rememberSaveable(queued) { mutableStateOf(false) }
    val focus=LocalFocusManager.current
    val glass=LocalGlass.current
    val compact=glass?.style==GlassStyle.SMOKE
    Box(Modifier.fillMaxSize().background(if(glass!=null) Color.Transparent else colors.background)) {
        if(glass==null) DownloadBackdrop(wallpaper,p)
        Scaffold(containerColor=Color.Transparent,contentColor=colors.onBackground,
            bottomBar={
                TransferBar(state,selected,errors,onLogs,onDownload,onControl)
            }) { padding ->
            LazyColumn(Modifier.padding(padding).fillMaxSize().imePadding(),
                contentPadding=PaddingValues(if(compact) 12.dp else 16.dp),verticalArrangement=Arrangement.spacedBy(if(compact) 10.dp else 14.dp),
                horizontalAlignment=Alignment.CenterHorizontally) {
                item("header") {
                    if(glass==null) DownloadHeader(onBubble,onSettings,onLibrary)
                    else Box(Modifier.widthIn(max=620.dp)) { GlassDownloadHeader(glass.style,onBubble,onSettings,onLibrary) }
                }
                if(!transferring) item("links") {
                    LinkPanel(text,p,!state.busy,wallpaper != null,onText,onPaste) {
                        focus.clearFocus()
                        onFetch()
                    }
                }
                item("save-settings") {
                    if(queued && (transferring || !showOptions)) SaveSummary(p,state.busy) { showOptions=true }
                    else SaveOptions(p,state.busy,wallpaper != null,onRange,onFolder,
                        onCollapse=if(queued) ({showOptions=false}) else null)
                }
                if(queued) {
                    item("queue") { QueueActions(state.videos.size,selected,!state.busy) }
                    items(state.videos,key={ "video-"+it.key }) { video ->
                        VideoPanel(video,wallpaper != null,p.glass,state.busy) { onPreview(video) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun DownloadBackdrop(wallpaper: Bitmap?, p: Preferences) {
    val colors=MaterialTheme.colorScheme
    if(wallpaper != null) {
        WallpaperLayer(wallpaper,p,Modifier.fillMaxSize())
        // A subtle scrim behind the floating title and transparent cards keeps text legible.
        Box(Modifier.fillMaxSize().background(colors.background.copy(alpha=.28f+p.glass*.32f)))
    } else {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to colors.primary.copy(alpha=if(p.dark) .23f else .12f),
            .56f to Color.Transparent)))
    }
}

@Composable
internal fun DownloadHeader(onBubble: ()->Unit, onSettings: ()->Unit, onLibrary: ()->Unit) {
    val colors=MaterialTheme.colorScheme
    Column(Modifier.widthIn(max=620.dp).fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            TitleLogo(Modifier.weight(1f))
            if(BuildConfig.BETA) {
                Text("β",color=accentInk(),fontSize=14.sp,fontWeight=FontWeight.Bold,
                    modifier=Modifier.background(colors.surface.copy(alpha=.8f),RoundedCornerShape(7.dp))
                        .padding(horizontal=7.dp,vertical=1.dp).semantics { contentDescription="ベータ版" })
            }
            Spacer(Modifier.weight(.45f))
            HeaderAction("バブル",DownloadIcon.Bubble,onBubble)
            HeaderAction("環境設定",DownloadIcon.Settings,onSettings)
        }
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.SpaceBetween) {
            Text("ダウンロード",Modifier.weight(1f),fontWeight=FontWeight.Bold,fontSize=24.sp,lineHeight=30.sp)
            Button(onClick=onLibrary,shape=RoundedCornerShape(15.dp),
                contentPadding=PaddingValues(horizontal=13.dp,vertical=10.dp)) {
                Mark(DownloadIcon.Library,18)
                Spacer(Modifier.width(6.dp))
                Text("ライブラリー",fontWeight=FontWeight.SemiBold,fontSize=13.sp)
            }
        }
    }
}

@Composable
private fun HeaderAction(label: String, icon: DownloadIcon, action: ()->Unit) {
    val colors=MaterialTheme.colorScheme
    Surface(onClick=action,shape=RoundedCornerShape(15.dp),color=colors.surface.copy(alpha=.84f),
        border=BorderStroke(1.dp,colors.onSurface.copy(alpha=.09f))) {
        Column(Modifier.widthIn(min=54.dp).padding(horizontal=6.dp,vertical=5.dp),
            horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(2.dp)) {
            Mark(icon,20,accentInk())
            Text(label,fontSize=10.sp,lineHeight=13.sp,color=colors.onSurface)
        }
    }
}

@Composable
internal fun LinkPanel(text: String, p: Preferences, enabled: Boolean, image: Boolean,
    onChange: (String)->Unit, onPaste: ()->Boolean, onFetch: ()->Unit) {
    val colors=MaterialTheme.colorScheme
    val actionPadding=PaddingValues(horizontal=6.dp,vertical=11.dp)
    Panel(image,p.glass) {
        OutlinedTextField(value=text,onValueChange=onChange,modifier=Modifier.fillMaxWidth(),maxLines=5,
            placeholder={ Text("URLを入力（1行に1件）",fontSize=14.sp) },
            leadingIcon={ Mark(DownloadIcon.Link,20,accentInk()) },
            trailingIcon=if(text.isNotEmpty()) ({
                IconButton(enabled=enabled,onClick={onChange("")},modifier=Modifier.semantics { contentDescription="リンクを削除" }) {
                    Mark(DownloadIcon.Close)
                }
            }) else null,
            enabled=enabled,shape=RoundedCornerShape(14.dp),textStyle=MaterialTheme.typography.bodyMedium,
            keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Uri,autoCorrectEnabled=false),
            colors=OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor=colors.onSurface.copy(alpha=.16f),focusedBorderColor=accentInk(),
                cursorColor=accentInk(),unfocusedContainerColor=colors.background.copy(alpha=.55f)))
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            val ready=text.isNotBlank()
            // Only a successful paste triggers feedback, including on repeated taps.
            var pasteCount by remember { mutableIntStateOf(0) }
            val confirmed=pasteCount>0 && ready
            LaunchedEffect(pasteCount,ready) {
                if(pasteCount>0) {
                    if(ready) delay(1250)
                    pasteCount=0
                }
            }
            Button(onClick={ pasteCount=if(onPaste() && BuildConfig.BETA) pasteCount+1 else 0 },
                enabled=enabled,modifier=Modifier.weight(1f).semantics {
                    if(confirmed) {
                        stateDescription="貼り付けました"
                        liveRegion=LiveRegionMode.Polite
                    }
                },
                shape=RoundedCornerShape(14.dp),contentPadding=actionPadding,
                colors=if(ready) ButtonDefaults.buttonColors(containerColor=colors.primary.copy(alpha=.16f),
                    contentColor=accentInk()) else ButtonDefaults.buttonColors()) {
                PasteMark(confirmed)
                Spacer(Modifier.width(6.dp))
                Text("リンクを追加",fontWeight=FontWeight.SemiBold)
            }
            Button(onClick=onFetch,enabled=enabled && ready,modifier=Modifier.weight(1f),
                shape=RoundedCornerShape(14.dp),contentPadding=actionPadding) {
                Text("情報を取得",fontWeight=FontWeight.SemiBold)
                Spacer(Modifier.width(6.dp))
                Mark(DownloadIcon.Next,18)
            }
        }
        val hint=when {
            p.playlists -> "プレイリストは全件追加します"
            LocalGlass.current!=null -> "「リンクを追加」でURLを貼り付け"
            else -> "「リンクを追加」でコピーしたURLを貼り付け"
        }
        Text(hint,color=colors.onSurfaceVariant,fontSize=12.sp,lineHeight=17.sp)
    }
}

// Visual reference: https://animate-ui.com/docs/vue/primitives/animate-ui/copy-button
@Composable
private fun PasteMark(confirmed: Boolean) {
    val icon=if(confirmed) DownloadIcon.Check else DownloadIcon.Paste
    if(LocalUiMotion.current) {
        AnimatedContent(icon,transitionSpec={
            (fadeIn(tween(135))+scaleIn(tween(155),initialScale=.64f)) togetherWith
                (fadeOut(tween(90))+scaleOut(tween(90),targetScale=.65f))
        },label="paste-confirmation") { Mark(it,18) }
    } else Mark(icon,18)
}

@Composable
internal fun Panel(image: Boolean, glass: Float, animateSize: Boolean=false, content: @Composable ColumnScope.()->Unit) {
    val colors=MaterialTheme.colorScheme
    val skin=LocalGlass.current?.style
    val compact=skin==GlassStyle.SMOKE
    Surface(modifier=Modifier.widthIn(max=620.dp).fillMaxWidth().glassPane(),shape=RoundedCornerShape((skin?.radius ?: 22).dp),
        border=if(skin!=null) null else BorderStroke(1.dp,colors.onSurface.copy(alpha=if(image) .16f else .08f)),
        color=if(skin!=null) Color.Transparent else colors.surface.copy(alpha=if(image) 1-glass else 1f),contentColor=colors.onSurface) {
        val size=if(animateSize && LocalUiMotion.current) Modifier.animateContentSize(tween(220)) else Modifier
        Column(Modifier.padding(if(compact) 12.dp else 15.dp).then(size),
            verticalArrangement=Arrangement.spacedBy(if(compact) 6.dp else 10.dp),content=content)
    }
}

@Composable
private fun QueueActions(total: Int, selected: Int, enabled: Boolean) {
    var expanded by remember { mutableStateOf(false) }
    fun selectAll(select: Boolean) {
        Store.state.update { s -> if(s.busy) s else s.copy(videos=s.videos.map { it.copy(selected=select) }) }
        Store.save()
        expanded=false
    }
    Row(Modifier.widthIn(max=620.dp).fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text("保存キュー",fontWeight=FontWeight.Bold,fontSize=18.sp)
        Text("$selected / $total 件",Modifier.padding(start=10.dp).weight(1f),fontSize=13.sp)
        if(!enabled) return@Row
        TextButton(onClick={selectAll(selected != total)},
            colors=ButtonDefaults.textButtonColors(contentColor=MaterialTheme.colorScheme.onSurface)) {
            Text(if(selected == total) "解除" else "全選択")
        }
        Box {
            IconButton(onClick={expanded=true},enabled=enabled,
                modifier=Modifier.semantics { contentDescription="キューの操作" }) { Mark(DownloadIcon.More) }
            DropdownMenu(expanded && enabled,onDismissRequest={expanded=false}) {
                DropdownMenuItem(text={ Text("保存済みを除外") },onClick={expanded=false; SavedDownloads.excludeSaved()})
                DropdownMenuItem(text={ Text("選択した項目をキューから削除") },enabled=selected>0,
                    onClick={expanded=false; Store.removeSelected()})
            }
        }
    }
}
