package io.github.l1zerox.pandora

import org.junit.Assert.*
import org.junit.Test

class AlbumTrackOrderTest {
    private val a=LibraryEntry("content://order/a","A","audio/mpeg",album="Album",track=1)
    private val b=a.copy(uri="content://order/b",title="B",track=2)
    private val c=a.copy(uri="content://order/c",title="C",track=3)
    private val entries=listOf(c,a,b)
    private val id=albumId(albumNameKey(a.album))
    @Test fun savedOrdersRoundTripWithoutLosingExistingCollections() {
        val base=LibraryCollections(favorites=setOf(a.uri),playlists=listOf(UserPlaylist("p","P",listOf(a.uri))),
            folders=listOf(UserPlaylist("folder:f","F",listOf(b.uri))),albums=listOf(UserPlaylist("album:m","M",listOf(c.uri))))
        val saved=base.withAlbumOrder(id,listOf(c.uri,a.uri,b.uri))
        assertEquals(saved,LibraryCollections.parse(saved.json()))
        assertEquals(base,saved.copy(albumOrders=emptyMap()))
    }
    @Test fun oldAndMalformedOrderFieldsDoNotEraseOtherSettings() {
        assertTrue(LibraryCollections.parse("{}").albumOrders.isEmpty())
        val data=LibraryCollections.parse("""{"favorites":["a"],"albumOrders":{"bad":["x"],"album:ok":["a","a","","b"],"album:invalid":"bad"}}""")
        assertEquals(setOf("a"),data.favorites)
        assertEquals(mapOf("album:ok" to listOf("a","b")),data.albumOrders)
        assertEquals(setOf("a"),LibraryCollections.parse("""{"favorites":["a"],"albumOrders":42}""").favorites)
    }
    @Test fun albumListingPlaybackShuffleAndCarQueueUseTheSameOrder() {
        val data=LibraryCollections().withAlbumOrder(id,listOf(c.uri,a.uri,b.uri))
        val expected=listOf(c.uri,a.uri,b.uri)
        assertEquals(expected,libraryAlbums(entries,data).single().tracks.map { it.uri })
        assertEquals(expected,organizedLibrary(entries,data,id,LibrarySort.NEWEST,false).map { it.uri })
        assertEquals(expected,musicShuffleEntries(entries,data,a.uri,MusicShuffleScope.ALBUM).map { it.uri })
        val car=CarMusicCatalog(entries,data)
        val album=car.children(CAR_ALBUMS,0,80)!!.single()
        assertEquals(expected,car.queue(album.id)!!.entries.map { it.uri })
        assertEquals(1,car.queue(car.children(album.id,0,80)!![1].id)!!.index)
    }
    @Test fun manualAlbumOrdersAreIndependentOfOtherAlbumsAndCanBeReset() {
        val data=LibraryCollections(albums=listOf(UserPlaylist("album:m","Manual",listOf(a.uri,b.uri))))
            .withAlbumOrder("album:m",listOf(b.uri,a.uri))
        assertEquals(listOf(b.uri,a.uri),libraryAlbums(entries,data).first { it.id == "album:m" }.tracks.map { it.uri })
        val reset=data.withAlbumOrder("album:m",null)
        assertEquals(listOf(a.uri,b.uri),libraryAlbums(entries,reset).first { it.id == "album:m" }.tracks.map { it.uri })
        assertTrue(reset.albumOrders.isEmpty())
    }
    @Test fun newlyImportedTracksFollowSavedTracksAndDeletedOrDuplicateUrisAreIgnored() {
        val order=listOf("deleted",c.uri,c.uri,a.uri)
        assertEquals(listOf(c,a,b),orderedAlbumTracks(albumTracks(entries),order))
        assertEquals(listOf(a,b,c),orderedAlbumTracks(albumTracks(entries),emptyList()))
    }
    @Test fun deletingTrackRemovesItFromEverySavedAlbumOrder() {
        val data=LibraryCollections().withAlbumOrder(id,listOf(a.uri,b.uri)).withAlbumOrder("album:m",listOf(b.uri,c.uri))
        assertEquals(mapOf(id to listOf(a.uri),"album:m" to listOf(c.uri)),data.without(b.uri).albumOrders)
    }
    @Test fun movingTracksInEitherDirectionKeepsEveryOtherRelativePosition() {
        val order=listOf("a","b","c","d")
        assertEquals(listOf("b","c","a","d"),moveAlbumTrack(order,"a","c"))
        assertEquals(listOf("a","d","b","c"),moveAlbumTrack(order,"d","b"))
        assertSame(order,moveAlbumTrack(order,"missing","b")); assertSame(order,moveAlbumTrack(order,"a","a"))
    }
    @Test fun draggedRowCrossesItsNeighborsByCenterAndNeverTargetsItselfOrTheGaps() {
        val slots=listOf(AlbumDragSlot("a",0,0,76),AlbumDragSlot("b",1,82,76),AlbumDragSlot("c",2,164,76))
        assertNull(albumDragTarget("a",0f,76,slots))
        assertNull(albumDragTarget("a",40f,76,slots)) // center in the gap
        assertEquals("b",albumDragTarget("a",50f,76,slots)!!.uri)
        assertEquals("c",albumDragTarget("a",140f,76,slots)!!.uri)
        assertNull(albumDragTarget("a",Float.NaN,76,slots))
    }
    @Test fun edgeScrollingIsBoundedSymmetricAndInactiveInTheMiddle() {
        assertEquals(0f,albumDragEdgeScroll(200f,0,400,56f,14f))
        assertEquals(-14f,albumDragEdgeScroll(-30f,0,400,56f,14f))
        assertEquals(14f,albumDragEdgeScroll(430f,0,400,56f,14f))
        assertEquals(-albumDragEdgeScroll(25f,0,400,56f,14f),albumDragEdgeScroll(375f,0,400,56f,14f))
        assertEquals(0f,albumDragEdgeScroll(Float.NaN,0,400,56f,14f))
        assertEquals(0f,albumDragEdgeScroll(1f,0,0,56f,14f))
    }
    @Test fun savingAnOrderCannotChangeTrackMetadataOrAlbumMembership() {
        val data=LibraryCollections().withAlbumOrder(id,listOf(c.uri,a.uri,b.uri))
        val album=libraryAlbums(entries,data).single()
        assertEquals(entries.toSet(),album.tracks.toSet())
        assertEquals(listOf(3,1,2),album.tracks.map { it.track })
        assertTrue(data.albums.isEmpty())
        assertEquals(listOf(a.uri,b.uri,c.uri),organizedLibrary(entries,data,id,LibrarySort.TITLE,false).map { it.uri })
    }
}
