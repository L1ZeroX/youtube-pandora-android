package io.github.l1zerox.pandora

import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun SaveSummary(p: Preferences, busy: Boolean, onOpen: ()->Unit) {
    val colors=MaterialTheme.colorScheme
    val video=p.format=="MP4"
    Surface(modifier=Modifier.widthIn(max=620.dp).fillMaxWidth().glassPane(18),shape=RoundedCornerShape(18.dp),
        color=if(LocalGlass.current!=null) androidx.compose.ui.graphics.Color.Transparent else colors.surface.copy(alpha=.92f),contentColor=colors.onSurface,
        border=BorderStroke(1.dp,colors.onSurface.copy(alpha=.09f))) {
        Row(Modifier.clickable(enabled=!busy,onClick=onOpen).padding(14.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Mark(if(video) DownloadIcon.Video else DownloadIcon.Music,22,accentInk())
            Column(Modifier.weight(1f)) {
                Text("保存設定",fontWeight=FontWeight.Bold,fontSize=14.sp)
                val summary=buildList {
                    add(p.format)
                    add(if(video) p.quality else p.audio)
                    if(video && p.fps!="元のまま") add(p.fps)
                    if(p.preferJapaneseAudio) add("吹き替え優先")
                    add(p.saveRange.summary())
                }
                Text(summary.joinToString("  ·  "),fontSize=13.sp,lineHeight=19.sp,color=colors.onSurfaceVariant)
            }
            if(!busy) Mark(DownloadIcon.Down,18,accentInk())
        }
    }
}

@Composable
internal fun SaveOptions(p: Preferences, busy: Boolean, image: Boolean, onRange: ()->Unit, onFolder: ()->Unit,
    onCollapse: (()->Unit)?=null) {
    val colors=MaterialTheme.colorScheme
    val video=p.format=="MP4"
    var expanded by rememberSaveable { mutableStateOf(false) }
    // https://animate-ui.com/docs/primitives/base-ui/accordion
    // Resize the existing panel without keeping stale, clickable settings during exit.
    Panel(image,p.glass,animateSize=true) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Text("保存設定",fontWeight=FontWeight.Bold,fontSize=17.sp,modifier=Modifier.weight(1f))
            Row(Modifier.clickable { expanded=!expanded }.heightIn(min=40.dp),verticalAlignment=Alignment.CenterVertically) {
                Text(if(expanded) "詳細を閉じる" else "詳細設定",color=accentInk(),fontSize=13.sp)
                Box(Modifier.disclosureArrow(expanded)) { Mark(DownloadIcon.Down,18,accentInk()) }
            }
        }
        ChoiceStrip(listOf("動画 MP4","音声 MP3"),if(video) 0 else 1,!busy,
            listOf(DownloadIcon.Video,DownloadIcon.Music)) { Store.downloadFormat(if(it==0) "MP4" else "MP3") }
        Column {
            if(video) {
                OptionPicker(DownloadIcon.Quality,"画質",p.quality,listOf("1080p以下","720p以下","最高"),!busy) {
                    Store.preferences(p.copy(quality=it))
                }
            } else {
                OptionPicker(DownloadIcon.Music,"音質",p.audio,listOf("128kbps","192kbps","320kbps"),!busy) {
                    Store.preferences(p.copy(audio=it))
                }
            }
            OptionRow(DownloadIcon.Range,"保存範囲",p.saveRange.summary(),!busy,onRange,
                modifier=Modifier.semantics { contentDescription="保存範囲を変更" })
            if(p.saveRange.enabled) {
                Text("指定した区間を直接取得します。配信形式によって前後のデータも読み込みます。",
                    fontSize=12.sp,lineHeight=18.sp,color=colors.onSurfaceVariant)
            }
            if(video && (expanded || p.fps != "元のまま")) {
                OptionPicker(DownloadIcon.Rate,"フレームレート",p.fps,
                    listOf("元のまま","24fps","30fps","60fps",INTERPOLATED_FPS),!busy) { Store.preferences(p.copy(fps=it)) }
                if(p.fps==INTERPOLATED_FPS) Text("フレーム補間は端末で処理するため時間がかかります。",
                    fontSize=12.sp,lineHeight=18.sp,color=colors.onSurfaceVariant)
            }
            OptionRow(DownloadIcon.Folder,"保存先",p.saveFolders.forFormat(p.format)?.name ?: "標準",!busy,onFolder)
            if(expanded) Text(saveLocationLabel(p.format,p.saveFolders.forFormat(p.format)),
                fontSize=12.sp,lineHeight=18.sp,color=colors.onSurfaceVariant)
        }
        if(expanded || p.preferJapaneseAudio) {
            SettingsSwitch("オートダビング版を優先",p.preferJapaneseAudio,!busy,
                "日本語の吹き替えがない場合は元の音声を使います。") {
                Store.preferences(p.copy(preferJapaneseAudio=it))
            }
        }
        if(!video) ArtworkSettings(p,busy)
        if(onCollapse!=null) TextButton(onClick=onCollapse,modifier=Modifier.fillMaxWidth(),
            colors=ButtonDefaults.textButtonColors(contentColor=accentInk())) { Text("保存設定を閉じる") }
    }
}

@Composable
private fun OptionPicker(icon: DownloadIcon,title: String,value: String,options: List<String>,enabled: Boolean,
    onSelect: (String)->Unit) {
    var open by remember { mutableStateOf(false) }
    Column {
        OptionRow(icon,title,value,enabled,{open=true},dropdown=true)
        Box(Modifier.align(Alignment.End)) {
            DropdownMenu(expanded=open && enabled,onDismissRequest={open=false}) {
                options.forEach { option ->
                    DropdownMenuItem(text={ Text(option,fontWeight=if(option == value) FontWeight.Bold else FontWeight.Normal) },
                        onClick={open=false; onSelect(option)})
                }
            }
        }
    }
}

@Composable
private fun OptionRow(icon: DownloadIcon,title: String,value: String,enabled: Boolean,onClick: ()->Unit,
    modifier: Modifier=Modifier,dropdown: Boolean=false) {
    val colors=MaterialTheme.colorScheme
    HorizontalDivider(color=colors.onSurface.copy(alpha=.08f))
    Row(modifier.fillMaxWidth().clickable(enabled=enabled,onClick=onClick).heightIn(min=48.dp).padding(vertical=6.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(9.dp)) {
        Mark(icon,19,colors.onSurfaceVariant)
        Text(title,fontSize=14.sp,lineHeight=20.sp,modifier=Modifier.weight(1f))
        Text(value,fontSize=14.sp,lineHeight=20.sp,fontWeight=FontWeight.Medium,
            color=if(enabled) accentInk() else colors.onSurfaceVariant,
            modifier=Modifier.weight(1.15f),textAlign=androidx.compose.ui.text.style.TextAlign.End,
            maxLines=2,overflow=TextOverflow.Ellipsis)
        Mark(if(dropdown) DownloadIcon.Down else DownloadIcon.Right,16,colors.onSurfaceVariant)
    }
}
