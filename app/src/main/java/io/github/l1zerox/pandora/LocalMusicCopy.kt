package io.github.l1zerox.pandora

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.core.net.toUri
import java.net.URI
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

private const val MUSIC_FOLDER = "Music/YoutubePandora/"
private val copyLock = Mutex()

// Only explicit local audio selections. Never read a streaming URL, cloud or Spotify provider.
internal fun LibraryEntry.localAudioExtension(): String? {
    val source = runCatching { URI(uri) }.getOrNull() ?: return null
    if (source.scheme != "content" || source.rawAuthority !in setOf(
            "media","com.android.externalstorage.documents","com.android.providers.media.documents",
            "com.android.providers.downloads.documents")) return null
    return when (mime.lowercase()) {
        "audio/mp3", "audio/mpeg" -> "mp3"
        "audio/mp4", "audio/x-m4a" -> "m4a"
        "audio/flac", "audio/x-flac" -> "flac"
        "audio/wav", "audio/x-wav" -> "wav"
        "audio/ogg" -> "ogg"
        "audio/aac" -> "aac"
        "audio/opus" -> "opus"
        else -> null
    }
}

internal fun LibraryEntry.localAudioName(extension: String): String {
    val stem = safeName(title).take(42).trim('.',' ').ifBlank { "Music" }
    val suffix = UUID.nameUUIDFromBytes(uri.toByteArray()).toString().take(12)
    return "$stem [$suffix].$extension"
}

internal enum class MusicCopyResult { COPIED, EXISTS }

/** Publish a new file only after copying succeeds. Do not move, replace, or delete the source. */
internal suspend fun copyLocalSong(context: Context, entry: LibraryEntry): MusicCopyResult = withContext(Dispatchers.IO) {
    copyLock.withLock {
        val extension = requireNotNull(entry.localAudioExtension())
        val source = entry.uri.toUri()
        val resolver = context.contentResolver
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val name = entry.localAudioName(extension)
        val mediaUri = if (source.authority == "media") source else runCatching {
            MediaStore.getMediaUri(context,source)
        }.getOrNull()
        val alreadyMusic = mediaUri?.let {
            runCatching {
                resolver.query(it,arrayOf(MediaStore.MediaColumns.RELATIVE_PATH),null,null,null)?.use { cursor ->
                    cursor.moveToFirst() && cursor.getString(0).orEmpty().startsWith("Music/",ignoreCase=true)
                }
            }.getOrNull()
        } == true
        if (alreadyMusic || resolver.query(collection,arrayOf(MediaStore.MediaColumns._ID),
                "relative_path=? AND _display_name=? AND is_pending=0",arrayOf(MUSIC_FOLDER,name),null)
                ?.use { it.moveToFirst() } == true) return@withLock MusicCopyResult.EXISTS

        val metadata = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME,name)
            put(MediaStore.MediaColumns.RELATIVE_PATH,MUSIC_FOLDER)
            put(MediaStore.MediaColumns.MIME_TYPE,entry.mime)
            put(MediaStore.MediaColumns.IS_PENDING,1)
        }
        val target: Uri = checkNotNull(resolver.insert(collection,metadata))
        check(target != source)
        var published = false
        try {
            val bytes = checkNotNull(resolver.openInputStream(source)).use { input ->
                checkNotNull(resolver.openOutputStream(target)).use { output ->
                    val buffer = ByteArray(65536)
                    var total = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer,0,count)
                        total += count
                    }
                    total
                }
            }
            check(bytes > 0)
            currentCoroutineContext().ensureActive()
            val ready = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING,0) }
            check(resolver.update(target,ready,null,null) == 1)
            published = true
            MusicCopyResult.COPIED
        } finally {
            if (!published) runCatching { resolver.delete(target,null,null) }
        }
    }
}
