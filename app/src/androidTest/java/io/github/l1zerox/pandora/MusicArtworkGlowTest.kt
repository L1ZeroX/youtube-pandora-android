package io.github.l1zerox.pandora

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class MusicArtworkGlowTest {
    @get:Rule val screen = createComposeRule()

    @Test fun orbitLoopsWithoutMovingTheCoverAndStopsWhenPaused() {
        var playing by mutableStateOf(true)
        lateinit var view: View
        screen.mainClock.autoAdvance = false
        screen.setContent {
            view = LocalView.current
            Box(Modifier.size(200.dp).background(Color.Black),contentAlignment=Alignment.Center) {
                Box(Modifier.size(152.dp).artworkGlow(Color.Cyan,playing).background(Color.Red))
            }
        }
        fun capture(): Bitmap = screen.runOnIdle {
            Bitmap.createBitmap(view.width,view.height,Bitmap.Config.ARGB_8888).also {
                view.draw(Canvas(it))
            }
        }
        try {
            screen.mainClock.advanceTimeBy(96)
            screen.waitForIdle()
            screen.mainClock.advanceTimeBy(96)
            val first = capture()
            screen.mainClock.advanceTimeBy(ARTWORK_CYCLE_MS / 4L)
            val next = capture()
            assertFalse(first.sameAs(next))
            screen.mainClock.advanceTimeBy(3L * ARTWORK_CYCLE_MS / 4L)
            assertTrue(first.sameAs(capture()))
            screen.runOnIdle { playing=false }
            screen.mainClock.advanceTimeBy(560)
            val paused = capture()
            assertFalse(paused.sameAs(first))
            screen.mainClock.advanceTimeBy(720)
            assertTrue(paused.sameAs(capture()))
            val center = (100 * view.resources.displayMetrics.density).toInt()
            listOf(first,next,paused).forEach {
                assertEquals(android.graphics.Color.RED,it.getPixel(center,center))
            }
        } finally { screen.mainClock.autoAdvance=true }
    }

    @Test fun menuSavesOnlyTheArtworkSettingAndHonorsReducedMotion() {
        val old = Store.state.value.preferences
        try {
            Store.preferences(old.copy(uiMotion=true,artworkGlow=true))
            screen.setContent {
                MaterialTheme { MusicPlayerScreen(null,"テスト",null,null,"",{},{}) }
            }
            fun menu() {
                screen.onNodeWithContentDescription("再生メニュー").performClick()
            }
            menu()
            val light=screen.onNodeWithText("ジャケットの光")
            if (!BuildConfig.BETA) {
                light.assertDoesNotExist()
                return
            }
            light.assertIsOn().performClick()
            screen.runOnIdle {
                assertEquals(old.copy(uiMotion=true,artworkGlow=false),Store.state.value.preferences)
                val saved=Store.context.getSharedPreferences("pandora",0).getString("preferences","{}")
                assertFalse(JSONObject(saved!!).getBoolean("artworkGlow"))
            }
            menu()
            light.assertIsOff().performClick()
            screen.runOnIdle { Store.preferences(old.copy(uiMotion=false,artworkGlow=true)) }
            menu()
            light.assertIsNotEnabled()
        } finally { screen.runOnIdle { Store.preferences(old) } }
    }
}
