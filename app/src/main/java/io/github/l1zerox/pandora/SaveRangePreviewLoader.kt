package io.github.l1zerox.pandora

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.os.SystemClock
import android.util.LruCache
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID

internal interface RangePreviewLoader {
    suspend fun storyboard(video: Video): SaveRangeStoryboard?
    suspend fun frame(tile: StoryboardTile): Bitmap
    fun invalidate(video: Video) {}
}

internal class NetworkRangePreviewLoader(context: Context): RangePreviewLoader {
    private val app=context.applicationContext
    override suspend fun storyboard(video: Video): SaveRangeStoryboard? = metadataLock.withLock {
        if(isSpotifySource(video.url,video.site)) return@withLock null
        val key=mediaIdentity(video.url)
        cached(key)?.let { return@withLock it }
        val id="range-preview-${UUID.randomUUID()}"
        val source=try {
            withTimeout(35_000) { runInterruptible(Dispatchers.IO) {
                YoutubeDL.init(app)
                BundledExtractor.install(app) { if(Thread.currentThread().isInterrupted) throw InterruptedException() }
                val request=YoutubeDLRequest(video.url).apply {
                    addOption("--match-filter",downloadSourceFilter)
                    addOption("--dump-single-json"); addOption("--skip-download"); addOption("--no-playlist")
                    addOption("--ignore-no-formats-error"); addOption("--no-warnings"); addOption("--no-progress")
                    // Only the image formats are needed. Leave actual download requests unchanged.
                    if(youtubeVideoId(video.url) != null)
                        addOption("--extractor-args","youtube:skip=hls,dash,translated_subs;player_skip=initial_data")
                    addOption("--socket-timeout","10"); addOption("--retries","1"); addOption("--extractor-retries","1")
                }
                val output=YoutubeDL.execute(request,id).out
                check(output.length <= 8*1024*1024)
                parseSaveRangeStoryboard(JSONObject(output))
            } }
        } finally {
            // This request has its own ID: never use Engine.cancel(), which also stops download descendants.
            withContext(NonCancellable+Dispatchers.IO) { YoutubeDL.destroyProcessById(id) }
        }
        currentCoroutineContext().ensureActive()
        if(source != null) remember(key,source)
        source
    }
    override fun invalidate(video: Video) {
        val old=metadata.remove(mediaIdentity(video.url))
        old?.second?.let { images.invalidate(it) }
    }
    override suspend fun frame(tile: StoryboardTile): Bitmap = images.frame(tile)

    companion object {
        private val metadataLock=Mutex()
        private val metadata=LruCache<String,Pair<Long,SaveRangeStoryboard>>(16)
        private val images=RangePreviewImages()
        private fun cached(key: String) = metadata.get(key)?.takeIf {
            SystemClock.elapsedRealtime()-it.first < 300_000
        }?.second

        private fun remember(key: String, board: SaveRangeStoryboard) {
            metadata.put(key,SystemClock.elapsedRealtime() to board)
        }

        fun rememberDiscovery(video: Video, json: JSONObject) {
            // Malformed optional images must never fail the queue or its download.
            val board=runCatching { parseSaveRangeStoryboard(json) }.getOrNull() ?: return
            remember(mediaIdentity(video.url),board)
        }
    }
}

/** Both handles can load different sheets in parallel. Share work if they land on the same one. */
internal class RangePreviewImages(
    private val fetch: (String)->ByteArray = ::fetchSheet,
    private val decode: (ByteArray,StoryboardTile)->Bitmap = ::decodeStoryboardTile
) {
    private val sheets=object: LruCache<String,ByteArray>(8*1024*1024) {
        override fun sizeOf(key: String,value: ByteArray)=value.size
    }
    private val frames=object: LruCache<StoryboardTile,Bitmap>(2*1024*1024) {
        override fun sizeOf(key: StoryboardTile,value: Bitmap)=value.allocationByteCount
    }
    private class Gate(val mutex: Mutex=Mutex(),var users: Int=0)
    private val gates=mutableMapOf<String,Gate>()

    suspend fun frame(tile: StoryboardTile): Bitmap {
        frames.get(tile)?.let { return it }
        val gate=synchronized(gates) { gates.getOrPut(tile.url) { Gate() }.also { it.users++ } }
        try {
            return gate.mutex.withLock {
                frames.get(tile) ?: runInterruptible(Dispatchers.IO) {
                    val bytes=sheets.get(tile.url) ?: fetch(tile.url).also { sheets.put(tile.url,it) }
                    decode(bytes,tile).also { frames.put(tile,it) }
                }
            }
        } finally {
            synchronized(gates) { if(--gate.users == 0) gates.remove(tile.url) }
        }
    }
    fun invalidate(board: SaveRangeStoryboard) {
        val urls=board.sheets.mapTo(hashSetOf()) { it.url }
        urls.forEach { sheets.remove(it) }
        frames.snapshot().keys.filter { it.url in urls }.forEach { frames.remove(it) }
    }
}

private fun fetchSheet(url: String): ByteArray {
    val connection=URL(url).openConnection() as HttpURLConnection
    try {
        connection.connectTimeout=8000; connection.readTimeout=8000
        connection.setRequestProperty("User-Agent","Mozilla/5.0")
        require(connection.responseCode == 200)
        require(connection.contentLengthLong <= 4*1024*1024)
        val deadline=SystemClock.elapsedRealtime()+15_000
        return connection.inputStream.use { input -> ByteArrayOutputStream().use { output ->
            val buffer=ByteArray(16384)
            while(true) {
                if(Thread.currentThread().isInterrupted) throw InterruptedException()
                check(SystemClock.elapsedRealtime() < deadline)
                val count=input.read(buffer); if(count < 0) break
                check(output.size()+count <= 4*1024*1024)
                output.write(buffer,0,count)
            }
            output.toByteArray()
        } }
    } finally { connection.disconnect() }
}

/** Decode just the selected cell, avoiding a full-resolution sprite bitmap for every drag event. */
@Suppress("DEPRECATION")
internal fun decodeStoryboardTile(bytes: ByteArray,tile: StoryboardTile): Bitmap {
    val bounds=BitmapFactory.Options().apply { inJustDecodeBounds=true }
    BitmapFactory.decodeByteArray(bytes,0,bytes.size,bounds)
    require(bounds.outWidth > 0 && bounds.outHeight > 0 && bounds.outWidth.toLong()*bounds.outHeight <= 4_000_000)
    require(tile.width in 1..640 && tile.height in 1..640 && tile.left >= 0 && tile.top >= 0 &&
        tile.left.toLong()+tile.width <= bounds.outWidth && tile.top.toLong()+tile.height <= bounds.outHeight)
    val decoder=requireNotNull(BitmapRegionDecoder.newInstance(bytes,0,bytes.size,false))
    try {
        return requireNotNull(decoder.decodeRegion(Rect(tile.left,tile.top,tile.left+tile.width,tile.top+tile.height),
            BitmapFactory.Options().apply { inPreferredConfig=Bitmap.Config.ARGB_8888 }))
    } finally { decoder.recycle() }
}
