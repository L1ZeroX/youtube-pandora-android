package io.github.l1zerox.pandora

import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class RangePreviewLoaderTest {
    private val tile=StoryboardTile("a",0,0,16,9)
    private fun decode()=Bitmap.createBitmap(16,9,Bitmap.Config.ARGB_8888)

    @Test fun distinctSheetsStartBeforeEitherCompletes()=runBlocking {
        val started=CountDownLatch(2)
        val images=RangePreviewImages({
            started.countDown()
            check(started.await(5,TimeUnit.SECONDS))
            byteArrayOf()
        },{ _,_->decode() })
        val first=async { images.frame(tile) }
        val second=async { images.frame(tile.copy(url="b")) }
        assertNotSame(first.await(),second.await())
    }

    @Test fun handlesShareSheetAndDecodedFramesUntilInvalidated()=runBlocking {
        val fetches=AtomicInteger()
        val decodes=AtomicInteger()
        val images=RangePreviewImages({ fetches.incrementAndGet(); byteArrayOf() },
            { _,_->decodes.incrementAndGet(); decode() })
        val frames=List(12) { async { images.frame(tile) } }.awaitAll()
        images.frame(tile.copy(left=16))
        assertSame(frames.first(),images.frame(tile))
        assertEquals(1,fetches.get())
        assertEquals(2,decodes.get())
        images.invalidate(SaveRangeStoryboard(16,9,2,1,1.0,2.0,listOf(StoryboardSheet("a",0.0,2.0,2))))
        assertNotSame(frames.first(),images.frame(tile))
        assertEquals(2,fetches.get())
    }

    @Test fun fullDiscoveryPrimesShortLinksWithoutRunningAnotherExtractor()=runBlocking {
        val loader=NetworkRangePreviewLoader(ApplicationProvider.getApplicationContext())
        val video=Video("one","https://www.youtube.com/watch?v=AbCd_12-345","One",duration=2.0)
        val json=JSONObject("""{"duration":2,"formats":[{"protocol":"mhtml","width":16,"height":9,
            "columns":2,"rows":1,"fps":1,"url":"https://example.com/",
            "fragments":[{"url":"a.jpg","duration":2}]}]}""")
        NetworkRangePreviewLoader.rememberDiscovery(video,json)
        try {
            val board=loader.storyboard(video.copy(url="https://youtu.be/AbCd_12-345?si=sample"))
            assertEquals("https://example.com/a.jpg",board?.tile(1)?.url)
        } finally { loader.invalidate(video) }
    }
}
