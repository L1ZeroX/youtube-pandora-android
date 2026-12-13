package io.github.l1zerox.pandora

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import kotlinx.coroutines.*
import java.io.File

@Composable
internal fun ArtworkSettings(p: Preferences, busy: Boolean) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var pendingUri by rememberSaveable { mutableStateOf<String?>(null) }
    fun choose(mode: String) {
        if(Store.state.value.busy) return
        Store.preferences(Store.state.value.preferences.copy(artworkMode=mode))
        error=""
    }
    fun save(bitmap: Bitmap, crop: ArtworkCrop) {
        if(Store.state.value.busy || loading) return
        scope.launch {
            loading=true; error=""
            var target: File? = null
            var accepted=false
            try {
                withContext(Dispatchers.IO) { target=saveCroppedArtwork(context,bitmap,crop) }
                check(!Store.state.value.busy) { "処理が始まったため変更できません。完了後に画像を選んでください。" }
                val previous=Store.state.value.preferences.artworkImage
                Store.preferences(Store.state.value.preferences.copy(artworkMode="ギャラリー",artworkImage=target!!.absolutePath))
                accepted=true
                pendingUri=null
                if(previous.isNotBlank()) File(previous).takeIf {
                    it.parentFile?.canonicalFile == File(context.filesDir,"artwork").canonicalFile
                }?.delete()
            } catch(e: CancellationException) { throw e }
            catch(e: Exception) { error=e.message ?: "画像を読み込めませんでした。" }
            finally { if(!accepted) target?.delete(); loading=false }
        }
    }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if(uri != null) {
            if(Store.state.value.busy) error="処理中は画像を変更できません。完了後に選んでください。"
            else { error=""; pendingUri=uri.toString() }
        }
    }
    HorizontalDivider(color=MaterialTheme.colorScheme.onSurface.copy(alpha=.08f))
    Text("アルバムアート",fontSize=15.sp,fontWeight=FontWeight.Bold)
    val modes=listOf("サムネイル","ギャラリー","なし")
    ChoiceStrip(modes,modes.indexOf(p.artworkMode),!busy && !loading) { index ->
        if(modes[index] == "ギャラリー") picker.launch(arrayOf("image/*")) else choose(modes[index])
    }
    if(p.artworkMode == "ギャラリー" && p.artworkImage.isNotBlank()) {
        AsyncImage(model=File(p.artworkImage),contentDescription="選択したアルバムアート",
            modifier=Modifier.fillMaxWidth().height(140.dp).border(2.dp,MaterialTheme.colorScheme.primary,RoundedCornerShape(12.dp))
                .clip(RoundedCornerShape(12.dp)).padding(6.dp),contentScale=ContentScale.Fit)
    }
    Text(when {
        loading -> "画像を保存中…"
        p.artworkMode=="ギャラリー" -> "選んだ画像をすべてのMP3に使います。もう一度タップして変更できます。"
        p.artworkMode=="なし" -> "画像を埋め込まずに保存します。"
        else -> "動画ごとにサムネイルを使います。"
    },fontSize=12.sp,lineHeight=18.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
    if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error,fontSize=12.sp)
    pendingUri?.let { uri -> key(uri) {
        var bitmap by remember { mutableStateOf<Bitmap?>(null) }
        var decoding by remember { mutableStateOf(true) }
        LaunchedEffect(uri) {
            try { bitmap=withContext(Dispatchers.IO) { loadArtworkBitmap(context,Uri.parse(uri)) } }
            catch(e: CancellationException) { throw e }
            catch(e: Exception) { error=e.message ?: "画像を読み込めませんでした。" }
            finally { decoding=false }
        }
        ArtworkCropDialog(bitmap,decoding,loading,busy,error,
            onDismiss={pendingUri=null; error=""},onSave={ crop -> bitmap?.let { save(it,crop) } })
    } }
}
