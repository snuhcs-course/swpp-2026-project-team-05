# Editorial Reader analysis (Android)

User-approved design: 2026-12-07, the interactive “읽기 중심” proposal. This
supersedes the timeline, framed glance list and separate comparison-page layout
in `reader-expression-pair.md`. Existing analysis content and navigation remain
authoritative; no DB, API, analysis or scroll-selection change is required.

## Article view

Show the stored “이 기사의 시각” summary between quiet horizontal separators,
with a small label and 16sp/26sp sans-serif summary. Initially show up to three
publisher logos and “다른 보도 N곳”. N counts distinct publishers, not distinct
perspectives. Tapping this row expands the actual stored groups and their labels;
omit empty groups. All publishers remain accessible and open their exact article.
Do not truncate the summary or generate replacement prose. A legacy count-only
card may show its stored labels/counts without inventing links.

When an economy article has both a view card and economic lens, keep the detailed
economic lens inside this disclosure instead of stacking two analysis boxes above
the body. Without a view card the existing economic lens remains available as before.

## Sentence comparison

Use the heading “다른 보도와 비교”, a fixed close action, a compact current-outlet
and source-expression reference, and one vertically scrollable comparison list.
Use no timeline, nested outline boxes, separate full article region or floating
pager. Keep the approved neutral light/dark surfaces and purple selected expression.

Preserve the actual stored base, message headlines, stance and same-wording
versions. Group titles are data-driven, not fixed positive/neutral/negative tabs.
Pages outside stored groups remain reachable in the fallback section. Without
groups use the existing tone/category grouping, or a plain publisher list.

Selecting a wording opens its context and pair-specific explanation immediately
under that row. Every compared article has its own peer row with its publisher name, logo and
actual evidence marker, even when another outlet uses identical wording. No
publisher is a representative parent and no nested publisher selectors appear. The source reference is static: it shows the current phrase and explanation,
without a chevron, click action, expanded passage or return-to-reader action. A horizontal swipe
still moves between comparisons; selecting another row updates the same selected
page state. Selection is keyed to the current finding, initially the first
comparison with every detail initially collapsed, and never retains a previous finding's index.
The sheet always occupies its full reader-sheet height (90% screen content height),
independent of whether any detail is expanded; only the inner list scrolls.

Tapping the open wording row/chevron again collapses its context without closing
the sheet. Tapping it once more restores that same publisher's context; choosing
a publisher or swiping always opens the newly selected comparison.

Show the current article only in the top reference. Its base/message membership
appears as a quiet label there. Do not repeat a current-only version in the other
outlet list. If other outlets share its wording, keep those outlets and their
individual selectors in the list. Omit groups left empty by this presentation
filter; the stored grouping and comparison pages remain unchanged.

The context uses the existing grounded passage excerpt and marker; the explanation
is the selected page's stored evidence summary (structured prefixes may be parsed
by the existing formatter). Never reuse another page's explanation. Keep the article
title available in the expanded detail and “이 기사 읽기” closing the sheet before
navigating, with the full original page object and its evidence. No external-original
link is added. Only other outlets expose the read-article action; the current source is already open.

Close/back/downward pull preserve the existing Reader and scroll position. Only
pulling downward at the top of the list dismisses it. Large text and long content
wrap/scroll rather than hiding publishers or actions. Empty comparisons open no
sheet. Coach completion and comparison-page telemetry retain their existing roles.

## Group hierarchy refinement (2026-12-07)

The article disclosure coalesces repeated identical side keys, preserving their
focus labels and every article link. Focus labels lead; logos align to the right
and wrap within a bounded area. Every side heading shows its total distinct publisher count and no publisher
logos. All stored focus labels, including generic labels, remain as child rows
with their own right-aligned publisher links. Do not promote a subset of child
publishers to the parent heading or merge away the parent/child distinction.

Sentence comparison groups all message groups with the same stored stance into
one visible section, in first-appearance order. Fallback tone/category sections
likewise coalesce by the same exact heading; unknown categories remain separate.
Message groups and same-wording versions remain intact inside that section.
Their message headline appears only in the opened detail, above the original
context and pair-specific explanation. Never infer stance from tone or wording.

The stored base is an analysis grouping, not an objectivity or correctness verdict.
Do not label it “담담한 표현” or “비교 기준”. Only the current reading reference
has a softly tinted area. Other base outlets appear under “다른 표현” at the same
visual level as the remaining classifications.
The grey reference area contains only the currently read article, regardless
of base membership. Every other outlet stays outside it, using that outlet’s
actual evidence marker. Each article remains reachable once. Base is not an
additional neutral message group. Sheet height and initially collapsed details
remain unchanged. No stored analysis, API or DB changes are required.

The current reference always includes the selected finding's original explanation
beneath its phrase, including on initial open and when all comparison details
are collapsed. It is the same text as the annotation dock, shown fully in the
sheet's existing scroll region with no extra heading, card or read-more action.
Other outlets keep their own pair-specific explanations in their expanded detail;
never substitute or synthesize one explanation for the other. Blank source
explanation adds no paragraph or reserved spacing.

## Peer article rows (2026-12-07 follow-up)

Keep stored message/version groups unchanged as analysis metadata. Render each
comparison article as a separate, equally indented row within its classification.
Use that article's publisher and marker; never use a group's first publisher or
marker to represent another member. Identical markers remain separate rows.
A row toggles only its own context, stored group headline, pair explanation and
read action. Existing initial collapse, fixed sheet height, source explanation
and static grey source reference remain unchanged.

Comparison article rows within the same classification have no horizontal
separators, whether collapsed or expanded. Use row spacing within a classification
and one horizontal divider only where the displayed classification changes.
