package io.github.l1zerox.pandora

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.util.concurrent.CancellationException

class SaveFoldersTest {
    @get:Rule val temp=TemporaryFolder()

    @Test fun oldPreferencesUseBothOriginalDownloadPaths() {
        val folders=readSaveFolders(null)
        assertNull(folders.forFormat("MP4"))
        assertNull(folders.forFormat("MP3"))
        assertEquals("内部ストレージ/Download/YoutubePandora!/mp4/",saveLocationLabel("MP4",folders.video))
        assertEquals("内部ストレージ/Download/YoutubePandora!/mp3/",saveLocationLabel("MP3",folders.audio))
    }

    @Test fun separateFoldersSurviveReloadAndCanBeResetIndependently() {
        val videos=SaveFolder("content://test/tree/videos","動画")
        val music=SaveFolder("content://test/tree/music","音楽")
        val configured=SaveFolders().withFolder("MP4",videos).withFolder("MP3",music)
        val reloaded=readSaveFolders(JSONObject(configured.json().toString()))
        assertEquals(videos,reloaded.forFormat("MP4"))
        assertEquals(music,reloaded.forFormat("MP3"))
        assertEquals(SaveFolders(audio=music),readSaveFolders(reloaded.withFolder("MP4",null).json()))
        assertEquals(SaveFolders(video=videos),readSaveFolders(reloaded.withFolder("MP3",null).json()))
    }

    @Test fun invalidDestinationDoesNotDiscardTheOtherFormat() {
        val folders=readSaveFolders(JSONObject("""{"video":{"uri":"file:///storage/example"},"audio":{"uri":"content://test/tree/music","name":"音楽"}}"""))
        assertNull(folders.forFormat("MP4"))
        assertEquals("音楽",folders.forFormat("MP3")?.name)
    }

    @Test fun writeChecksCancellationBetweenBuffersAndCopiesAllBytesWhenResumed() {
        val bytes=ByteArray(700_000) { (it % 239).toByte() }
        val file=temp.newFile().apply { writeBytes(bytes) }
        val output=ByteArrayOutputStream()
        val cancelled=runCatching {
            copySavedMedia(file,output) { if(output.size() > 0) throw CancellationException() }
        }.exceptionOrNull()
        assertTrue(cancelled is CancellationException)
        assertTrue(output.size() in 1 until bytes.size)
        output.reset()
        copySavedMedia(file,output) {}
        assertArrayEquals(bytes,output.toByteArray())
    }
}
