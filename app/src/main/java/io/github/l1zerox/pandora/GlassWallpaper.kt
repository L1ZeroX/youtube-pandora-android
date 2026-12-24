package io.github.l1zerox.pandora

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.createBitmap

/** Original still artwork for users without a wallpaper. Draw once at a bounded resolution. */
internal fun glassWallpaper(style:GlassStyle,dark:Boolean):Bitmap {
    val out=createBitmap(432,920)
    val canvas=Canvas(out)
    val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    val clamp=Shader.TileMode.CLAMP
    val base=if(dark) Color(0xff040917) else Color(0xffeff8ff)
    val a=style.hue
    val b=style.glow
    val c=when(style) {
        GlassStyle.PRISM -> Color(0xff00daff)
        GlassStyle.PEARL -> Color(0xffaddfff)
        GlassStyle.SMOKE -> Color(0xff89451f)
        else -> Color(0xff4143ef)
    }
    canvas.drawColor(lerp(base,a,.09f).toArgb())
    fun wash(x:Float,y:Float,r:Float,color:Color,alpha:Float) {
        paint.shader=RadialGradient(x,y,r,color.copy(alpha=alpha).toArgb(),color.copy(alpha=0f).toArgb(),clamp)
        canvas.drawCircle(x,y,r,paint)
    }
    wash(400f,150f,360f,a,.85f)
    wash(5f,535f,388f,c,if(dark) .72f else .44f)
    wash(422f,780f,336f,b,.56f)
    // Layered, translucent caustics. Each theme has a different silhouette.
    fun ribbon(y:Float,tilt:Float,bend:Float,tone:Color,weight:Float) {
        val path=Path()
        for(i in 0..62) {
            val t=i/62f
            val lift=116f*t*t
            path.reset()
            path.moveTo(-30f,y+lift)
            path.cubicTo(154f,y+bend+lift*.16f,279f,y+tilt-bend+lift*1.6f,465f,y+tilt+lift*.36f)
            paint.style=Paint.Style.STROKE
            paint.strokeWidth=if(i==0) 1.2f else 2.8f+t*4f
            paint.shader=LinearGradient(0f,y,430f,y+tilt, intArrayOf(tone.toArgb(),
                lerp(tone,Color.White,.72f).toArgb(),tone.toArgb()),null,clamp)
            paint.alpha=((if(i==0) 145f else 28f)*(1-t)*weight).toInt().coerceIn(0,255)
            canvas.drawPath(path,paint)
        }
        paint.alpha=255
        paint.style=Paint.Style.FILL
    }
    when(style) {
        GlassStyle.SMOKE -> {
            ribbon(410f,-315f,50f,b,.65f); ribbon(828f,-380f,-38f,a,.85f)
        }
        GlassStyle.PRISM -> {
            ribbon(320f,-220f,-240f,b,1f); ribbon(370f,290f,22f,c,.9f)
            ribbon(770f,-390f,160f,a,1.3f); ribbon(770f,-365f,155f,b,.7f)
        }
        GlassStyle.PEARL -> {
            wash(135f,220f,245f,b,.7f)
            ribbon(120f,80f,270f,c,1.3f); ribbon(720f,-230f,-265f,b,1f)
        }
        else -> {
            ribbon(280f,-170f,115f,b,.95f); ribbon(690f,-275f,-188f,a,1.2f)
            ribbon(770f,-150f,-196f,b,.68f)
        }
    }
    return out
}
