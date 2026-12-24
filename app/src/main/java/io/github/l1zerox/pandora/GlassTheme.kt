package io.github.l1zerox.pandora

import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class GlassStyle(val id:String, val label:String, val note:String, val hue:Color,
    val glow:Color, val accent:Color, val radius:Int) {
    STANDARD("standard","標準","これまでの画面",Color(0xff3960cf),Color(0xff779fee),Color(0xff3864db),22),
    FROST("frost","フロスト","青いすりガラスとアルバムリスト",Color(0xff1676ee),Color(0xff63f6ff),Color(0xff155ac5),24),
    PRISM("prism","プリズム","虹色の反射と2列のアルバム",Color(0xff9742ff),Color(0xffff67bc),Color(0xff7642cf),20),
    SMOKE("smoke","スモーク","琥珀色の光とコンパクトな一覧",Color(0xffbd6020),Color(0xffffbf6d),Color(0xffa34813),14),
    PEARL("pearl","パール","真珠の光沢と丸い操作ボタン",Color(0xff0b978c),Color(0xffffb291),Color(0xff006f68),30);

    companion object {
        fun selected(id:String, beta:Boolean = BuildConfig.BETA): GlassStyle =
            if(beta) entries.firstOrNull { it.id == id } ?: STANDARD else STANDARD
    }
}

internal data class GlassScene(val style:GlassStyle,val dark:Boolean,val blur:ImageBitmap?,
    val bounds:State<Rect>,val transparency:Float,val opacity:Float,val base:Color)

internal val LocalGlass=staticCompositionLocalOf<GlassScene?> { null }

@Composable
internal fun GlassPage(p:Preferences,wallpaper:Bitmap?,library:Boolean,content:@Composable ()->Unit) {
    val style=GlassStyle.selected(p.glassStyle)
    if(style==GlassStyle.STANDARD) { content(); return }
    val dark=p.dark
    val colors=MaterialTheme.colorScheme
    val base=lerp(if(dark) Color(0xff060b17) else Color(0xfff8fbff),style.hue,if(dark) .065f else .035f)
    val surface=lerp(base,style.hue,if(dark) .10f else .025f)
    val ink=if(dark) Color.White else Color(0xff101928)
    val scheme=colors.copy(primary=style.accent,onPrimary=Color.White,surface=surface,onSurface=ink,
        onSurfaceVariant=lerp(ink,base,.12f),background=base,onBackground=ink,
        secondaryContainer=lerp(surface,style.hue,.3f),onSecondaryContainer=ink)
    val boundary=remember { mutableStateOf(Rect.Zero) }
    val strength=if(library) p.libraryBlur.coerceIn(0,20) else (p.blur.toInt()/2+4).coerceIn(4,20)
    val backdrop by key(style,dark,wallpaper) {
        produceState<Bitmap?>(wallpaper) {
            if(wallpaper==null) value=withContext(Dispatchers.Default) { glassWallpaper(style,dark) }
        }
    }
    val blurred by key(backdrop) {
        produceState<ImageBitmap?>(null,strength) {
            val src=backdrop ?: return@produceState
            value=withContext(Dispatchers.Default) {
                (if(strength==0) src else blurThumbnail(src,maxEdge=120,passes=strength)).asImageBitmap()
            }
        }
    }
    // Keep even a pure white wallpaper from washing out a dark pane at maximum transparency.
    val opacity=if(wallpaper==null) 0f else .50f+.50f*p.opacity.coerceIn(0f,1f)
    val alpha=if(library) p.libraryGlass else p.glass
    val scene=remember(style,dark,blurred,alpha,opacity) { GlassScene(style,dark,blurred,boundary,alpha,opacity,base) }
    MaterialTheme(colorScheme=scheme) {
        CompositionLocalProvider(LocalGlass provides scene) {
            Box(Modifier.fillMaxSize().background(base).onGloballyPositioned {
                boundary.value=Rect(it.positionInWindow(),it.size.toSize())
            }) {
                if(wallpaper!=null) WallpaperLayer(wallpaper,p,Modifier.fillMaxSize())
                else backdrop?.let { Image(it.asImageBitmap(),null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop) }
                // Bound contrast for text outside the panes, even with a custom white/black wallpaper.
                Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(
                    base.copy(alpha=if(wallpaper!=null) .69f else .34f),
                    base.copy(alpha=if(wallpaper!=null) .60f else .02f),
                    base.copy(alpha=if(wallpaper!=null) .65f else .22f)))))
                content()
            }
        }
    }
}

// A single blurred texture is shared by all panes. Scroll changes only the crop, never the blur.
@Composable
internal fun Modifier.glassPane(radius:Int=LocalGlass.current?.style?.radius ?: 20,
    tint:Color?=null, transparency:Float?=null, interactive:Boolean=true):Modifier {
    val scene=LocalGlass.current ?: return this
    val style=scene.style
    val shape=RoundedCornerShape(radius.dp)
    val dark=scene.dark
    val frost=scene.blur
    val glass=(transparency ?: scene.transparency).coerceIn(0f,1f)
    val shade=lerp(scene.base,tint ?: style.hue,if(tint==null) .08f else .27f)
    val mark=if(dark) Color.White else style.accent
    val rim=remember(style,dark) { Brush.linearGradient(listOf(mark.copy(alpha=.52f),
        style.glow.copy(alpha=.20f),mark.copy(alpha=.10f),style.hue.copy(alpha=.42f),mark.copy(alpha=.30f))) }
    var at by remember { mutableStateOf(Offset.Zero) }
    val moving=interactive && LocalUiMotion.current
    val shine=remember { Animatable(1f) }
    // Glare Card (https://ui.aceternity.com/components/glare-card) adapted to a single touch.
    // Observe the initial pass without consuming button, scroll, drag or long-press input.
    val input=if(moving) Modifier.pointerInput(Unit) {
        coroutineScope {
            awaitEachGesture {
                val tap=awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial)
                launch {
                    shine.snapTo(if(size.width>0) -.45f+.25f*tap.position.x/size.width else -.4f)
                    shine.animateTo(1f,tween(680,easing=LinearOutSlowInEasing))
                }
            }
        }
    } else Modifier
    return clip(shape).border(1.dp,rim,shape).then(input)
        .onGloballyPositioned { at=it.positionInWindow() }.drawWithCache {
            val reflection=Brush.linearGradient(listOf(
                Color.White.copy(alpha=if(dark) .13f else .46f),Color.White.copy(alpha=.018f),
                style.glow.copy(alpha=if(style==GlassStyle.PRISM) .12f else .046f)))
            val highlight=Brush.linearGradient(listOf(Color.Transparent,Color.White.copy(alpha=.19f),Color.Transparent),
                start=Offset(-size.width*.3f,0f),end=Offset(size.width*.2f,size.width*.16f))
            val alpha=(.80f-glass*.40f + if(style==GlassStyle.SMOKE) .09f else 0f).coerceIn(.48f,.94f)
            onDrawBehind {
                val bounds=scene.bounds.value
                drawRect(scene.base)
                if(frost!=null && bounds.width>0 && bounds.height>0) {
                    val pos=libraryBackdropPlacement(IntSize(frost.width,frost.height),bounds,at)
                    drawImage(frost,dstOffset=pos.first,dstSize=pos.second,alpha=1-scene.opacity,filterQuality=FilterQuality.Low)
                }
                drawRect(shade.copy(alpha=alpha))
                drawRect(reflection)
                if(moving && shine.value < 1f) {
                    val x=shine.value*size.width*1.55f
                    drawContext.canvas.save()
                    drawContext.canvas.translate(x,0f)
                    drawRect(highlight,topLeft=Offset(-x,0f),size=size)
                    drawContext.canvas.restore()
                }
            }
        }
}
