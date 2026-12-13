package io.github.l1zerox.pandora

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.conflate

private data class StoryboardResult(val loading: Boolean = true,val source: SaveRangeStoryboard? = null)
private data class PreviewFrame(val loading: Boolean = true,val image: Bitmap? = null)

@Composable
internal fun SaveRangeFramePreviews(video: Video, selection: SaveRangeBarSelection, loader: RangePreviewLoader? = null) = key(video.key,video.url) {
    val context=LocalContext.current
    val owner=loader ?: remember(context) { NetworkRangePreviewLoader(context) }
    var retry by remember { mutableIntStateOf(0) }
    fun reload() { owner.invalidate(video); retry++ }
    val result by key(retry,owner) { produceState(StoryboardResult()) {
        value=try { StoryboardResult(false,owner.storyboard(video)) }
        catch(_: TimeoutCancellationException) { StoryboardResult(false) }
        catch(e: CancellationException) { throw e }
        catch(_: Exception) { StoryboardResult(false) }
    } }
    val source=result.source
    val colors=MaterialTheme.colorScheme
    // Reserve the same two cells before and after loading so a late response never moves the slider.
    Box(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            if(source != null) {
                RangeFrame("開始",source.tile(selection.start),owner,retry,Modifier.weight(1f),::reload)
                RangeFrame("終了",source.tile(selection.end,true),owner,retry,Modifier.weight(1f),::reload)
            } else {
                repeat(2) {
                    Box(Modifier.weight(1f).aspectRatio(16f/9).clip(RoundedCornerShape(12.dp))
                        .background(colors.onSurface.copy(.05f)))
                }
            }
        }
        if(source == null) {
            Column(Modifier.align(Alignment.Center),horizontalAlignment=Alignment.CenterHorizontally) {
                if(result.loading) {
                    CircularProgressIndicator(Modifier.size(22.dp),strokeWidth=2.dp,color=accentInk())
                    Spacer(Modifier.height(6.dp))
                    Text("プレビューを取得中…",fontSize=12.sp,color=colors.onSurfaceVariant)
                } else {
                    Text("この動画の位置プレビューを取得できません。範囲指定は使えます。",
                        fontSize=12.sp,lineHeight=16.sp,color=colors.onSurfaceVariant,
                        textAlign=androidx.compose.ui.text.style.TextAlign.Center)
                    TextButton(onClick=::reload,contentPadding=PaddingValues(horizontal=8.dp)) {
                        Text("プレビューを再取得",color=accentInk())
                    }
                }
            }
        }
    }
}

@Composable
private fun RangeFrame(label: String,tile: StoryboardTile,loader: RangePreviewLoader,retry: Int,
    modifier: Modifier, reload: ()->Unit) {
    val requested by rememberUpdatedState(tile)
    val result by key(loader,retry) { produceState(PreviewFrame()) {
        // Keep an in-flight sheet for the most recent cell, without displaying obsolete results.
        snapshotFlow { requested }.conflate().collect { target ->
            val last=value.image
            value=PreviewFrame(true,last)
            val image=try { loader.frame(target) }
                catch(e: CancellationException) { throw e }
                catch(_: Exception) { null }
            if(target == requested) value=PreviewFrame(false,image)
        }
    } }
    Box(modifier.aspectRatio(16f/9).clip(RoundedCornerShape(12.dp))
        .background(MaterialTheme.colorScheme.onSurface.copy(.08f)).testTag("save-range-preview-$label"),
        contentAlignment=Alignment.Center) {
        val image=result.image
        if(image != null) Image(image.asImageBitmap(),"${label}位置のプレビュー",Modifier.fillMaxSize(),contentScale=ContentScale.Fit)
        else if(!result.loading) TextButton(onClick=reload) { Text("再読み込み",color=accentInk(),fontSize=12.sp) }
        if(result.loading) {
            if(image == null) CircularProgressIndicator(Modifier.size(20.dp),color=accentInk(),strokeWidth=2.dp)
            else LinearProgressIndicator(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(2.dp),color=accentInk())
        }
    }
}
