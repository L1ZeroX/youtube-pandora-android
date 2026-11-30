package io.github.l1zerox.pandora

import androidx.compose.ui.graphics.Color
import org.junit.Assert.*
import org.junit.Test
import java.util.Locale

class AudioDetailsTest {
    @Test fun detectsSourceCodecInsteadOfContainerOrFileTitle() {
        assertEquals("AAC",sourceAudioDetails("audio/mp4a-latm","audio/mp4",48000,0).format)
        assertEquals("ALAC",sourceAudioDetails("audio/alac","audio/mp4",96000,24).format)
        assertEquals("Opus",sourceAudioDetails("audio/opus","application/ogg",48000,0).format)
        assertEquals("Vorbis",sourceAudioDetails("audio/vorbis","application/ogg",44100,0).format)
    }
    @Test fun recognizesNormalizedMimeTypesAndSourcePcmContainers() {
        assertEquals("MP3",sourceAudioDetails(" Audio/MPEG; charset=binary ",null,44100,0).format)
        assertEquals("WAV",sourceAudioDetails("audio/raw","audio/x-wav",44100,16).format)
        assertEquals("AIFF",sourceAudioDetails("audio/raw","audio/x-aiff",44100,24).format)
        assertEquals("PCM",sourceAudioDetails("audio/raw",null,44100,32).format)
        assertEquals("FLAC",sourceAudioDetails(null,"audio/x-flac",96000,24).format)
    }
    @Test fun containerOnlyOggDoesNotGuessVorbisOrOpus() {
        assertEquals("OGG",sourceAudioDetails(null,"application/ogg",0,0).format)
        assertEquals("M4A",sourceAudioDetails(null,"audio/mp4",0,0).format)
        assertEquals("",sourceAudioDetails("audio/unknown","video/mp4",0,0).format)
    }
    @Test fun lossyFilesDoNotInventABitDepth() {
        for(mime in listOf("audio/mpeg","audio/aac","audio/opus")) {
            val details=sourceAudioDetails(mime,null,48000,0)
            assertEquals(0,details.bitsPerSample)
            assertEquals("— bit",details.labels[2].text)
        }
    }
    @Test fun preservesSourceSampleRateAndDepthWithoutRounding() {
        val details=sourceAudioDetails("audio/flac",null,88200,24)
        assertEquals(88200,details.sampleRate)
        assertEquals(24,details.bitsPerSample)
        assertEquals(listOf("FLAC","88.2 kHz","24 bit"),details.labels.map { it.text })
        assertEquals("22.05 kHz",AudioDetails("MP3",22050).labels[1].text)
        assertEquals("44.101 kHz",AudioDetails("FLAC",44101,24).labels[1].text)
        assertEquals("0.001 kHz",AudioDetails("PCM",1,16).labels[1].text)
    }
    @Test fun missingAndInvalidMetadataHasExplicitNeutralPlaceholders() {
        assertEquals(AudioDetails(),sourceAudioDetails(null,null,-1,0))
        assertEquals(AudioDetails(),sourceAudioDetails(null,null,Int.MAX_VALUE,128))
        assertEquals(listOf("形式 —","— kHz","— bit"),AudioDetails().labels.map { it.text })
        assertTrue(AudioDetails().labels.all { it.tone == AudioInfoTone.CHARCOAL })
    }
    @Test fun rateLabelUsesUnambiguousKilohertzUnitsAcrossDeviceLocales() {
        val previous=Locale.getDefault()
        try {
            Locale.setDefault(Locale.GERMANY)
            assertEquals("44.1 kHz",AudioDetails("MP3",44100).labels[1].text)
            assertEquals("48 kHz",AudioDetails("AAC",48000).labels[1].text)
            assertEquals("96 kHz",AudioDetails("FLAC",96000,24).labels[1].text)
        } finally { Locale.setDefault(previous) }
    }
    @Test fun formatAndRateColorsChangeIndependently() {
        assertNotEquals(AudioDetails("MP3",44100).labels[0].tone,AudioDetails("FLAC",44100).labels[0].tone)
        assertEquals(AudioDetails("MP3",44100).labels[1].tone,AudioDetails("FLAC",44100).labels[1].tone)
        val expected=listOf(22050 to AudioInfoTone.RED,44100 to AudioInfoTone.GREEN,48000 to AudioInfoTone.BLUE,
            88200 to AudioInfoTone.PURPLE,96000 to AudioInfoTone.PURPLE,192000 to AudioInfoTone.YELLOW,384000 to AudioInfoTone.ORANGE)
        expected.forEach { (rate,tone) -> assertEquals(tone,AudioDetails("FLAC",rate,24).labels[1].tone) }
    }
    @Test fun bitDepthUsesItsOwnColor() {
        assertEquals(AudioInfoTone.WHITE,AudioDetails("WAV",44100,16).labels[2].tone)
        assertEquals(AudioInfoTone.BLUE,AudioDetails("FLAC",96000,24).labels[2].tone)
        assertEquals(AudioInfoTone.PURPLE,AudioDetails("WAV",96000,32).labels[2].tone)
    }
    @Test fun everyLabelHasReadableTextForBothDarkAndBrightArtwork() {
        for(tone in AudioInfoTone.entries) {
            val background=audioInfoColor(tone)
            assertEquals(1f,background.alpha)
            val text=libraryTextColor(background)
            assertTrue("$tone contrast",libraryContrast(text,background) >= 4.5f)
            assertTrue(text == Color.White || text == Color.Black)
        }
    }
}
