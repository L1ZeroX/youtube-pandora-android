package io.github.l1zerox.pandora

import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ShuffleOrder.DefaultShuffleOrder
import androidx.media3.session.MediaController
import kotlin.random.Random

internal data class MusicQueueSnapshot(
    val entries: List<LibraryEntry> = emptyList(),
    val current: Int = -1,
    val upcoming: List<Int> = emptyList(),
    val shuffled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val canMove: Boolean = false
) {
    val currentEntry get() = entries.getOrNull(current)
    val nextEntries get() = upcoming.map(entries::get)
    val canEdit get() = canMove && upcoming.size > 1 && nextEntries.distinctBy { it.uri }.size == upcoming.size
}

internal fun upcomingQueueIndices(count: Int, current: Int, nextIndex: (Int)->Int): List<Int> {
    if(current !in 0 until count) return emptyList()
    val visited=mutableSetOf(current)
    val upcoming=mutableListOf<Int>()
    var index=nextIndex(current)
    while(index in 0 until count && visited.add(index)) {
        upcoming.add(index)
        index=nextIndex(index)
    }
    return upcoming
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal fun musicQueueSnapshot(player: Player?): MusicQueueSnapshot {
    if(player == null || !player.isCommandAvailable(Player.COMMAND_GET_TIMELINE) ||
        !player.isCommandAvailable(Player.COMMAND_GET_CURRENT_MEDIA_ITEM)) return MusicQueueSnapshot()
    val entries=(0 until player.mediaItemCount).map { index ->
        val entry=player.getMediaItemAt(index).artworkEntry()
        if(entry.title.isBlank()) entry.copy(title="曲名不明") else entry
    }
    val current=player.currentMediaItemIndex
    val timeline=player.currentTimeline
    val repeat=player.repeatMode
    val cycling=if(repeat == Player.REPEAT_MODE_ALL) repeat else Player.REPEAT_MODE_OFF
    val shuffled=player.shuffleModeEnabled
    val upcoming=if(timeline.windowCount == entries.size) upcomingQueueIndices(entries.size,current) {
        timeline.getNextWindowIndex(it,cycling,shuffled)
    } else emptyList()
    val canMove=player.isCommandAvailable(Player.COMMAND_CHANGE_MEDIA_ITEMS) &&
        (!shuffled || player.isCommandAvailable(Player.COMMAND_SET_SHUFFLE_MODE))
    return MusicQueueSnapshot(entries,current,upcoming,shuffled,repeat,canMove)
}

internal data class MusicQueueMove(val from: Int, val to: Int)

/** Move only other entries, keeping the playing item and everything not shown in the draft. */
internal fun musicQueueMoves(count: Int, current: Int, upcoming: List<Int>, desired: List<Int>): List<MusicQueueMove>? {
    val next=upcoming.toSet()
    if(current !in 0 until count || current in next || next.size != upcoming.size ||
        desired.size != next.size || desired.toSet() != next || next.any { it !in 0 until count }) return null
    if(upcoming == desired) return emptyList()
    val remaining=(0 until count).filterNot { it == current || it in next }
    val target=remaining+current+desired
    val working=(0 until count).toMutableList()
    val moves=mutableListOf<MusicQueueMove>()
    fun move(from: Int, to: Int) {
        if(from != to) {
            working.add(to,working.removeAt(from))
            moves.add(MusicQueueMove(from,to))
        }
    }
    for(index in target.indices.reversed()) {
        val item=target[index]
        if(item != current) {
            move(working.indexOf(item),index)
        } else {
            // The suffix is already placed. Move the remaining entries past the current one.
            while(working[index] != current) {
                val from=working.indexOf(current)
                move(from+1,from)
            }
        }
    }
    return moves
}

/** Replace the upcoming slots in the existing permutation, including slots across a repeat-all wrap. */
internal fun editedShuffleOrder(shuffled: List<Int>, current: Int, upcoming: List<Int>, desired: List<Int>): IntArray? {
    val count=shuffled.size
    val anchor=shuffled.indexOf(current)
    if(anchor < 0 || shuffled.toSet().size != count || shuffled.any { it !in 0 until count } ||
        upcoming.size >= count || desired.size != upcoming.size || desired.toSet() != upcoming.toSet()) return null
    val result=shuffled.toIntArray()
    for(i in upcoming.indices) {
        val slot=(anchor+1+i) % count
        if(shuffled[slot] != upcoming[i]) return null
        result[slot]=desired[i]
    }
    return result
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
internal fun applyMusicQueueOrder(player: Player, expected: MusicQueueSnapshot, desired: List<String>): Boolean {
    // The activity controller cannot set ExoPlayer's shuffle permutation. The in-process
    // service checks the draft against its live player on the same application looper.
    if(expected.shuffled && player is MediaController) {
        return player.isConnected && PlaybackRuntime.reorderShuffledQueue?.invoke(expected,desired) == true
    }
    if(!expected.canEdit || musicQueueSnapshot(player) != expected) return false
    val indexByUri=expected.upcoming.associateBy { expected.entries[it].uri }
    val order=desired.map { indexByUri[it] ?: return false }
    if(order == expected.upcoming) return true
    if(expected.shuffled) {
        if(player !is ExoPlayer) return false
        val existing=player.shuffleOrder
        val shuffled=buildList(existing.length) {
            var next=existing.firstIndex
            repeat(existing.length) {
                add(next)
                next=existing.getNextIndex(next)
            }
        }
        val edited=editedShuffleOrder(shuffled,expected.current,expected.upcoming,order) ?: return false
        player.setShuffleOrder(DefaultShuffleOrder(edited,Random.nextLong()))
        return true
    }
    val moves=musicQueueMoves(expected.entries.size,expected.current,expected.upcoming,order) ?: return false
    moves.forEach { player.moveMediaItem(it.from,it.to) }
    return true
}
