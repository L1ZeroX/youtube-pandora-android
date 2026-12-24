package io.github.l1zerox.pandora

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun TransferBar(state: ScreenState,selected: Int,errors: Int,onLogs: ()->Unit,
    onDownload: (Boolean)->Unit,onControl: (String)->Unit) {
    val colors=MaterialTheme.colorScheme
    val hasFailure=remember(state.videos) { state.videos.any { it.status=="失敗" } }
    val buttons=PaddingValues(horizontal=10.dp,vertical=12.dp)
    val shape=RoundedCornerShape(15.dp)
    val idle=state.message == DEFAULT_DOWNLOAD_MESSAGE
    val skin=LocalGlass.current?.style
    val panel=if(skin!=null) Modifier.padding(horizontal=12.dp,vertical=6.dp).glassPane() else Modifier
    Surface(modifier=panel,color=if(skin!=null) Color.Transparent else colors.surface,contentColor=colors.onSurface,
        shape=if(skin!=null) RoundedCornerShape(skin.radius.dp) else RoundedCornerShape(topStart=23.dp,topEnd=23.dp),
        border=if(skin!=null) null else BorderStroke(1.dp,colors.onSurface.copy(alpha=.08f))) {
        Box(Modifier.fillMaxWidth().navigationBarsPadding(),contentAlignment=Alignment.Center) {
            Column(Modifier.widthIn(max=652.dp).padding(horizontal=16.dp).padding(bottom=if(state.busy || state.videos.isNotEmpty()) 12.dp else 0.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    val message=when {
                        !idle -> state.message
                        state.videos.isEmpty() -> "保存キューは空です"
                        else -> "${state.videos.size}件のキューから $selected 件を選択"
                    }
                    Text(message,modifier=Modifier.weight(1f),fontSize=13.sp,lineHeight=18.sp,
                        color=if(idle) colors.onSurfaceVariant else colors.onSurface,
                        maxLines=2,overflow=TextOverflow.Ellipsis)
                    TextButton(onClick=onLogs,colors=ButtonDefaults.textButtonColors(contentColor=accentInk())) {
                        Text(if(errors>0) "ログ ($errors)" else "ログを見る",fontSize=13.sp)
                    }
                }
                if(state.busy) {
                    TransferProgressRow(state)
                    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        if(state.operation=="DOWNLOAD") Button(
                            onClick={onControl(if(state.paused) "RESUME" else "PAUSE")},enabled=!state.stopping,
                            modifier=Modifier.weight(1f),contentPadding=buttons,shape=shape) {
                            Text(if(state.paused) "再開" else "一時停止")
                        }
                        OutlinedButton(onClick={onControl("STOP")},enabled=!state.stopping,modifier=Modifier.weight(1f),
                            contentPadding=buttons,shape=shape,colors=ButtonDefaults.outlinedButtonColors(contentColor=colors.onSurface)) {
                            Text("キャンセル")
                        }
                    }
                } else if(state.videos.isNotEmpty()) {
                    Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        if(hasFailure) OutlinedButton(onClick={onDownload(true)},shape=shape,contentPadding=buttons,
                            colors=ButtonDefaults.outlinedButtonColors(contentColor=accentInk())) { Text("再試行") }
                        Button(onClick={onDownload(false)},enabled=selected>0,modifier=Modifier.weight(1f),
                            shape=shape,contentPadding=buttons) {
                            Mark(DownloadIcon.Download)
                            Spacer(Modifier.width(6.dp))
                            Text(if(selected==0) "項目を選択" else "ダウンロード · ${selected}件",fontWeight=FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransferProgressRow(state: ScreenState) {
    val colors=MaterialTheme.colorScheme
    val title=remember(state.videos,state.current) { state.videos.firstOrNull { it.key==state.current }?.title }
    // Capture a snapshot so old draw and accessibility callbacks stay valid after a phase change.
    val fraction=state.progress?.takeIf { it.isFinite() }?.coerceIn(0f,1f)
    val bar=Modifier.fillMaxWidth().testTag("download-progress")
    if(title != null) Text(title,maxLines=1,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.SemiBold,
        fontSize=14.sp,modifier=Modifier.padding(bottom=8.dp))
    if(fraction == null) LinearProgressIndicator(modifier=bar,color=accentInk())
    else LinearProgressIndicator(progress={ fraction },modifier=bar,color=accentInk())
    Row(Modifier.fillMaxWidth().padding(vertical=9.dp),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        val status=buildList {
            if(state.total>0) add("${state.done} / ${state.total} 件")
            if(state.speed.isNotBlank()) add(state.speed)
            state.eta?.let { add("残り ${durationText(it)}") }
        }.joinToString("   ·   ")
        Text(if(state.paused) state.detail else status.ifBlank { state.detail },fontSize=12.sp,lineHeight=17.sp,
            maxLines=2,overflow=TextOverflow.Ellipsis,color=colors.onSurfaceVariant,modifier=Modifier.weight(1f))
        if(fraction!=null) Text("${(fraction*100).toInt()}%",color=accentInk(),fontSize=14.sp,fontWeight=FontWeight.Bold)
    }
}
