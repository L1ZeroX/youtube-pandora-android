package io.github.l1zerox.pandora

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

class MusicAudioDetailsTest {
    @get:Rule val screen=createComposeRule()

    @Test fun readsRealWavSourceHeadersAndHandlesMissingFiles() = runBlocking {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val file=File(context.cacheDir,"audio-info-${System.nanoTime()}.wav")
        val rate=44100; val bytes=rate*2
        val header=ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
            .put("RIFF".toByteArray()).putInt(bytes+36).put("WAVEfmt ".toByteArray()).putInt(16)
            .putShort(1).putShort(1).putInt(rate).putInt(rate*2).putShort(2).putShort(16)
            .put("data".toByteArray()).putInt(bytes).array()
        try {
            file.outputStream().use { it.write(header); it.write(ByteArray(bytes)) }
            val details=readAudioDetails(context,file.toURI().toString())
            assertEquals("WAV",details.format)
            assertEquals(rate,details.sampleRate)
            if(Build.VERSION.SDK_INT >= 31) assertEquals(16,details.bitsPerSample)
            file.delete()
            val missing=readAudioDetails(context,file.toURI().toString())
            assertEquals(0,missing.sampleRate)
            assertEquals(0,missing.bitsPerSample)
        } finally { file.delete() }
    }

    @Test fun changingTrackClearsOldLabelsAndRejectsALatePreviousResult() {
        var uri by mutableStateOf("first")
        val pending=mapOf("first" to CompletableDeferred<AudioDetails>(),"second" to CompletableDeferred(),"third" to CompletableDeferred())
        val started=mutableSetOf<String>()
        screen.setContent {
            MaterialTheme {
                val details by rememberAudioDetails(uri) { source ->
                    started+=source
                    // Simulate a native metadata call that finishes even after coroutine cancellation.
                    withContext(NonCancellable) { pending.getValue(source).await() }
                }
                AudioDetailsLabels(details)
            }
        }
        screen.waitUntil { "first" in started }
        pending.getValue("first").complete(AudioDetails("MP3",44100))
        screen.onNodeWithText("MP3").assertExists()
        screen.runOnIdle { uri="second" }
        screen.waitUntil { "second" in started }
        screen.onNodeWithText("MP3").assertDoesNotExist()
        screen.onNodeWithText("— kHz").assertExists()
        screen.runOnIdle { uri="third" }
        screen.waitUntil { "third" in started }
        pending.getValue("third").complete(AudioDetails("FLAC",96000,24))
        screen.onNodeWithText("FLAC").assertExists()
        pending.getValue("second").complete(AudioDetails("AAC",48000))
        screen.waitForIdle()
        screen.onNodeWithText("FLAC").assertExists()
        screen.onNodeWithText("AAC").assertDoesNotExist()
    }
}
