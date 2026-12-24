package io.github.l1zerox.pandora

import java.net.URI

internal const val SPOTIFY_NO_DOWNLOAD = "Spotifyのリンクはダウンロードできません。"

// Match a domain boundary, never an unrelated title, query parameter or lookalike hostname.
private val spotifyDomains = listOf(
    "spotify.com", "spotify.link", "spoti.fi", "spotify.app.link", "spotify.app.goo.gl",
    "spotifycdn.com", "spotifycdn.net", "spotifyusercontent.com", "scdn.co", "spotify.audio",
    "spotify-com.akamaized.net", "audio-ak-spotify-com.akamaized.net", "spotify.map.fastly.net"
)

internal fun isSpotifyUrl(value: String): Boolean {
    val text = value.trim()
    if (text.startsWith("spotify:", ignoreCase = true)) return true
    val host = runCatching { URI(text).host }.getOrNull()?.trimEnd('.')?.lowercase() ?: return false
    return spotifyDomains.any { host == it || host.endsWith(".$it") }
}

internal fun isSpotifySource(url: String, site: String): Boolean =
    isSpotifyUrl(url) || site.startsWith("spotify", ignoreCase = true)

internal fun checkDownloadSource(url: String, site: String = "") {
    require(!isSpotifySource(url, site)) { SPOTIFY_NO_DOWNLOAD }
}

internal fun shareNotice(text: String, added: Int): String {
    val success = if (added > 0) "$added 件をDLキューに追加しました。" else ""
    return if (linksIn(text).any(::isSpotifyUrl)) success + SPOTIFY_NO_DOWNLOAD
        else success.ifBlank { "追加できる新しいURLはありません。" }
}

internal fun downloadClipboardText(text: String): String {
    if (linksIn(text).none(::isSpotifyUrl)) return text
    return sharedUrls(text).joinToString("\n").also { require(it.isNotEmpty()) { SPOTIFY_NO_DOWNLOAD } }
}

// Keep the live filter conjunctive. Multiple --match-filter options are alternatives in yt-dlp.
// Also check URLs resolved by extractors (e.g. when the input is a third-party redirect).
internal val downloadSourceFilter: String by lazy {
    val domains = spotifyDomains.joinToString("|") { it.replace(".", "[.]") }
    val source = "(?i)^(?:spotify:|https?://(?:[^/?#@]*@)?(?:[^/?#:@]+[.])?(?:$domains)[.]?(?:[:/?#]|$))"
    "!is_live & !is_upcoming & extractor!~=?(?i)^spotify" +
        " & webpage_url!~=?$source & url!~=?$source"
}
