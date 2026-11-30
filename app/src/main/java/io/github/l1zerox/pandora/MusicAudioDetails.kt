package io.github.l1zerox.pandora

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** A fresh state for each URI also prevents an old track's late result from being displayed. */
@Composable
internal fun rememberAudioDetails(uri: String, load: suspend (String)->AudioDetails): State<AudioDetails> = key(uri) {
    produceState(AudioDetails()) { value=load(uri) }
}

internal fun audioInfoColor(tone: AudioInfoTone): Color = when(tone) {
    AudioInfoTone.RED -> Color(0xFFF09B9B)
    AudioInfoTone.GREEN -> Color(0xFFA8DFB3)
    AudioInfoTone.CHARCOAL -> Color(0xFF30343B)
    AudioInfoTone.BLUE -> Color(0xFFA4C9FF)
    AudioInfoTone.WHITE -> Color(0xFFF2F2F2)
    AudioInfoTone.YELLOW -> Color(0xFFF2DC90)
    AudioInfoTone.ORANGE -> Color(0xFFF4BD91)
    AudioInfoTone.PURPLE -> Color(0xFFD7B5F4)
}

@Composable
internal fun MusicAudioDetails(uri: String, modifier: Modifier = Modifier) {
    val context=LocalContext.current.applicationContext
    val details by rememberAudioDetails(uri) { readAudioDetails(context,it) }
    AudioDetailsLabels(details,modifier)
}

@Composable
internal fun AudioDetailsLabels(details: AudioDetails, modifier: Modifier = Modifier) {
    FlowRow(modifier.testTag("music-audio-details"),horizontalArrangement=Arrangement.spacedBy(4.dp),
        verticalArrangement=Arrangement.spacedBy(4.dp)) {
        details.labels.forEachIndexed { index,label ->
            val color=audioInfoColor(label.tone)
            val shape=RoundedCornerShape(4.dp)
            val outlined=index != 1
            val decoration=if(outlined) Modifier.border(1.dp,
                if(label.tone == AudioInfoTone.CHARCOAL) Color.LightGray else color,shape)
                else Modifier.background(color,shape)
            Text(label.text,decoration.padding(horizontal=6.dp,vertical=2.dp),
                color=if(outlined) Color.White else libraryTextColor(color),fontSize=10.sp,lineHeight=14.sp,fontWeight=FontWeight.Medium)
        }
    }
}
