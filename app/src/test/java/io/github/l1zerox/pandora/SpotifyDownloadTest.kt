package io.github.l1zerox.pandora

import org.junit.Assert.*
import org.junit.Test

class SpotifyDownloadTest {
    private val track = "https://open.spotify.com/intl-ja/track/123?si=a"
    private val video = "https://youtu.be/AbCd_12-345"

    @Test fun spotifyNeverEntersDiscoveryOrQueue() {
        for (url in listOf(track,"https://spotify.com","http://OPEN.SPOTIFY.COM.:80/playlist/abc",
            "spotify:track:test","https://spotify.link/a","https://spoti.fi/a","https://spotify.app.link/a",
            "https://audio-ak-spotify-com.akamaized.net/audio/a","https://i.scdn.co/image/a",
            "https://audio4-fa.scdn.co/file/a","https://podcasters.spotify.com/pod/show/example",
            "https://audio-ak.spotifycdn.com/a")) {
            assertTrue(url,isSpotifyUrl(url))
            assertEquals(SPOTIFY_NO_DOWNLOAD,assertThrows(IllegalArgumentException::class.java) { validUrls(url) }.message)
            assertTrue(sharedUrls(url).isEmpty())
            assertTrue(appendSharedVideos(emptyList(),url).isEmpty())
        }
    }

    @Test fun legitimateOtherDomainsAreUnaffected() {
        listOf(video,"https://notspotify.com/a","https://spotify.com.example.org/a",
            "https://example.org/?title=spotify.com","https://example.org/spotify:track:test").forEach {
            assertFalse(isSpotifyUrl(it))
            assertEquals(listOf(it),validUrls(it))
        }
    }

    @Test fun mixedShareKeepsOnlyDownloadableUrls() {
        val text="Listen $track\n$video\nhttps://spoti.fi/share\n$video"
        assertEquals(listOf(video),sharedUrls(text))
        assertEquals(listOf(video),appendSharedVideos(emptyList(),text).map { it.url })
        assertEquals(video,downloadClipboardText(text))
        assertTrue(shareNotice(text,1).contains("1 件"))
        assertTrue(shareNotice(text,1).contains(SPOTIFY_NO_DOWNLOAD))
        assertThrows(IllegalArgumentException::class.java) { validUrls("$video\n$track") }
    }

    @Test fun pasteIsBlockedBeforeAddingAnyText() {
        assertEquals(SPOTIFY_NO_DOWNLOAD,assertThrows(IllegalArgumentException::class.java) {
            downloadClipboardText("おすすめ！ $track")
        }.message)
        assertEquals("text\n$video",downloadClipboardText("text\n$video"))
        assertEquals(SPOTIFY_NO_DOWNLOAD,shareNotice("spotify:album:a",0))
    }

    @Test fun rejectExtractorMetadataEvenWithADifferentLandingPage() {
        assertTrue(isSpotifySource("https://example.org/song","SpotifyEpisode"))
        assertFalse(isSpotifySource(video,"Youtube"))
        assertThrows(IllegalArgumentException::class.java) { checkDownloadSource(track) }
        assertThrows(IllegalArgumentException::class.java) { checkDownloadSource(video,"spotify:show") }
    }
}
