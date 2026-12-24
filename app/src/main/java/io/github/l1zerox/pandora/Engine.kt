package io.github.l1zerox.pandora

import android.content.ContentValues
import android.content.Context
import android.provider.MediaStore
import android.system.Os
import android.system.OsConstants
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import org.json.JSONObject
import java.io.File
import java.util.UUID
import java.util.concurrent.CancellationException
import java.util.concurrent.atomic.AtomicBoolean

class Engine(private val context: Context, private val progress: (String, Float?, String) -> Unit) {
    private val control = TransferControl()
    val paused get() = control.paused
    @Volatile private var native: Process? = null
    private var recoveryUpdateAttempted = false
    private val id = UUID.randomUUID().toString()
    fun init(installBundled: Boolean = true) {
        AppLog.info("準備","yt-dlp / FFmpegを初期化")
        YoutubeDL.init(context); FFmpeg.init(context); check()
        if(installBundled) BundledExtractor.install(context,::check)
        AppLog.info("準備","初期化完了 / yt-dlp ${BundledExtractor.version(context) ?: "確認できません"} / QuickJS=${File(context.applicationInfo.nativeLibraryDir,"libqjs.so").exists()} / 空き容量 ${context.filesDir.usableSpace / (1024*1024)} MiB")
    }
    fun check() { control.check() }
    fun pause() { control.pause(); stopProcesses() }
    fun cancel() {
        control.cancel(); stopProcesses()
    }
    @Synchronized private fun stopProcesses() {
        native?.destroyForcibly()
        // Stop only descendants of this app's PID, never processes owned by another app.
        killDescendants()
        runCatching { YoutubeDL.destroyProcessById(id) }
    }
    private fun killDescendants() {
        val parentMap = mutableMapOf<Int, Int>()
        File("/proc").listFiles()?.forEach { file ->
            val pid = file.name.toIntOrNull() ?: return@forEach
            runCatching {
                val status = File(file,"status").readLines()
                fun number(prefix: String) = status.first { it.startsWith(prefix) }.substringAfter(':').trim().split(Regex("\\s+"))[0].toInt()
                if(number("Uid:") == android.os.Process.myUid()) parentMap[pid] = number("PPid:")
            }
        }
        val descendants = mutableSetOf(android.os.Process.myPid())
        repeat(12) { parentMap.forEach { (pid, parent) -> if(parent in descendants) descendants.add(pid) } }
        descendants.filter { it != android.os.Process.myPid() }.reversed().forEach { pid -> runCatching { Os.kill(pid, OsConstants.SIGKILL) } }
    }
    private fun request(url: String) = YoutubeDLRequest(url).apply {
        addOption("--socket-timeout", "20"); addOption("--retries", "3")
        addOption("--no-colors"); addOption("--newline"); addOption("--no-mtime")
        addOption("--match-filter", downloadSourceFilter)
    }
    private fun isTransferReport(line: String) = line.startsWith(AUDIO_SELECTION_PREFIX) ||
        line.startsWith(AUDIO_FILE_PREFIX) || line.startsWith(VIDEO_INFO_PREFIX)

    private fun execute(request: YoutubeDLRequest, onReport: ((String)->Unit)? = null, range: ResolvedSaveRange? = null): String {
        check()
        val lateStopHandled=AtomicBoolean(false)
        return YoutubeDL.execute(request, id) { percent, eta, line ->
            if(control.stopped) {
                // Covers a stop arriving between check() and the library's process creation.
                if(lateStopHandled.compareAndSet(false,true)) stopProcesses()
                return@execute
            }
            val trimmed=line.trimStart()
            if(isTransferReport(trimmed)) { onReport?.invoke(trimmed); return@execute }
            if(line.trimStart().startsWith("{")) return@execute
            if (range != null && '=' in line && line.substringBefore('=').all { it.isLetterOrDigit() || it == '_' }) {
                if (line.startsWith("out_time_us=")) {
                    val seconds = line.substringAfter('=').toDoubleOrNull()?.div(1e6) ?: return@execute
                    val fraction = range.duration?.let { (seconds / it).toFloat().coerceIn(0f, 1f) }
                    progress("ダウンロード中", fraction, "指定範囲を取得中 · ${durationText(seconds.coerceAtLeast(0.0))}")
                }
                return@execute
            }
            transferProgress(line)?.let { progress("ダウンロード中",it.fraction,line); return@execute }
            val phase = if(line.contains("[download]")) "ダウンロード中" else if(line.contains("[Merger]") || line.contains("[ExtractAudio]")) "変換中" else "情報を確認中"
            progress(phase, percent.takeIf { it >= 0 }?.coerceIn(0f,100f)?.div(100f),
                line.take(300) + if(eta >= 0) " · 残り ${durationText(eta.toDouble())}" else "")
        }.also { response ->
            check()
            if(onReport != null) response.out.lineSequence().map { it.trimStart() }.filter(::isTransferReport).forEach(onReport)
            if(response.err.isNotBlank()) AppLog.info("yt-dlp診断",response.err)
        }.out
    }
    fun discover(url: String, playlist: Boolean): List<Video> {
        checkDownloadSource(url)
        AppLog.info("情報取得","開始 / プレイリスト=$playlist / $url")
        val req = request(url).apply {
            addOption("--dump-single-json"); addOption("--skip-download"); addOption("--flat-playlist")
            addOption("--playlist-end", "500")
            if(!playlist) addOption("--no-playlist")
        }
        val root = JSONObject(execute(req))
        val entries = root.optJSONArray("entries")
        return if(entries == null) {
            val item=video(root,url)
            // A duration refresh often already contains all the preview sheets.
            NetworkRangePreviewLoader.rememberDiscovery(item,root)
            listOf(item)
        } else (0 until entries.length()).mapNotNull { i ->
            entries.optJSONObject(i)?.let { runCatching { video(it,url) }.getOrNull() }
        }
    }
    private fun video(json: JSONObject, fallback: String): Video {
        require(!json.optBoolean("is_live") && json.optString("live_status") !in listOf("is_live", "is_upcoming")) { "配信中・配信予定のライブは対象外です。" }
        val site = json.optString("extractor_key", json.optString("ie_key", json.optString("extractor", "video")))
        val videoId = json.optString("id")
        val url = if(site.startsWith("youtube",true) && videoId.isNotBlank()) "https://www.youtube.com/watch?v=$videoId"
            else json.optString("webpage_url",json.optString("url",fallback))
        checkDownloadSource(url,site)
        checkDownloadSource(json.optString("url"),json.optString("extractor"))
        validUrls(url)
        val thumbnails = json.optJSONArray("thumbnails")
        val thumb = json.optString("thumbnail").ifBlank { thumbnails?.optJSONObject((thumbnails.length()-1).coerceAtLeast(0))?.optString("url") ?: "" }
        return Video("${site.lowercase()}:${videoId.ifBlank { url }}",url,json.optString("title","タイトル不明"),site,
            parsedDuration(json.optString("duration")) ?: parsedDuration(json.optString("duration_string")),thumb,
            resolved=json.optString("_type") !in listOf("url","url_transparent"))
    }
    fun download(video: Video, preferences: Preferences, workspace: File? = null): String {
        checkDownloadSource(video.url,video.site)
        // Reject a known out-of-bounds start before spending time downloading the source.
        val range=resolveSaveRange(preferences.saveRange,video.duration)
        if(range != null) AppLog.info("保存範囲","指定区間を直接取得 / ${preferences.saveRange.summary()}")
        val folder=preferences.saveFolders.forFormat(preferences.format)
        if(folder != null) requireSaveFolder(context,folder)
        val work = (workspace ?: File(context.cacheDir, "download-${UUID.randomUUID()}")).apply { mkdirs() }
        try {
            var selectedAudio: AudioDecision? = null
            var selectedSource: File? = null
            var media=video
            val resolveInline=video.resolveDuringTransfer(preferences)
            fun reportTransfer(line: String) {
                if(line.startsWith(VIDEO_INFO_PREFIX)) {
                    if(resolveInline && !media.resolved) {
                        media=video.withTransferInfo(line) ?: return
                        Store.edit(video.key) { it.withMetadata(media) }
                        Store.save()
                    }
                    return
                }
                if(line.startsWith(AUDIO_FILE_PREFIX)) { selectedSource=selectedAudioSource(work,line); return }
                val decision=parseAudioSelection(line) ?: return
                if(decision == selectedAudio) return
                selectedAudio=decision
                Store.edit(video.key) { it.copy(audioInfo=decision.label) }; Store.save()
                AppLog.info("音声の選択","${decision.label} / ${decision.details}")
            }
            if(preferences.preferJapaneseAudio) {
                progress("情報を確認中",null,"日本語音声の対応を確認しています…")
                Store.edit(video.key) { it.copy(audioInfo="日本語音声を判別中…") }
            }
            withYoutubeRecovery(video.url,::check,::recoverYoutubeDownload) {
            selectedAudio=null; selectedSource=null
            val req = request(video.url).apply {
                addOption("--no-playlist"); addOption("-f", formatSelector(preferences))
                addOption("-S", "res,fps,vcodec:h264,acodec:aac")
                addOption("-o", File(work,if(preferences.preferJapaneseAudio) AUDIO_OUTPUT_NAME else "source.%(ext)s").absolutePath)
                addOption("--merge-output-format", "mkv")
                addTransferOptions(range,preferences.format,preferences.concurrentFragments)
                if(resolveInline) addOption("--print",VIDEO_INFO_TEMPLATE)
                // Observe the chosen audio even with priority off; observation never changes -f.
                addAudioSelectionOptions()
                addOption("--progress-template","download:PANDORA_PROGRESS|%(progress.status)s|%(progress.downloaded_bytes)s|%(progress.total_bytes)s|%(progress.total_bytes_estimate)s|%(progress.speed)s|%(progress.eta)s")
            }
            execute(req,::reportTransfer,range)
            }
            if(resolveInline && !media.resolved) {
                // Older extractors may omit the before_dl fields. Retain the previous lookup as a fallback.
                val found=discover(video.url,false).firstOrNull() ?: error("動画情報を取得できませんでした。")
                media=video.withMetadata(found)
                Store.edit(video.key) { it.withMetadata(media) }
                Store.save()
            }
            if(preferences.preferJapaneseAudio && selectedAudio == null) {
                val label="音声の言語を判別できず、通常の取得結果を使用"
                Store.edit(video.key) { it.copy(audioInfo=label) }; Store.save()
                AppLog.info("音声の選択",label)
            }
            AppLog.info("ダウンロード","取得完了、動画の解析へ")
            val source = (if(preferences.preferJapaneseAudio || range != null) selectedSource?.takeIf { it.isFile } else
                work.listFiles()!!.firstOrNull { it.name.matches(Regex("source\\.[a-zA-Z0-9]+")) && it.extension !in listOf("part","ytdl","json") })
                ?: error("保存する動画ファイルがありません。")
            check()
            val metadata = JSONObject(runNative("libffprobe.so",listOf("-v","error","-show_streams","-show_format","-of","json",source.absolutePath)))
            val streams = metadata.getJSONArray("streams")
            val list = (0 until streams.length()).map { streams.getJSONObject(it) }
            val visual = list.firstOrNull { it.optString("codec_type") == "video" && it.optJSONObject("disposition")?.optInt("attached_pic") != 1 }
            val audio = list.firstOrNull { it.optString("codec_type") == "audio" }
            val duration = parsedDuration(metadata.optJSONObject("format")?.optString("duration"))
                ?: parsedDuration(audio?.optString("duration")) ?: parsedDuration(visual?.optString("duration"))
                ?: (if (range == null) positiveDuration(media.duration) else range.duration) ?: 0.0
            if(range == null && duration > 0) {
                Store.edit(video.key) { if(mediaIdentity(it.url) == mediaIdentity(video.url)) it.copy(duration=duration) else it }
                Store.save()
            }
            val output = File(work, "output.${preferences.format.lowercase()}")
            AppLog.info("動画解析","映像=${visual?.optString("codec_name")} / ${visual?.optInt("width")}x${visual?.optInt("height")} / fps=${visual?.optString("avg_frame_rate")} (nominal=${visual?.optString("r_frame_rate")}) / 音声=${audio?.optString("codec_name")} / 時間=$duration 秒")
            val outputDuration=range?.duration ?: duration
            // The section already starts at zero. Only cap the output duration during conversion.
            val args = conversionInputArgs(source.absolutePath).toMutableList()
            var interpolating = false
            var attachedCover = false
            if(preferences.format == "MP3") {
                require(audio != null) { "音声がない動画です。" }
                progress("変換中",null,"アルバムアートを準備しています…")
                val cover=prepareMp3Artwork(context,media,preferences,work)
                attachedCover=cover != null
                check()
                args += mp3EncodingArgs(preferences.audio,cover?.absolutePath)
            } else {
                require(visual != null) { "映像がありません。MP3を選択してください。" }
                val motionFilter = if(preferences.fps == INTERPOLATED_FPS) {
                    interpolationFilter(frameRate(visual.optString("avg_frame_rate")) ?: frameRate(visual.optString("r_frame_rate")),outputDuration)
                } else null
                interpolating = motionFilter != null
                if(interpolating) {
                    require(runNative("libffmpeg.so",listOf("-hide_banner","-filters")).contains("minterpolate")) { "この端末のFFmpegはフレーム補間に対応していません。" }
                    AppLog.info("フレーム補間","中間フレームを生成して60fpsにします（CPU）。")
                }
                val copy = canCopyVideo(visual.optString("codec_name"),visual.optString("pix_fmt"),preferences.fps,
                    visual.optString("avg_frame_rate"),visual.optString("r_frame_rate"))
                AppLog.info("変換方式",if(copy) "映像を再圧縮せずMP4へ保存" else "CPU変換 / 入力1スレッド・フィルター1・映像出力2 / ${preferences.fps}")
                args += listOf("-map","0:v:0","-map","0:a:0?") + videoEncodingArgs(copy,preferences.fps,motionFilter)
                args += if(range == null && audio?.optString("codec_name") == "aac") listOf("-c:a","copy") else listOf("-c:a","aac","-b:a","192k")
                args += listOf("-movflags","+faststart")
                if(selectedAudio?.usesJapanese == true && audio != null) args += listOf("-metadata:s:a:0","language=jpn")
                args += autoDubbedMetadataArgs(selectedAudio,audio != null)
            }
            args += range?.outputArgs() ?: emptyList()
            val conversionDetail = (if(interpolating) "フレーム補間中（CPU・60fps）" else "${preferences.format} 変換中") +
                (if(range != null) " · ${preferences.saveRange.summary()}" else "")
            progress("変換中", null, conversionDetail)
            val conversionStart=System.nanoTime()
            args += listOf("-progress","pipe:1","-nostats",output.absolutePath)
            runNative("libffmpeg.so",args) { line ->
                if(line.startsWith("out_time_us=")) line.substringAfter('=').toDoubleOrNull()?.let {
                    val detail="PANDORA_CONVERT|${it/1e6}|$outputDuration|${(System.nanoTime()-conversionStart)/1e9}"
                    progress("変換中",transferProgress(detail)?.fraction,detail)
                }
            }
            require(output.exists() && output.length() > 0) { "変換後のファイルがありません。" }
            val verifiedOutput=if(attachedCover || interpolating || range != null)
                JSONObject(runNative("libffprobe.so",listOf("-v","error","-show_streams","-show_format","-of","json",output.absolutePath))) else null
            if(range != null) {
                val outputStreams=requireNotNull(verifiedOutput).getJSONArray("streams")
                val expectedType=if(preferences.format == "MP3") "audio" else "video"
                require(positiveDuration(parsedDuration(verifiedOutput.optJSONObject("format")?.optString("duration"))) != null &&
                    (0 until outputStreams.length()).any { outputStreams.getJSONObject(it).optString("codec_type") == expectedType }) {
                    "指定範囲に保存できる映像・音声がありません。開始・終了時刻を確認してください。"
                }
            }
            if(attachedCover) {
                val verified=requireNotNull(verifiedOutput).getJSONArray("streams")
                require((0 until verified.length()).any { verified.getJSONObject(it).optJSONObject("disposition")?.optInt("attached_pic") == 1 }) {
                    "MP3へのアルバムアート埋め込みを確認できませんでした。"
                }
            }
            if(interpolating) {
                val verified=requireNotNull(verifiedOutput).getJSONArray("streams")
                val rate=(0 until verified.length()).map { verified.getJSONObject(it) }.first { it.optString("codec_type") == "video" }.optString("avg_frame_rate")
                require(kotlin.math.abs((frameRate(rate) ?: 0.0)-60) < .01) { "補間後の60fps検証に失敗しました。" }
            }
            check()
            val format=preferences.format
            progress("端末へ保存中",null,saveLocationLabel(format,folder))
            val name="${safeName(media.title)} [${safeName(media.key.substringAfter(':'))}]${range?.fileSuffix().orEmpty()}.${format.lowercase()}"
            val uri=if(folder == null) publish(output,name,format) else {
                check()
                writeFolderDownload(context,folder,name,format,{ copySavedMedia(output,it,::check) }) { document ->
                    check()
                    SavedDownloads.record(media,format,document.toString(),preferences.saveRange.identity(),folderFile=name)
                }.also { AppLog.info("保存","書き込み完了 / $it") }
            }
            if(preferences.format == "MP4" && autoDubbedMetadataArgs(selectedAudio,audio != null).isNotEmpty()) {
                runCatching { SavedAudioMetadata.recordAutoDubbed(context,uri) }
                    .onSuccess { AppLog.info("音声ラベル","オートダビング版をライブラリーへ記録 / $uri") }
                    .onFailure { AppLog.error("音声ラベルの記録",it) }
            }
            return uri
        } finally { if(!control.paused) work.deleteRecursively() }
    }
    private fun runNative(binary: String, args: List<String>, line: ((String)->Unit)? = null): String {
        check()
        val builder = NativeRuntime.command(context,binary,args)
        AppLog.info("ネイティブ処理","$binary 開始 / ライブラリー参照先=python,ffmpeg")
        ProcessDiagnostics.memory(context,"$binary 開始前")
        val process = builder.start(); native = process
        AppLog.info("ネイティブ処理","$binary プロセス起動完了")
        if(control.stopped) process.destroyForcibly()
        val output = StringBuilder()
        var lastMemory=System.nanoTime()
        var firstLine=true
        try {
            process.inputStream.bufferedReader().useLines { lines -> lines.forEach {
                check()
                if(firstLine) {
                    firstLine=false
                    AppLog.info("ネイティブ出力","$binary 最初の出力: ${it.take(500)}")
                }
                line?.invoke(it)
                if(binary == "libffmpeg.so" && System.nanoTime()-lastMemory > 5_000_000_000L) {
                    lastMemory=System.nanoTime(); ProcessDiagnostics.memory(context,"変換中")
                }
                if(binary == "libffmpeg.so" && (it.contains("Error",ignoreCase=true) || it.contains("failed",ignoreCase=true) || it.startsWith("Stream mapping:"))) AppLog.info("FFmpeg出力",it)
                if(output.length > 100_000) output.delete(0,50_000)
                output.appendLine(it)
            } }
            val exit = process.waitFor(); check()
            AppLog.info("ネイティブ処理","$binary 終了コード=$exit")
            check(exit == 0) { "${if(binary == "libffprobe.so") "動画の解析" else "変換"}に失敗しました: ${output.takeLast(1600)}" }
            return output.toString()
        } finally { if(process.isAlive) process.destroyForcibly(); native = null }
    }
    private fun publish(file: File, name: String, format: String): String {
        val resolver = context.contentResolver
        // Video/Audio insert endpoints reject Download paths; publish typed media via Downloads.
        val collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        AppLog.info("保存","開始 / ${saveRelativePath(format)} / ${file.length()} bytes")
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME,name)
            put(MediaStore.MediaColumns.MIME_TYPE,savedMediaMime(format))
            put(MediaStore.MediaColumns.RELATIVE_PATH,saveRelativePath(format))
            put(MediaStore.MediaColumns.IS_PENDING,1)
        }
        val uri = resolver.insert(collection,values) ?: error("保存先を作成できません。")
        try {
            resolver.openOutputStream(uri,"w")!!.use { copySavedMedia(file,it,::check) }
            check()
            check(resolver.update(uri,ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING,0) },null,null) == 1) {
                "保存したメディアを公開できませんでした。"
            }
            AppLog.info("保存","書き込み・公開完了 / $uri")
            return uri.toString()
        } catch(error: Exception) { resolver.delete(uri,null,null); throw error }
    }
    private fun recoverYoutubeDownload() {
        check()
        AppLog.info("YouTube 403","yt-dlp ${BundledExtractor.version(context)} / 動画情報を取り直して1回だけ再試行します。")
        if(!recoveryUpdateAttempted) {
            recoveryUpdateAttempted=true
            progress("更新を確認中",null,"YouTube 403のためyt-dlpを確認しています…")
            try { update() }
            catch(error: Exception) { check(); AppLog.error("yt-dlp更新",error) }
        }
        check()
        progress("再試行中",null,"動画データのURLを取得し直しています…")
    }
    fun update() {
        check()
        YoutubeDL.updateYoutubeDL(context,YoutubeDL.UpdateChannel.STABLE)
        check()
        AppLog.info("yt-dlp更新","現在のバージョン: ${BundledExtractor.version(context) ?: "確認できません"}")
    }
}
