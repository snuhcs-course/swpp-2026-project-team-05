package com.swpp.team5.frameless.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.swpp.team5.frameless.R
import com.swpp.team5.frameless.data.*
import com.swpp.team5.frameless.telemetry.TelemetryEvent
import com.swpp.team5.frameless.ui.components.PublisherLogo
import com.swpp.team5.frameless.ui.components.CoachTooltip
import com.swpp.team5.frameless.ui.theme.Fl
import kotlinx.coroutines.launch

/** Counts publishers, not perspectives; the same publisher can occur in several stored labels. */
internal fun viewCardPublishers(card: ViewCardUi): List<ViewCardArticleUi> =
    card.sides.flatMap { it.items }.flatMap { it.articles }
        .distinctBy { it.publisher.code.ifBlank { it.publisher.name } }

internal fun viewCardPublisherCount(card: ViewCardUi): Int =
    viewCardPublishers(card).size.takeIf { it > 0 } ?: card.others.sumOf { it.count.coerceAtLeast(0) }

/** Pair text always belongs to the selected page; a missing summary never borrows the first pair's reason. */
internal fun editorialPairDescription(page: ComparisonArticleUi): String =
    pairEvidence(page)?.summary?.trim().orEmpty().let { pairRationale(it)?.second ?: it }

internal fun editorialComparisonSections(finding: FindingUi): List<GlanceSection> {
    val sections = glanceSections(finding) ?: finding.comparisons.indices.groupBy { glanceHeading(finding, finding.comparisons[it]) }
        .map { (label, pages) ->
            GlanceSection(GlanceKind.OTHER,
                pages.groupBy { pairEvidence(finding.comparisons[it])?.markerText?.trim().orEmpty().ifBlank { "#$it" } }
                    .values.map { same -> GlanceVersion(same, false,
                        pairEvidence(finding.comparisons[same.first()])?.markerText.orEmpty()) },
                headline = label.orEmpty())
        }
    // The current article is already anchored above the list. Keep every other
    // outlet of a shared version, but never repeat a source-only row here.
    return sections.mapNotNull { section ->
        val versions = section.versions.filter { it.pages.isNotEmpty() }.map { it.copy(includesCurrent = false) }
        section.copy(versions = versions).takeIf { versions.isNotEmpty() }
    }
}

/** Keep swipe navigation in the same order as the visible stance buckets. */
private fun editorialPagesInOrder(finding: FindingUi): List<ComparisonArticleUi> {
    val groups = finding.groups ?: return pagesInGlanceOrder(finding)
    val ids = (groups.base + groups.groups.groupBy { it.stance }.values.flatten()
        .flatMap { it.versions.flatten() }).distinct()
    val ranks = ids.withIndex().associate { it.value to it.index }
    return finding.comparisons.sortedBy { ranks[it.articleId] ?: ids.size }
}

/** Presentation buckets preserve message/version membership and only coalesce identical classification keys. */
internal fun editorialComparisonBuckets(sections: List<GlanceSection>): List<List<GlanceSection>> =
    sections.groupBy { section -> section.kind to if (section.kind == GlanceKind.GROUP) section.stance else section.headline }
        .values.toList()

internal fun editorialViewSides(card: ViewCardUi): List<ViewCardSideUi> =
    card.sides.groupBy { it.side }.values.mapNotNull { same ->
        val items = same.flatMap { it.items }.filter { it.articles.isNotEmpty() }.groupBy { it.label }.map { (label, items) ->
            ViewCardItemUi(label, items.flatMap { it.articles }.distinctBy { it.articleId })
        }
        same.first().copy(items = items).takeIf { items.isNotEmpty() }
    }

private fun repeatedSideLabel(side: ViewCardSideUi, label: String): Boolean =
    label.trim() == side.title.trim() || when (side.side) {
        "favor" -> label.trim() in setOf("옹호를 앞세움", "옹호를 앞세운 기사")
        "against" -> label.trim() in setOf("비판을 앞세움", "비판을 앞세운 기사")
        "neutral" -> label.trim() in setOf("중립", "사실 전달", "중립·사실 전달")
        else -> false
    }

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun EditorialViewPublisherLinks(articles: List<ViewCardArticleUi>, onOpenArticle: (String) -> Unit) {
    FlowRow(Modifier.widthIn(max = 144.dp), horizontalArrangement = Arrangement.End) {
        articles.forEach { article ->
            Box(Modifier.size(44.dp).clickable(role = Role.Button) { onOpenArticle(article.articleId) }
                .testTag("view-card-article-${article.articleId}")
                .semantics { contentDescription = "${article.publisher.name} 기사 열기" }, contentAlignment = Alignment.Center) {
                PublisherLogo(article.publisher, Modifier.size(25.dp))
            }
        }
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun EditorialViewCard(
    card: ViewCardUi,
    onOpenArticle: (String) -> Unit,
    supportingContent: (@Composable () -> Unit)? = null
) {
    var expanded by remember(card) { mutableStateOf(false) }
    val publishers = remember(card) { viewCardPublishers(card) }
    val count = remember(card) { viewCardPublisherCount(card) }
    val sides = remember(card) { editorialViewSides(card) }
    Column(Modifier.fillMaxWidth().testTag("reader-view-summary")) {
        HorizontalDivider(color = Fl.Line.copy(alpha = 0.65f))
        Column(Modifier.padding(vertical = 17.dp)) {
            Text("이 기사의 시각", fontSize = 11.sp, lineHeight = 16.sp, color = Fl.Muted,
                fontWeight = FontWeight.Medium, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(7.dp))
            Text(card.sentence, fontSize = 16.sp, lineHeight = 26.sp,
                fontWeight = FontWeight.Medium, color = Fl.Ink)
            if (count > 0 || supportingContent != null) {
                Row(Modifier.fillMaxWidth().padding(top = 7.dp)
                    .clickable(role = Role.Button, onClickLabel = "다른 보도 펼치기") { expanded = !expanded }
                    .heightIn(min = 44.dp).testTag("view-card-disclosure")
                    .semantics { stateDescription = if (expanded) "펼쳐짐" else "접힘" },
                    verticalAlignment = Alignment.CenterVertically) {
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        publishers.take(3).forEach { PublisherLogo(it.publisher, Modifier.size(22.dp)) }
                    }
                    Text(if (count > 0) "다른 보도 ${count}곳" else "경제 관점 자세히", fontSize = 12.sp, color = Fl.Muted,
                        modifier = Modifier.weight(1f).padding(start = if (publishers.isEmpty()) 0.dp else 8.dp))
                    Icon(painterResource(if (expanded) R.drawable.ic_portal_chevron_up else R.drawable.ic_portal_chevron_down),
                        null, tint = Fl.Muted, modifier = Modifier.size(16.dp))
                }
            }
            if (expanded) {
                sides.forEach { side ->
                    HorizontalDivider(color = Fl.Line.copy(alpha = 0.5f), modifier = Modifier.padding(vertical = 8.dp))
                    val generic = side.items.filter { repeatedSideLabel(side, it.label) }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(side.title, fontSize = 11.sp, lineHeight = 17.sp, color = Fl.Muted,
                            fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).semantics { heading() })
                        if (generic.isNotEmpty()) EditorialViewPublisherLinks(generic.flatMap { it.articles }.distinctBy { it.articleId }, onOpenArticle)
                    }
                    side.items.filterNot { repeatedSideLabel(side, it.label) }.forEach { item ->
                        Row(Modifier.fillMaxWidth().padding(top = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(item.label, fontSize = 13.sp, lineHeight = 20.sp, color = Fl.Ink,
                                modifier = Modifier.weight(1f).padding(end = 12.dp))
                            EditorialViewPublisherLinks(item.articles, onOpenArticle)
                        }
                    }
                }
                if (sides.isEmpty()) card.others.forEach {
                    Text("${it.label} · ${it.count}곳", fontSize = 12.sp, lineHeight = 21.sp, color = Fl.Muted)
                }
                supportingContent?.invoke()
            }
        }
        HorizontalDivider(color = Fl.Line.copy(alpha = 0.65f))
    }
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun EditorialFindingSheet(
    finding: FindingUi,
    onDismiss: () -> Unit,
    onOpenArticle: (ComparisonArticleUi) -> Unit,
    coachVisible: Boolean,
    onCoachDone: () -> Unit,
    sourcePublisher: String,
    sourceLogo: PublisherItem?,
    sourcePage: ComparisonArticleUi?,
    onReaderEvent: (String, Map<String, Any>) -> Unit
) {
    if (finding.comparisons.isEmpty()) return
    val ordered = remember(finding) { finding.copy(comparisons = editorialPagesInOrder(finding)) }
    val sections = remember(ordered) { editorialComparisonSections(ordered) }
    val currentSection = remember(ordered) {
        glanceSections(ordered)?.firstOrNull { section -> section.versions.any { it.includesCurrent } }
    }
    var selected by remember(ordered) { mutableIntStateOf(0) }
    var expanded by remember(ordered) { mutableStateOf(false) }
    val scroll = rememberScrollState()
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    var dismissing by remember { mutableStateOf(false) }
    val close: (() -> Unit) -> Unit = { after ->
        if (!dismissing) {
            dismissing = true
            scope.launch { sheet.hide(); onDismiss(); after() }
        }
    }
    val dismiss: () -> Unit = { close {} }
    val select: (Int) -> Unit = { index ->
        if (index in ordered.comparisons.indices || (index == -1 && sourcePage != null)) {
            selected = index
            expanded = true
        }
        else if (index == -1) dismiss()
    }
    val toggle: (Int) -> Unit = { index ->
        if (selected == index && expanded) expanded = false else select(index)
    }
    LaunchedEffect(selected) {
        if (selected > 0) onReaderEvent(TelemetryEvent.COMPARISON_PAGE,
            mapOf("page" to selected + 1, "pages" to ordered.comparisons.size))
    }
    val maxHeight = LocalConfiguration.current.screenHeightDp.dp * 0.9f
    val swipeThreshold = with(LocalDensity.current) { 56.dp.toPx() }
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = sheet, sheetGesturesEnabled = false,
        containerColor = Fl.Card, contentColor = Fl.Ink,
        dragHandle = {
            Box(Modifier.fillMaxWidth().height(32.dp).then(downwardDismissModifier(dismiss)),
                contentAlignment = Alignment.Center) {
                Box(Modifier.size(30.dp, 4.dp).background(Fl.Line, RoundedCornerShape(3.dp)))
            }
        }) {
        Column(Modifier.fillMaxWidth().height(maxHeight)) {
            Row(Modifier.fillMaxWidth().then(downwardDismissModifier(dismiss))
                .padding(start = 22.dp, end = 10.dp, bottom = 7.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("다른 보도와 비교", fontSize = 20.sp, lineHeight = 28.sp,
                    fontWeight = FontWeight.SemiBold, color = Fl.Ink, modifier = Modifier.weight(1f).semantics { heading() })
                IconButton(onClick = dismiss, modifier = Modifier.semantics { contentDescription = "비교 상세 닫기" }) {
                    Icon(painterResource(R.drawable.ic_portal_close), null, tint = Fl.Muted, modifier = Modifier.size(19.dp))
                }
            }
            Column(Modifier.fillMaxWidth().weight(1f)
                .nestedScroll(rememberPullDownDismissConnection(scroll, dismiss))
                .pointerInput(ordered, selected) {
                    var distance = 0f
                    detectHorizontalDragGestures(onDragStart = { distance = 0f },
                        onHorizontalDrag = { change, amount -> change.consume(); distance += amount },
                        onDragCancel = { distance = 0f }, onDragEnd = {
                            if (kotlin.math.abs(distance) >= swipeThreshold) {
                                val minimum = if (sourcePage != null) -1 else 0
                                select((selected + if (distance < 0) 1 else -1).coerceIn(minimum, ordered.comparisons.lastIndex))
                            }
                        })
                }
                .verticalScroll(scroll).padding(horizontal = 22.dp).padding(bottom = 26.dp)
                .testTag("comparison-glance")) {
                val base = sections.filter { it.kind == GlanceKind.BASE }
                val sourceIsBase = currentSection?.kind == GlanceKind.BASE
                if (!sourceIsBase) {
                    EditorialCurrentReference(finding, sourcePublisher, sourceLogo, sourcePage, currentSection, selected, expanded, toggle, dismiss)
                    HorizontalDivider(color = Fl.Line.copy(alpha = 0.6f), modifier = Modifier.padding(bottom = 18.dp))
                }
                if (sourceIsBase || base.isNotEmpty()) {
                    Column(Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 22.dp)
                        .background(Fl.Inset, RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 13.dp)
                        .testTag("comparison-base-reference")) {
                        Text("비교 기준 · 담담한 표현", fontSize = 11.sp, lineHeight = 17.sp,
                            color = Fl.Muted, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
                        if (sourceIsBase) EditorialCurrentReference(finding, sourcePublisher, sourceLogo, sourcePage,
                            currentSection, selected, expanded, toggle, dismiss)
                        if (sourceIsBase) {
                            EditorialBasePublishers(base, ordered, selected, expanded, select) { page -> close { onOpenArticle(page) } }
                        } else EditorialComparisonRows(base, ordered, sourcePublisher, sourceLogo, selected, expanded, select, toggle) { page ->
                            close { onOpenArticle(page) }
                        }
                    }
                }
                if (coachVisible) CoachTooltip(step = 3, totalSteps = 3, title = "어떻게 다르게 썼을까요?",
                    body = "다른 표현을 누르면 기사 속 문맥과 차이를 볼 수 있어요.", primaryLabel = "완료",
                    onPrimary = onCoachDone, secondaryLabel = null, onSecondary = {},
                    modifier = Modifier.padding(bottom = 16.dp))
                if (ordered.comparisons.all { editorialPairDescription(it).isBlank() } && ordered.comparisonOverview.isNotBlank()) {
                    Text(ordered.comparisonOverview, fontSize = 12.sp, lineHeight = 20.sp, color = Fl.Muted,
                        modifier = Modifier.padding(bottom = 18.dp))
                }
                editorialComparisonBuckets(sections.filter { it.kind != GlanceKind.BASE }).forEach { bucket ->
                    val heading = bucket.first().copy(versions = bucket.flatMap { it.versions })
                    EditorialSectionHeading(heading, ordered, sourcePublisher)
                    EditorialComparisonRows(bucket, ordered, sourcePublisher, sourceLogo, selected, expanded, select, toggle) { page ->
                        close { onOpenArticle(page) }
                    }
                    Spacer(Modifier.height(22.dp))
                }
            }
        }
    }
}

@Composable
private fun EditorialCurrentReference(
    finding: FindingUi, sourcePublisher: String, sourceLogo: PublisherItem?, sourcePage: ComparisonArticleUi?,
    currentSection: GlanceSection?, selected: Int, expanded: Boolean, toggle: (Int) -> Unit,
    dismiss: () -> Unit
) {
    Column(Modifier.fillMaxWidth().clickable(role = Role.Button) { toggle(-1) }
        .padding(top = 7.dp, bottom = 18.dp).testTag("comparison-current-reference")) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
            sourceLogo?.let { PublisherLogo(it, Modifier.size(23.dp)) }
            Text(if (sourcePublisher.isBlank()) "현재 기사" else "$sourcePublisher · 현재 기사",
                fontSize = 11.sp, color = Fl.Muted, modifier = Modifier.weight(1f).testTag("comparison-current-publisher"))
            if (sourcePage != null) Icon(painterResource(
                if (selected == -1 && expanded) R.drawable.ic_portal_chevron_down else R.drawable.ic_portal_chevron_right),
                null, tint = Fl.Muted, modifier = Modifier.size(15.dp))
        }
        Spacer(Modifier.height(9.dp))
        Text("“${finding.markerText}”", fontSize = 17.sp, lineHeight = 27.sp,
            fontWeight = FontWeight.Medium, color = Fl.InkDiff)
        currentSection?.takeIf { it.kind != GlanceKind.BASE }?.let { section ->
            val membership = when (section.kind) {
                GlanceKind.BASE -> ""
                GlanceKind.GROUP -> stanceLabel(section.stance)
                GlanceKind.OTHER -> section.headline
            }
            if (membership.isNotBlank()) Text(membership, fontSize = 11.sp, lineHeight = 18.sp,
                color = Fl.Muted, modifier = Modifier.padding(top = 7.dp))
        }
    }
    if (expanded && selected == -1 && sourcePage != null) EditorialComparisonDetail(sourcePage, current = true,
        headline = currentSection?.takeIf { it.kind == GlanceKind.GROUP }?.headline.orEmpty()) { dismiss() }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun EditorialBasePublishers(
    base: List<GlanceSection>, ordered: FindingUi, selected: Int, expanded: Boolean,
    select: (Int) -> Unit, onRead: (ComparisonArticleUi) -> Unit
) {
    val pages = base.flatMap { it.versions }.flatMap { it.pages }.distinct()
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        pages.forEach { index ->
            val pub = ordered.comparisons[index].publisher
            EditorialPublisherSelector(pub.name, pub, expanded && selected == index) { select(index) }
        }
    }
    if (expanded && selected in pages) {
        val page = ordered.comparisons[selected]
        EditorialComparisonDetail(page, current = false) { onRead(page) }
    }
}

@Composable
private fun EditorialComparisonRows(
    sections: List<GlanceSection>, ordered: FindingUi, sourcePublisher: String, sourceLogo: PublisherItem?,
    selected: Int, expanded: Boolean, select: (Int) -> Unit, toggle: (Int) -> Unit,
    onRead: (ComparisonArticleUi) -> Unit
) {
    sections.forEach { section ->
        section.versions.forEach { version ->
            val active = expanded && selected in version.pages
            EditorialWordingRow(version, ordered, sourcePublisher, sourceLogo, selected, expanded, select, toggle)
            if (active) {
                val page = ordered.comparisons[selected]
                EditorialComparisonDetail(page, current = false, headline = if (section.kind == GlanceKind.GROUP) section.headline else "") { onRead(page) }
            }
        }
    }
}

@Composable
private fun EditorialSectionHeading(section: GlanceSection, finding: FindingUi, sourcePublisher: String) {
    val count = section.versions.flatMap { version ->
        version.pages.map { finding.comparisons[it].publisher.code } +
            if (version.includesCurrent) listOf("current:$sourcePublisher") else emptyList()
    }.distinct().size
    val title = when (section.kind) {
        GlanceKind.BASE -> "기준 · $BASE_TITLE"
        GlanceKind.GROUP -> stanceLabel(section.stance)
        GlanceKind.OTHER -> section.headline.ifBlank { "다른 표현" }
    }
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, fontSize = 12.sp, lineHeight = 19.sp, fontWeight = FontWeight.SemiBold, color = Fl.Ink,
            modifier = Modifier.weight(1f).padding(end = 9.dp).semantics { heading() })
        Text("${count}곳", fontSize = 11.sp, color = Fl.Muted)
    }
}

@Composable
@OptIn(ExperimentalLayoutApi::class)
private fun EditorialWordingRow(
    version: GlanceVersion, finding: FindingUi, sourcePublisher: String, sourceLogo: PublisherItem?,
    selected: Int, expanded: Boolean, onSelect: (Int) -> Unit, onToggle: (Int) -> Unit
) {
    val active = expanded && (selected in version.pages || (selected == -1 && version.includesCurrent))
    val firstPage = version.pages.firstOrNull() ?: -1
    Column {
        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp)
            .clickable(role = Role.Button) { onToggle(if (selected in version.pages) selected else firstPage) }
            .semantics {
                contentDescription = version.pages.joinToString(" · ") { finding.comparisons[it].publisher.name }
                    .ifBlank { sourcePublisher.ifBlank { "현재 기사" } }
                this.selected = active
            }
            .padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (active) Box(Modifier.width(3.dp).height(21.dp).background(Fl.InkDiff, RoundedCornerShape(2.dp)))
            else Spacer(Modifier.width(3.dp))
            Spacer(Modifier.width(8.dp))
            val first = version.pages.firstOrNull()?.let { finding.comparisons[it].publisher } ?: sourceLogo
            first?.let { PublisherLogo(it, Modifier.size(23.dp)); Spacer(Modifier.width(10.dp)) }
            Text(version.phrase.ifBlank { finding.comparisons.getOrNull(firstPage)?.title.orEmpty() },
                fontSize = 15.sp, lineHeight = 24.sp, color = if (active) Fl.InkDiff else Fl.Ink,
                fontWeight = if (active) FontWeight.Medium else FontWeight.Normal, modifier = Modifier.weight(1f))
            Icon(painterResource(if (active) R.drawable.ic_portal_chevron_down else R.drawable.ic_portal_chevron_right),
                null, tint = Fl.Muted, modifier = Modifier.padding(start = 8.dp).size(15.dp))
        }
        // Same wording is one row; every underlying publisher still has its own touch target.
        if (version.pages.size > 1 || version.includesCurrent) {
            FlowRow(Modifier.fillMaxWidth().padding(start = 11.dp, bottom = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (version.includesCurrent) EditorialPublisherSelector(sourcePublisher.ifBlank { "현재 기사" }, sourceLogo,
                    expanded && selected == -1, onClick = { onSelect(-1) })
                version.pages.forEach { index ->
                    val pub = finding.comparisons[index].publisher
                    EditorialPublisherSelector(pub.name, pub, expanded && selected == index, onClick = { onSelect(index) })
                }
            }
        }
        if (!active) HorizontalDivider(color = Fl.Line.copy(alpha = 0.5f))
    }
}

@Composable
private fun EditorialPublisherSelector(name: String, publisher: PublisherItem?, selected: Boolean, onClick: () -> Unit) {
    Row(Modifier.heightIn(min = 44.dp).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = name; this.selected = selected }.padding(horizontal = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        publisher?.let { PublisherLogo(it, Modifier.size(20.dp)) }
        Text(name, fontSize = 11.sp, color = if (selected) Fl.InkDiff else Fl.Muted)
    }
}

@Composable
private fun EditorialComparisonDetail(page: ComparisonArticleUi, current: Boolean, headline: String = "", onRead: () -> Unit) {
    val evidence = remember(page) { pairEvidence(page) }
    val ink = Fl.InkDiff
    val context = remember(page, ink) {
        evidence?.let { ev ->
            val excerpt = if (ev.scope == "BODY") passageExcerpt(page.body, ev.sentenceRange, ev.markerRange) else null
            buildAnnotatedString {
                val text = excerpt?.text ?: ev.sentenceText
                append(text)
                val start = excerpt?.marker?.first ?: text.indexOf(ev.markerText)
                val end = excerpt?.marker?.let { it.last + 1 } ?: (start + ev.markerText.length)
                if (start >= 0 && end in (start + 1)..text.length) addStyle(SpanStyle(color = ink,
                    fontWeight = FontWeight.SemiBold), start, end)
            }
        }
    }
    val reason = remember(page) { editorialPairDescription(page) }
    Column(Modifier.fillMaxWidth().padding(top = 3.dp, bottom = 10.dp)
        .background(Fl.Inset, RoundedCornerShape(12.dp)).padding(14.dp)
        .testTag("comparison-inline-detail")) {
        if (headline.isNotBlank()) Text(headline, fontSize = 12.sp, lineHeight = 20.sp,
            color = Fl.Ink, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 8.dp))
        context?.let { Text(it, fontSize = 13.sp, lineHeight = 23.sp, color = Fl.Ink,
            modifier = Modifier.testTag("comparison-excerpt")) }
        if (reason.isNotBlank()) Text(reason, fontSize = 12.sp, lineHeight = 21.sp, color = Fl.Muted,
            modifier = Modifier.padding(top = if (context == null) 0.dp else 10.dp).testTag("comparison-pair-explanation"))
        Text(page.title, fontSize = 11.sp, lineHeight = 18.sp, color = Fl.Muted, maxLines = 2,
            overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 12.dp))
        Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(role = Role.Button, onClick = onRead)
            .padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(if (current) CURRENT_ARTICLE_BACK else "이 기사 읽기", fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold, color = Fl.Ink, modifier = Modifier.weight(1f))
            Icon(painterResource(R.drawable.ic_portal_external_link), null, tint = Fl.Ink, modifier = Modifier.size(15.dp))
        }
    }
}
