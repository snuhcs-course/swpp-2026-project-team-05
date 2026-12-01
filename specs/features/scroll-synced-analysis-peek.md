# Scroll-synced analysis annotation (Android)

| Field | Value |
| --- | --- |
| Status | Implemented |
| Owner | Android Reader owner |
| Clients | Android only |
| Last reviewed | 2026-11-30 |
| Supplements | [`../ui/news-app-v1-ui.md`](../ui/news-app-v1-ui.md) §§5–6 |
| Test specification | [`../testing/scroll-synced-analysis-peek.spec.md`](../testing/scroll-synced-analysis-peek.spec.md) |

## 1. Purpose

Expression analysis should read like a book annotation, not a card that chases
the sentence or repeatedly covers article text. When an analyzed article has at
least one displayable finding, Android reserves one fixed annotation dock below
the Reader and keeps one finding in it while the user reads.

```text
read article → annotation follows the reading position → existing comparison sheet → target Reader
```

Direct marker taps select the dock explanation; the dock opens the existing
comparison sheet. The former top `비교 포인트` preview is removed.

## 2. Scope and non-goals

This is an Android presentation change over existing `FindingUi` data. It does
not change the API, database, analysis pipeline, grounding, finding order, Web,
comparison sheet, target-article navigation, or saving behavior.

## 3. Fixed annotation dock

- The dock is 118 dp high and participates in Reader layout below the article
  viewport. It never overlays article text and its height never changes when the
  active finding changes.
- When analysis is enabled and at least one finding is displayable, the dock is
  always populated. Initial selection is the first title finding, otherwise the
  first body finding.
- It shows natural-language labels, the exact source marker, up to two lines of
  stored explanation, and `다른 보도 N곳 ›` when grounded comparisons exist.
- Source-only findings show no comparison action and never open an empty sheet.
- When analysis is disabled or the completed result contains zero displayable
  findings, no dock is reserved. The existing analysis-state notice explains
  the zero-finding case.

## 4. Scroll-synced selection

- Every measured TITLE/BODY finding gets an ordered target within the actual
  scroll range. Its preferred target puts the first marker fragment at the 55%
  reading anchor. Ordinary separated markers keep that central behavior.
- Reserve small scroll intervals (target separation up to 20dp) for adjacent or
  same-line findings. At the top/bottom, redistribute targets inside the range
  where each marker can actually be visible. Compress spacing if the real scroll
  range is too short; never add article padding just to create scroll space.
- Coverage in reading order takes priority over exact central alignment: a slow
  complete scroll can visit every reachable finding, including clustered edges.
  Large jumps/flings may skip intermediate findings; do not queue delayed changes.
- Select the nearest scheduled target within a 10%-viewport scroll window while
  its physical marker is visible. Reading order breaks equal-distance ties. Long
  gaps retain the active annotation. No dwell timer or arbitrary cycling exists.
- Multi-line markers have one stable first-fragment anchor. Selection geometry
  does not jump between fragments as the user scrolls.
- A direct finger drag emits one low-intensity system haptic when the active
  finding actually changes. It is throttled to at least 150 ms, respects the
  device haptic setting, and stays silent for fling inertia, initial/restored
  position, programmatic movement, tutorial movement, and direct marker taps.
- Long gaps retain the last active annotation rather than flashing an empty
  state. Initial layout, restored scroll, coach movement, and comparison-focus
  movement do not change the annotation automatically.
- At the physical end of the article, the last visible finding wins even
  when it cannot reach the ordinary band. Off-screen findings are never selected
  by this boundary rule, and the Reader does not add artificial trailing space.
- When the user scrolls back to the physical top, select the first displayable
  finding as on initial entry: TITLE first, otherwise the first BODY finding,
  even if it cannot reach the reading band. This reset does not move the article
  and does not run on initial/restored layout or replace an idle manual choice.
- While a real user scroll is in progress, a short low-contrast tick at the
  right edge marks the 55% anchor. It is decorative and never crosses the text.

## 5. Interaction and existing flow

- Tapping any analyzed title or body expression selects it immediately in the
  dock without moving the article. That manual choice survives recomposition,
  detail open/close, and idle time; the next actual user scroll may replace it
  when the next actual user scroll reaches another scheduled finding.
- Repeatedly tapping the already selected expression has the same selection-only
  behavior. Every deliberate expression tap gives the fixed dock a brief, subtle
  background response (about 260 ms), including a repeated selection. It never
  clears/reloads the explanation, moves the article, changes dock height or opens
  comparison details. Scroll-driven selection and restoration do not pulse.
  Respect the system animation duration setting; no extra tap haptic is added.
- Tapping a comparison-backed dock opens the existing `FindingDetailSheet` for
  the active finding. Closing the sheet returns to the same Reader and leaves
  the annotation selected.
- Existing publisher paging, `이 기사 읽기`, original links, comparison Reader
  back-stack and article saving are unchanged. The top `비교 포인트` preview
  is removed without adding another comparison entry.
- The standalone label-guide question mark is omitted; comparison routing is unchanged.
- Android Back leaves the Reader when only the persistent dock is visible; the
  dock is not treated as a dismissible modal.

## 6. Accessibility and layout

- The dock's comparison action has a natural-language click label; raw A–G
  codes and evaluation IDs are never exposed.
- Marker meaning does not rely on color: the active source marker retains
  underline and selected styling.
- Large text truncates within the fixed dock instead of changing its height or
  covering the article. Complete comparison context remains available in the
  existing detail sheet.

## 7. Acceptance criteria

- An analyzed Reader with findings always has exactly one 118 dp annotation
  dock; scrolling and finding changes do not resize it.
- The annotation follows scheduled findings immediately during a user scroll;
  direct marker taps also update it immediately.
- Haptic feedback occurs only on finding transitions during a direct user drag,
  never on every scroll frame or during inertial/programmatic movement.
- No floating analysis card follows or obscures article text.
- One dock tap reaches the existing comparison detail and target-article flow.
- Zero-finding, analysis-off, direct marker, coach, comparison-point, and Back
  behavior remain explicit and regression-tested.
