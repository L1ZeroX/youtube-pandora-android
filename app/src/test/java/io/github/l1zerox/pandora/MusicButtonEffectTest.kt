package io.github.l1zerox.pandora

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import org.junit.Assert.*
import org.junit.Test

class MusicButtonEffectTest {
    @Test fun oldInstallationsAndUnknownStylesUseThePlainButtons() {
        assertEquals(MusicButtonEffect.OFF,MusicButtonEffect.fromId(Preferences().musicButtonEffect))
        assertEquals(MusicButtonEffect.OFF,MusicButtonEffect.fromId("unknown"))
        assertEquals(5,MusicButtonEffect.entries.size)
        MusicButtonEffect.entries.forEach { assertEquals(it,MusicButtonEffect.fromId(it.id)) }
    }

    @Test fun onlyAnActiveBassButtonRequestsExtraAudioAnalysis() {
        for(effect in MusicButtonEffect.entries) {
            val prefs=Preferences(libraryPlayerWave=false,libraryPlayerEffect=PlaybackEffect.BARS.id,musicButtonEffect=effect.id)
            assertEquals(effect==MusicButtonEffect.BASS,playbackBassEnabled(prefs,buttonListening=true))
            assertFalse(playbackBassEnabled(prefs,buttonListening=false))
            assertTrue(playbackBassEnabled(prefs.copy(libraryPlayerWave=true),buttonListening=false))
        }
    }

    @Test fun transportSymbolsHaveContrastAcrossArtworkAndIntermediateColors() {
        for(accent in listOf(Color.Black,Color.White,Color.Gray,Color.Red,Color.Green,Color.Blue,Color(0xFFFA84CC))) {
            val palette=buttonGradient(accent)
            val shades=listOf(palette.base,palette.second,palette.light)
            for(a in shades) for(b in shades) for(step in 0..10) {
                assertTrue(libraryContrast(Color.Black,lerp(a,b,step/10f)) >= 4.5f)
            }
        }
    }
}
