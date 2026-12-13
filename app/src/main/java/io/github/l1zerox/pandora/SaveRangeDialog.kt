package io.github.l1zerox.pandora

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun SaveRangeDialog(initial: SaveRange, editable: Boolean, onApply: (SaveRange)->Unit, onDismiss: ()->Unit,
    videos: List<Video> = emptyList(), resolving: Boolean = false, onResolve: ((Video)->Unit)? = null,
    previewLoader: RangePreviewLoader? = null) {
    var enabled by rememberSaveable { mutableStateOf(initial.enabled) }
    var start by rememberSaveable { mutableStateOf(saveTimeText(initial.startSeconds)) }
    var end by rememberSaveable { mutableStateOf(initial.endSeconds?.let(::saveTimeText).orEmpty()) }
    var error by rememberSaveable { mutableStateOf("") }
    var referenceKey by rememberSaveable { mutableStateOf("") }
    var choosingReference by remember { mutableStateOf(false) }
    val references=remember(videos) { saveRangeBarReferences(videos) }
    val reference=references.firstOrNull { it.key == referenceKey } ?: references.firstOrNull()
    val maximum=saveRangeBarMaximum(reference?.duration)
    val unresolved=remember(videos) { saveRangeBarCandidates(videos).firstOrNull { saveRangeBarMaximum(it.duration) == null } }
    var requested by rememberSaveable { mutableStateOf(false) }
    fun resolve() {
        if(unresolved != null && onResolve != null) {
            requested=true; error=""
            runCatching { onResolve(unresolved) }.onFailure { error="動画の長さを取得できませんでした。再試行してください。" }
        }
    }
    LaunchedEffect(maximum,editable,unresolved?.key) {
        if(maximum == null && editable && !requested) resolve()
    }
    val selection=remember(start,end,maximum) { saveRangeBarSelection(start,end,maximum ?: 1) }
    val colors=MaterialTheme.colorScheme
    val ink=accentInk()
    Dialog(onDismissRequest=onDismiss,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        val focus=LocalFocusManager.current
        fun change(value: SaveRangeBarSelection) {
            focus.clearFocus()
            if(value.start != selection.start) start=saveTimeText(value.start)
            if(value.end != selection.end) end=value.endText(selection,end)
            error=""
        }
        Surface(Modifier.padding(horizontal=12.dp,vertical=8.dp).widthIn(max=460.dp).fillMaxWidth(),
            shape=RoundedCornerShape(24.dp),color=colors.surface) {
            Column(Modifier.padding(horizontal=18.dp,vertical=12.dp)) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.size(40.dp).background(ink.copy(.12f),RoundedCornerShape(13.dp)),
                        contentAlignment=Alignment.Center) { Mark(DownloadIcon.Range,23,ink) }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text("保存範囲",fontSize=20.sp,lineHeight=26.sp,fontWeight=FontWeight.Bold)
                        Text(if(!enabled) "全体を保存" else "時間を指定",fontSize=12.sp,
                            lineHeight=18.sp,color=colors.onSurfaceVariant)
                    }
                    Switch(checked=enabled,onCheckedChange={
                        enabled=it; error=""; focus.clearFocus()
                        if(it && maximum != null && end.isBlank() && (start.isBlank() || parseSaveTime(start) == 0L))
                            end=saveTimeText(maximum)
                    },enabled=editable,modifier=Modifier.semantics { contentDescription="保存範囲を指定" })
                }
                Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState()).padding(vertical=10.dp),
                    verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    if(reference != null && maximum != null) {
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            if(references.size > 1) Box(Modifier.weight(1f)) {
                                OutlinedButton(onClick={choosingReference=true},enabled=editable,
                                    contentPadding=PaddingValues(horizontal=12.dp)) {
                                    Text("基準: ${reference.title} ▾",maxLines=1,overflow=TextOverflow.Ellipsis,color=ink)
                                }
                                DropdownMenu(expanded=choosingReference,onDismissRequest={choosingReference=false}) {
                                    references.forEach { video -> DropdownMenuItem(text={
                                        Text("${video.title} · ${durationText(video.duration)}",maxLines=2,overflow=TextOverflow.Ellipsis)
                                    },onClick={referenceKey=video.key; choosingReference=false},enabled=editable) }
                                }
                            } else Text(reference.title,Modifier.weight(1f),maxLines=1,
                                overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.Medium,fontSize=14.sp)
                            Text(saveTimeText(maximum),color=colors.onSurfaceVariant,fontSize=13.sp)
                        }
                        if(enabled) SaveRangeFramePreviews(reference,selection,previewLoader)
                        Column {
                            if(enabled) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,
                                verticalAlignment=Alignment.CenterVertically) {
                                Text("開始 ${saveTimeText(selection.start)}",fontSize=13.sp,fontWeight=FontWeight.Medium)
                                Text("区間 ${saveTimeText(selection.end-selection.start)}",
                                    Modifier.background(ink.copy(.12f),RoundedCornerShape(8.dp)).padding(horizontal=8.dp,vertical=3.dp),
                                    fontSize=12.sp,lineHeight=16.sp,fontWeight=FontWeight.Bold,color=ink)
                                Text(if(end.isBlank()) "終了 最後まで" else "終了 ${saveTimeText(selection.end)}",
                                    fontSize=13.sp,fontWeight=FontWeight.Medium)
                            }
                            key(reference.key,maximum) {
                                SaveRangeSlider(if(enabled) selection else SaveRangeBarSelection(0,maximum),
                                    maximum,editable && enabled,::change)
                            }
                        }
                    } else {
                        SaveRangeSlider(SaveRangeBarSelection(0,1),1,false) {}
                        Text(if(resolving) "動画の長さを取得しています…" else if(videos.isEmpty()) "リンクを追加するとバーで指定できます。"
                            else "長さの取得後にバーを操作できます。時刻の手入力も使えます。",
                            fontSize=13.sp,color=colors.onSurfaceVariant)
                        if(resolving) LinearProgressIndicator(Modifier.fillMaxWidth())
                        if(onResolve != null && unresolved != null && !resolving) TextButton(onClick=::resolve,enabled=editable) {
                            Text("動画の長さを取得",color=ink)
                        }
                    }
                    if(enabled) {
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                            for(first in listOf(true,false)) {
                                val label=if(first) "開始" else "終了"
                                Column(Modifier.weight(1f)) {
                                    OutlinedTextField(value=if(first) start else end,onValueChange={
                                        if(first) start=it.take(24) else end=it.take(24)
                                        error=""
                                    },label={Text(label+"時刻")},placeholder={Text(if(first) "0:00" else "最後まで")},
                                        singleLine=true,enabled=editable,modifier=Modifier.fillMaxWidth(),
                                        shape=RoundedCornerShape(12.dp),keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Ascii))
                                    if(maximum != null) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                                        for(step in listOf(-1,1)) {
                                            val time=if(first) selection.start else selection.end
                                            val next=selection.adjust(first,time+step,maximum)
                                            val action=if(step < 0) "1秒戻す" else "1秒進める"
                                            TextButton(onClick={change(next)},enabled=editable && next != selection,
                                                modifier=Modifier.weight(1f).semantics { contentDescription=label+"を"+action },
                                                shape=RoundedCornerShape(10.dp),contentPadding=PaddingValues(0.dp),
                                                colors=ButtonDefaults.textButtonColors(containerColor=ink.copy(.09f),contentColor=ink)) {
                                                Text(if(step < 0) "−1秒" else "＋1秒",fontSize=13.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Text("入力例　30 ／ 1:30 ／ 1:02:15\n終了は空欄で最後まで。"+
                            if(maximum != null) "画像は目安です。" else "",
                            fontSize=12.sp,lineHeight=18.sp,color=colors.onSurfaceVariant)
                    } else Text("右上のスイッチで保存する区間を選べます。",fontSize=13.sp,
                        lineHeight=19.sp,color=colors.onSurfaceVariant)
                    if(!editable && !resolving) Text("ダウンロード・一時停止中は変更できません。",fontSize=12.sp)
                }
                if(error.isNotEmpty()) Text(error,color=colors.error,fontSize=13.sp)
                HorizontalDivider(color=colors.onSurface.copy(.12f))
                Row(Modifier.fillMaxWidth().padding(top=8.dp),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    TextButton(onClick=onDismiss,modifier=Modifier.weight(1f)) { Text("キャンセル",color=colors.onSurfaceVariant) }
                    Button(enabled=editable,modifier=Modifier.weight(1f),onClick={
                        runCatching {
                            val changed=if(enabled) saveRangeFromInput(true,start,end) else initial.copy(enabled=false)
                            if(references.size == 1 && saveRangeBarCandidates(videos).size == 1)
                                resolveSaveRange(changed,reference?.duration)
                            onApply(changed)
                        }.onFailure { error=it.message ?: "時刻を確認してください。" }
                    }) { Text("適用",fontWeight=FontWeight.Bold) }
                }
            }
        }
    }
}
