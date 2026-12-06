package io.github.l1zerox.pandora

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private enum class FolderPage { LIST, CREATE, RENAME, DELETE }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LibraryFolderDialog(collection: String, onSelect: (String)->Unit, onDismiss: ()->Unit,
    moving: List<String> = emptyList(), onMoved: ()->Unit = {}, initiallyCreating: Boolean = false) {
    val data by LibraryExtras.state.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableStateOf(if(initiallyCreating) FolderPage.CREATE else FolderPage.LIST) }
    var targetId by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf("") }
    val target = data.folders.firstOrNull { it.id == targetId }
    val isMoving = moving.isNotEmpty()
    val keyboard = LocalSoftwareKeyboardController.current
    fun openPage(next: FolderPage, folder: UserPlaylist? = null) {
        page = next
        targetId = folder?.id.orEmpty()
        name = folder?.name.orEmpty()
        error = ""
    }
    fun returnToList() {
        keyboard?.hide()
        if(initiallyCreating) onDismiss() else openPage(FolderPage.LIST)
    }
    fun finish(id: String) {
        if(isMoving) onMoved() else { onSelect(id); onDismiss() }
    }
    fun choose(id: String) {
        if(!isMoving) { finish(id); return }
        runCatching { LibraryExtras.moveToFolder(id,moving) }
            .onSuccess { finish(id) }.onFailure { error="移動できませんでした。もう一度お試しください。" }
    }
    fun saveName() {
        if(name.isBlank()) return
        if(page == FolderPage.CREATE) {
            runCatching { LibraryExtras.createFolder(name,moving) }
                .onSuccess { keyboard?.hide(); finish(it) }
                .onFailure { error="作成できませんでした。もう一度お試しください。" }
        } else if(page == FolderPage.RENAME && target != null) {
            runCatching { LibraryExtras.renameFolder(target.id,name) }
                .onSuccess { returnToList() }.onFailure { error="名前を保存できませんでした。" }
        }
    }
    val title = when(page) {
        FolderPage.CREATE -> "新規フォルダー"
        FolderPage.RENAME -> "フォルダー名を変更"
        FolderPage.DELETE -> "フォルダーを削除"
        FolderPage.LIST -> if(isMoving) "移動先を選択" else "フォルダー管理"
    }
    ModalBottomSheet(onDismissRequest=onDismiss,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal=20.dp).padding(bottom=12.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Text(title,Modifier.weight(1f),style=MaterialTheme.typography.titleLarge)
                TextButton(onClick=if(page == FolderPage.LIST) onDismiss else ::returnToList) {
                    Text(if(page == FolderPage.LIST) "閉じる" else "キャンセル")
                }
            }
            if(error.isNotEmpty()) Text(error,color=MaterialTheme.colorScheme.error)
            when(page) {
                FolderPage.LIST -> {
                    if(isMoving) Text("選択中 · ${moving.size}件",style=MaterialTheme.typography.bodyMedium,
                        color=MaterialTheme.colorScheme.onSurfaceVariant)
                    Button(onClick={openPage(FolderPage.CREATE)},modifier=Modifier.fillMaxWidth().padding(vertical=8.dp)) {
                        FolderGlyph()
                        Spacer(Modifier.width(8.dp))
                        Text("新規フォルダーを作成")
                    }
                    LazyColumn(Modifier.weight(1f,fill=false)) {
                        if(!isMoving && collection != LIBRARY_FOLDER_ROOT) item {
                            TextButton(onClick={choose(LIBRARY_FOLDER_ROOT)}) { Text("フォルダー一覧に戻る") }
                        }
                        items(data.folders,key={it.id}) { folder ->
                            FolderSheetRow(folder.name,"${folder.uris.size}件",onClick={choose(folder.id)},
                                current=!isMoving && collection == folder.id,trailing={
                                    if(isMoving) Text("›",fontSize=22.sp)
                                    else {
                                        var menu by remember { mutableStateOf(false) }
                                        Box {
                                            IconButton(onClick={menu=true},modifier=Modifier.semantics { contentDescription="${folder.name}の操作" }) {
                                                Text("⋮",fontSize=22.sp)
                                            }
                                            DropdownMenu(expanded=menu,onDismissRequest={menu=false}) {
                                                DropdownMenuItem(text={Text("名前を変更")},onClick={menu=false; openPage(FolderPage.RENAME,folder)})
                                                DropdownMenuItem(text={Text("削除")},onClick={menu=false; openPage(FolderPage.DELETE,folder)})
                                            }
                                        }
                                    }
                                })
                        }
                        item {
                            if(data.folders.isEmpty()) Text("フォルダーはまだありません",Modifier.padding(vertical=16.dp),
                                style=MaterialTheme.typography.bodyMedium,color=MaterialTheme.colorScheme.onSurfaceVariant)
                            HorizontalDivider()
                            FolderSheetRow("未分類",if(isMoving) "フォルダーから外す" else "フォルダーに入っていない項目",
                                onClick={choose(if(isMoving) "" else "unfiled")},current=!isMoving && collection == "unfiled",
                                trailing={Text("›",fontSize=22.sp)})
                        }
                    }
                }
                FolderPage.CREATE, FolderPage.RENAME -> {
                    val focus = remember { FocusRequester() }
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical=8.dp),
                        verticalArrangement=Arrangement.spacedBy(14.dp)) {
                        OutlinedTextField(name,{name=it.take(60); error=""},Modifier.fillMaxWidth().focusRequester(focus),
                            label={Text("フォルダー名")},singleLine=true,leadingIcon={FolderGlyph()},
                            keyboardOptions=KeyboardOptions(imeAction=ImeAction.Done),
                            keyboardActions=KeyboardActions(onDone={saveName()}))
                        Button(onClick=::saveName,enabled=name.isNotBlank(),modifier=Modifier.fillMaxWidth()) {
                            Text(when { page == FolderPage.RENAME -> "変更を保存"; isMoving -> "作成して${moving.size}件を移動"; else -> "作成" })
                        }
                    }
                    LaunchedEffect(Unit) { focus.requestFocus() }
                }
                FolderPage.DELETE -> {
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical=8.dp),
                        verticalArrangement=Arrangement.spacedBy(16.dp)) {
                        Text("「${target?.name.orEmpty()}」を削除します。中の動画や音楽は未分類に戻ります。")
                        Button(enabled=target != null,onClick={
                            runCatching { LibraryExtras.deleteFolder(targetId) }.onSuccess {
                                if(collection == targetId) onSelect(LIBRARY_FOLDER_ROOT)
                                openPage(FolderPage.LIST)
                            }.onFailure { error="削除できませんでした。" }
                        },colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.error),
                            modifier=Modifier.fillMaxWidth()) { Text("フォルダーを削除する") }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FolderGlyph() {
    Icon(painterResource(R.drawable.ic_library_folder),null,Modifier.size(22.dp))
}

@Composable
private fun FolderSheetRow(name: String, detail: String, onClick: ()->Unit, current: Boolean, trailing: @Composable ()->Unit) {
    ListItem(modifier=Modifier.fillMaxWidth().clickable(role=Role.Button,onClick=onClick),
        colors=ListItemDefaults.colors(containerColor=Color.Transparent),
        leadingContent={Surface(shape=RoundedCornerShape(12.dp),color=MaterialTheme.colorScheme.secondaryContainer) {
            Box(Modifier.size(40.dp),contentAlignment=Alignment.Center) { FolderGlyph() }
        }},
        headlineContent={Text(name,maxLines=2,overflow=TextOverflow.Ellipsis)},
        supportingContent={Text(if(current) "$detail · 表示中" else detail)},
        trailingContent=trailing)
}
