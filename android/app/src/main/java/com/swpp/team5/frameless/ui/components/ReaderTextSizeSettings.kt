package com.swpp.team5.frameless.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swpp.team5.frameless.data.ReaderTextSize
import com.swpp.team5.frameless.data.ReaderTextSizeStore
import com.swpp.team5.frameless.data.SharedPrefsReaderTextSizeStore
import com.swpp.team5.frameless.ui.theme.Fl

internal data class ReaderTextSizeUi(val size: ReaderTextSize = ReaderTextSize.DEFAULT, val open: () -> Unit = {})
internal val LocalReaderTextSize = staticCompositionLocalOf { ReaderTextSizeUi() }

@Composable
internal fun ReaderTextSizeHost(store: ReaderTextSizeStore? = null, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val persistence = remember(context, store) { store ?: SharedPrefsReaderTextSizeStore(context) }
    var size by remember(persistence) { mutableStateOf(persistence.size) }
    var visible by rememberSaveable { mutableStateOf(false) }
    CompositionLocalProvider(LocalReaderTextSize provides ReaderTextSizeUi(size) { visible = true }) {
        content()
        if (visible) ReaderTextSizeSheet(size, onSize = {
            persistence.size = it
            size = it
        }, onDismiss = { visible = false })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderTextSizeSheet(size: ReaderTextSize, onSize: (ReaderTextSize) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Fl.Card, dragHandle = null) {
        Column(Modifier.fillMaxWidth().heightIn(max = LocalConfiguration.current.screenHeightDp.dp * 0.85f)
            .verticalScroll(rememberScrollState()).padding(horizontal = 22.dp).padding(bottom = 24.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("글자 크기", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Fl.Ink,
                    modifier = Modifier.weight(1f))
                TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text("완료", color = Fl.Ink, fontWeight = FontWeight.SemiBold)
                }
            }
            Text("기사의 제목과 본문에 적용돼요", fontSize = 12.sp, color = Fl.Muted,
                modifier = Modifier.padding(top = 2.dp, bottom = 18.dp))
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Fl.Inset).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                ReaderTextSize.entries.forEach { choice ->
                    Box(Modifier.weight(1f).clip(RoundedCornerShape(10.dp))
                        .background(if (choice == size) Fl.Card else Fl.Inset)
                        .selectable(choice == size, role = Role.RadioButton, onClick = { onSize(choice) })
                        .heightIn(min = 52.dp).padding(horizontal = 4.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center) {
                        Text(choice.label, color = if (choice == size) Fl.Ink else Fl.Muted,
                            fontSize = 14.sp, fontWeight = if (choice == size) FontWeight.SemiBold else FontWeight.Normal)
                    }
                }
            }
            Column(Modifier.fillMaxWidth().padding(top = 18.dp).clip(RoundedCornerShape(14.dp))
                .background(Fl.Inset).padding(18.dp)) {
                Text("미리보기", fontSize = 11.sp, color = Fl.Muted)
                Text("같은 사건도 표현은 다를 수 있어요.\n서로 다른 보도를 편안하게 읽어 보세요.",
                    fontSize = size.scaled(15).sp, lineHeight = size.scaled(27).sp,
                    fontFamily = FontFamily.SansSerif, color = Fl.Ink,
                    modifier = Modifier.padding(top = 10.dp).testTag("reader-size-preview"))
            }
            TextButton(onClick = { onSize(ReaderTextSize.DEFAULT) },
                modifier = Modifier.padding(top = 10.dp).heightIn(min = 48.dp)) {
                Text("기본값으로", fontSize = 13.sp, color = Fl.Muted)
            }
        }
    }
}
