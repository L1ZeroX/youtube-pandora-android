package io.github.l1zerox.pandora

import android.content.Context
import android.media.AudioFormat
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.os.Build
import androidx.core.net.toUri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** Reads headers on IO once per selected URI; never decodes or reconfigures playback. */
internal suspend fun readAudioDetails(context: Context, source: String): AudioDetails = withContext(Dispatchers.IO) {
    if(source.isBlank()) return@withContext AudioDetails()
    val uri=source.toUri()
    var container=runCatching { context.contentResolver.getType(uri) }.getOrNull()
    var mime: String?=null
    var rate=0
    var bits=0
    val extractor=MediaExtractor()
    try {
        extractor.setDataSource(context,uri,null)
        for(index in 0 until extractor.trackCount) {
            val format=extractor.getTrackFormat(index)
            val track=format.getString(MediaFormat.KEY_MIME).orEmpty()
            if(!track.startsWith("audio/")) continue
            mime=track
            rate=format.integerOrZero(MediaFormat.KEY_SAMPLE_RATE)
            // This is an extracted raw source track, not a lossy decoder's PCM output.
            val encoding=format.integerOrZero(MediaFormat.KEY_PCM_ENCODING)
            if(track == "audio/raw") bits=when(encoding) {
                AudioFormat.ENCODING_PCM_8BIT -> 8
                AudioFormat.ENCODING_PCM_16BIT -> 16
                AudioFormat.ENCODING_PCM_FLOAT -> 32
                else -> if(Build.VERSION.SDK_INT >= 31) when(encoding) {
                    AudioFormat.ENCODING_PCM_24BIT_PACKED -> 24
                    AudioFormat.ENCODING_PCM_32BIT -> 32
                    else -> 0
                } else 0
            }
            break
        }
    } catch(_: Exception) { /* Metadata below can still identify unsupported extractor formats. */ }
    finally { runCatching { extractor.release() } }
    ensureActive()
    val metadata=MediaMetadataRetriever()
    try {
        metadata.setDataSource(context,uri)
        container=metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE) ?: container
        if(Build.VERSION.SDK_INT >= 31) {
            if(rate <= 0) rate=metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_SAMPLERATE)?.toIntOrNull() ?: 0
            val sourceBits=metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITS_PER_SAMPLE)?.toIntOrNull() ?: 0
            if(sourceBits in 1..64) bits=sourceBits
        }
    } catch(_: Exception) { /* Keep any source track information already read. */ }
    finally { runCatching { metadata.release() } }
    ensureActive()
    sourceAudioDetails(mime,container,rate,bits)
}

private fun MediaFormat.integerOrZero(key: String)=runCatching { getInteger(key) }.getOrDefault(0)
