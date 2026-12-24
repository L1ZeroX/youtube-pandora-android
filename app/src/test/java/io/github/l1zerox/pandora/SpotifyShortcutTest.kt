package io.github.l1zerox.pandora

import org.junit.Assert.*
import org.junit.Test
import org.json.JSONArray
import org.json.JSONObject

class SpotifyShortcutTest {
    private val id="abcdefghijkABCDEFGHIJK"
    private val list="https://open.spotify.com/playlist/$id"

    @Test fun normalizeWithoutTrackingAndWithoutPlayback() {
        val link=spotifyShortcut("$list?si=private#fragment","  My mix  ")
        assertEquals(SpotifyShortcut(list,"My mix"),link)
        assertEquals(list,spotifyShortcut("spotify:playlist:$id")?.url)
        assertEquals(list,singleSpotifyShare("聴いてみて！ https://open.spotify.com/intl-ja/playlist/$id?si=private")?.url)
        assertEquals("https://open.spotify.com/collection/tracks",spotifyShortcut("spotify:collection:tracks")?.url)
        assertEquals("https://spotify.link/example",spotifyShortcut("https://spotify.link/example?si=secret")?.url)
        for (kind in listOf("track","album")) assertEquals("https://open.spotify.com/$kind/$id",spotifyShortcut("spotify:$kind:$id")?.url)
    }

    @Test fun protectOtherSharesAndRejectLookalikes() {
        assertNull(singleSpotifyShare("$list https://youtu.be/test"))
        for (bad in listOf("https://open.spotify.com@other.test/playlist/$id","https://open.spotify.com.evil.test/playlist/$id",
            "file:///track/$id","spotify:local:someone:record:name","https://example.org/playlist/$id",
            "https://open.spotify.com/playlist/$id/extra","https://spotify.link/../bad","https://spoti.fi:9999/example",
            "https://open.spotify.com/track/malformed")) assertNull(bad,spotifyShortcut(bad))
    }

    @Test fun savedShortcutsAreRevalidatedAndDeduplicated() {
        val obj=JSONObject().put("url",list).put("name","Drive")
        val data=JSONArray().put(obj).put(obj).put(JSONObject().put("url","file:///tmp/x")).put("bad")
        assertEquals(listOf(SpotifyShortcut(list,"Drive")),decodeShortcuts(data.toString()))
        assertTrue(decodeShortcuts("bad").isEmpty())
    }

    @Test fun onlyLocalAudioCanBeCopied() {
        val song=LibraryEntry("content://media/external/downloads/13","テスト","audio/mpeg")
        assertEquals("mp3",song.localAudioExtension())
        assertEquals("flac",song.copy(mime="audio/flac").localAudioExtension())
        assertNull(song.copy(mime="video/mp4").localAudioExtension())
        for (bad in listOf(list,"spotify:track:$id","content://com.spotify.music/private","content://cloud.audio/item","file:///x")) {
            assertNull(song.copy(uri=bad).localAudioExtension())
        }
        assertNotEquals(song.localAudioName("mp3"),song.copy(uri=song.uri+"1").localAudioName("mp3"))
        assertFalse(song.copy(title="../other/song").localAudioName("mp3").contains('/'))
    }
}
