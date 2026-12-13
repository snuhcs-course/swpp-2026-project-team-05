# Editorial Reader analysis (Android)

Reviewed intent: the user-approved December 7 “읽기 중심” design and follow-up
hierarchy, explanation continuity, peer-row and classification-divider decisions
(PRs #176, #177, #179, #181, #182). This is the current Android presentation
contract; it supersedes historical layout descriptions in `reader-expression-pair.md`.
Verification: [reader-editorial-ui.spec.md](../testing/reader-editorial-ui.spec.md).
No DB, API, generated-analysis, scroll-highlight or Web presentation changes.

## Article-level perspective disclosure

- Show the stored perspective summary verbatim between quiet rules at 16sp/26sp.
  Do not truncate it or generate prose.
- Use a single heading with the current publisher's logo and `{publisher}의 보도 초점`,
  including when the card is collapsed. With no publisher name, use
  `이 기사의 보도 초점` without a logo. A standalone economic lens keeps its own
  heading and publisher attribution. A lens nested inside the perspective
  disclosure does not repeat the attribution.
- A new Reader visit starts with collapsed details. Show up to three publisher
  logos and `다른 보도 N곳`. N counts distinct publishers, not messages or
  perspectives. Returning from another article restores the source article's
  disclosure, scroll position and selected finding from the same navigation
  entry.
- Expand the stored side → focus → article hierarchy. Coalesce identical side
  keys and identical focus labels within a side, retaining every article link.
  Omit empty sides/items. Keep side keys distinct; do not infer political stance.
  The expanded list starts at the side headings and preserves article IDs.
- Map the nine reviewed stock side titles to friendly display sentences.
  Unfamiliar side titles display verbatim. Display the heading in semibold and
  leave room for the total distinct publisher count to its right, including when
  the heading wraps. Each focus stays in its own indented row in stored order,
  with its full stored label and right-aligned, wrapping publisher links.
  This includes `사실 전달` under `사실 전달에 초점을 뒀어요` and labels
  similar to their parent. Three disjoint two-publisher children yield a
  parent count of six.
- Every article link opens that exact article. A legacy count-only card may
  show stored labels/counts without inventing destinations.
- If a view card and economic lens coexist, put the detailed lens inside the
  disclosure. Without a view card, keep the existing economic lens accessible.

## Comparison sheet and current reference

- Heading: `다른 보도와 비교`, with a fixed close action. Use one vertical
  scroll region, no timeline, nested publisher selectors, numeric pager,
  separate full article region or gesture-instruction copy.
- The sheet's content height is fixed at 90% of screen height within available
  system constraints. All compared details start collapsed; opening/collapsing
  rows does not resize the sheet. A different finding resets selection/detail.
- Only the current article has a quiet grey reference area. Show its publisher,
  selected expression and original `finding.explanation` in full, even before
  another article is expanded. Blank explanation adds no paragraph. No extra
  explanation heading, card or read-more action is needed.
- The current reference is static: no chevron, click action, duplicate expanded
  passage or return-to-reader button. The article is already open behind it.
- A source-only finding stays in the dock and opens no empty sheet.

## Classifications, messages and peer rows

- Preserve stored base, target, message headlines, stances and versions as
  analysis metadata. Base is not proof of neutrality, correctness or objectivity;
  never label a publisher `비교 기준` or `담담한 표현`.
- Other base outlets appear under `다른 보도의 표현` as peer rows outside
  the grey source area. A current-only base adds no empty heading or section.
  Never infer the base's stance.
- Coalesce message groups sharing an exact stored stance into one visible
  classification, in first-appearance order. Keep their individual message
  membership; show a message headline only in that article's expanded detail.
- Without stored groups, use existing tone/category classification, coalescing
  equal headings. Do not infer stance from tone or wording. Uncovered articles
  stay reachable in the fallback section; omit sections left empty.
- Every comparison article gets an equally indented row with its own publisher
  name, logo and actual evidence marker (title fallback if unavailable). Even
  identical wording gets separate peer rows. No first publisher or marker
  represents another article and no nested publisher choices remain.
- Classification counts deduplicate publishers. Use spacing between rows of
  the same classification; draw a horizontal rule only when classification
  changes. Expansion must not change divider placement.

## Selection, explanation and navigation

- Selecting a row opens only its own grounded context, stored message headline,
  pair-specific explanation, destination title and `이 기사 읽기` action.
  The context uses the existing grounded excerpt and marker formatter.
- Re-tap the same row/chevron to collapse; re-tap to reopen the same article.
  Another row replaces the detail. Horizontal swipes visit other articles only,
  in visible classification/row order, and open the selected detail.
- Never borrow a different article's pair explanation or use the source
  explanation as a substitute. Missing pair summary adds no invented text.
  The stored comparison overview may appear once only when every pair summary
  is blank; it is not duplicated within article details.
- `이 기사 읽기` dismisses the sheet before passing the exact full comparison
  article and evidence to the ordinary Reader. No external-original link is
  added here or in the ordinary Android Reader; publisher attribution remains.
- Close, Back and downward dismissal preserve the source Reader, its position
  and selected annotation. Pulling down in content dismisses only at its top;
  vertical scrolling otherwise owns the gesture. Existing coach completion,
  comparison telemetry and Reader back-stack behavior remain intact.
- During Reader coach step 3, place the tooltip below the fixed comparison
  heading and above the scrolling evidence. Use the same dim tint as steps
  1–2 around the fixed card and behind the sheet. Leave the evidence viewport
  readable and scrollable while the `이전` / `완료` actions stay visible.
- Preserve light/dark theme tokens. Long content and large text wrap/scroll;
  do not hide publishers, source explanation or article actions.

## Reader back gesture preview

When the full-screen Reader can navigate back, an accepted horizontal edge drag
reveals the immediate destination underneath. The destination is the article the
reader came from, or the originating list when there is no earlier article.
Android's predictive gesture and the in-app fallback use the same destination.
Continue reading at the destination's existing position on completion. A
cancelled gesture returns the current article to its original position.
The background is visual only during the gesture. Comparison sheets and
tutorial overlays keep their own back behavior. The app does not prescribe the
system's gesture threshold or animation curve.
