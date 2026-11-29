package com.swpp.team5.frameless.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import com.swpp.team5.frameless.R
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swpp.team5.frameless.ui.theme.Fl

/** One product signature across Home, authentication, search, and the tutorial. */
@Composable
internal fun BrandRow(modifier: Modifier = Modifier, compact: Boolean = false) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(9.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Image(painterResource(R.drawable.ic_brand_mark), contentDescription = null,
            modifier = Modifier.size(if (compact) 23.dp else 27.dp).clearAndSetSemantics { })
        Text("FrameLESS", color = Fl.Ink, fontFamily = Fl.Serif,
            fontSize = if (compact) 18.sp else 20.sp,
            fontWeight = FontWeight.Bold, letterSpacing = (-0.4).sp)
    }
}
