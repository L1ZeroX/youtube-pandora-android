package io.github.l1zerox.pandora

import android.content.Context
import android.content.Intent
import android.net.Uri
import java.net.URI
import org.json.JSONArray
import org.json.JSONObject

// Plain user-supplied bookmarks. No Spotify token, transferred audio, or Pandora playlist items.
internal data class SpotifyShortcut(val url: String, val name: String)

internal fun spotifyShortcut(value: String, name: String = ""): SpotifyShortcut? {
    val raw = value.trim()
    if (raw.isEmpty() || raw.length > 2048) return null
    val key = name.trim().take(80)
    val uri = runCatching { URI(raw) }.getOrNull() ?: return null
    val path = when {
        uri.scheme.equals("spotify", true) -> uri.rawSchemeSpecificPart.substringBefore('?').replace(':','/')
        uri.scheme.equals("https", true) && uri.rawUserInfo == null && uri.port == -1 -> {
            val host = uri.host?.lowercase() ?: return null
            val part = uri.rawPath.trim('/')
            if (host in setOf("spotify.link","spoti.fi")) {
                if (!part.matches(Regex("[a-zA-Z0-9_-]{1,128}"))) return null
                return SpotifyShortcut("https://$host/$part",key.ifEmpty { "Spotify リンク" })
            }
            if (host != "open.spotify.com") return null
            part.removePrefix("embed/").replaceFirst(Regex("^intl-[a-zA-Z-]+/"),"")
        }
        else -> return null
    }
    if (path == "collection/tracks") return SpotifyShortcut("https://open.spotify.com/$path",key.ifEmpty { "お気に入りの曲" })
    val (type,id) = Regex("(playlist|track|album)/([A-Za-z0-9]{22})").matchEntire(path)?.destructured ?: return null
    val title = when (type) {
        "playlist" -> "プレイリスト"
        "album" -> "アルバム"
        else -> "曲"
    }
    return SpotifyShortcut("https://open.spotify.com/$type/$id",key.ifEmpty { "$title · " + id.takeLast(5) })
}

internal fun singleSpotifyShare(text: String): SpotifyShortcut? {
    val link = linksIn(text).take(2).singleOrNull() ?: return null
    return spotifyShortcut(link)
}

internal fun decodeShortcuts(json: String): List<SpotifyShortcut> = runCatching {
    val array = JSONArray(json)
    (0 until array.length()).mapNotNull { i ->
        val item = array.optJSONObject(i) ?: return@mapNotNull null
        spotifyShortcut(item.optString("url"),item.optString("name"))
    }.distinctBy { it.url }
}.getOrDefault(emptyList())

internal class SpotifyShortcuts(context: Context) {
    private val prefs = context.getSharedPreferences("music_shortcuts",Context.MODE_PRIVATE)
    fun load() = decodeShortcuts(prefs.getString("links",null).orEmpty())
    fun update(link: SpotifyShortcut, remove: Boolean = false): List<SpotifyShortcut> {
        val safe = requireNotNull(spotifyShortcut(link.url,link.name))
        val previous = load()
        val rest = previous.filterNot { it.url == safe.url }
        val existing = previous.firstOrNull { it.url == safe.url }
        val keepName = existing != null && safe == spotifyShortcut(safe.url)
        val next = if (remove) rest else listOf(if (keepName) requireNotNull(existing) else safe) + rest
        val data = JSONArray()
        next.forEach { data.put(JSONObject().put("url",it.url).put("name",it.name)) }
        prefs.edit().putString("links",data.toString()).apply()
        return next
    }
}

internal fun spotifyViewIntent(link: SpotifyShortcut?, official: Boolean): Intent {
    val address = if (link == null) "https://open.spotify.com/" else requireNotNull(spotifyShortcut(link.url)).url
    return Intent(Intent.ACTION_VIEW,Uri.parse(address)).apply {
        if (official) setPackage("com.spotify.music")
    }
}

internal fun openSpotify(context: Context, link: SpotifyShortcut? = null): Boolean {
    // An explicit tap opens Spotify. The official client owns playback and the mixed queue.
    return runCatching { context.startActivity(spotifyViewIntent(link,true)) }
        .recoverCatching { context.startActivity(spotifyViewIntent(link,false)) }.isSuccess
}
