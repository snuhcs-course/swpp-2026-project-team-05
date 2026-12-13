package com.swpp.team5.frameless.ui.screens

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swpp.team5.frameless.R
import com.swpp.team5.frameless.data.PublisherListFilter
import com.swpp.team5.frameless.ui.theme.Fl

@Composable
internal fun PublisherListControls(
    selected: PublisherListFilter,
    onSelect: (PublisherListFilter) -> Unit
) {
    val indicatorOffset by animateDpAsState(
        if (selected == PublisherListFilter.ALL) 4.dp else 88.dp,
        animationSpec = tween(160), label = "publisher-filter"
    )
    Row(Modifier.fillMaxWidth().background(Fl.Card).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Box(Modifier.width(176.dp).height(48.dp).background(Fl.Inset, RoundedCornerShape(12.dp))) {
            Box(Modifier.offset(x = indicatorOffset).width(84.dp).height(40.dp).align(Alignment.CenterStart)
                .background(Fl.Card, RoundedCornerShape(9.dp)))
            Row(Modifier.fillMaxSize().padding(horizontal = 4.dp).selectableGroup()) {
                PublisherListFilter.entries.forEach { option ->
                    val active = selected == option
                    Box(Modifier.weight(1f).fillMaxHeight()
                        .testTag("publisher-filter-${option.name}")
                        .selectable(selected = active, role = Role.Tab, onClick = { onSelect(option) }),
                        contentAlignment = Alignment.Center) {
                        Text(if (option == PublisherListFilter.ALL) "전체" else "구독",
                            fontSize = 14.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (active) Fl.Ink else Fl.Muted)
                    }
                }
            }
        }
        Text(if (selected == PublisherListFilter.ALL) "가나다순" else "구독한 순서",
            modifier = Modifier.padding(start = 12.dp), fontSize = 12.sp, color = Fl.Muted)
    }
}

@Composable
internal fun EmptyPublisherSubscriptions(onShowAll: () -> Unit) {
    PortalEmpty("아직 구독한 언론사가 없어요", "관심 있는 언론사를 구독해 보세요", "전체 언론사 보기", onShowAll)
}

@Composable
internal fun PublisherNameSearch(query: String, testTag: String, onQuery: (String) -> Unit) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = LocalFocusManager.current
    BasicTextField(
        value = query, onValueChange = onQuery, singleLine = true,
        textStyle = TextStyle(color = Fl.Ink, fontSize = 14.sp),
        cursorBrush = SolidColor(Fl.Ink),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide(); focus.clearFocus() }),
        modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 12.dp)
            .heightIn(min = 48.dp).background(Fl.Inset, RoundedCornerShape(14.dp))
            .testTag(testTag).semantics { contentDescription = "언론사 검색" },
        decorationBox = { input ->
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_portal_search), contentDescription = null,
                    tint = Fl.Muted, modifier = Modifier.size(18.dp))
                Box(Modifier.padding(start = 10.dp).weight(1f)) {
                    if (query.isEmpty()) Text("언론사 검색", fontSize = 14.sp, color = Fl.Muted)
                    input()
                }
                if (query.isNotEmpty()) IconButton(onClick = { onQuery("") }) {
                    Icon(painterResource(R.drawable.ic_portal_close), contentDescription = "언론사 검색어 지우기",
                        tint = Fl.Muted, modifier = Modifier.size(18.dp))
                } else Spacer(Modifier.size(48.dp))
            }
        }
    )
}
