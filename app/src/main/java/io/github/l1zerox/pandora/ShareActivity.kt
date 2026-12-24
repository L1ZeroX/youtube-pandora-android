package io.github.l1zerox.pandora

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme

/** Receive the selected share target without bringing the download screen over the source app. */
class ShareActivity : ComponentActivity() {
    private var routed=false
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if(intent?.action != Intent.ACTION_SEND) { finish(); return }
        val text=intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty()
        val shortcut=if(BuildConfig.BETA) singleSpotifyShare(text) else null
        if(shortcut!=null) {
            routed=true
            val settings=Store.state.value.preferences
            setContent {
                PandoraUiTheme(if(settings.dark) darkColorScheme() else lightColorScheme(),settings.uiMotion) {
                    SpotifyLinkEditor(shortcut.url,onDismiss={finish()}) {
                        SpotifyShortcuts(this).update(it)
                        Toast.makeText(this,"「プレイリスト」→「Spotifyで聴く」にリンクを保存しました。",Toast.LENGTH_LONG).show()
                        finish()
                    }
                }
            }
            return
        }
        if(savedInstanceState == null) {
            val added=Store.receiveShare(text)
            Toast.makeText(this,shareNotice(text,added),Toast.LENGTH_LONG).show()
            if(added==0 && linksIn(text).any(::isSpotifyUrl)) finish()
        }
    }
    override fun onResume() {
        super.onResume()
        if(routed || isFinishing) return
        routed=true
        // Start while this user-launched activity is resumed, including a cold service start.
        if(!BubbleRuntime.sync(this)) {
            startActivity(Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        }
        finish()
    }
}
