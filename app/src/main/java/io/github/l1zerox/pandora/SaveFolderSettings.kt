package io.github.l1zerox.pandora

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun SaveFolderSettings(folders: SaveFolders, busy: Boolean, onDismiss: ()->Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var pickingFormat by rememberSaveable { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by rememberSaveable { mutableStateOf("") }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        val format=pickingFormat
        pickingFormat=null
        if(format != null && uri != null && !Store.state.value.busy) scope.launch {
            error=""
            loading=true
            try {
                val folder=withContext(Dispatchers.IO) { selectSaveFolder(context,uri) }
                Store.saveFolder(format,folder)
            } catch(cancel: CancellationException) {
                throw cancel
            } catch(failure: Exception) {
                AppLog.error("保存先フォルダーの選択",failure)
                error="書き込みできるフォルダーを選んでください。"
            } finally {
                loading=false
            }
        }
    }
    AlertDialog(onDismissRequest={ if(!loading) onDismiss() },title={Text("保存先")},text={
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            for((format,label) in listOf("MP4" to "動画（MP4）","MP3" to "音楽（MP3）")) {
                val folder=folders.forFormat(format)
                Column {
                    Text(label,fontWeight=FontWeight.SemiBold)
                    Text(saveLocationLabel(format,folder),style=MaterialTheme.typography.bodySmall)
                    FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(enabled=!busy && !loading && pickingFormat == null,onClick={
                            pickingFormat=format
                            error=""
                            runCatching { picker.launch(null) }.onFailure {
                                pickingFormat=null
                                error="フォルダー選択画面を開けませんでした。"
                            }
                        }) { Text("フォルダーを選ぶ") }
                        if(folder != null) TextButton(enabled=!busy && !loading,onClick={
                            error=""
                            Store.saveFolder(format,null)
                        }) { Text("標準に戻す") }
                    }
                }
            }
            if(error.isNotEmpty()) Text(error,color=MaterialTheme.colorScheme.error)
        }
    },confirmButton={TextButton(enabled=!loading,onClick=onDismiss) { Text("閉じる") }})
}
