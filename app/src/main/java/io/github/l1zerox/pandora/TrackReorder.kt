package io.github.l1zerox.pandora

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.isActive
import kotlin.math.abs

internal class TrackReorderState(val list: LazyListState) {
    var dragging by mutableStateOf<String?>(null)
        private set
    private var top by mutableFloatStateOf(0f)
    private var grip=0f
    private var rowHeight=0
    private var expectedIndex=-1

    fun start(key: String, pointer: Offset): Boolean {
        if(dragging != null) return false
        val row=list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key } ?: return false
        top=row.offset.toFloat()
        grip=pointer.y.coerceIn(0f,row.size.toFloat())
        rowHeight=row.size
        expectedIndex=row.index
        dragging=key
        return true
    }

    fun finish(key: String): Boolean {
        if(dragging != key) return false
        dragging=null
        return true
    }

    fun offset(key: String): Float =
        if(dragging == key) top-(list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }?.offset ?: top.toInt()) else 0f

    fun shift(amount: Float) { top+=amount }

    fun moveOver(keys: Set<String>, onMove: (String,String)->Unit) {
        val key=dragging ?: return
        val visible=list.layoutInfo.visibleItemsInfo
        // LazyColumn must finish placing the previous move before another crossing.
        if(visible.firstOrNull { it.key == key }?.index != expectedIndex) return
        val slots=visible.mapNotNull {
            val id=it.key as? String ?: return@mapNotNull null
            if(id in keys) AlbumDragSlot(id,it.index,it.offset,it.size) else null
        }
        val target=albumDragTarget(key,top,rowHeight,slots) ?: return
        val first=list.firstVisibleItemIndex
        val offset=list.firstVisibleItemScrollOffset
        expectedIndex=target.index
        onMove(key,target.uri)
        list.requestScrollToItem(first,offset)
    }

    suspend fun scrollAtEdge(edge: Float, step: Float) {
        val info=list.layoutInfo
        val amount=albumDragEdgeScroll(top+grip,info.viewportStartOffset,info.viewportEndOffset,edge,step)
        if(amount != 0f) list.scrollBy(amount)
    }
}

@Composable
internal fun rememberTrackReorderState(keys: Set<String>, revision: Any? = null,
    onMove: (String,String)->Unit): TrackReorderState {
    val list=rememberLazyListState()
    val reorder=remember(list,revision) { TrackReorderState(list) }
    val latestKeys by rememberUpdatedState(keys)
    val move by rememberUpdatedState(onMove)
    val edge=with(LocalDensity.current) { 56.dp.toPx() }
    val step=with(LocalDensity.current) { 14.dp.toPx() }
    LaunchedEffect(reorder,keys) {
        reorder.dragging?.takeUnless { it in keys }?.let(reorder::finish)
    }
    LaunchedEffect(reorder,reorder.dragging) {
        if(reorder.dragging == null) return@LaunchedEffect
        while(isActive) {
            withFrameNanos { }
            reorder.scrollAtEdge(edge,step)
            reorder.moveOver(latestKeys,move)
        }
    }
    return reorder
}

@Composable
internal fun Modifier.trackReorderMotion(item: LazyItemScope, reorder: TrackReorderState, key: String): Modifier {
    val active=reorder.dragging == key
    val position by animateFloatAsState(reorder.offset(key),animationSpec=if(active) snap() else tween(160),label="track-row-drop")
    return with(item) {
        this@trackReorderMotion.animateItem(fadeInSpec=null,fadeOutSpec=null,placementSpec=if(active) null else tween(180))
            .zIndex(if(active || abs(position) > .5f) 1f else 0f)
            .graphicsLayer { translationY=position }
    }
}

@Composable
internal fun Modifier.trackReorderHandle(reorder: TrackReorderState, key: String, title: String, order: List<String>,
    index: Int, longPress: Boolean, onMove: (String,String)->Unit, onStart: ()->Unit = {},
    onDrop: ()->Unit = {}, onCancel: ()->Unit = {}): Modifier {
    val haptics=LocalHapticFeedback.current
    val keys by rememberUpdatedState(remember(order) { order.toSet() })
    val move by rememberUpdatedState(onMove)
    val startDrag by rememberUpdatedState(onStart)
    val drop by rememberUpdatedState(onDrop)
    val cancel by rememberUpdatedState(onCancel)
    return semantics {
        contentDescription="${title}の曲順を変更"
        stateDescription="${index+1} / ${order.size}"
        customActions=listOfNotNull(
            order.getOrNull(index-1)?.let { previous -> CustomAccessibilityAction("上へ移動") { move(key,previous); true } },
            order.getOrNull(index+1)?.let { next -> CustomAccessibilityAction("下へ移動") { move(key,next); true } })
    }.pointerInput(reorder,key,longPress) {
        fun start(point: Offset) {
            if(reorder.start(key,point)) {
                startDrag()
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            }
        }
        fun shift(amount: Float) {
            if(reorder.dragging == key) {
                reorder.shift(amount)
                reorder.moveOver(keys,move)
            }
        }
        fun end() { if(reorder.finish(key)) drop() }
        fun abort() { if(reorder.finish(key)) cancel() }
        if(longPress) detectDragGesturesAfterLongPress(onDragStart=::start,onDragEnd=::end,onDragCancel=::abort) { change,amount ->
            if(reorder.dragging == key) { change.consume(); shift(amount.y) }
        }
        else detectVerticalDragGestures(onDragStart=::start,onDragEnd=::end,onDragCancel=::abort) { _,amount -> shift(amount) }
    }
}
