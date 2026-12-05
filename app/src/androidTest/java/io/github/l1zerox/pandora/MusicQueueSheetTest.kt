package io.github.l1zerox.pandora

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

@androidx.annotation.OptIn(UnstableApi::class)
class MusicQueueSheetTest {
    @get:Rule val screen=createComposeRule()

    @Test fun openQueueAndDragHandleToReorderOnReleaseWithoutRestartingPlayback() {
        val instrumentation=InstrumentationRegistry.getInstrumentation()
        val ids=listOf("current","first","second")
        lateinit var player: ExoPlayer
        instrumentation.runOnMainSync {
            player=ExoPlayer.Builder(instrumentation.targetContext).build().apply {
                setMediaItems(ids.map { id ->
                    MediaItem.Builder().setMediaId(id).setUri("file:///music-queue-test/$id.mp3")
                        .setMediaMetadata(MediaMetadata.Builder().setTitle(id).build()).build()
                },0,2_500)
            }
        }
        try {
            screen.setContent {
                MaterialTheme(colorScheme=darkColorScheme()) {
                    MusicPlayerScreen(player,"current",null,null,"",onBack={},onStop={})
                }
            }
            screen.onNodeWithText("再生リスト").performClick()
            val list=screen.onNodeWithTag("music-queue-list")
            val first=screen.onNodeWithContentDescription("firstの曲順を変更")
            val second=screen.onNodeWithContentDescription("secondの曲順を変更")
            first.assertIsDisplayed()
            second.assertIsDisplayed()
            screen.onNodeWithText("編集").assertDoesNotExist()
            val bounds=list.fetchSemanticsNode().boundsInRoot
            val start=first.fetchSemanticsNode().boundsInRoot.center-bounds.topLeft
            val end=second.fetchSemanticsNode().boundsInRoot.center-bounds.topLeft
            screen.mainClock.autoAdvance=false
            list.performTouchInput {
                down(start)
                moveTo(start+Offset(0f,(end.y-start.y)*.4f),100)
                moveTo(end,160)
            }
            screen.mainClock.advanceTimeBy(240)
            screen.runOnIdle { assertEquals(ids,itemIds(player)) }
            list.performTouchInput { up() }
            screen.mainClock.autoAdvance=true
            screen.runOnIdle {
                assertEquals(listOf("current","second","first"),itemIds(player))
                assertEquals("current",player.currentMediaItem?.mediaId)
                assertEquals(2_500L,player.currentPosition)
                assertFalse(player.playWhenReady)
            }
        } finally {
            screen.mainClock.autoAdvance=true
            instrumentation.runOnMainSync { player.release() }
        }
    }

    private fun itemIds(player: ExoPlayer)=(0 until player.mediaItemCount).map { player.getMediaItemAt(it).mediaId }
}
