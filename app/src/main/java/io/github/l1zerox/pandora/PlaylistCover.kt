package io.github.l1zerox.pandora

import android.graphics.Bitmap
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.core.graphics.createBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun playlistCoverEntries(list: UserPlaylist, entries: Map<String, LibraryEntry>,
    overrides: Map<String, String>, albums: List<UserPlaylist>): List<LibraryEntry> {
    val collections = LibraryCollections(albums=albums)
    return list.uris.asSequence().mapNotNull(entries::get).distinctBy { entry ->
        val custom = libraryArtworkKeys(entry,collections).firstNotNullOfOrNull(overrides::get)
        custom ?: albumNameKey(entry.album).ifBlank { entry.uri }
    }.take(4).toList()
}

private fun coverTile(source: Bitmap): Bitmap {
    val side = minOf(source.width, source.height)
    val left = (source.width - side) / 2
    val top = (source.height - side) / 2
    val tile = createBitmap(256,256)
    Canvas(tile).drawBitmap(source,Rect(left,top,left+side,top+side),Rect(0,0,256,256),Paint(Paint.FILTER_BITMAP_FLAG))
    return tile
}

internal suspend fun loadPlaylistCover(context: Context, id: String, members: List<LibraryEntry>): Bitmap? = withContext(Dispatchers.IO) {
    LibraryArtwork.file(playlistArtworkKey(id))?.let { file ->
        runCatching { loadArtworkBitmap(context,file.toUri(),512) }.getOrNull()?.let { return@withContext it }
    }
    val tiles = members.mapNotNull { LibraryRepository.artwork(context,it)?.let(::coverTile) }
    if (tiles.size < 2) return@withContext tiles.firstOrNull()
    val result = createBitmap(256,256)
    val canvas = Canvas(result)
    val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    val positions = when (tiles.size) {
        2 -> listOf(Rect(0,0,128,256),Rect(128,0,256,256))
        3 -> listOf(Rect(0,0,128,256),Rect(128,0,256,128),Rect(128,128,256,256))
        else -> listOf(Rect(0,0,128,128),Rect(128,0,256,128),Rect(0,128,128,256),Rect(128,128,256,256))
    }
    tiles.zip(positions).forEach { (tile,dest) ->
        val crop = if (dest.height() > dest.width()) Rect(64,0,192,256) else Rect(0,0,256,256)
        canvas.drawBitmap(tile,crop,dest,paint)
    }
    result
}

@Composable
internal fun PlaylistCover(list: UserPlaylist, entries: Map<String, LibraryEntry>, modifier: Modifier) {
    val context = LocalContext.current
    val overrides by LibraryArtwork.state.collectAsStateWithLifecycle()
    val data by LibraryExtras.state.collectAsStateWithLifecycle()
    val members = remember(list.uris,entries,overrides,data.albums) {
        playlistCoverEntries(list,entries,overrides,data.albums)
    }
    val cover by rememberArtworkResult(listOf(list.id,overrides,members,data.albums)) {
        loadPlaylistCover(context,list.id,members)
    }
    Box(modifier.clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment=Alignment.Center) {
        cover?.let { Image(it.asImageBitmap(),null,Modifier.fillMaxSize()) }
            ?: Text("♫",color=MaterialTheme.colorScheme.onSecondaryContainer)
    }
}
