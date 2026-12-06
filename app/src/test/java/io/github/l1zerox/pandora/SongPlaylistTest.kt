package io.github.l1zerox.pandora

import org.junit.Assert.*
import org.junit.Test

class SongPlaylistTest {
    @Test fun suggestedNameSkipsNamesAlreadyInUse() {
        assertEquals("マイプレイリスト #1",nextPlaylistName(emptyList()))
        val lists=listOf(UserPlaylist("one","マイプレイリスト #1"),UserPlaylist("two","ドライブ"),UserPlaylist("four","マイプレイリスト #3"))
        assertEquals("マイプレイリスト #2",nextPlaylistName(lists))
    }

    @Test fun severalListsCanReceiveTheSameBatchWithoutDuplicatesOrChangingExistingOrder() {
        val data=LibraryCollections(playlists=listOf(UserPlaylist("a","A",listOf("2","1")),UserPlaylist("b","B"),UserPlaylist("c","C")))
        val selected=setOf("a","b")
        val batch=listOf("1","3","3")
        val updated=data.addTo(selected,batch)
        assertEquals(listOf(listOf("2","1","3"),listOf("1","3"),emptyList<String>()),updated.playlists.map { it.uris })
        assertEquals(updated,updated.addTo(selected,batch))
        assertEquals(updated,LibraryCollections.parse(updated.json()))
    }

    @Test fun coverUsesDifferentAlbumsInPlaylistOrderAndSkipsUnavailableTracks() {
        val tracks=(1..7).map { LibraryEntry("u$it","Track $it","audio/mpeg",album=if(it<3) "Same" else "Album $it") }
        val list=UserPlaylist("list","List",listOf("missing")+tracks.map { it.uri })
        assertEquals(listOf("u1","u3","u4","u5"),playlistCoverEntries(list,tracks.associateBy { it.uri },emptyMap(),emptyList()).map { it.uri })
    }

    @Test fun customTrackAndManualAlbumCoversAreDistinctFromPlaylistOverrides() {
        val entries=listOf("a","b","c").map { LibraryEntry(it,it,"audio/mpeg",album="Album") }.associateBy { it.uri }
        val manual=UserPlaylist("manual","Album",listOf("a","b","c"))
        val playlist=UserPlaylist("manual","List",listOf("a","b","c"))
        val covers=mapOf(trackArtworkKey("b") to "track.jpg",albumArtworkKey(manual.id) to "album.jpg",playlistArtworkKey(playlist.id) to "list.jpg")
        assertEquals(listOf("a","b"),playlistCoverEntries(playlist,entries,covers,listOf(manual)).map { it.uri })
        assertNotEquals(playlistArtworkKey(playlist.id),albumArtworkKey(manual.id))
    }
}
