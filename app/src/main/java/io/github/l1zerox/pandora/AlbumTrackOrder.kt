package io.github.l1zerox.pandora

/** Missing/deleted members are ignored; newly imported tracks follow the saved ones in natural order. */
internal fun orderedAlbumTracks(tracks: List<LibraryEntry>, order: List<String>): List<LibraryEntry> {
    val ranks=order.distinct().withIndex().associate { it.value to it.index }
    return tracks.sortedBy { ranks[it.uri] ?: Int.MAX_VALUE }
}
internal fun moveAlbumTrack(order: List<String>, source: String, target: String): List<String> {
    val from=order.indexOf(source); val to=order.indexOf(target)
    if(from < 0 || to < 0 || from == to) return order
    return order.toMutableList().apply { add(to,removeAt(from)) }
}
internal data class AlbumDragSlot(val uri: String, val index: Int, val top: Int, val height: Int)
internal fun albumDragTarget(uri: String, top: Float, height: Int, slots: List<AlbumDragSlot>): AlbumDragSlot? {
    if(!top.isFinite() || height <= 0) return null
    val center=top+height/2f
    return slots.firstOrNull { it.uri != uri && center >= it.top && center < it.top.toLong()+it.height }
}
internal fun albumDragEdgeScroll(pointer: Float, start: Int, end: Int, edge: Float, step: Float): Float {
    if(!pointer.isFinite() || !edge.isFinite() || !step.isFinite() || end <= start || edge <= 0 || step <= 0) return 0f
    val band=minOf(edge,(end-start)/2f)
    return when {
        pointer < start+band -> -((start+band-pointer)/band).coerceIn(0f,1f)*step
        pointer > end-band -> ((pointer-end+band)/band).coerceIn(0f,1f)*step
        else -> 0f
    }
}
