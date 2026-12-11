# Reader paired expression panel (Android)

> Android presentation updated by the user-approved 2026-12-07 design. See
> [editorial feature](../features/reader-editorial-ui.md) and
> [current verification](../testing/reader-editorial-ui.spec.md). The layout-specific
> descriptions below are historical; grounding and navigation requirements remain.

| Field | Value |
| --- | --- |
| Status | Implemented; remaining verification gaps are recorded in the test specification |
| Owner | Android UI owner |
| Related behavior | [`../ui/news-app-v1-ui.md`](../ui/news-app-v1-ui.md) §6.3–6.4, [`home-feed-refresh.md`](home-feed-refresh.md) |
| Last reviewed | 2026-11-25 |

## 1. Purpose

Opening a comparison from a highlighted expression is FrameLESS's signature
moment. Each publisher page of the comparison sheet now opens with the two
expressions side by side, so the reader sees at once that the same content was
written in different words, before reading the compared article itself.

This is a presentation change on Android only. It uses stored finding and
comparison evidence already delivered to the Reader; no API, database,
pipeline, or mapper change.

## 2. Sheet frame

- Surface: theme-aware `Fl.Card`, matching the Reader in light and dark mode.
- The fixed heading keeps the exact text `같은 내용을 다른 기사에서는` (theme ink,
  serif) and the `비교 상세 닫기` close action.
- The stored comparison overview is still shown once, unchanged, between the
  heading and the pager, as plain text beside a thin theme-colored rule instead of a
  grey box. It is not repeated inside pages.
- There is no floating pager pill. Pages move by swiping or by tapping a row of
  the glance list above the pager; the tapped row's page opens and its row is
  tinted while that page is shown.
- When the highlight has stored wording groups (`wording_groups` on the
  finding, `server/wording_groups.py`), the glance list is: a tinted 기준 box
  (`기준 · 가장 담담하게 쓴 표현`, the plainest wording), then a vertical line with
  one stop per message group: the stance (`비판·우려` / `옹호·기대` / `중립`,
  SemEval-2016 Task 6 against / favor / none toward the stored target) and the
  group's headline in large serif type, then one row per wording. Outlets that
  share a wording share one row, their logos packed together and overlapping;
  `현재 기사` marks the row holding the current article. Pages not covered by
  the stored groups are listed last under `그 밖의 표현`, so each page stays
  reachable. Each page then opens with its group's stance and headline (or
  `기준`). Without stored groups, the tone / category list is used, also with
  same-wording outlets on one row.
- The current article is a page too, left of the first comparison (the sheet
  still opens on the first comparison). A row with only the current article
  opens that page: `현재 기사 · <publisher>`, its title and its own passage
  around the highlight, marked like the other outlets', with `이 기사로
  돌아가기` closing the sheet back to the article. A row the current article
  shares with other outlets (same wording) opens the first of those outlets,
  as before.

## 3. Paired expression panel (top of every publisher page)

A compact comparison card (revised in phase 4c; the phase 4 two-column layout
was too cramped at 360dp and the phase 4b lavender band read as a dense text
block):

- Small theme-ink heading `표현 비교` above the card.
- A `Fl.Inset` card with a thin `Fl.Line` border and rounded corners.
- Top side: a filled theme-ink pill `현재 기사`, the current publisher name beside
  it, the finding's stored marker in quotes (serif 22sp, at most two lines with
  ellipsis, theme analysis tint), then one muted context line.
- Connector: the centred text `같은 내용을 이렇게 다르게` between two hairlines.
- Bottom side: an outlined theme-ink pill `다른 보도`, the page publisher name beside
  it, the marker of the page's first BODY evidence (falling back to the first
  evidence of any scope) in quotes, then one muted context line.
- Both sides share one layout: identical pill size, publisher style, phrase type,
  highlight, spacing and context style. The filled versus outlined pill only
  marks which article is open; it is not a judgment, and neither side is
  coloured or sized as correct, preferred, or dominant.
- Context: one line with end ellipsis; when the phrase starts deep in the
  sentence, the context starts shortly before it with a leading `…`. The phrase
  is underlined inside the context. Context that would only repeat the phrase is
  omitted. A missing publisher name leaves only the pill.
- Each side is read by screen readers as one unit (pill, publisher, phrase,
  context). The heading and connector are read as their visible text; the
  hairlines are silent.
- If either phrase is missing, the panel is omitted for that page; nothing is
  generated, paraphrased or summarised. Evidence summaries are not shown.
- Paging swaps only the bottom side; the top side stays the same.
- No score, ranking, bias judgment, red/blue coding, outlet logo, or "VS" label.

## 4. Article actions

Publisher and time caption, speaker label rules (`기자 표현` omitted), article
title, `이 기사 읽기` (closes the sheet, then opens the Reader), the
tutorial 3 / 3 callout, publisher paging, and all callbacks remain available.
The full compared article is no longer rendered below these controls. Keep the
existing paired markers and their context previews; do not add a replacement
excerpt area. Full-text reading and comparison focus belong to the ordinary
Reader reached through `이 기사 읽기`.

The comparison sheet has no external-original link, including its tutorial.
The current article's page keeps `이 기사로 돌아가기` instead. Android has no
external-original action in the ordinary Reader or comparison UI. Canonical URLs
remain stored for provenance; in-app `이 기사 읽기` and publisher attribution remain.

The sheet fits its remaining comparison content up to the available screen
height. Long pages can scroll. A downward pull at the top and the fixed close action retain their
existing dismissal behavior. Removing the body must not leave an empty
full-screen article-reading region.

## 5. Not shown

No score, bias verdict, political label, ranking, red/blue colouring, invented
explanation, fake comparison count, or fabricated text.

## 6. Relationship to the annotation dock

The paired markers are the explicit comparison-card exception in
[`../ui/news-app-v1-ui.md`](../ui/news-app-v1-ui.md) §6.3. They let both expressions
be read in one place; the dock's categories and explanation remain outside the
expanded sheet. The stored proposition overview is still shown once above pages.

## 7. Verification status

The three `ExpressionPairInstrumentedTest` cases passed on the connected 360dp
physical phone, including publisher paging, accessibility grouping, and
two-line phrase truncation. Enlarged-font and long-publisher combinations remain
explicit gaps in the linked behavioral test specification.
