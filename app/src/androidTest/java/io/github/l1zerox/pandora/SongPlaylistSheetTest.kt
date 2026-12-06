package io.github.l1zerox.pandora

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.util.UUID

class SongPlaylistSheetTest {
    @get:Rule val screen=createComposeRule()

    @Test fun addSongToTwoListsAndShowExistingMembership() {
        val marker=UUID.randomUUID().toString()
        val uri="content://playlist-test/$marker"
        val first=LibraryExtras.create("A $marker")
        val second=LibraryExtras.create("B $marker")
        val existing=LibraryExtras.create("C $marker",listOf(uri))
        try {
            screen.setContent {
                var open by remember { mutableStateOf(false) }
                MaterialTheme {
                    AddSongButton("テスト曲",MaterialTheme.colorScheme.primary) { open=true }
                    if(open) PlaylistSheet(emptyList(),onDismiss={open=false},uris=listOf(uri),songTitle="テスト曲")
                }
            }
            screen.onNodeWithContentDescription("テスト曲をプレイリストに追加").performClick()
            screen.onNodeWithText("C $marker").assertIsOn().assertIsNotEnabled()
            screen.onNodeWithText("A $marker").performClick()
            screen.onNodeWithText("B $marker").performClick()
            screen.onNodeWithText("2件のリストに追加").performClick()
            screen.runOnIdle {
                for(id in listOf(first,second,existing)) assertEquals(listOf(uri),LibraryExtras.state.value.playlists.single { it.id==id }.uris)
            }
        } finally { listOf(first,second,existing).forEach(LibraryExtras::deletePlaylist) }
    }
}
