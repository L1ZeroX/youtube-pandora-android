package io.github.l1zerox.pandora

import java.util.Locale
import java.math.BigDecimal

internal enum class AudioInfoTone { RED, GREEN, CHARCOAL, BLUE, WHITE, YELLOW, ORANGE, PURPLE }
internal data class AudioInfoLabel(val text: String, val tone: AudioInfoTone)
internal data class AudioDetails(val format: String = "", val sampleRate: Int = 0, val bitsPerSample: Int = 0) {
    val labels: List<AudioInfoLabel> get() = listOf(
        AudioInfoLabel(format.ifBlank { "形式 —" },when(format) {
            "MP3" -> AudioInfoTone.RED
            "AAC", "M4A" -> AudioInfoTone.ORANGE
            "FLAC" -> AudioInfoTone.GREEN
            "ALAC" -> AudioInfoTone.PURPLE
            "WAV", "PCM" -> AudioInfoTone.BLUE
            "Vorbis", "Opus", "OGG" -> AudioInfoTone.YELLOW
            "AIFF" -> AudioInfoTone.WHITE
            else -> AudioInfoTone.CHARCOAL
        }),
        AudioInfoLabel(if(sampleRate > 0) "${BigDecimal.valueOf(sampleRate.toLong(),3).stripTrailingZeros().toPlainString()} kHz" else "— kHz",when {
            sampleRate <= 0 -> AudioInfoTone.CHARCOAL
            sampleRate < 44_100 -> AudioInfoTone.RED
            sampleRate < 48_000 -> AudioInfoTone.GREEN
            sampleRate < 88_200 -> AudioInfoTone.BLUE
            sampleRate <= 96_000 -> AudioInfoTone.PURPLE
            sampleRate <= 192_000 -> AudioInfoTone.YELLOW
            else -> AudioInfoTone.ORANGE
        }),
        AudioInfoLabel(if(bitsPerSample > 0) "$bitsPerSample bit" else "— bit",when {
            bitsPerSample <= 0 -> AudioInfoTone.CHARCOAL
            bitsPerSample <= 16 -> AudioInfoTone.WHITE
            bitsPerSample <= 24 -> AudioInfoTone.BLUE
            bitsPerSample <= 32 -> AudioInfoTone.PURPLE
            else -> AudioInfoTone.YELLOW
        })
    )
}

/** Source metadata only: no guessed bit depth from bitrate or a decoder's output format. */
internal fun sourceAudioDetails(trackMime: String?, containerMime: String?, sampleRate: Int, bitsPerSample: Int): AudioDetails {
    fun mime(value: String?)=value.orEmpty().substringBefore(';').trim().lowercase(Locale.ROOT)
    val container=mime(containerMime)
    val track=mime(trackMime)
    val format=when(track.ifBlank { container }) {
        "audio/mpeg", "audio/mp3", "audio/x-mp3" -> "MP3"
        "audio/mp4a-latm", "audio/aac", "audio/aac-adts" -> "AAC"
        "audio/mp4", "audio/x-m4a" -> "M4A"
        "audio/flac", "audio/x-flac" -> "FLAC"
        "audio/alac", "audio/x-alac" -> "ALAC"
        "audio/wav", "audio/wave", "audio/x-wav", "audio/vnd.wave" -> "WAV"
        "audio/raw" -> when(container) {
            "audio/wav", "audio/wave", "audio/x-wav", "audio/vnd.wave" -> "WAV"
            "audio/aiff", "audio/x-aiff" -> "AIFF"
            else -> "PCM"
        }
        "audio/vorbis" -> "Vorbis"
        "audio/ogg", "application/ogg" -> "OGG"
        "audio/opus" -> "Opus"
        "audio/aiff", "audio/x-aiff" -> "AIFF"
        "audio/amr", "audio/3gpp", "audio/amr-wb" -> "AMR"
        "audio/ac3" -> "AC-3"
        "audio/eac3", "audio/eac3-joc" -> "E-AC-3"
        else -> ""
    }
    return AudioDetails(format,sampleRate.takeIf { it in 1..768_000 } ?: 0,bitsPerSample.takeIf { it in 1..64 } ?: 0)
}
