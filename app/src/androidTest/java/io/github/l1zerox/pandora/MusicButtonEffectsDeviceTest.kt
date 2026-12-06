package io.github.l1zerox.pandora

import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.media3.ui.R as MediaUiR
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class MusicButtonEffectsDeviceTest {
    @get:Rule val screen=createComposeRule()

    @Test fun playerMenuAppliesEveryStyleAndSavesTheChoice() {
        val original=MusicButtonEffect.fromId(Store.state.value.preferences.musicButtonEffect)
        try {
            screen.setContent { MaterialTheme { MusicPlayerScreen(null,"テスト曲",null,null,"",onBack={},onStop={}) } }
            MusicButtonEffect.entries.forEach { effect ->
                screen.onNodeWithContentDescription("再生メニュー").performClick()
                screen.onNodeWithText("ボタンのエフェクト（実験）").performClick()
                screen.onNodeWithText(effect.label).performClick()
                screen.runOnIdle {
                    assertEquals(effect.id,Store.state.value.preferences.musicButtonEffect)
                    val json=Store.context.getSharedPreferences("pandora",0).getString("preferences","{}")
                    assertEquals(effect.id,JSONObject(json!!).getString("musicButtonEffect"))
                }
            }
        } finally { Store.musicButtonEffect(original) }
    }

    @Test fun allThreeButtonsChangeAppearanceAndKeepSeparateActions() {
        var style by mutableStateOf(MusicButtonEffect.OFF)
        val position=mutableFloatStateOf(.16f)
        var nextEnabled by mutableStateOf(true)
        val taps=mutableListOf<String>()
        screen.setContent { MaterialTheme {
            val palette=musicPalette(Color(0xFFFA84CC))
            val colors=buttonGradient(palette.accent)
            Row {
                MusicTransportButton(MediaUiR.drawable.exo_icon_previous,"前の曲",true,{taps+="前"},palette,style,colors,position)
                MusicTransportButton(MediaUiR.drawable.exo_icon_play,"再生",true,{taps+="再生"},palette,style,colors,position,primary=true)
                MusicTransportButton(MediaUiR.drawable.exo_icon_next,"次の曲",nextEnabled,{taps+="次"},palette,style,colors,position)
            }
        } }
        val buttons=listOf("前の曲","再生","次の曲").map { screen.onNodeWithContentDescription(it) }
        fun samples(button: SemanticsNodeInteraction): List<Color> {
            val image=button.captureToImage().toPixelMap()
            return (1 until image.height step 2).flatMap { y -> (1 until image.width step 2).map { x -> image[x,y] } }
        }
        for(effect in MusicButtonEffect.entries) {
            screen.runOnIdle { style=effect; position.floatValue=.16f }
            val before=buttons.map(::samples)
            screen.runOnIdle { position.floatValue=.67f }
            buttons.forEachIndexed { i,button ->
                assertEquals("$effect, button $i",effect==MusicButtonEffect.OFF,before[i]==samples(button))
            }
        }
        buttons.forEach { it.performClick() }
        screen.runOnIdle { assertEquals(listOf("前","再生","次"),taps); nextEnabled=false }
        buttons.last().assertIsNotEnabled()
    }

    @Test fun motionFreezesWhenPausedAndBassFollowsMeasuredLevels() {
        screen.mainClock.autoAdvance=false
        var advancing by mutableStateOf(true)
        var effect by mutableStateOf(MusicButtonEffect.RING)
        lateinit var phase: State<Float>
        val previous=BassRuntime.level.value
        fun advance(ms: Long) {
            screen.runOnIdle { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications() }
            repeat(2) { screen.mainClock.advanceTimeByFrame(); screen.waitForIdle() }
            screen.mainClock.advanceTimeBy(ms)
            screen.waitForIdle()
        }
        try {
            screen.setContent {
                val current=rememberButtonMotion(effect,advancing,"test")
                SideEffect { phase=current }
                androidx.compose.material3.Text(effect.label)
            }
            advance(400)
            val playing=screen.runOnIdle { phase.value }
            assertTrue(playing>0f)
            screen.runOnIdle { advancing=false }
            advance(32)
            val paused=screen.runOnIdle { phase.value }
            advance(400)
            assertEquals(paused,screen.runOnIdle { phase.value },0f)
            screen.runOnIdle { BassRuntime.level.value=0f; effect=MusicButtonEffect.BASS; advancing=true }
            advance(300)
            screen.onNodeWithText("ベースパルス").assertExists()
            assertEquals(0f,screen.runOnIdle { phase.value },.01f)
            screen.runOnIdle { BassRuntime.level.value=.9f }
            advance(300)
            assertEquals(.9f,screen.runOnIdle { phase.value },.02f)
            screen.runOnIdle { BassRuntime.level.value=0f }
            advance(300)
            assertEquals(0f,screen.runOnIdle { phase.value },.02f)
        } finally { screen.mainClock.autoAdvance=true; BassRuntime.level.value=previous }
    }
}
