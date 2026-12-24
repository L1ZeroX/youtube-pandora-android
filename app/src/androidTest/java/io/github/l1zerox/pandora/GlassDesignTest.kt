package io.github.l1zerox.pandora

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.InputModeManager
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*

class GlassDesignTest {
    @get:Rule val screen=createComposeRule()

    @Test fun onlyBetaAcceptsKnownDesigns() {
        assertEquals(GlassStyle.STANDARD,GlassStyle.selected(Preferences().glassStyle,true))
        assertEquals(GlassStyle.STANDARD,GlassStyle.selected("unknown",true))
        GlassStyle.entries.forEach {
            assertEquals(it,GlassStyle.selected(it.id,true))
            assertEquals(GlassStyle.STANDARD,GlassStyle.selected(it.id,false))
        }
    }

    @Test fun pickerPersistsOnlyDesignAndCanReturnToStandard() {
        val saved=Store.state.value.preferences
        screen.setContent {
            val state by Store.state.collectAsState()
            MaterialTheme { GlassPicker(state.preferences) }
        }
        val picker=screen.onNodeWithTag("glass-picker")
        if(!BuildConfig.BETA) {
            picker.assertDoesNotExist()
            return
        }
        try {
            for(style in listOf(GlassStyle.PRISM,GlassStyle.STANDARD)) {
                picker.performClick()
                screen.onNodeWithText(style.label).performScrollTo().performClick()
                screen.runOnIdle {
                    assertEquals(saved.copy(glassStyle=style.id),Store.state.value.preferences)
                    val json=Store.context.getSharedPreferences("pandora",0).getString("preferences",null)
                    assertEquals(style.id,JSONObject(checkNotNull(json)).getString("glassStyle"))
                }
            }
        } finally { screen.runOnIdle { Store.preferences(saved) } }
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun narrowTabsAndActionsKeepInputWithMotionOff() {
        Assume.assumeTrue(BuildConfig.BETA)
        lateinit var input:InputModeManager
        var selected by mutableIntStateOf(1)
        var opened=0
        screen.setContent {
            input=LocalInputModeManager.current
            PandoraUiTheme(androidx.compose.material3.darkColorScheme(),false) {
                GlassPage(Preferences(glassStyle="prism"),null,true) {
                    Column(Modifier.width(268.dp).glassPane()) {
                        GlassTabs(listOf("曲","アルバム","プレイリスト"),selected) { selected=it }
                        GlassAction(DownloadIcon.Settings,"環境設定") { opened++ }
                    }
                }
            }
        }
        screen.onNodeWithText("プレイリスト").performTouchInput { click() }.assertIsSelected()
        screen.runOnIdle { input.requestInputMode(InputMode.Keyboard) }
        val first=screen.onNodeWithText("曲")
        first.requestFocus().performKeyInput { pressKey(Key.Enter) }.assertIsSelected()
        screen.onNodeWithContentDescription("環境設定").performTouchInput { click() }
        screen.runOnIdle { assertEquals(1,opened) }
    }

    @Test fun narrowSongCardLeavesTitleAboveAllThreeButtons() {
        Assume.assumeTrue(BuildConfig.BETA)
        val entry=LibraryEntry("test-song","夜明けの街","audio/mpeg",204_000)
        screen.setContent {
            GlassPage(Preferences(glassStyle="frost"),null,true) {
                Column(Modifier.width(272.dp)) {
                    LibraryCardBody(entry,null,libraryCardPalette(null,true),LibraryLayout.STANDARD,
                        play={GlassAction(DownloadIcon.Music,"再生") {}},
                        addSong={GlassAction(DownloadIcon.Library,"追加") {}},
                        menu={GlassAction(DownloadIcon.Settings,"メニュー") {}})
                }
            }
        }
        val title=screen.onNodeWithText(entry.title).fetchSemanticsNode().boundsInRoot
        val buttons=listOf("再生","追加","メニュー").map {
            screen.onNodeWithContentDescription(it).assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }
        assertTrue(buttons.all { it.top>=title.bottom })
        val sorted=buttons.sortedBy { it.left }
        assertTrue(sorted.zipWithNext().all { (a,b) -> a.right<=b.left })
    }
}
