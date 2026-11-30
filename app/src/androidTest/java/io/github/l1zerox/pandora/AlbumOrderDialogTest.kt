package io.github.l1zerox.pandora

import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class AlbumOrderDialogTest {
    @get:Rule val screen=createComposeRule()
    private val tracks=(1..3).map { LibraryEntry("content://album-order-test/$it","Song $it","audio/mpeg",album="Order test",track=it) }
    private val album=MusicAlbum("album:order-test","Order test","",tracks)
    @Test fun longPressingTheHandleMovesTheRowVisuallyAndSavesOnlyAfterSave() {
        var saved: List<String>?=null
        screen.setContent { MaterialTheme { AlbumOrderDialog(album,{saved=it},{}) } }
        screen.mainClock.autoAdvance=false
        val list=screen.onNodeWithTag("album-order-list")
        val bounds=list.fetchSemanticsNode().boundsInRoot
        val handle=screen.onNodeWithTag("album-order-handle:${tracks[0].uri}").fetchSemanticsNode().boundsInRoot
        val last=screen.onNodeWithTag("album-order-handle:${tracks[2].uri}").fetchSemanticsNode().boundsInRoot
        val start=Offset(handle.center.x-bounds.left,handle.center.y-bounds.top)
        val end=Offset(start.x,last.center.y-bounds.top)
        list.performTouchInput { down(start) }
        screen.mainClock.advanceTimeBy(700)
        list.performTouchInput { moveTo(end,300) }
        screen.mainClock.advanceTimeBy(240)
        val moved=screen.onNodeWithTag("album-order-row:${tracks[0].uri}").fetchSemanticsNode().boundsInRoot
        assertEquals(last.center.y,moved.center.y,12f)
        screen.runOnIdle { assertNull(saved) }
        list.performTouchInput { up() }
        screen.mainClock.advanceTimeBy(300)
        screen.mainClock.autoAdvance=true
        screen.onNodeWithText("保存").performClick()
        screen.runOnIdle { assertEquals(listOf(tracks[1].uri,tracks[2].uri,tracks[0].uri),saved) }
    }
    @Test fun accessibleMoveAndCancelDoNotPersistDraftAndOriginalOrderCanBeRestored() {
        var saved: List<String>?=listOf("unchanged"); var cancelled=false
        screen.setContent { MaterialTheme { AlbumOrderDialog(album.copy(tracks=tracks.reversed()),{saved=it},{cancelled=true}) } }
        val actions=screen.onNodeWithTag("album-order-handle:${tracks[2].uri}").fetchSemanticsNode().config[SemanticsActions.CustomActions]
        screen.runOnIdle { assertTrue(actions.first { it.label == "下へ移動" }.action()) }
        screen.onNodeWithText("キャンセル").performClick()
        screen.runOnIdle { assertTrue(cancelled); assertEquals(listOf("unchanged"),saved) }
        screen.onNodeWithText("元の曲順").performClick()
        screen.onNodeWithText("保存").performClick()
        screen.runOnIdle { assertNull(saved) }
    }
    @Test fun savedOrderSurvivesLibraryReloadWithoutEditingMusicMetadata() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val name="Order test ${UUID.randomUUID()}"
        val entries=tracks.map { it.copy(album=name) }
        val id=albumId(albumNameKey(name))
        try {
            LibraryExtras.saveAlbumOrder(id,entries.reversed().map { it.uri })
            LibraryExtras.init(context)
            val restored=libraryAlbums(entries,LibraryExtras.state.value).first { it.id == id }
            assertEquals(entries.reversed(),restored.tracks)
            assertEquals(listOf(3,2,1),restored.tracks.map { it.track })
        } finally { LibraryExtras.saveAlbumOrder(id,null) }
    }
}
