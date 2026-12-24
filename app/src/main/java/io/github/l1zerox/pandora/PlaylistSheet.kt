package io.github.l1zerox.pandora

import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@Composable
internal fun AddSongButton(title: String, color: Color, onClick: () -> Unit) {
    IconButton(onClick=onClick,modifier=Modifier.semantics { contentDescription="${title}をプレイリストに追加" }) {
        Text("⊕",fontSize=26.sp,color=color)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PlaylistSheet(entries: List<LibraryEntry>, onDismiss: () -> Unit,
    uris: List<String> = emptyList(), songTitle: String = "", onOpen: (String) -> Unit = {}, onAdded: () -> Unit = onDismiss) {
    val data by LibraryExtras.state.collectAsStateWithLifecycle()
    val catalog = remember(entries) { entries.associateBy { it.uri } }
    val picking = uris.isNotEmpty()
    val singleSong = uris.singleOrNull()?.let { catalog[it] }?.takeUnless { it.video }
    val showSpotify = BuildConfig.BETA && (!picking || singleSong!=null)
    var spotify by rememberSaveable(uris) { mutableStateOf(false) }
    var selected by rememberSaveable(uris) { mutableStateOf<List<String>>(emptyList()) }
    var creating by rememberSaveable { mutableStateOf(false) }
    var rename by rememberSaveable { mutableStateOf<String?>(null) }
    var cover by rememberSaveable { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf("") }
    val pending = selected.toSet().intersect(data.playlists.map { it.id }.toSet())
    if(spotify && showSpotify) {
        SpotifySheet(singleSong) { spotify=false }
        return
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded=true)
    ModalBottomSheet(onDismissRequest=onDismiss,sheetState=sheetState) {
        Column(Modifier.fillMaxWidth().padding(horizontal=20.dp).padding(bottom=16.dp)) {
            Text(if(picking) "プレイリストに追加" else "プレイリスト",style=MaterialTheme.typography.titleLarge)
            if(picking) Text(songTitle.ifBlank { "${uris.size}件を選択中" },maxLines=1,overflow=TextOverflow.Ellipsis,
                style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick={creating=true}) { Text("＋ 新しいプレイリスト") }
            if(showSpotify) OutlinedButton(onClick={spotify=true},modifier=Modifier.fillMaxWidth()) {
                Text("Spotifyで聴く")
            }
            LazyColumn(Modifier.weight(1f,fill=false)) {
                items(data.playlists.asReversed(),key={it.id}) { list ->
                    val included = remember(list.uris,uris) { picking && list.uris.toHashSet().containsAll(uris) }
                    val checked = list.id in pending
                    val choose: () -> Unit = {
                        if (!picking) onOpen(list.id)
                        else if (!included) selected=if(checked) selected-list.id else selected+list.id
                    }
                    val action = if (picking) Modifier.toggleable(value=included || checked,enabled=!included,role=Role.Checkbox) { choose() }
                        else Modifier.clickable(onClick=choose)
                    Row(Modifier.fillMaxWidth().then(action).padding(vertical=6.dp),
                        horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically) {
                        PlaylistCover(list,catalog,Modifier.size(52.dp))
                        Column(Modifier.weight(1f)) {
                            Text(list.name,maxLines=2,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.titleMedium)
                            Text("${list.uris.size}件"+if(included) " · 追加済み" else "",style=MaterialTheme.typography.bodySmall)
                        }
                        if (picking) Checkbox(checked=included || checked,onCheckedChange=null,enabled=!included)
                        else {
                            var menu by remember { mutableStateOf(false) }
                            Box {
                                IconButton(onClick={menu=true},modifier=Modifier.semantics { contentDescription="${list.name}を編集" }) { Text("⋮") }
                                DropdownMenu(expanded=menu,onDismissRequest={menu=false}) {
                                    DropdownMenuItem(text={Text("名前を変更")},onClick={menu=false; rename=list.id})
                                    DropdownMenuItem(text={Text("カバー画像を変更")},onClick={menu=false; cover=list.id})
                                }
                            }
                        }
                    }
                }
            }
            if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error)
            if(picking) Button(enabled=pending.isNotEmpty(),onClick={
                runCatching { LibraryExtras.add(pending,uris) }.onSuccess { onAdded() }
                    .onFailure { error="追加できませんでした。もう一度お試しください。" }
            },modifier=Modifier.fillMaxWidth()) { Text(if(pending.isEmpty()) "追加" else "${pending.size}件のリストに追加") }
        }
    }
    if(creating) PlaylistNameDialog(nextPlaylistName(data.playlists),onDismiss={creating=false},creating=true,onSave={name ->
        val id=LibraryExtras.create(name,uris,pending)
        creating=false
        if(picking) onAdded() else onOpen(id)
    })
    data.playlists.firstOrNull { it.id == rename }?.let { list ->
        PlaylistNameDialog(list.name,onDismiss={rename=null},onSave={ LibraryExtras.rename(list.id,it); rename=null })
    }
    data.playlists.firstOrNull { it.id == cover }?.let { list ->
        LibraryArtworkEditor(playlistArtworkKey(list.id),list.name,null,
            preview={PlaylistCover(list,catalog,Modifier.size(140.dp))},onDismiss={cover=null})
    }
}
