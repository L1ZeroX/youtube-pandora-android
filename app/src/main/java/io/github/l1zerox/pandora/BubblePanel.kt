package io.github.l1zerox.pandora

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.compose.ui.graphics.toArgb
import androidx.core.view.isVisible
import kotlin.math.roundToInt

/** Only the expanded overlay owns these views. A progress tick never rebuilds the controls. */
@android.annotation.SuppressLint("ViewConstructor") // Created by BubbleService with live callbacks, never inflated from XML.
internal class BubblePanel(
    context: Context,
    close: ()->Unit,
    open: (String?)->Unit,
    command: (String)->Unit,
    exit: ()->Unit
): LinearLayout(context) {
    private fun dp(value: Int)=(value*resources.displayMetrics.density).roundToInt()
    private fun surface(fill: Int, radius: Int=13, border: Int=0)=GradientDrawable().apply {
        cornerRadius=dp(radius).toFloat()
        setColor(fill)
        if(border != 0) setStroke(dp(1),border)
    }
    private fun label(size: Int=14, bold: Boolean=false, lines: Int=2)=TextView(context).apply {
        textSize=size.toFloat()
        setTextColor(Color.WHITE)
        if(bold) setTypeface(typeface,Typeface.BOLD)
        maxLines=lines
        ellipsize=TextUtils.TruncateAt.END
        setPadding(0,dp(2),0,dp(2))
    }
    private fun row()=LinearLayout(context).apply { gravity=Gravity.CENTER_VERTICAL }
    private fun LinearLayout.cell(view: View) {
        addView(view,LayoutParams(0,LayoutParams.WRAP_CONTENT,1f))
    }
    private fun pair(left: View,right: View)=row().apply {
        cell(left)
        addView(Space(context),dp(6),1)
        cell(right)
    }
    private fun Button.style(fill: Int=0x20FFFFFF, border: Int=0x25FFFFFF) {
        val face=surface(fill,border=border)
        background=InsetDrawable(RippleDrawable(ColorStateList.valueOf(0x35FFFFFF),face,null),0,dp(3),0,dp(3))
    }
    private fun button(name: String, action: ()->Unit)=Button(context).apply {
        text=name
        isAllCaps=false
        textSize=13f
        setTextColor(Color.WHITE)
        minWidth=0
        minimumWidth=0
        minHeight=dp(48)
        setPadding(dp(6),dp(6),dp(6),dp(6))
        stateListAnimator=null
        backgroundTintList=null
        style()
        setOnClickListener { action() }
    }
    private fun Button.available(active: Boolean) {
        isEnabled=active
        alpha=if(active) 1f else .58f
    }
    private fun TextView.show(value: String) {
        if(text.toString() != value) text=value
    }

    private val cover=ImageView(context).apply {
        scaleType=ImageView.ScaleType.CENTER_CROP
        background=surface(Color.BLACK,9)
        clipToOutline=true
    }
    private val title=label(14,true)
    private val phase=label(12)
    private val transfer=LinearLayout(context).apply {
        orientation=VERTICAL
        background=surface(0x46000000,16)
        setPadding(dp(12),dp(8),dp(12),dp(8))
    }
    private val meter=ProgressBar(context,null,android.R.attr.progressBarStyleHorizontal).apply {
        max=1000
        progressBackgroundTintList=ColorStateList.valueOf(0x45FFFFFF)
    }
    private val metrics=label(13,true,3)
    private val summary=label(12).apply { isEnabled=false }
    private val audio=label(12)
    private val pause=button("一時停止") { command(if(Store.state.value.paused) "RESUME" else "PAUSE") }
    private val cancel=button("キャンセル") { command("CANCEL") }
    private val actions=pair(pause,cancel)
    private val mp4=button(context.getString(R.string.bubble_format_video)) { Store.downloadFormat("MP4") }
    private val mp3=button(context.getString(R.string.bubble_format_audio)) { Store.downloadFormat("MP3") }
    private val formats=pair(mp4,mp3)
    private val range=button("") { open(OPEN_SAVE_RANGE) }
    private val artwork=button("") { open(OPEN_ARTWORK) }
    private val download=button("ダウンロード") { command("DOWNLOAD") }
    private val status=label(12,lines=3)
    private val heading=label(14,true)
    private val rows=LinearLayout(context).apply { orientation=VERTICAL }
    private val previous=button("前の8件") { page--; updateQueue(Store.state.value) }
    private val next=button("次の8件") { page++; updateQueue(Store.state.value) }
    private val paging=pair(previous,next)
    private val deletes=mutableListOf<Button>()
    private var page=0
    private var renderedPage=-1
    private var videos: List<Video>?=null
    private var saved: List<SavedDownload>?=null
    private var format=""
    private var clip=""
    private var accent=0
    private var picture: Bitmap?=null
    val clipboardStatus=label(12,lines=3)

    init {
        orientation=VERTICAL
        setPadding(dp(14),dp(8),dp(14),dp(10))
        addView(row().apply {
            cell(label(18,true,1).apply { setText(R.string.bubble_heading) })
            val dismiss=button("閉じる",close).apply {
                contentDescription="閉じる"
                style(0x13000000,0x40FFFFFF)
            }
            addView(dismiss,dp(68),LayoutParams.WRAP_CONTENT)
        })
        transfer.addView(row().apply {
            addView(cover,LayoutParams(dp(64),dp(48)).apply { marginEnd=dp(10) })
            cell(LinearLayout(context).apply {
                orientation=VERTICAL
                addView(title)
                addView(phase)
            })
        })
        transfer.addView(audio)
        transfer.addView(meter,LayoutParams.MATCH_PARENT,dp(14))
        transfer.addView(metrics)
        transfer.addView(summary)
        addView(transfer)
        addView(actions)
        addView(formats)
        addView(range)
        addView(artwork)
        addView(download)
        addView(status)
        addView(heading.apply { setPadding(0,dp(10),0,dp(4)) })
        addView(rows)
        addView(paging)
        addView(clipboardStatus.apply {
            text=if(Store.state.value.preferences.bubbleClipboard) "コピーしたURLを確認中…" else "クリップボードの自動追加はオフです。"
            setPadding(0,dp(8),0,dp(8))
        })
        addView(Space(context),LayoutParams(1,0,1f))
        addView(pair(button("アプリを開く") { open(null) },button("バブルを終了",exit)))
    }

    fun update(s: ScreenState, palette: BubblePalette, bitmap: Bitmap?) {
        val p=s.preferences
        val color=palette.accent.toArgb()
        if(accent != color || format != p.format) {
            accent=color
            for((button,type) in listOf(mp4 to "MP4",mp3 to "MP3")) {
                button.isSelected=p.format == type
                val label=context.getString(if(type == "MP4") R.string.bubble_format_video else R.string.bubble_format_audio)
                button.text=if(button.isSelected) context.getString(R.string.bubble_format_active,label) else label
                if(button.isSelected) button.style(color,0xABFFFFFF.toInt()) else button.style(0x2A000000)
            }
            download.style(color,0x66FFFFFF)
            pause.style(color,0x66FFFFFF)
            val highlight=ColorStateList.valueOf(palette.ring.toArgb())
            meter.progressTintList=highlight
            meter.indeterminateTintList=highlight
        }
        formats.isVisible=!s.busy
        mp4.available(!s.busy)
        mp3.available(!s.busy)
        range.isVisible=!s.busy
        range.show(context.getString(R.string.bubble_save_range,p.saveRange.summary()))
        range.available(!s.busy)
        artwork.isVisible=!s.busy && p.format == "MP3"
        artwork.show("アルバムアート　${p.artworkMode}　›")
        artwork.available(!s.busy)
        val count=s.videos.count { it.selected && it.status != "完了" }
        download.isVisible=!s.busy && count>0
        download.show("${count}件を${p.format}でダウンロード")
        transfer.isVisible=s.busy
        actions.isVisible=s.busy
        status.isVisible=!s.busy && s.message != DEFAULT_DOWNLOAD_MESSAGE && s.message.isNotBlank()
        if(status.isVisible) status.show(s.message)
        if(s.busy) {
            val video=bubbleVideo(s)
            cover.isVisible=bitmap != null
            if(picture !== bitmap) { picture=bitmap; cover.setImageBitmap(bitmap) }
            title.show(video?.title ?: "処理中")
            val processed=if(s.total>0) "  ·  ${s.done}/${s.total}件完了" else ""
            phase.show((if(s.paused) "一時停止中" else s.message)+processed)
            val art=if(p.format == "MP3") "  ·  ${p.artworkMode}" else ""
            summary.show("${p.format}  ·  ${p.saveRange.summary()}$art")
            audio.isVisible=!video?.audioInfo.isNullOrBlank()
            audio.show(video?.audioInfo.orEmpty())
            val fraction=s.progress?.takeIf { it.isFinite() }?.coerceIn(0f,1f)
            meter.isIndeterminate=fraction == null && !s.paused
            meter.progress=((fraction ?: 0f)*1000).roundToInt()
            val percent=fraction?.let { "${(it*100).roundToInt()}%" } ?: "—"
            val eta=s.eta?.let(::durationText) ?: "—"
            metrics.show("$percent    ${s.speed.ifBlank { "—" }}    残り $eta")
            pause.isVisible=s.operation == "DOWNLOAD"
            pause.show(if(s.paused) "再開" else "一時停止")
            pause.available(!s.stopping)
            cancel.available(!s.stopping)
        }
        updateQueue(s)
    }

    private fun updateQueue(s: ScreenState) {
        val pages=((s.videos.size+7)/8).coerceAtLeast(1)
        page=page.coerceIn(0,pages-1)
        val pageLabel=if(pages>1) "   ·   ${page+1} / $pages ページ" else ""
        heading.show(if(s.videos.isEmpty()) "「共有」から動画を追加できます" else "キュー ${s.videos.size} 件$pageLabel")
        val downloads=SavedDownloads.state.value
        val selectedRange=s.preferences.saveRange.identity()
        if(videos != s.videos || renderedPage != page || saved != downloads ||
            format != s.preferences.format || clip != selectedRange) {
            videos=s.videos
            saved=downloads
            format=s.preferences.format
            clip=selectedRange
            renderedPage=page
            rows.removeAllViews()
            deletes.clear()
            s.videos.drop(page*8).take(8).forEach { video ->
                val item=row().apply {
                    background=surface(0x37000000)
                    setPadding(dp(10),dp(4),dp(4),dp(4))
                }
                val details=listOfNotNull(
                    if(video.selected) video.status else "対象外",
                    video.duration?.let(::durationText),
                    video.audioInfo.ifBlank { null },
                    if(downloads.containsDownload(video,format,clip)) "保存済み（$format）" else null
                )
                item.cell(LinearLayout(context).apply {
                    orientation=VERTICAL
                    addView(label(13,true).apply { text=video.title })
                    addView(label(12).apply { text=details.joinToString(" · ") })
                })
                val delete=button("削除") { Store.removeQueueVideo(video.key) }.apply {
                    contentDescription="キューから削除: ${video.title}"
                    style(0x18FFFFFF,0)
                }
                deletes.add(delete)
                item.addView(delete,dp(54),LayoutParams.WRAP_CONTENT)
                rows.addView(item,LayoutParams(LayoutParams.MATCH_PARENT,LayoutParams.WRAP_CONTENT).apply { topMargin=dp(4) })
            }
        }
        deletes.forEach { it.available(!s.busy) }
        paging.isVisible=pages>1
        previous.available(page>0)
        next.available(page<pages-1)
    }
}
