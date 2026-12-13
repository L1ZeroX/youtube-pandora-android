package io.github.l1zerox.pandora

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.roundToLong

// Accessibility SetProgress uses Float. Keep one-second precision even on long sources.
internal fun saveRangeBarMaximum(duration: Double?): Long? = duration
    ?.takeIf { it.isFinite() && it > 0 && it <= 16_777_216 }
    ?.let { ceil(it).toLong() }

internal fun saveRangeBarCandidates(videos: List<Video>)=videos.filter { it.selected }.ifEmpty { videos }
internal fun saveRangeBarReferences(videos: List<Video>) = saveRangeBarCandidates(videos).filter { saveRangeBarMaximum(it.duration) != null }

internal data class SaveRangeBarSelection(val start: Long, val end: Long) {
    fun endText(previous: SaveRangeBarSelection, previousText: String)=
        if(previousText.isBlank() && end == previous.end) "" else saveTimeText(end)
}

/** Project an unfinished text edit onto the bar without changing the user's input. */
internal fun saveRangeBarSelection(start: String, end: String, maximum: Long): SaveRangeBarSelection {
    require(maximum in 1..16_777_216)
    val first=(parseSaveTime(start) ?: 0).coerceIn(0,maximum-1)
    val last=(parseSaveTime(end) ?: maximum).coerceIn(first+1,maximum)
    return SaveRangeBarSelection(first,last)
}

internal fun SaveRangeBarSelection.adjust(first: Boolean, seconds: Long, maximum: Long) =
    if(first) copy(start=seconds.coerceIn(0,end-1)) else copy(end=seconds.coerceIn(start+1,maximum))

/** Positions are relative to the track, increasing in time even for RTL layouts. */
internal class RangeGesture(
    private val initial: SaveRangeBarSelection, private val maximum: Long,
    private val width: Int, private val down: Float, private val touchRadius: Float
) {
    private fun x(seconds: Long)=width * (seconds.toDouble()/maximum)
    private val startDistance=abs(down-x(initial.start))
    private val endDistance=abs(down-x(initial.end))
    private var first: Boolean?=null

    fun move(position: Float, tap: Boolean=false): SaveRangeBarSelection {
        if(!position.isFinite() || !down.isFinite() || width <= 0) return initial
        if(!tap && position == down && first == null) return initial
        // Choose once. With nearly coincident grips a drag outwards expands that side.
        // Only the shared boundary is ambiguous, even if both times round to the same pixel.
        val useStart=first ?: when {
            !tap && startDistance <= touchRadius && endDistance <= touchRadius &&
                down >= x(initial.start)-.5 && down <= x(initial.end)+.5 &&
                abs(startDistance-endDistance) <= 2 -> position < down
            else -> startDistance <= endDistance
        }.also { first=it }
        val origin=if(useStart) initial.start else initial.end
        // Pressing the visible outer grip without dragging must not shift a long clip.
        if(tap && minOf(startDistance,endDistance) <= touchRadius &&
            (down < x(initial.start) || down > x(initial.end))) return initial
        val delta=(position-down).toDouble()*maximum/width
        val seconds=if(!tap && minOf(startDistance,endDistance) <= touchRadius) origin+delta.roundToLong()
            else (position.toDouble()*maximum/width).roundToLong()
        return initial.adjust(useStart,seconds,maximum)
    }
}

@Composable
internal fun SaveRangeSlider(selection: SaveRangeBarSelection, maximum: Long, enabled: Boolean,
    onChange: (SaveRangeBarSelection)->Unit) {
    val colors=MaterialTheme.colorScheme
    val tint=accentInk().copy(alpha=if(enabled) 1f else .38f)
    val rtl=LocalLayoutDirection.current == LayoutDirection.Rtl
    val current by rememberUpdatedState(selection)
    val change by rememberUpdatedState(onChange)
    var draggingStart by remember { mutableStateOf<Boolean?>(null) }
    val inset=16.dp
    val gestures=if(!enabled) Modifier else Modifier.pointerInput(maximum,rtl) {
        val slop=viewConfiguration.touchSlop
        val padding=inset.roundToPx()
        try {
            awaitEachGesture {
                val down=awaitFirstDown()
                val width=(size.width-2*padding).coerceAtLeast(1)
                fun logical(x: Float)=(if(rtl) size.width-x else x)-padding
                val initial=current
                val gesture=RangeGesture(initial,maximum,width,logical(down.position.x),24.dp.toPx())
                var last=initial
                var dragging=false
                while(true) {
                    val event=awaitPointerEvent()
                    val pointer=event.changes.firstOrNull { it.id == down.id } ?: break
                    if(pointer.isConsumed || event.changes.size > 1) break
                    val delta=pointer.position-down.position
                    if(!dragging) {
                        if(abs(delta.y)>slop && abs(delta.y)>abs(delta.x)) break
                        dragging=abs(delta.x)>slop
                    }
                    if(dragging || !pointer.pressed) {
                        pointer.consume()
                        val next=gesture.move(logical(pointer.position.x),tap=!dragging)
                        if(next != last) {
                            draggingStart=next.start != last.start
                            change(next)
                            last=next
                        }
                    }
                    if(!pointer.pressed) break
                }
                draggingStart=null
            }
        } finally { draggingStart=null }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().height(52.dp).testTag("save-range-slider").then(gestures),
        contentAlignment=Alignment.CenterStart) {
        val density=LocalDensity.current
        val pad=with(density) { inset.roundToPx() }
        val width=(constraints.maxWidth-2*pad).coerceAtLeast(1)
        fun position(seconds: Long)=(width*(seconds.toDouble()/maximum)).roundToInt()
        val start=position(selection.start)
        val end=position(selection.end)
        Box(Modifier.padding(horizontal=inset).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))
            .background(colors.onSurface.copy(alpha=.15f)).testTag("save-range-track")) {
            Box(Modifier.offset { IntOffset(start,0) }.width(with(density) { (end-start).coerceAtLeast(1).toDp() })
                .fillMaxHeight().background(tint))
        }
        @Composable fun grip(first: Boolean) {
            val seconds=if(first) selection.start else selection.end
            val name=if(first) "開始" else "終了"
            val limit=if(first) 0f..(selection.end-1).toFloat() else (selection.start+1).toFloat()..maximum.toFloat()
            fun seek(value: Float): Boolean {
                if(!enabled || !value.isFinite()) return false
                val next=selection.adjust(first,value.roundToLong(),maximum)
                if(selection == next) return false
                onChange(next)
                return true
            }
            Box(Modifier.offset { IntOffset(position(seconds)+pad-24.dp.roundToPx(),0) }
                .size(48.dp).semantics {
                    contentDescription=name+"時刻の調整"
                    stateDescription=saveTimeText(seconds)
                    progressBarRangeInfo=ProgressBarRangeInfo(seconds.toFloat(),limit)
                    if(!enabled) disabled()
                    setProgress { seek(it) }
                }.onKeyEvent {
                    if(it.type != KeyEventType.KeyDown || it.key !in listOf(Key.DirectionLeft,Key.DirectionRight)) false
                    else seek((seconds+if((it.key == Key.DirectionRight) != rtl) 1 else -1).toFloat())
                }.focusable(enabled),contentAlignment=Alignment.Center) {
                // The grip sits outside the clip. Its inside edge marks the exact cut.
                Box(Modifier.offset(x=if(first) (-7).dp else 7.dp).width(14.dp)
                    .height(if(draggingStart == first) 42.dp else 34.dp)
                    .background(tint,RoundedCornerShape(5.dp)),contentAlignment=Alignment.Center) {
                    Box(Modifier.size(2.dp,14.dp).background(colors.surface,RoundedCornerShape(1.dp)))
                }
                Box(Modifier.size(2.dp,24.dp).background(tint)
                    .testTag(if(first) "save-range-start" else "save-range-end"))
            }
        }
        grip(true)
        grip(false)
    }
}
