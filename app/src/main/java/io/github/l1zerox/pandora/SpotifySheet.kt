package io.github.l1zerox.pandora

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
internal fun SpotifyLinkEditor(initial: String, onDismiss: () -> Unit, onSave: (SpotifyShortcut) -> Unit) {
    var url by rememberSaveable { mutableStateOf(initial) }
    var name by rememberSaveable { mutableStateOf("") }
    val target = remember(url,name) { spotifyShortcut(url,name) }
    AlertDialog(onDismissRequest=onDismiss,title={ Text("Spotifyへのリンク") },text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Text("この端末にリンクだけを保存します。音源はダウンロードしません。")
            OutlinedTextField(url,{ url=it.take(2048) },Modifier.fillMaxWidth(),label={ Text("Spotifyの共有リンク") },
                singleLine=true,isError=url.isNotBlank() && target==null)
            if (target==null && url.isNotBlank()) Text("プレイリスト、曲、アルバムのリンクを確認してください。",
                style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.error)
            OutlinedTextField(name,{ name=it.take(80) },Modifier.fillMaxWidth(),singleLine=true,
                label={ Text("表示名（任意）") },placeholder={ Text("ドライブ用") })
        }
    },confirmButton={
        Button(onClick={ target?.let(onSave) },enabled=target!=null) { Text("リンクを保存") }
    },dismissButton={ TextButton(onClick=onDismiss) { Text("キャンセル") } })
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SpotifySheet(song: LibraryEntry?, back: () -> Unit) {
    val context = LocalContext.current
    val storage = remember(context) { SpotifyShortcuts(context) }
    var links by remember { mutableStateOf(storage.load()) }
    LifecycleResumeEffect(storage) {
        links=storage.load()
        onPauseOrDispose {}
    }
    var showGuide by rememberSaveable { mutableStateOf(links.isEmpty() && song==null) }
    var editing by rememberSaveable { mutableStateOf(false) }
    var confirm by rememberSaveable { mutableStateOf(false) }
    var copying by remember { mutableStateOf(false) }
    var result by rememberSaveable(song?.uri) { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    fun launchSpotify(link: SpotifyShortcut?) {
        if (!openSpotify(context,link)) Toast.makeText(context,"Spotifyを開けませんでした。",Toast.LENGTH_LONG).show()
    }

    ModalBottomSheet(onDismissRequest=back,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        LazyColumn(Modifier.fillMaxWidth().imePadding(),contentPadding=PaddingValues(18.dp,0.dp,18.dp,24.dp),
            verticalArrangement=Arrangement.spacedBy(10.dp)) {
            item {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("Spotifyで聴く",Modifier.weight(1f),style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.Bold)
                    TextButton(onClick=back) { Text("戻る") }
                }
                Text("端末の曲とSpotifyの曲は、Spotify側の同じプレイリストで連続再生できます。")
                TextButton(onClick={showGuide=!showGuide}) { Text(if (showGuide) "手順を隠す  ▲" else "設定手順を見る  ▼") }
                if (showGuide) OutlinedCard {
                    Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                        Text("① Spotifyの「設定とプライバシー」→「アプリとデバイス」で「ローカルのオーディオファイル」をオンにします。")
                        Text("② 「マイライブラリ」→「ローカルファイル」で端末の曲を選び、Spotifyの曲と同じプレイリストに追加します。")
                        Text("③ 下のリンクからSpotifyを開き、再生を押します。以降の曲送りはSpotifyが行います。")
                    }
                }
            }
            if (song!=null) item {
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                        Text(song.title,maxLines=2,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.Bold)
                        if (song.localAudioExtension()!=null) {
                            Text("曲がSpotifyに表示されない場合だけ、端末のMusicフォルダーにコピーできます。",
                                style=MaterialTheme.typography.bodySmall)
                            OutlinedButton(enabled=!copying,onClick={ confirm=true }) {
                                Text(if(copying) "コピー中…" else "Musicにコピー")
                            }
                        } else Text("この保存場所や形式からはコピーできません。")
                        if (result.isNotBlank()) Text(result,style=MaterialTheme.typography.bodyMedium)
                    }
                }
            } else if (showGuide) item {
                Text("曲が見つからない場合は、パンドラの曲の「＋」から「Spotifyで聴く」を開いてください。",
                    style=MaterialTheme.typography.bodySmall)
            }
            item {
                Button(onClick={ launchSpotify(null) },modifier=Modifier.fillMaxWidth()) { Text("Spotifyを開く") }
                OutlinedButton(onClick={ launchSpotify(spotifyShortcut("spotify:collection:tracks")) },
                    modifier=Modifier.fillMaxWidth()) { Text("お気に入りの曲を開く") }
                HorizontalDivider(Modifier.padding(vertical=8.dp))
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("保存したリンク",Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                    TextButton(onClick={ editing=true }) { Text("＋ リンクを追加") }
                }
                if (links.isEmpty()) Text("Spotifyの共有メニューからパンドラを選んでも登録できます。曲の自動同期は行いません。",
                    style=MaterialTheme.typography.bodyMedium)
            }
            items(links,key={ it.url }) { link ->
                OutlinedCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal=6.dp),verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).clickable(onClickLabel="Spotifyで開く") { launchSpotify(link) }.padding(10.dp)) {
                            Text(link.name,fontWeight=FontWeight.SemiBold,maxLines=2,overflow=TextOverflow.Ellipsis)
                            Text("Spotifyで開く ↗",style=MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick={ links=storage.update(link,remove=true) }) { Text("リンク解除") }
                    }
                }
            }
        }
    }
    if (editing) SpotifyLinkEditor("",onDismiss={editing=false}) {
        links=storage.update(it)
        showGuide=false
        editing=false
    }
    if (confirm && song!=null) AlertDialog(onDismissRequest={confirm=false},title={Text("端末の曲をコピー")},text={
        Text("「"+song.title+"」を Music/YoutubePandora/ に複製します。元の曲は残ります。ほかの音楽アプリからも見えるようになります。")
    },dismissButton={ TextButton(onClick={confirm=false}) { Text("キャンセル") } },confirmButton={
        Button(onClick={
            confirm=false
            copying=true
            result=""
            scope.launch {
                try {
                    result=when(copyLocalSong(context,song)) {
                        MusicCopyResult.COPIED -> "コピーしました。Spotifyのローカルファイルから追加してください。"
                        MusicCopyResult.EXISTS -> "Musicにある曲です。Spotifyのローカルファイルを確認してください。"
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    result="コピーできませんでした。空き容量と元のファイルを確認してください。"
                } finally { copying=false }
            }
        }) { Text("コピーする") }
    })
}
