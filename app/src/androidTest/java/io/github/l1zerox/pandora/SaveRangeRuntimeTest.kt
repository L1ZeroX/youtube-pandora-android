package io.github.l1zerox.pandora

import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.net.ServerSocket
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

class SaveRangeRuntimeTest {
    @Test fun downloadsClipsThroughEngineAndPublishesThemWithRangeNames() {
        val context=InstrumentationRegistry.getInstrumentation().targetContext
        val original=Store.state.value
        val details=mutableListOf<String>()
        val engine=Engine(context) { _,_,detail -> if(detail.startsWith("PANDORA_CONVERT|")) details+=detail }
        engine.init()
        val work=File(context.cacheDir,"save-range-runtime-test").apply { mkdirs() }
        val saved=mutableListOf<Uri>()
        val cover=File(File(context.filesDir,"artwork").apply { mkdirs() },"save-range-test.jpg")
        val server=ServerSocket(0)
        val furthestRequest=AtomicLong()
        val executor=Executors.newSingleThreadExecutor()
        fun native(binary: String,args: List<String>): String {
            val process=NativeRuntime.command(context,binary,args).start()
            val text=process.inputStream.bufferedReader().readText()
            assertEquals(text,0,process.waitFor())
            return text
        }
        try {
            val fixture=File(work,"source.mp4")
            native("libffmpeg.so",listOf("-y","-f","lavfi","-i","testsrc2=s=320x180:r=16:d=30",
                "-f","lavfi","-i","sine=frequency=880:sample_rate=48000:duration=30","-c:v","libx264",
                "-preset","ultrafast","-pix_fmt","yuv420p","-g","80","-c:a","aac","-movflags","+faststart",fixture.absolutePath))
            val bytes=fixture.readBytes()
            val bitmap=Bitmap.createBitmap(80,80,Bitmap.Config.ARGB_8888)
            bitmap.eraseColor(android.graphics.Color.CYAN)
            try { cover.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG,90,it) } } finally { bitmap.recycle() }
            executor.submit {
                while(!server.isClosed) runCatching {
                    server.accept().use { socket ->
                        val reader=socket.getInputStream().bufferedReader()
                        val request=reader.readLine().orEmpty()
                        val headers=generateSequence { reader.readLine() }.takeWhile { it.isNotEmpty() }.toList()
                        val range=headers.firstOrNull { it.startsWith("Range:",ignoreCase=true) }
                        val start=range?.substringAfter("bytes=")?.substringBefore('-')?.toIntOrNull() ?: 0
                        val end=range?.substringAfter('-')?.toIntOrNull()?.coerceAtMost(bytes.lastIndex) ?: bytes.lastIndex
                        furthestRequest.updateAndGet { maxOf(it,start.toLong()) }
                        val status=if(range==null) "200 OK" else "206 Partial Content"
                        val contentRange=if(range==null) "" else "Content-Range: bytes $start-$end/${bytes.size}\r\n"
                        val output=socket.getOutputStream()
                        output.write(("HTTP/1.1 $status\r\nContent-Type: video/mp4\r\nAccept-Ranges: bytes\r\n"+
                            "${contentRange}Content-Length: ${end-start+1}\r\nConnection: close\r\n\r\n").toByteArray())
                        if(!request.startsWith("HEAD")) output.write(bytes,start,end-start+1)
                        output.flush()
                    }
                }
            }
            val video=Video("range-test","http://127.0.0.1:${server.localPort}/source.mp4","Save range test",duration=30.0)
            val range=SaveRange(true,21,23)
            val settings=listOf(Preferences(saveRange=range,quality="最高"),
                Preferences(format="MP3",saveRange=range,artworkMode="ギャラリー",artworkImage=cover.absolutePath),
                Preferences(saveRange=range.copy(enabled=false),quality="最高"))
            for(p in settings) {
                Store.state.value=ScreenState(videos=listOf(video),preferences=p)
                Store.save(); Store.init(context)
                assertEquals(p,Store.state.value.preferences)
                details.clear()
                furthestRequest.set(0)
                val uri=Uri.parse(engine.download(video,p)); saved+=uri
                if(p.saveRange.enabled) {
                    assertTrue("Expected remote seek",furthestRequest.get()>bytes.size/2)
                    assertEquals(video.duration,Store.state.value.videos.single().duration)
                }
                context.contentResolver.query(uri,arrayOf(MediaStore.MediaColumns.DISPLAY_NAME,MediaStore.MediaColumns.IS_PENDING),null,null,null)!!.use {
                    assertTrue(it.moveToFirst()); assertEquals(0,it.getInt(1))
                    assertEquals(p.saveRange.enabled,it.getString(0).contains("[clip_0-21-0-23]"))
                }
                val copy=File(work,"verified.${p.format.lowercase()}")
                context.contentResolver.openInputStream(uri)!!.use { input -> copy.outputStream().use { input.copyTo(it) } }
                val json=JSONObject(native("libffprobe.so",listOf("-v","error","-show_streams","-show_format","-of","json",copy.absolutePath)))
                val expected=if(p.saveRange.enabled) 2.0 else 30.0
                assertEquals(expected,json.getJSONObject("format").getDouble("duration"),.15)
                assertTrue(details.any { it.split('|')[2].toDouble() == expected })
                if(p.format == "MP3") {
                    val streams=json.getJSONArray("streams")
                    assertTrue((0 until streams.length()).any { streams.getJSONObject(it).optJSONObject("disposition")?.optInt("attached_pic") == 1 })
                }
            }
            assertThrows(IllegalArgumentException::class.java) { engine.download(video,Preferences(saveRange=SaveRange(true,30))) }
        } finally {
            Store.state.value=original; Store.save()
            saved.forEach { context.contentResolver.delete(it,null,null) }
            server.close(); executor.shutdownNow(); cover.delete(); work.deleteRecursively()
        }
    }
}
