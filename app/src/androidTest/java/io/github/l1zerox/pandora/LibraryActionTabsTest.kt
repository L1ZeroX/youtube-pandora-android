package io.github.l1zerox.pandora

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Before
import org.junit.Rule
import org.junit.Test

class LibraryActionTabsTest {
    @get:Rule val screen=createAndroidComposeRule<LibraryActivity>()

    @Before fun dismissStartupUpdatePrompts() {
        val extractor=screen.runOnUiThread {
            AppUpdates.check()
            ExtractorUpdates.owner(screen.activity).also { it.check() }
        }
        screen.waitUntil(timeoutMillis=30_000) { !extractor.state.value.checking && !AppUpdates.state.value.checking }
        screen.runOnUiThread { extractor.dismiss(); AppUpdates.dismiss() }
    }

    @Test fun musicActionsAreGroupedAndSearchSurvivesSwitchingTabs() {
        val toggle=screen.onNodeWithTag("library-controls-toggle")
        screen.onNodeWithText("探す").assertDoesNotExist()
        toggle.performClick()
        screen.onNodeWithText("探す").assertIsSelected()
        screen.onNodeWithTag("library-search-button").performClick()
        screen.onNode(hasSetTextAction()).performTextInput("サンプル")
        screen.onNode(hasSetTextAction()).performImeAction()
        screen.onNodeWithText("追加").performClick()
        screen.onNodeWithText("曲を取り込む").assertIsDisplayed()
        screen.onNodeWithTag("library-folder-button").assertDoesNotExist()
        screen.onNodeWithText("アルバムを追加").assertIsDisplayed()
        screen.onNodeWithText("管理").performClick()
        screen.onNodeWithText("並べ替え").assertIsDisplayed()
        screen.onNodeWithText("表示調整").assertIsDisplayed()
        screen.onNodeWithContentDescription("レイアウトを変更").assertIsDisplayed()
        toggle.performClick()
        toggle.performClick()
        screen.onNodeWithText("管理").assertIsSelected()
        screen.onNodeWithText("探す").performClick()
        screen.onNode(hasSetTextAction()).assertTextContains("サンプル")
    }

    @Test fun addTabOpensAlbumEditor() {
        screen.onNodeWithTag("library-controls-toggle").performClick()
        screen.onNodeWithText("追加").performClick()
        screen.onNodeWithText("アルバムを追加").performClick()
        screen.onNodeWithText("アルバム名").assertIsDisplayed()
    }

    @Test fun videoOffersVideoImportAndShortsFiltering() {
        screen.onNodeWithText("動画").performClick()
        screen.onNodeWithTag("library-controls-toggle").performClick()
        val shorts=screen.onNode(hasText("ショート") and hasAnyAncestor(hasTestTag("library-controls-content")))
        shorts.performClick().assertIsSelected()
        screen.onNodeWithText("追加").performClick()
        screen.onNodeWithText("動画を取り込む").assertIsDisplayed()
        screen.onNodeWithText("アルバムを追加").assertDoesNotExist()
        screen.onNodeWithText("探す").performClick()
        shorts.assertIsSelected()
    }
}
