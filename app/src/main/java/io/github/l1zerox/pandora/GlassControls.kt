package io.github.l1zerox.pandora

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun GlassPicker(p:Preferences) {
    if(!BuildConfig.BETA) return
    val selected=GlassStyle.selected(p.glassStyle)
    var open by rememberSaveable { mutableStateOf(false) }
    OutlinedButton(onClick={open=true},modifier=Modifier.fillMaxWidth().testTag("glass-picker")) {
        Text("画面デザイン",Modifier.weight(1f))
        Text(selected.label)
        Mark(DownloadIcon.Right,18)
    }
    if(open) AlertDialog(onDismissRequest={open=false},title={Text("画面デザイン")},text={
        Column(Modifier.verticalScroll(rememberScrollState()).selectableGroup()) {
            Text("ダウンロードとライブラリーに適用します。",style=MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(10.dp))
            GlassStyle.entries.forEach { option ->
                val active=option==selected
                Row(Modifier.fillMaxWidth().heightIn(min=64.dp).clip(RoundedCornerShape(14.dp))
                    .background(if(active) MaterialTheme.colorScheme.primary.copy(alpha=.12f) else Color.Transparent)
                    .selectable(active,role=Role.RadioButton) {
                        Store.preferences(Store.state.value.preferences.copy(glassStyle=option.id))
                        open=false
                    }.padding(8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(44.dp).background(Brush.linearGradient(listOf(option.accent,option.glow)),
                        RoundedCornerShape((option.radius/2).dp)),contentAlignment=Alignment.Center) {
                        Box(Modifier.size(28.dp,17.dp).background(Color.White.copy(alpha=.54f),RoundedCornerShape(5.dp)))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(option.label,fontWeight=FontWeight.Bold)
                        Text(option.note,style=MaterialTheme.typography.bodySmall)
                    }
                    if(active) Mark(DownloadIcon.Check,18,MaterialTheme.colorScheme.primary)
                }
            }
        }
    },confirmButton={TextButton(onClick={open=false}) { Text("閉じる") }})
}

// Motion's press/release pattern, with the hit target outside the transform.
// https://motion.dev/docs/react-gestures
@Composable
internal fun GlassAction(icon:DownloadIcon,label:String,enabled:Boolean=true,tag:String=label,action:()->Unit) {
    val presses=remember { MutableInteractionSource() }
    val held by presses.collectIsPressedAsState()
    val scale=if(LocalUiMotion.current) animateFloatAsState(if(held) .88f else 1f,
        spring(dampingRatio=.72f,stiffness=550f),label="glass-press") else null
    Box(Modifier.size(48.dp).testTag(tag).semantics { contentDescription=label }
        .clickable(presses,null,enabled,role=Role.Button,onClick=action),contentAlignment=Alignment.Center) {
        val radius=if(LocalGlass.current?.style==GlassStyle.SMOKE) 12 else 22
        Box(Modifier.size(44.dp).graphicsLayer {
            scaleX=scale?.value ?: 1f; scaleY=scaleX; alpha=if(enabled) 1f else .48f
        }.glassPane(radius,interactive=false),contentAlignment=Alignment.Center) {
            Mark(icon,21,MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
internal fun GlassDownloadHeader(style:GlassStyle,onBubble:()->Unit,onSettings:()->Unit,onLibrary:()->Unit) {
    val compact=style==GlassStyle.SMOKE
    val pearl=style==GlassStyle.PEARL
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(if(compact) 4.dp else 14.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            TitleLogo(Modifier.width(if(compact) 92.dp else 110.dp))
            Text("β",fontWeight=FontWeight.Bold,fontSize=13.sp,modifier=Modifier
                .semantics { contentDescription="ベータ版" }.clip(RoundedCornerShape(7.dp))
                .background(LocalContentColor.current.copy(alpha=.11f)).padding(horizontal=7.dp,vertical=1.dp))
            Spacer(Modifier.weight(1f))
            GlassAction(DownloadIcon.Bubble,"バブル",action=onBubble)
            GlassAction(DownloadIcon.Settings,"環境設定",action=onSettings)
        }
        if(style==GlassStyle.PRISM) {
            Row(Modifier.fillMaxWidth().glassPane().padding(5.dp),verticalAlignment=Alignment.CenterVertically) {
                Row(Modifier.weight(1f).heightIn(min=46.dp).background(MaterialTheme.colorScheme.primary,RoundedCornerShape(16.dp)),
                    horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically) {
                    Mark(DownloadIcon.Download,18,Color.White)
                    Text("ダウンロード",color=Color.White,fontWeight=FontWeight.Bold,fontSize=14.sp)
                }
                TextButton(onClick=onLibrary,modifier=Modifier.weight(1f),colors=ButtonDefaults.textButtonColors(contentColor=LocalContentColor.current)) {
                    Mark(DownloadIcon.Library,18)
                    Text("ライブラリー")
                }
            }
        } else {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Text("ダウンロード",Modifier.weight(1f),fontWeight=FontWeight.Bold,
                    fontSize=if(compact) 21.sp else 25.sp,lineHeight=30.sp)
                Row(Modifier.glassPane(if(pearl) 28 else if(compact) 12 else 20)
                    .clickable(role=Role.Button,onClick=onLibrary).heightIn(min=48.dp).padding(horizontal=12.dp),
                    horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically) {
                    Mark(DownloadIcon.Library,18)
                    Text("ライブラリー",fontSize=13.sp,fontWeight=FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
internal fun GlassLibraryTitle(loading:Boolean,onBack:()->Unit,onRefresh:()->Unit) {
    Row(Modifier.fillMaxWidth().testTag("library-header"),verticalAlignment=Alignment.CenterVertically) {
        GlassAction(DownloadIcon.Back,"戻る",tag="library-back",action=onBack)
        Text("ライブラリー",Modifier.weight(1f).testTag("library-heading"),textAlign=TextAlign.Center,
            fontWeight=FontWeight.Bold,fontSize=22.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
        GlassAction(DownloadIcon.Refresh,"更新",!loading,"library-refresh",onRefresh)
    }
}

// The raised active segment and the secondary row share one spring, not moving touch targets.
// https://www.affectui.com/components/segmented-control
// https://motion.dev/docs/react-layout-animations
@Composable
internal fun GlassTabs(labels:List<String>,selected:Int,icons:List<DownloadIcon> = emptyList(),pick:(Int)->Unit) {
    val colors=MaterialTheme.colorScheme
    val primary=icons.isNotEmpty()
    val position=selectionPosition(selected,labels.size)
    val settled=position.atTarget(selected)
    val radius=if(LocalGlass.current?.style==GlassStyle.PEARL) 24.dp else 13.dp
    val fill=if(primary) LocalGlass.current?.style?.accent ?: colors.primary else colors.onSurface.copy(alpha=.14f)
    val ink=if(primary) Color.White else colors.onSurface
    val track=if(primary) Modifier.background(colors.onSurface.copy(alpha=.09f),RoundedCornerShape(radius+3.dp)) else Modifier
    Row(Modifier.fillMaxWidth().selectableGroup().then(track).padding(3.dp)
        .selectionTrack(position,labels.size,settled,radius,fill,ink)) {
        labels.forEachIndexed { index,label ->
            val active=selected==index
            Row(Modifier.weight(1f).clip(RoundedCornerShape(radius))
                .selectable(active,role=Role.Tab) { pick(index) }.heightIn(min=48.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center) {
                val text=if(active && settled) ink else colors.onSurface
                if(primary) { Mark(icons[index],18,text); Spacer(Modifier.width(6.dp)) }
                Text(label,color=text,fontSize=if(primary) 15.sp else 13.sp,
                    fontWeight=if(active) FontWeight.Bold else FontWeight.Medium,textAlign=TextAlign.Center)
            }
        }
    }
}
