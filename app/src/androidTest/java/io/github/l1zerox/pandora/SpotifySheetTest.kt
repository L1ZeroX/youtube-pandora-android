package io.github.l1zerox.pandora

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.*
import org.junit.Assert.*

class SpotifySheetTest {
    @get:Rule val screen=createComposeRule()

    @Test fun savingLinkNeverStartsPlaybackOrAddsDownload() {
        val url="https://open.spotify.com/playlist/1234567890123456789012"
        var saved: SpotifyShortcut?=null
        val before=Store.state.value.videos
        screen.setContent {
            Box(Modifier.fillMaxSize()) {
                MaterialTheme { SpotifyLinkEditor(url,onDismiss={},onSave={ saved=it }) }
            }
        }
        val name=screen.onAllNodes(hasSetTextAction())[1]
        name.performTextInput("ドライブ")
        screen.onNodeWithText("リンクを保存").performClick()
        screen.runOnIdle {
            assertEquals(SpotifyShortcut(url,"ドライブ"),saved)
            assertEquals(before,Store.state.value.videos)
            val intent=spotifyViewIntent(saved,true)
            assertEquals("com.spotify.music",intent.`package`)
            assertEquals(url,intent.dataString)
            assertEquals(android.content.Intent.ACTION_VIEW,intent.action)
        }
    }

    @Test fun songCopyRequiresConfirmationAndCanBeCancelled() {
        Assume.assumeTrue(BuildConfig.BETA)
        val song=LibraryEntry("content://media/external/downloads/999999999","テスト用の曲","audio/mpeg")
        screen.setContent {
            MaterialTheme { PlaylistSheet(listOf(song),{},uris=listOf(song.uri)) }
        }
        screen.onNodeWithText("Spotifyで聴く").performClick()
        screen.onNodeWithText("Musicにコピー").performScrollTo().performClick()
        screen.onNodeWithText("コピーする").assertExists()
        screen.onNodeWithText("キャンセル").performClick()
        screen.onNodeWithText("コピーする").assertDoesNotExist()
        screen.onNodeWithText("Musicにコピー").assertIsEnabled()
    }
}
