# Scroll-synced analysis annotation (Android)

| Field | Value |
| --- | --- |
| Status | Implemented |
| Owner | Android Reader owner |
| Clients | Android only |
| Last reviewed | 2026-12-01 |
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

Direct marker taps and the dock open the existing comparison sheet when
comparison evidence exists. Scroll selection updates only the dock explanation. The former top `비교 포인트` preview is removed.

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
- Hiding a populated dock must preserve the article's reading position, including
  at its bottom edge. A trailing compensation area inside the scroll content
  offsets the extra viewport height while the dock is hidden; it is removed when
  the dock returns. Articles without displayable findings receive no such area.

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
- MY's News settings includes a `진동 기능` switch. It defaults to on for
  existing and new installations and is stored on the device using the existing
  news preferences. It works for guests/offline reading, survives app restarts
  and account changes, and affects feedback immediately without changing
  automatic finding selection. Toggling it does not emit a preview vibration.
- With vibration enabled, each actual automatic finding change caused by user
  scrolling emits one short system click, including fling inertia after release
  and the final settling frame. Selection and feedback are applied together;
  clearing the user-scroll flag at rest happens after processing that frame.
  On API 30+ devices supporting the native CLICK primitive, play one immediate
  CLICK at 0.70 scale to keep it noticeable but moderate. This uses the normal
  `VIBRATE` manifest permission, TOUCH usage, and no bypass flags. Check the
  system touch-feedback switch as well as the app preference. Unsupported
  devices on API 27+ fall back to `VIRTUAL_KEY`; API 26 remains silent. The
  connected Galaxy S22 maps segment/context/clock ticks to the same pattern
  50065, so changing between those tick constants does not tune this phone's
  strength. No long one-shot vibration, waveform or additional setting is added.
- No dwell timer, debounce, minimum interval or delayed playback queue exists.
  Only findings actually selected are signaled; skipped intermediate findings
  during a fast fling do not generate queued vibrations. Initial/restored
  positions, idle reflow, programmatic/tutorial movement, direct marker taps,
  unchanged candidates and the off preference remain silent.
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
- The 55% anchor remains an internal selection reference. No decorative tick
  or reading line is displayed; selection thresholds, geometry, scroll gating
  and haptics are unchanged.

## 5. Interaction and existing flow

- A deliberate tap on any analyzed title or body expression immediately selects
  that finding and opens its existing comparison sheet when the dock has a
  displayable comparison. This is identical for the current and another finding;
  it never needs a second tap. Closing the sheet retains that finding in the dock
  and the same article position. A later user scroll may select another finding.
- Without displayable comparison evidence, a marker tap selects its explanation
  in the dock and gives the existing subtle 260 ms response, including repeated
  taps; it never opens an empty sheet. Plain text and analysis-off text have no
  comparison tap target. No extra tap haptic is added.
- Scroll-driven selection, restoration, programmatic movement and initial layout
  never open the comparison sheet. The candidate schedule, immediate selection,
  fixed dock bounds and the configured scroll-haptic policy are unchanged.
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
- Zero-finding, analysis-off, direct marker, coach, removed top-preview, and Back
  behavior remain explicit and regression-tested.
