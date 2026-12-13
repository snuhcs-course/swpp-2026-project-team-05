# First-run tutorial (Android)

| Field | Value |
| --- | --- |
| Status | Implemented |
| Owner | Reader / onboarding feature owner |
| Related behavior | [`Publisher subscriptions`](news-app-features.md#11-publisher-subscriptions); [`../ui/news-app-v1-ui.md`](../ui/news-app-v1-ui.md) §§4–6 |
| Last reviewed | 2026-12-07 |

## 0. Product decision

The tutorial is a separate feature from publisher subscriptions: it is skippable,
adds no server-side tutorial state, and does not change subscription or topic
selection rules. Its replay entry follows the current portal navigation.

## 1. Purpose

A first-time reader does not know that purple highlights are tappable, what a
label chip means, or how the comparison sheet relates to the article. The
tutorial teaches the core loop once, in place, and states the product stance:
FrameLESS does not judge an article as biased; it shows where the same event
was worded differently.

## 2. Onboarding (first launch)

- Shown once per installation, after session restore, before the feed. The
  feed still initializes in the background.
- One quiet help action in the all-topics `전체 뉴스` section is shown only until
  the reader coach is completed or skipped. It shows the intro again and
  re-arms the reader coach marks for the next article with findings. It is not
  repeated in `정치`, `사회`, `경제`, or `언론사`. MY also exposes
  `튜토리얼 다시 보기`.
- The single intro screen reveals the `조세일보` and `경기일보` examples in that
  order. After each card finishes appearing, there is the same brief pause.
  A short comparison labeled `비교 포인트:` then appears between the cards
  with a subtle tinted background.
  The group holds at the center of the reading area for about one and a half
  seconds after the comparison appears, then moves upward together and stays
  visible. The FrameLESS introduction enters below it, one sentence
  at a time, followed by the footer actions. With system animations disabled,
  the final content and actions appear immediately. Content can scroll at
  larger font sizes.
- `시작하기` with a trailing right-arrow icon, `건너뛰기`, and system Back complete the intro and
  return to the preserved origin, including MY on replay. On first launch
  they lead to the home feed.
- Signed-out readers can also choose `로그인하러 가기`. This completes the
  intro and opens the existing login screen, which can return to the origin.

## 3. Reader coach marks (first analyzed article)

Start when the reader opens an article that shows at least one finding, analysis
is enabled, onboarding has been seen, the coach has never completed, and the
reader was not opened from a comparison sheet. Articles without findings do not
start or consume the coach.

| Step | Spotlight | Primary action |
| --- | --- | --- |
| 1 / 3 | First finding (title first, otherwise body; the body scrolls it into view). Copy explains automatic scroll selection and direct phrase comparison. | `하단 설명 보기` selects the dock for step 2. Tapping the spotlight opens a valid comparison directly at step 3; a source-only finding goes to step 2. |
| 2 / 3 | The fixed annotation dock. Copy explains its classification and opening comparison details. | `다음` opens the comparison sheet. If the finding has no comparisons the label reads `완료` (2 / 2) and ends the coach. |
| 3 / 3 | Fixed callout below the comparison heading, above scrolling evidence: retain the current expression/explanation and open a peer row for its context; `이 기사 읽기` = read the full article in the app. | `완료` ends the coach. |

- Outside the spotlight, touches are blocked while a coach mark is visible.
- Spotlight holes follow the actual marked glyph ranges on each rendered line,
  including wrapped titles and body text split by images. Do not use one bounding
  rectangle that also exposes unrelated words between wrapped fragments. Body
  holes are clipped to the reading viewport; all fragments select the same finding.
- Scroll-synced automatic dock replacement is suppressed while any coach step is active;
  the tutorial continues to demonstrate the explicit marker-tap path.
- `건너뛰기`, system Back (steps 1–2), or dismissing the sheet (step 3) end the
  coach and mark it seen.
- If findings disappear while step 1 is visible, the coach ends.

## 4. Classification continuity

- The dock shows the existing natural-language A–G feature labels. The current
  reference carries its selected expression and original explanation into the
  comparison sheet without requiring another tap.
- The sheet's stance/message classifications are different metadata from A–G
  expression categories; do not imply the sheet repeats every dock category.
- The current peer-row presentation follows `reader-editorial-ui.md`; the
  restored intro animation and three-step Reader coach remain unchanged.

## 5. Persistence

Device-local `SharedPreferences` (`frameless_tutorial`): `intro_seen`,
`reader_coach_seen`. Not tied to an account and not synced to Web.

## 6. Non-goals

- Android/Web tutorial-state synchronization or server-side tutorial state.
  Web has a separate browser-local onboarding/coach under `web-news-parity.md`.
- Changing finding, comparison, or analysis behavior.
- Coach marks on the feed, search, saved list, or Following controls.
