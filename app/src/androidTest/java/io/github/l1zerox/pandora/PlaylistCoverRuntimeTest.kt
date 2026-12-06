package io.github.l1zerox.pandora

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.util.UUID

class PlaylistCoverRuntimeTest {
    @Test fun collageAndCroppedCustomCoverSurviveRenameAndReset() = runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val marker=UUID.randomUUID().toString()
        val tracks=(1..4).map { LibraryEntry("content://playlist-test/$marker/$it","Song $it","audio/mpeg") }
        val colors=listOf(Color.RED,Color.GREEN,Color.BLUE,Color.YELLOW)
        val list=LibraryExtras.create(marker,tracks.map { it.uri })
        val coverKey=playlistArtworkKey(list)
        val sample=Bitmap.createBitmap(120,80,Bitmap.Config.ARGB_8888)
        fun assertCollage(cover: Bitmap) {
            assertEquals(cover.width,cover.height)
            assertTrue(Color.red(cover.getPixel(60,60))>230)
            assertTrue(Color.green(cover.getPixel(190,60))>230)
            assertTrue(Color.blue(cover.getPixel(60,190))>230)
            val fourth=cover.getPixel(190,190)
            assertTrue(Color.red(fourth)>230 && Color.green(fourth)>230)
        }
        try {
            tracks.zip(colors).forEach { (track,color) ->
                sample.eraseColor(color)
                LibraryArtwork.set(trackArtworkKey(track.uri),saveCroppedArtwork(context,sample,ArtworkCrop()))
            }
            assertCollage(loadPlaylistCover(context,list,tracks)!!)
            sample.eraseColor(Color.MAGENTA)
            LibraryArtwork.set(coverKey,saveCroppedArtwork(context,sample,ArtworkCrop(2f)))
            LibraryExtras.rename(list,"Test $marker")
            LibraryArtwork.init(context)
            val custom=loadPlaylistCover(context,list,tracks)!!
            assertEquals(custom.width,custom.height)
            val pixel=custom.getPixel(20,20)
            assertTrue(Color.red(pixel)>230 && Color.blue(pixel)>230 && Color.green(pixel)<30)
            LibraryArtwork.set(coverKey,null)
            assertCollage(loadPlaylistCover(context,list,tracks)!!)
        } finally {
            LibraryExtras.deletePlaylist(list)
            tracks.forEach { LibraryArtwork.set(trackArtworkKey(it.uri),null) }
            sample.recycle()
        }
    }
}
