package io.github.l1zerox.pandora

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class UiMotionTest {
    @get:Rule val screen=createComposeRule()

    @Test fun selectionMovesWithoutBlockingOrMovingTheTouchTargets() {
        var selected by mutableIntStateOf(0)
        var enabled by mutableStateOf(true)
        var animate by mutableStateOf(true)
        lateinit var position: State<Float>
        screen.setContent {
            CompositionLocalProvider(LocalUiMotion provides animate) {
                position=selectionPosition(selected,3)
                Column(Modifier.padding(top=72.dp).width(268.dp)) {
                    ChoiceStrip(listOf("左","中","右"),selected,enabled) { selected=it }
                }
            }
        }
        screen.mainClock.autoAdvance=false
        try {
            val first=screen.onNodeWithText("左")
            val last=screen.onNodeWithText("右")
            val bounds=last.fetchSemanticsNode().boundsInRoot
            last.performTouchInput { down(center) }
            screen.mainClock.advanceTimeByFrame()
            last.performTouchInput { up() }
            screen.waitForIdle()
            screen.mainClock.advanceTimeBy(96)
            last.assertIsSelected()
            assertEquals(bounds,last.fetchSemanticsNode().boundsInRoot)
            screen.runOnIdle { assertTrue(position.value>0f && position.value<2f) }
            first.performClick()
            screen.mainClock.advanceTimeBy(350)
            first.assertIsSelected()
            screen.runOnIdle { assertEquals(0f,position.value); animate=false }
            screen.mainClock.advanceTimeBy(48)
            last.performClick()
            screen.waitForIdle()
            screen.mainClock.advanceTimeBy(48)
            last.assertIsSelected()
            screen.runOnIdle { assertEquals(2f,position.value); enabled=false }
            screen.mainClock.autoAdvance=true
            first.assertIsNotEnabled()
            first.performTouchInput { click() }
            screen.runOnIdle { assertEquals(2,selected) }
        } finally { screen.mainClock.autoAdvance=true }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun narrowRtlLibraryTabsKeepFocusAndKeyboardSelection() {
        var tab by mutableStateOf(LibraryActionTab.BROWSE)
        lateinit var input: InputModeManager
        screen.setContent {
            input=LocalInputModeManager.current
            CompositionLocalProvider(LocalUiMotion provides true,LocalLayoutDirection provides LayoutDirection.Rtl) {
                Column(Modifier.width(250.dp)) {
                    LibraryActionTabs(tab,Color.Blue) { tab=it }
                }
            }
        }
        val manage=screen.onNodeWithText("管理")
        val browse=screen.onNodeWithText("探す")
        assertTrue(manage.fetchSemanticsNode().boundsInRoot.left < browse.fetchSemanticsNode().boundsInRoot.left)
        screen.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        manage.requestFocus().assertIsFocused()
        manage.performKeyInput { pressKey(Key.Enter) }
        manage.assertIsSelected().assertIsFocused()
        browse.assertIsNotSelected()
    }

    @Test fun pasteConfirmationRequiresSuccessAndClearsOnFailureOrTimeout() {
        var accepts=false
        var text by mutableStateOf("https://example.org/one")
        screen.setContent {
            PandoraUiTheme(lightColorScheme(),true) {
                LinkPanel(text,Preferences(),true,false,{text=it},{
                    if(accepts) text=appendClipboardText(text,"https://example.org/two")
                    accepts
                },{})
            }
        }
        val add=screen.onNodeWithText("リンクを追加")
        val success=screen.onNode(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,"貼り付けました"))
        screen.mainClock.autoAdvance=false
        try {
            fun tap(ok: Boolean) {
                accepts=ok
                add.performClick()
                screen.mainClock.advanceTimeBy(64)
            }
            tap(false)
            success.assertDoesNotExist()
            tap(true)
            if(BuildConfig.BETA) success.assertExists() else success.assertDoesNotExist()
            screen.runOnIdle { assertEquals("https://example.org/one\nhttps://example.org/two",text) }
            tap(false)
            success.assertDoesNotExist()
            tap(true)
            screen.mainClock.advanceTimeBy(900)
            tap(true)
            screen.mainClock.advanceTimeBy(650)
            if(BuildConfig.BETA) success.assertExists()
            screen.mainClock.advanceTimeBy(900)
            success.assertDoesNotExist()
        } finally { screen.mainClock.autoAdvance=true }
    }
}

@OptIn(ExperimentalTestApi::class)
class ReducedMotionTest {
    @get:Rule val screen=createComposeRule(effectContext=object: MotionDurationScale {
        override val scaleFactor=0f
    })

    @Test fun systemScaleZeroTakesPrecedenceOverTheAppSetting() {
        var active=true
        screen.setContent {
            PandoraUiTheme(lightColorScheme(),true) { active=LocalUiMotion.current }
        }
        screen.runOnIdle { assertFalse(active) }
    }
}
