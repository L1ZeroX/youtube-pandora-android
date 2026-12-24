package io.github.l1zerox.pandora

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import coil.request.ImageRequest
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max

class MainActivity : ComponentActivity() {
    private var artworkRequested by mutableStateOf(false)
    private var rangeRequested by mutableStateOf(false)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState); enableEdgeToEdge()
        artworkRequested=savedInstanceState?.getBoolean("artworkRequested") ?: false
        rangeRequested=savedInstanceState?.getBoolean("rangeRequested") ?: false
        if(savedInstanceState == null) acceptShare(intent)
        setContent { PandoraScreen(artworkRequested=artworkRequested,onArtworkClosed={artworkRequested=false},
            rangeRequested=rangeRequested,onRangeClosed={rangeRequested=false}) }
    }
    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); acceptShare(intent) }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean("artworkRequested",artworkRequested)
        outState.putBoolean("rangeRequested",rangeRequested)
        super.onSaveInstanceState(outState)
    }
    override fun onStart() { super.onStart(); BubbleRuntime.enter(this) }
    override fun onResume() {
        super.onResume()
        UpdateRelaunch.onAppVisible(this)
        BubbleRuntime.sync(this)
        SavedDownloads.refreshFolderBadges()
    }
    override fun onStop() { super.onStop(); BubbleRuntime.leave(this) }
    private fun acceptShare(intent: Intent?) {
        if(intent?.action == OPEN_ARTWORK) artworkRequested=true
        if(intent?.action == OPEN_SAVE_RANGE) rangeRequested=true
        if(intent?.action == Intent.ACTION_SEND) {
            val text = intent.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
            val count=Store.receiveShare(text)
            Toast.makeText(this,shareNotice(text,count),Toast.LENGTH_LONG).show()
        }
    }
}

@Composable
fun PandoraScreen(artworkRequested: Boolean = false, onArtworkClosed: ()->Unit = {},
    rangeRequested: Boolean = false, onRangeClosed: ()->Unit = {}) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s by Store.state.collectAsStateWithLifecycle()
    val p = s.preferences
    val bubblePermission by BubbleRuntime.permission.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf("") }
    var settings by rememberSaveable { mutableStateOf(false) }
    var settingsPage by rememberSaveable { mutableStateOf(SettingsPage.LOOK) }
    var backgroundSettings by rememberSaveable { mutableStateOf(false) }
    var rangeDialog by rememberSaveable { mutableStateOf(false) }
    var saveFoldersDialog by rememberSaveable { mutableStateOf(false) }
    var logs by rememberSaveable { mutableStateOf(false) }
    val logSnapshot by AppLog.state.collectAsStateWithLifecycle()
    var preview by remember { mutableStateOf<Video?>(null) }
    var error by remember { mutableStateOf("") }
    val clipboard = LocalClipboardManager.current
    fun pasteLinks(): Boolean {
        if(s.busy) return false
        return runCatching {
            val copied = clipboard.getText()?.text
            require(!copied.isNullOrBlank()) { "クリップボードにテキストがありません。リンクをコピーしてからお試しください。" }
            val filtered = downloadClipboardText(copied)
            if(filtered!=copied) Toast.makeText(context,SPOTIFY_NO_DOWNLOAD,Toast.LENGTH_SHORT).show()
            text = appendClipboardText(text,filtered)
            true
        }.getOrElse {
            error = it.message ?: "クリップボードを読み取れませんでした。"
            false
        }
    }
    var pending by remember { mutableStateOf<Intent?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        pending?.let { task -> runCatching { ContextCompat.startForegroundService(context,task) }.onFailure { error = it.message.orEmpty(); AppLog.error("処理開始",it) } }; pending = null
    }
    fun start(action: String, retry: Boolean = false) {
        if(s.busy) return
        try {
            if(action == "FETCH") require(validUrls(text).isNotEmpty()) { "URLを入力してください。" }
            val intent = Intent(context,DownloadService::class.java).setAction(action).putExtra("urls",text).putExtra("retry",retry)
            if(Build.VERSION.SDK_INT >= 33 && ContextCompat.checkSelfPermission(context,Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                pending = intent; permission.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else ContextCompat.startForegroundService(context,intent)
        } catch(e: Exception) { error = e.message ?: "開始できませんでした。"; AppLog.error("処理開始",e) }
    }
    LaunchedEffect(s.incomingUrl) { if(s.incomingUrl.isNotEmpty()) { text = s.incomingUrl; Store.state.update { it.copy(incomingUrl="") } } }
    val bitmap by rememberWallpaper(p.wallpaper)
    val accent = remember(bitmap,p.dark) { readableBadgeColor(bitmap?.let { accentColor(it,p.dark) } ?: Color(0xFF3864DB)) }
    val animatedAccent by animateColorAsState(accent,label="accent")
    val colors = if(p.dark) darkColorScheme(primary=animatedAccent,onPrimary=Color.White,
        background=appBackgroundColor(true),surface=appSurfaceColor(true)) else lightColorScheme(primary=animatedAccent,onPrimary=Color.White,
        background=appBackgroundColor(false),surface=appSurfaceColor(false))
    PandoraUiTheme(colors,p.uiMotion) {
        GlassPage(p,bitmap,library=false) {
        DownloadScreen(s,bitmap,text,logSnapshot.errors,
            onText={text=it},onPaste=::pasteLinks,onFetch={start("FETCH")},
            onBubble={
                BubbleRuntime.error.value=""
                Store.preferences(Store.state.value.preferences.copy(bubble=true))
                if(bubblePermission && BubbleRuntime.sync(context)) (context as? android.app.Activity)?.moveTaskToBack(true)
                else { settingsPage=SettingsPage.BUBBLE; settings=true }
            },
            onSettings={settingsPage=SettingsPage.LOOK; settings=true},
            onLibrary={context.startActivity(Intent(context,LibraryActivity::class.java))},
            onRange={rangeDialog=true},onFolder={saveFoldersDialog=true},onPreview={preview=it},
            onLogs={logs=true},onDownload={start("DOWNLOAD",it)},
            onControl={context.startService(Intent(context,DownloadService::class.java).setAction(it))})
        }
        if(artworkRequested) AlertDialog(onDismissRequest=onArtworkClosed,title={Text("MP3のアルバムアート")},text={
            Column(Modifier.verticalScroll(rememberScrollState())) { ArtworkSettings(p,s.busy) }
        },confirmButton={TextButton(onClick=onArtworkClosed) { Text("完了") }})
        if(error.isNotEmpty()) AlertDialog(onDismissRequest={error=""},title={Text("確認")},text={Text(error)},confirmButton={TextButton(onClick={error=""}) { Text("閉じる") }})
        if(logs) LogDialog { logs=false }
        if(rangeDialog || rangeRequested) SaveRangeDialog(p.saveRange,!s.busy,onApply={ selected ->
            if(!Store.state.value.busy) {
                Store.preferences(Store.state.value.preferences.copy(saveRange=selected))
                rangeDialog=false; onRangeClosed()
            }
        },onDismiss={rangeDialog=false; onRangeClosed()},videos=s.videos,resolving=s.busy && s.operation == "REFRESH",onResolve={video ->
            if(!Store.state.value.busy) ContextCompat.startForegroundService(context,Intent(context,DownloadService::class.java)
                .setAction("REFRESH").putExtra("urls",video.url))
        })
        if(saveFoldersDialog) SaveFolderSettings(p.saveFolders,s.busy,onDismiss={saveFoldersDialog=false})
        UpdatePrompt(allowed=!settings && !backgroundSettings && !logs && !artworkRequested && !rangeDialog && !rangeRequested &&
            !saveFoldersDialog && preview == null && error.isEmpty() && pending == null)
        preview?.let { selected ->
            val video=s.videos.firstOrNull { it.key == selected.key } ?: selected
            var thumbnailTone by remember(video.thumbnail) { mutableStateOf<Color?>(null) }
            AlertDialog(onDismissRequest={preview=null},title={TintBadge(video.title,color=thumbnailTone,maxLines=3)},text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                if(video.thumbnail.isNotBlank()) TintedThumbnail(video.thumbnail,Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(16.dp)),ContentScale.Fit) { thumbnailTone=it }
                Text("${video.site} · ${durationText(video.duration)} · ${video.status}")
                if(video.audioInfo.isNotBlank()) Text(video.audioInfo)
                if(positiveDuration(video.duration) == null) TextButton(enabled=!s.busy,onClick={
                    runCatching { ContextCompat.startForegroundService(context,Intent(context,DownloadService::class.java)
                        .setAction("REFRESH").putExtra("urls",video.url)) }
                        .onSuccess { preview=null }.onFailure { error="動画情報を更新できませんでした: ${it.message}" }
                }) { Text("動画情報を再取得") }
                if(video.error.isNotBlank()) {
                    SelectionContainer { Text(video.error,fontSize=12.sp,color=colors.error) }
                    val clipboard = LocalClipboardManager.current
                    TextButton(onClick={clipboard.setText(AnnotatedString("Youtube Pandora! Android ${BuildConfig.VERSION_NAME}\n${video.error}"))}) { Text("エラーをコピー") }
                }
                if(video.savedUri.isNotEmpty()) Button(onClick={runCatching {
                    val uri = Uri.parse(video.savedUri)
                    context.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri,context.contentResolver.getType(uri) ?: "*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                }.onFailure { error="ファイルを開くアプリが見つかりません。ライブラリーまたはファイル管理で保存先を確認してください。" }}) { Text("保存したファイルを開く") }
            }
        },confirmButton={TextButton(onClick={preview=null}) { Text("閉じる") }},dismissButton={TextButton(enabled=!s.busy,onClick={Store.state.update { it.copy(videos=it.videos.filterNot { it.key == video.key }) }; Store.save(); preview=null}) { Text("一覧から削除") }}) }
        if(settings) {
            var imageLoading by remember { mutableStateOf(false) }
            var imageError by remember { mutableStateOf("") }
            val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
                if(uri != null) scope.launch {
                    imageLoading=true
                    imageError=""
                    runCatching { withContext(Dispatchers.IO) {
                        val decoded = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver,uri)) { decoder, info, _ ->
                            val scale = (max(info.size.width,info.size.height)/1600f).coerceAtLeast(1f)
                            decoder.setTargetSize((info.size.width/scale).toInt(),(info.size.height/scale).toInt())
                            decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
                        }
                        val target = File(context.filesDir,"wallpaper-${System.currentTimeMillis()}.jpg")
                        target.outputStream().use { decoded.compress(Bitmap.CompressFormat.JPEG,90,it) }; decoded.recycle()
                        val old = Store.state.value.preferences.wallpaper
                        Store.preferences(Store.state.value.preferences.copy(wallpaper=target.absolutePath))
                        if(old.isNotBlank()) File(old).takeIf { it.parentFile == context.filesDir }?.delete()
                    } }.onFailure { imageError="画像を読み込めません: ${it.message}" }
                    imageLoading=false
                }
            }
            if(backgroundSettings) BackgroundPreviewDialog(bitmap,p,imageLoading,imageError,
                onChange={Store.preferences(it)},onPick={pick.launch(arrayOf("image/*"))},
                onDismiss={backgroundSettings=false})
            else SettingsDialog(p,s.busy,settingsPage,onPage={settingsPage=it},
                onBackground={backgroundSettings=true},onLogs={logs=true},onDismiss={settings=false})
        }
    }
}

internal fun accentColor(bitmap: Bitmap, dark: Boolean): Color {
    var best = floatArrayOf(215f,.6f,.7f); var score = -1f
    val hsv = FloatArray(3)
    val buckets = mutableMapOf<Int,Pair<Int,Int>>()
    for(y in 0 until bitmap.height step max(1,bitmap.height/32)) for(x in 0 until bitmap.width step max(1,bitmap.width/32)) {
        val pixel = bitmap.getPixel(x,y); android.graphics.Color.colorToHSV(pixel,hsv)
        val key = (hsv[0]/20).toInt(); val old = buckets[key]; buckets[key] = (old?.first?.plus(1) ?: 1) to pixel
    }
    for((count,pixel) in buckets.values) {
        android.graphics.Color.colorToHSV(pixel,hsv)
        val value = count * (.1f+hsv[1]) * hsv[2]*hsv[2]
        if(value > score) { score=value; best=hsv.clone() }
    }
    best[1]=best[1].coerceIn(.25f,.72f); best[2]=if(dark) .65f else .52f
    return Color(android.graphics.Color.HSVToColor(best))
}


@Composable
internal fun TintBadge(text: String, modifier: Modifier = Modifier, color: Color? = null,
                      strong: Boolean = false, maxLines: Int = 2) {
    val standard = readableBadgeColor(color ?: MaterialTheme.colorScheme.primary)
    Surface(modifier=modifier,shape=RoundedCornerShape(16.dp),
        color=if(strong) strongBadgeColor(standard) else standard,contentColor=Color.White) {
        Text(text,Modifier.padding(horizontal=12.dp,vertical=7.dp),fontSize=13.sp,
            fontWeight=if(strong) FontWeight.Bold else FontWeight.Medium,
            maxLines=maxLines,overflow=TextOverflow.Ellipsis)
    }
}

@Composable
private fun TintedThumbnail(url: String, modifier: Modifier, scale: ContentScale,
                            onBitmap: (Bitmap?)->Unit = {}, onTone: (Color?)->Unit) {
    val context = LocalContext.current
    // Reuse Coil's display request/cache; software pixels can safely be sampled.
    val request = remember(context,url) { ImageRequest.Builder(context).data(url).allowHardware(false).build() }
    AsyncImage(request,"サムネイル",modifier,contentScale=scale,
        onSuccess={ state ->
            onTone(runCatching { readableBadgeColor(accentColor(state.result.drawable.toBitmap(48,48),true)) }.getOrNull())
            onBitmap(runCatching { state.result.drawable.toBitmap() }.getOrNull())
        },onError={onTone(null);onBitmap(null)})
}


@Composable
internal fun VideoPanel(video: Video, image: Boolean, glass: Float, busy: Boolean, onPreview: ()->Unit) {
    var tone by remember(video.thumbnail) { mutableStateOf<Color?>(null) }
    var thumbnailFailed by remember(video.thumbnail) { mutableStateOf(false) }
    var thumbnailBitmap by remember(video.thumbnail) { mutableStateOf<Bitmap?>(null) }
    val colors=MaterialTheme.colorScheme
    Panel(image,glass) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Checkbox(checked=video.selected,onCheckedChange={checked ->
                Store.edit(video.key) { it.copy(selected=checked) }; Store.save()
            },enabled=!busy,modifier=Modifier.width(44.dp))
            TintBadge(video.title,color=tone,maxLines=2,modifier=Modifier.weight(1f).clickable(onClick=onPreview))
        }
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Box(Modifier.fillMaxWidth().aspectRatio(16f/9f).clip(RoundedCornerShape(18.dp))
                .background(colors.surfaceVariant).clickable(onClick=onPreview).testTag("thumbnail-${video.key}")) {
                Text(if(video.thumbnail.isBlank() || thumbnailFailed) "サムネイルを取得できません" else "サムネイルを読み込み中…",Modifier.align(Alignment.Center).padding(12.dp),
                    color=colors.onSurfaceVariant,fontSize=12.sp)
                if(video.thumbnail.isNotBlank()) TintedThumbnail(video.thumbnail,Modifier.fillMaxSize(),ContentScale.Crop,
                    onBitmap={thumbnailBitmap=it}) { tone=it; thumbnailFailed=it == null }
                ThumbnailGlassLabels(video.site.ifBlank { "サイト不明" },durationText(video.duration),thumbnailBitmap,tone,Modifier.matchParentSize())
            }
            Text(video.status,fontSize=12.sp,color=if(video.status == "失敗") colors.error else colors.onSurfaceVariant)
            SavedDownloadBadge(video)
            if(video.audioInfo.isNotBlank()) Text(video.audioInfo,fontSize=12.sp,color=colors.onSurfaceVariant)
            if(video.status == "失敗") Text(video.error.ifBlank { "タップして詳細を確認" },
                Modifier.clickable(onClick=onPreview),maxLines=2,overflow=TextOverflow.Ellipsis,fontSize=11.sp,color=colors.error)
        }
    }
}
