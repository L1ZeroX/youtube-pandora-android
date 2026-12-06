package io.github.l1zerox.pandora

import android.app.PendingIntent
import android.content.Intent
import androidx.core.content.edit
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaLibraryService.MediaLibrarySession
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

internal data class PlaybackStatus(val uri: String = "", val title: String = "", val playing: Boolean = false)
internal object PlaybackRuntime {
    val state=MutableStateFlow(PlaybackStatus())
    // Main-thread callback owned by the service; deletion also works while the UI controller is disconnected.
    var removeLibraryItem: ((String)->Unit)? = null
    var reorderShuffledQueue: ((MusicQueueSnapshot,List<String>)->Boolean)? = null
}

internal fun removeLibraryMedia(player: Player, uri: String) {
    if(player.currentMediaItem?.mediaId == uri) player.pause()
    for(index in player.mediaItemCount-1 downTo 0) {
        if(player.getMediaItemAt(index).mediaId == uri) player.removeMediaItem(index)
    }
    if(player.mediaItemCount == 0) player.stop()
}

@androidx.annotation.OptIn(UnstableApi::class)
class PlaybackService : MediaLibraryService() {
    private var session: MediaLibrarySession? = null
    private var library: CarLibraryCallback? = null
    private var betaTools: PlaybackBetaTools? = null
    private var artworkSync: PlaybackArtworkSync? = null
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    override fun onCreate() {
        super.onCreate()
        val preferences=Store.state.value.preferences
        BassRuntime.enabled=playbackBassEnabled(preferences,BassRuntime.level.subscriptionCount.value > 0)
        BassRuntime.bars=preferences.libraryPlayerWave && PlaybackEffect.fromId(preferences.libraryPlayerEffect) == PlaybackEffect.BARS
        scope.launch {
            combine(Store.state.map { it.preferences }.distinctUntilChanged(),BassRuntime.level.subscriptionCount) { p, listeners ->
                playbackBassEnabled(p,listeners > 0) to (p.libraryPlayerWave && PlaybackEffect.fromId(p.libraryPlayerEffect) == PlaybackEffect.BARS)
            }.distinctUntilChanged().collect { (enabled,bars) ->
                BassRuntime.bars=bars; BassRuntime.enabled=enabled
                BassRuntime.level.value=0f; BassRuntime.spectrum.value=emptyList()
            }
        }
        val player=ExoPlayer.Builder(this,BassRenderersFactory(this))
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),true)
            .setHandleAudioBecomingNoisy(true).setWakeMode(C.WAKE_MODE_LOCAL).build()
        player.addListener(object: Player.Listener {
            override fun onMediaItemTransition(item: androidx.media3.common.MediaItem?, reason: Int) {
                if(item != null && item.mediaMetadata.extras?.getBoolean("video") != true)
                    getSharedPreferences("car_playback",0).edit { putString("last_uri",item.mediaId) }
            }
            override fun onPlayerError(error: PlaybackException) { AppLog.error("ライブラリー再生",error) }
            override fun onEvents(player: Player, events: Player.Events) {
                if(!player.isPlaying) { BassRuntime.level.value=0f; BassRuntime.spectrum.value=emptyList() }
                PlaybackRuntime.state.value=PlaybackStatus(player.currentMediaItem?.mediaId.orEmpty(),
                    player.mediaMetadata.title?.toString().orEmpty(),player.isPlaying)
            }
        })
        val open=PendingIntent.getActivity(this,40,Intent(this,PlayerActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        library=CarLibraryCallback(this)
        session=MediaLibrarySession.Builder(this,player,library!!).setSessionActivity(open).build().also { library!!.attach(it) }
        artworkSync=PlaybackArtworkSync(this,player)
        betaTools=PlaybackBetaTools(player)
        PlaybackRuntime.removeLibraryItem={ uri -> removeLibraryMedia(player,uri) }
        PlaybackRuntime.reorderShuffledQueue={ expected,order -> applyMusicQueueOrder(player,expected,order) }
    }
    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? = session
    override fun onDestroy() {
        scope.cancel(); BassRuntime.enabled=false; BassRuntime.bars=false; BassRuntime.level.value=0f; BassRuntime.spectrum.value=emptyList()
        library?.close(); library=null
        artworkSync?.close(); artworkSync=null
        betaTools?.close(); betaTools=null
        PlaybackRuntime.removeLibraryItem=null
        PlaybackRuntime.reorderShuffledQueue=null
        session?.run { player.release(); release() }; session=null
        PlaybackRuntime.state.value=PlaybackStatus()
        super.onDestroy()
    }
}
