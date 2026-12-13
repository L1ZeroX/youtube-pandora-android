package io.github.l1zerox.pandora

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp

@Composable
internal fun TitleLogo(modifier: Modifier = Modifier) {
    Image(painterResource(R.drawable.pandora_title_logo),contentDescription="Youtube Pandora!",
        modifier=modifier.widthIn(max=158.dp).aspectRatio(2056f/765f),
        colorFilter=if(MaterialTheme.colorScheme.background.luminance()<.5f) nightLogo else null,
        contentScale=ContentScale.Fit)
}

// Lift the near-black lettering on dark surfaces while retaining the red play mark and transparency.
private val nightLogo=ColorFilter.colorMatrix(ColorMatrix(floatArrayOf(
    .4f,.45f,-.5f,0f,160f,
    -.80f,1f,-.05f,0f,202f,
    -.93f,.66f,.45f,0f,238f,
    0f,0f,0f,1f,0f
)))
