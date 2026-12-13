package io.github.l1zerox.pandora

import android.app.*
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.hardware.display.DisplayManager
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.*
import android.widget.*
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.graphics.toArgb
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Scale
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class PipBubblePlayback(val title: String, val artwork: Bitmap?, val elapsed: String)

internal object BubbleRuntime {
    // Read on the main thread by the existing bubble refresh while the PiP owner is visible.
    var pipPlayback: (() -> PipBubblePlayback?)? = null
    val foreground=MutableStateFlow(false)
    val hideForUpdate=MutableStateFlow(false)
    private val visible=java.util.Collections.newSetFromMap(java.util.WeakHashMap<Activity,Boolean>())
    fun enter(activity: Activity) { visible.add(activity); foreground.value=true }
    fun leave(activity: Activity) { visible.remove(activity); foreground.value=visible.isNotEmpty() }
    val permission=MutableStateFlow(false)
    val error=MutableStateFlow("")
    fun sync(context: Context): Boolean {
        permission.value=Settings.canDrawOverlays(context)
        if(Store.state.value.preferences.bubble && permission.value) {
            return runCatching { ContextCompat.startForegroundService(context,Intent(context,BubbleService::class.java)) }
                .onFailure { error.value="バブルを開始できませんでした。アプリを開いて再度お試しください。"; AppLog.error("バブル開始",it) }
                .isSuccess
        } else context.stopService(Intent(context,BubbleService::class.java))
        return false
    }
}

/** A separate foreground service owns only the overlay; dismissing it never stops downloads. */
class BubbleService : Service() {
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.Main.immediate)
    private lateinit var windows: WindowManager
    private lateinit var overlayContext: Context
    private var bubble: ProgressBubble? = null
    private var panel: ScrollView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var controls: BubblePanel?=null
    private var panelArtwork: Bitmap? = null
    private var panelColor: androidx.compose.ui.graphics.Color? = null
    private var palette=bubblePalette()
    private var artwork: Bitmap? = null
    private var artworkUrl=""
    private var artworkJob: Job? = null
    private val clipboard by lazy {
        BubbleClipboard(this,{
            Store.state.value.preferences.let { it.bubble && it.bubbleClipboard } &&
                panel?.hasWindowFocus() == true && !getSystemService(KeyguardManager::class.java).isKeyguardLocked
        },{ controls?.clipboardStatus?.text=it })
    }
    private var lastState=ScreenState()
    private val positions by lazy { getSharedPreferences("bubble-window",MODE_PRIVATE) }
    override fun onBind(intent: Intent?): IBinder? = null
    private fun dp(value: Int)=(value*overlayContext.resources.displayMetrics.density).roundToInt()
    override fun onCreate() {
        super.onCreate()
        val display = getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY)
        val displayContext = createDisplayContext(display)
        overlayContext = if (Build.VERSION.SDK_INT >= 30)
            displayContext.createWindowContext(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
        else displayContext
        overlayContext.setTheme(applicationInfo.theme)
        windows=overlayContext.getSystemService(WindowManager::class.java)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("bubble","バブル管理パネル",NotificationManager.IMPORTANCE_LOW))
        val open=PendingIntent.getActivity(this,20,Intent(this,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val close=PendingIntent.getService(this,21,Intent(this,BubbleService::class.java).setAction("CLOSE"),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val notice=NotificationCompat.Builder(this,"bubble").setSmallIcon(R.drawable.ic_pandora).setContentTitle("Pandora バブル")
            .setContentText("他のアプリ上でダウンロードを管理できます").setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
            .addAction(0,"バブルを終了",close).build()
        try {
            if(Build.VERSION.SDK_INT >= 34) startForeground(202,notice,android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            else startForeground(202,notice)
        } catch(e: Exception) { failed(e); return }
        scope.launch {
            combine(Store.state,BubbleRuntime.foreground,BubbleRuntime.hideForUpdate,SavedDownloads.state) { state,_,_,_ -> state }.collect { state ->
                lastState=state
                render()
            }
        }
        scope.launch { while(isActive) { delay(1000); render(refreshContent = false); refreshWindowLayout() } }
    }
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if(intent?.action == "CLOSE") {
            Store.preferences(Store.state.value.preferences.copy(bubble=false)); stopSelf()
        } else render()
        return START_NOT_STICKY
    }
    private fun render(refreshContent: Boolean = true) {
        if(!Store.state.value.preferences.bubble || !Settings.canDrawOverlays(this)) {
            hide(); stopSelf(); return
        }
        if (refreshContent) updateArtwork()
        if(BubbleRuntime.foreground.value || BubbleRuntime.hideForUpdate.value || getSystemService(KeyguardManager::class.java).isKeyguardLocked) {
            if (bubble != null || panel != null) hide()
            return
        }
        if(bubble == null) showBubble()
        updateBubble()
        if (refreshContent) updatePanel()
    }
    private fun updateArtwork() {
        val video=bubbleVideo(lastState)
        val url=video?.let { it.thumbnail.ifBlank { youtubeThumbnail(it.url) } }.orEmpty()
        if(url == artworkUrl) return
        artworkUrl=url; artworkJob?.cancel(); palette=bubblePalette(); artwork=null
        panelArtwork=null; panelColor=null; refreshPanelBackground()
        if(url.isBlank()) return
        artworkJob=scope.launch {
            var bitmap: Bitmap? = null
            for(attempt in 0..2) {
                bitmap=try {
                    val result=imageLoader.execute(ImageRequest.Builder(this@BubbleService).data(url)
                        .size(dp(96),dp(96)).scale(Scale.FILL).allowHardware(false).build())
                    (result as? SuccessResult)?.drawable?.toBitmap()
                } catch(e: CancellationException) { throw e } catch(_: Exception) { null }
                if(bitmap != null) break
                if(attempt < 2) delay(1500L*(attempt+1))
            }
            val glass=withContext(Dispatchers.Default) {
                bitmap?.let { blurThumbnail(it,maxEdge=96,passes=6) to libraryThumbnailColor(it) }
            }
            // A slow response from a previous queue item must not recolor the current one.
            if(artworkUrl == url) {
                artwork=bitmap
                panelArtwork=glass?.first; panelColor=glass?.second; refreshPanelBackground()
                palette=bitmap?.let { bubblePalette(accentColor(it,true)) } ?: bubblePalette()
                updateBubble(); updatePanel()
            }
        }
    }
    private fun updateBubble() {
        val view = bubble ?: return
        val playback = BubbleRuntime.pipPlayback?.invoke()
        view.update(lastState, palette, if (playback != null) playback.artwork else artwork, playback)
    }

    private fun bounds(): Pair<Int,Int> {
        if(Build.VERSION.SDK_INT >= 30) {
            val metrics = windows.currentWindowMetrics
            val insets = metrics.windowInsets.getInsetsIgnoringVisibility(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            return (metrics.bounds.width() - insets.left - insets.right).coerceAtLeast(1) to
                (metrics.bounds.height() - insets.top - insets.bottom).coerceAtLeast(1)
        }
        val frame = Rect()
        bubble?.takeIf { it.isAttachedToWindow }?.getWindowVisibleDisplayFrame(frame)
        if (!frame.isEmpty) return frame.width() to frame.height()
        return overlayContext.resources.displayMetrics.let { it.widthPixels to it.heightPixels }
    }
    private fun params(width: Int,height: Int)=WindowManager.LayoutParams(width,height,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
        PixelFormat.TRANSLUCENT).apply {
            gravity=Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= 30) {
                setFitInsetsTypes(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
                setFitInsetsIgnoringVisibility(true)
            }
        }
    private fun clamp(p: WindowManager.LayoutParams, area: Pair<Int,Int> = bounds()) {
        val (width,height)=area
        p.x=p.x.coerceIn(0,(width-p.width).coerceAtLeast(0))
        p.y=p.y.coerceIn(0,(height-p.height).coerceAtLeast(0))
    }
    private fun panelRect(area: Pair<Int,Int>, anchor: WindowManager.LayoutParams) = placeBubblePanel(
        area.first, area.second, BubbleWindowRect(anchor.x,anchor.y,anchor.width,anchor.height), dp(344), dp(if(lastState.videos.isEmpty() && !lastState.busy) 344 else 500), dp(8)
    )

    private fun refreshWindowLayout() {
        val icon = bubble ?: return
        val anchor = bubbleParams ?: return
        val area = bounds()
        val oldX = anchor.x
        val oldY = anchor.y
        clamp(anchor, area)
        runCatching {
            if (anchor.x != oldX || anchor.y != oldY) windows.updateViewLayout(icon, anchor)
            val view = panel ?: return
            val p = panelParams ?: return
            val rect = panelRect(area, anchor)
            if (p.x != rect.x || p.y != rect.y || p.width != rect.width || p.height != rect.height) {
                p.x = rect.x; p.y = rect.y; p.width = rect.width; p.height = rect.height
                windows.updateViewLayout(view, p)
            }
        }.onFailure(::failed)
    }
    private fun showBubble() {
        val view=ProgressBubble(overlayContext) { if(panel == null) showPanel() else hidePanel() }
        val p=params(dp(68),dp(68)).apply { x=positions.getInt("x",bounds().first-dp(76)); y=positions.getInt("y",dp(180)); clamp(this) }
        var downX=0f; var downY=0f; var oldX=0; var oldY=0; var moved=false
        view.setOnTouchListener { v,event ->
            when(event.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX=event.rawX; downY=event.rawY; oldX=p.x; oldY=p.y; moved=false; true }
                MotionEvent.ACTION_MOVE -> {
                    if(abs(event.rawX-downX)+abs(event.rawY-downY) > ViewConfiguration.get(overlayContext).scaledTouchSlop) moved=true
                    if(moved) {
                        hidePanel(); p.x=oldX+(event.rawX-downX).roundToInt(); p.y=oldY+(event.rawY-downY).roundToInt(); clamp(p)
                        runCatching { windows.updateViewLayout(v,p) }.onFailure(::failed)
                    }; true
                }
                MotionEvent.ACTION_UP -> {
                    if(!moved) v.performClick()
                    positions.edit().putInt("x",p.x).putInt("y",p.y).apply(); true
                }
                MotionEvent.ACTION_CANCEL -> true
                else -> false
            }
        }
        runCatching { windows.addView(view,p); bubble=view; bubbleParams=p }.onFailure(::failed)
    }
    private fun touchesBubble(event: MotionEvent): Boolean {
        val view=bubble?.takeIf { it.isAttachedToWindow } ?: return false
        val location=IntArray(2)
        view.getLocationOnScreen(location)
        return event.rawX >= location[0] && event.rawX < location[0]+view.width &&
            event.rawY >= location[1] && event.rawY < location[1]+view.height
    }
    private fun showPanel() {
        if(panel != null) return
        val anchor=bubbleParams ?: return
        val rect=panelRect(bounds(),anchor)
        val container=BubblePanel(overlayContext,::hidePanel,open={ action ->
            runCatching {
                startActivity(Intent(this,MainActivity::class.java).setAction(action).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
            }.onFailure(::failed)
        },command=::command,exit={
            Store.preferences(Store.state.value.preferences.copy(bubble=false))
            stopSelf()
        })
        val view=object: ScrollView(overlayContext) {
            private var backDispatcher: android.window.OnBackInvokedDispatcher? = null
            private var backCallback: android.window.OnBackInvokedCallback? = null
            override fun onAttachedToWindow() {
                super.onAttachedToWindow()
                if(Build.VERSION.SDK_INT >= 33) {
                    backDispatcher=findOnBackInvokedDispatcher()
                    backCallback=android.window.OnBackInvokedCallback { hidePanel() }.also {
                        backDispatcher?.registerOnBackInvokedCallback(android.window.OnBackInvokedDispatcher.PRIORITY_OVERLAY,it)
                    }
                }
            }
            override fun onDetachedFromWindow() {
                if(Build.VERSION.SDK_INT >= 33) backCallback?.let { backDispatcher?.unregisterOnBackInvokedCallback(it) }
                backCallback=null; backDispatcher=null
                super.onDetachedFromWindow()
            }
            override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
                super.onWindowFocusChanged(hasWindowFocus); clipboard.focusChanged(hasWindowFocus)
            }
            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if(event.keyCode == KeyEvent.KEYCODE_BACK) {
                    if(event.action == KeyEvent.ACTION_UP) hidePanel()
                    return true
                }
                return super.dispatchKeyEvent(event)
            }
        }.apply {
            addView(container); isFillViewport=true; isFocusableInTouchMode=true
            background=panelGlassBackground(); clipToOutline=true
            setOnTouchListener { _,event ->
                if(event.actionMasked == MotionEvent.ACTION_OUTSIDE) {
                    // The bubble handles its own tap on ACTION_UP. Closing here on DOWN would
                    // make that same tap reopen the panel instead of toggling it closed.
                    if(!touchesBubble(event)) hidePanel()
                    true
                } else false
            }
        }
        val p=params(rect.width,rect.height).apply {
            // Only the explicitly opened panel takes focus. The small bubble never does.
            flags=WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM or WindowManager.LayoutParams.FLAG_WATCH_OUTSIDE_TOUCH
            softInputMode=WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
            x=rect.x; y=rect.y
        }
        runCatching {
            windows.addView(view,p); panel=view; panelParams=p; controls=container
            bubble?.setPanelExpanded(true)
            view.requestFocus(); updatePanel()
        }.onFailure(::failed)
    }
    private fun updatePanel() { controls?.update(lastState,palette,artwork) }
    private fun command(action: String) {
        runCatching {
            val intent=Intent(this,DownloadService::class.java).setAction(action)
            if(action == "DOWNLOAD") ContextCompat.startForegroundService(this,intent) else startService(intent)
        }.onFailure { AppLog.error("バブル操作",it); Toast.makeText(this,"アプリを開いて再度操作してください。",Toast.LENGTH_LONG).show() }
    }
    private fun hidePanel() {
        clipboard.close()
        panel?.let { runCatching { windows.removeView(it) } }; panel=null; panelParams=null
        bubble?.setPanelExpanded(false)
        controls=null
    }
    private fun panelGlassBackground(): ArtworkGlassDrawable {
        val tint=androidx.compose.ui.graphics.lerp(artworkGlassTint(panelColor),
            androidx.compose.ui.graphics.Color(0xFF11151F),if(panelArtwork == null) .72f else .38f)
        return ArtworkGlassDrawable(panelArtwork,tint,overlayContext.resources.displayMetrics.density,strongFrost=true)
    }
    private fun refreshPanelBackground() { panel?.background=panelGlassBackground() }
    private fun hide() { hidePanel(); bubble?.let { runCatching { windows.removeView(it) } }; bubble=null; bubbleParams=null }
    private fun failed(error: Throwable) {
        BubbleRuntime.error.value="バブルを表示できませんでした。「他のアプリの上に表示」の許可を確認してください。"
        AppLog.error("バブル表示",error); hide(); stopSelf()
    }
    override fun onConfigurationChanged(newConfig: Configuration) { super.onConfigurationChanged(newConfig); render(); refreshWindowLayout() }
    override fun onDestroy() { scope.cancel(); hide(); stopForeground(STOP_FOREGROUND_REMOVE); super.onDestroy() }
}

internal class ProgressBubble @JvmOverloads constructor(context: Context, private val open: ()->Unit = {}): View(context) {
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    private val imagePaint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val imageMatrix=Matrix()
    private val ring=RectF()
    private val badge=RectF()
    private val icon=context.applicationInfo.loadIcon(context.packageManager)
    private var state=ScreenState()
    private var palette=bubblePalette()
    private var thumbnail: Bitmap? = null
    private var playback: PipBubblePlayback? = null
    private var panelExpanded=false
    init { isClickable=true; isFocusable=true; importantForAccessibility=IMPORTANT_FOR_ACCESSIBILITY_YES }
    fun update(value: ScreenState, colors: BubblePalette, bitmap: Bitmap?, pip: PipBubblePlayback?) {
        if (state === value && palette == colors && thumbnail === bitmap && playback == pip) return
        if(thumbnail !== bitmap) {
            thumbnail=bitmap
            imagePaint.shader=bitmap?.let { BitmapShader(it,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP) }
            positionThumbnail()
        }
        state=value; palette=colors; playback=pip; updateDescription()
        invalidate()
    }
    fun setPanelExpanded(value: Boolean) { panelExpanded=value; updateDescription(); invalidate() }
    private fun updateDescription() {
        val media = playback?.let { "${it.title}。再生位置 ${it.elapsed}" } ?: bubbleVideo(state)?.title.orEmpty()
        contentDescription="Pandora DL管理パネルを${if(panelExpanded) "閉じる" else "開く"}。$media。${if(state.paused) "一時停止中" else state.message}"
    }
    private fun positionThumbnail() {
        val bitmap=thumbnail ?: return
        val size=minOf(width,height).toFloat()
        if(size <= 0) return
        val scale=size*.75f/minOf(bitmap.width,bitmap.height)
        imageMatrix.setScale(scale,scale)
        imageMatrix.postTranslate((size-bitmap.width*scale)/2,(size-bitmap.height*scale)/2)
        imagePaint.shader?.setLocalMatrix(imageMatrix)
    }
    override fun onSizeChanged(w: Int,h: Int,oldw: Int,oldh: Int) { super.onSizeChanged(w,h,oldw,oldh); positionThumbnail() }
    override fun performClick(): Boolean { super.performClick(); open(); return true }
    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val size=minOf(width,height).toFloat(); val center=size/2
        paint.style=Paint.Style.FILL; paint.color=palette.surface.toArgb()
        canvas.drawCircle(center,center,size*.495f,paint)
        paint.style=Paint.Style.STROKE; paint.strokeWidth=size*.056f; paint.strokeCap=Paint.Cap.ROUND
        ring.set(size*.063f,size*.063f,size*.937f,size*.937f)
        paint.color=if(panelExpanded) 0x90FFFFFF.toInt() else palette.track.toArgb()
        canvas.drawOval(ring,paint)
        paint.color=palette.ring.toArgb()
        val fraction=state.progress?.takeIf { it.isFinite() }?.coerceIn(0f,1f)
        if(fraction != null && state.busy) canvas.drawArc(ring,-90f,fraction*360,false,paint)
        else if(state.busy && !state.paused) {
            canvas.drawArc(ring,(android.os.SystemClock.uptimeMillis()%1800)/5f,85f,false,paint); postInvalidateDelayed(80)
        }
        if(thumbnail != null) canvas.drawCircle(center,center,size*.375f,imagePaint)
        else {
            val top=if(state.busy || playback != null) .18f else .16f
            val edge=if(state.busy || playback != null) .22f else .16f
            icon.setBounds((size*edge).roundToInt(),(size*top).roundToInt(),
                (size*(1-edge)).roundToInt(),(size*(top+1-2*edge)).roundToInt())
            icon.draw(canvas)
        }
        if(playback != null || state.busy) {
            val label=playback?.elapsed ?: (if(state.paused) "Ⅱ" else fraction?.let { "${(it*100).roundToInt()}%" } ?: "DL")
            paint.style=Paint.Style.FILL; paint.textAlign=Paint.Align.CENTER; paint.textSize=size*.16f
            val width=paint.measureText(label)
            if(width > size*.63f) paint.textSize*=size*.63f/width
            val halfWidth=paint.measureText(label)/2+size*.055f
            badge.set(center-halfWidth,size*.64f,center+halfWidth,size*.85f)
            paint.color=0xDD000000.toInt(); canvas.drawRoundRect(badge,size*.08f,size*.08f,paint)
            paint.color=Color.WHITE; canvas.drawText(label,center,badge.centerY()-(paint.descent()+paint.ascent())/2,paint)
        }
    }
}
