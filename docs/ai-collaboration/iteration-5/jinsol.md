# AI Collaboration Contribution — Iteration 5

|                     |                                                                 |
| ------------------- | --------------------------------------------------------------- |
| **Team**            | Team 5 — FrameLESS                                             |
| **Iteration**       | Iteration 5 — Feedback-driven Reader Comparison Refinement     |
| **Period**          | November 21, 2026 – December 4, 2026                           |
| **Iteration goals** | Turn validated UAT feedback into narrower Reader improvements and keep the Reader comparison contract aligned with the implemented behavior. |
| **Authors**         | Lee Jinsol — Individual contribution                           |

---

## 1. Summary of AI Usage

I used ChatGPT/Codex and Claude as drafting, implementation, and review partners for my Iteration 5 Reader work. The work began with synthesizing feedback from four usability testers. Rather than treating every comment as a direct implementation request, I separated recurring usability problems from design questions that still required team review.

My individual implementation focus was a small Reader-context improvement: when the article header has scrolled away, a perspective card should still state which outlet's article the user is reading. This responded directly to tester feedback that the “이 기사의 시각” information was useful for locating the current article's stance, but the outlet name was inconvenient to recover after scrolling back to the top.

AI was also used to reconcile requirements and test specifications with the implemented 1:N comparison behavior. The documentation work did not introduce a new comparison algorithm or a new source of article data. It made the existing Reader behavior explicit: all eligible outlets can appear, each comparison can retain its own category/reason, and invalid reason strings are omitted instead of being presented as evidence.

I did not treat AI output as execution evidence. I reviewed the proposed diff and scope, applied the patches locally, ran the relevant Gradle commands on my own machine, checked patch integrity for the documentation work, pushed the branches myself, and inspected the resulting PR checks. Both PRs remain draft/open at the time of writing, so this report does not describe either change as merged into `main`.

### Scope boundaries used in the collaboration

- **Allowed to change:** Reader presentation copy/layout, Android Compose tests, Reader feature/test specifications, and documentation describing existing comparison behavior.
- **Required to preserve:** Stored publisher and comparison data, existing Reader navigation and callbacks, article highlights, the existing comparison matching/data pipeline, and existing backend/API/DB behavior.
- **Explicitly out of scope:** New article matching or ranking logic, a new bias-scoring model, changes to the database or backend/API, new news sources, and claims that the system’s analysis is objectively correct.

### AI tools used

| **Tool** | **Model / version** | **Used by** | **Main purpose** |
| --- | --- | --- | --- |
| ChatGPT / Codex | Not recorded | Lee Jinsol | UAT-feedback synthesis, scope review, requirements/specification drafting, patch review, and verification planning |
| Claude / Code session | Not recorded | Lee Jinsol | Focused Kotlin/Compose implementation proposal, test scaffolding, and PR-description drafting |

---

## 2. Major Tasks Where AI Contributed

| **#** | **Task** | **Related deliverable** | **AI role** | **Contribution level** | **Human owner** |
| --- | --- | --- | --- | --- | --- |
| T1 | Synthesize four UAT testers’ feedback into an implementation priority list and distinguish settled problems from design decisions still requiring team review | Iteration 5 feedback triage; downstream scope for PRs #144 and #150 | Organized feedback, identified recurring usability themes, and helped frame scope boundaries | Medium | Lee Jinsol |
| T2 | Add the current article’s publisher name to Reader perspective cards so the card remains identifiable after the article header scrolls away | `NewsReaderScreen.kt`, `ReaderPerspectiveCardLabelTest.kt`, `specs/features/economic-lens.md`, `specs/testing/reader-analysis-ui.spec.md`, [PR #144](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/144) | Drafted a presentation-only Compose change and focused test cases | Medium | Lee Jinsol |
| T3 | Align Reader comparison requirements, UI specifications, and test specifications with the implemented 1:N comparison behavior | `reader-comparison-summary.md`, `news-app-v1.md`, `reader-analysis-ui.spec.md`, `reader-comparison-summary.spec.md`, `news-app-v1-ui.md`, [PR #150](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/150) | Drafted a narrow documentation patch and consistency checklist | Medium | Lee Jinsol |

---

## 3. Representative Prompts and Outputs

The prompts below are reformatted for readability, but preserve the actual scope, constraints, and acceptance conditions I used during Iteration 5. They are representative examples rather than a claim that the text was copied verbatim from one single message.

### Example 1 — Name the current outlet on Reader perspective cards (T2)

**Define** — A tester liked the “이 기사의 시각” feature because it helped locate the current article on an advocacy–neutral–critical spectrum. However, the tester had to scroll back to the article header to remember which outlet was currently being read. The Reader needed local context inside both the politics/society perspective card and the economic perspective card.

**Context provided** — The existing `NewsReaderScreen.kt` Reader implementation, the `ViewCard` (“이 기사의 시각”) and `EconomicLensCard` (“경제 관점”) composables, the stored `article.publisher.name` value, the feedback that the article header may no longer be visible while reading, and the requirement not to alter analysis data or navigation.

**Prompt (reformatted for readability)**

```text
Task: Add the current article’s publisher name to the two Reader perspective cards.

Scope
- Change Android Reader presentation only.
- Thread the stored article.publisher.name into ViewCard and EconomicLensCard.
- Under each card heading, show:
  “현재 읽는 기사 · <publisher>”.

Behavior
- The label must appear below the heading and above the card’s existing insight.
- If the stored publisher name is blank, show no placeholder label.
- The label must remain readable in dark theme and at large font scale.

Invariants
- Do not change backend, API, DB, analysis data, article matching, highlights,
  tutorial behavior, authentication, Reader navigation, or article-opening callbacks.
- Preserve all existing card content.

Validation
- Add focused tests for both card types, blank names, dark theme, and 2× font scale.
```

**Output (excerpt)**

```text
Use a presentation-only helper that returns
“현재 읽는 기사 · <publisher>” only when the trimmed publisher name is nonblank.
Pass article.publisher.name from NewsReaderContent to both perspective cards.
Render the secondary line directly under each heading, keeping the existing
card content unchanged. Expose the card composables only as needed for focused
Compose tests; do not alter the data model or comparison behavior.
```

**Verify** — I reviewed the resulting diff and confirmed that the change was limited to Android Reader UI, focused tests, and corresponding specifications. On my local machine, I ran:

```text
./gradlew :app:testDebugUnitTest --tests \
  'com.swpp.team5.frameless.ui.screens.ReaderPerspectiveCardLabelTest'

./gradlew :app:lintDebug :app:assembleDebug
```

Both commands returned `BUILD SUCCESSFUL`. The focused test covers the politics/society card, economic card, dark theme at 2× font scale, and blank publisher handling. After rebasing the branch onto the then-current `main`, I pushed the updated branch and confirmed that the PR displayed successful checks. The change is recorded in draft [PR #144](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/144), not described here as merged.

**Integrate**

- **Kept:** Existing card content, stored publisher data, Reader callbacks, analysis data, and navigation behavior.
- **Modified:** Added one small contextual line under each perspective-card heading.
- **Discarded:** Any proposal to infer a publisher name, add a new data field, or alter the comparison-analysis result.
- **Result:** Draft PR #144 adds `현재 읽는 기사 · <publisher>` to both Reader perspective-card variants with focused Compose coverage.

### Example 2 — Align the Reader comparison contract with implemented behavior (T3)

**Define** — The UAT feedback showed that users primarily wanted a compact answer to “how do other outlets frame this event?” rather than repeated long-form comparison prose. At the same time, the written requirements had become inconsistent with the implemented Reader comparison behavior after the UI evolved.

**Context provided** — The current Reader behavior after the per-comparison category/reason work, the relevant product/UI/test specifications, the existing 1:N comparison flow, and the requirement that documentation must describe only behavior that exists or is intentionally specified.

**Prompt (reformatted for readability)**

```text
Task: Reconcile the Reader comparison specifications with the implemented flow.

Required contract
- Do not impose a three-outlet limit.
- State that all eligible outlets may appear in the 1:N summary and each can
  be opened as its own detailed comparison.
- Preserve a category/reason per comparison pair rather than presenting one
  event-wide reason as if it applied to every outlet.
- Show a reason only when it has a valid “category: evidence” form; hide blank
  or malformed values.
- Keep the original article’s reading position when opening and returning from
  a related article.

Scope
- Update documentation/specification files only.
- Do not change Android, Web, server, DB, or analysis data.
```

**Output (excerpt)**

```text
Update the product, UI, feature, and testing specifications together so they
describe one consistent Reader contract: a 1:N at-a-glance outlet summary,
a selected comparison detail view, per-pair category/reason presentation,
and omission of malformed explanation values. Keep article-opening/back
behavior explicit. Do not encode a fixed outlet-count cap.
```

**Verify** — I first checked that the patch applied cleanly with `git apply --check`, then applied it and ran `git diff --check`. The committed documentation-only change modifies five Reader-related specification files and is recorded in draft [PR #150](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/150). Its branch checks were successful. I did not claim that this documentation PR changed Android, Web, server, database, or analysis behavior.

**Integrate**

- **Kept:** The existing Reader comparison/data flow and the evidence requirement for exposed category/reason text.
- **Modified:** Product, UI, feature, and testing language so they describe the same 1:N comparison behavior.
- **Discarded:** The stale fixed three-outlet limit and wording that could make a pair-specific explanation appear event-wide.
- **Result:** Draft PR #150 provides a reviewed documentation contract for the Reader comparison experience.

### Example 3 — Turn UAT feedback into a bounded implementation plan (T1)

**Define** — Four testers gave overlapping but not identical feedback. The useful question was not “how can every comment be implemented?” but which feedback represented a recurring user problem, which feedback could reduce trust in the analysis, and which feedback required a product/design decision before engineering.

**Context provided** — Tester comments on the explanation dock, expression highlights, repeated comparison prose, missing current-outlet context, comparison-result density, unclear source coverage, and visual inconsistency across article categories.

**Prompt (reformatted for readability)**

```text
Synthesize the UAT feedback into a prioritized implementation plan.

For each point:
1. State the underlying user problem rather than only the requested UI change.
2. Separate high-confidence fixes from issues needing design agreement.
3. Identify whether the concern is about comprehension, trust, redundancy,
   source transparency, or visual consistency.
4. Do not propose a data/AI-model change unless the feedback actually supports it.
5. Keep evidence quality visible: a phrase highlight should not imply that every
   wording difference is necessarily meaningful bias.
```

**Output (excerpt)**

```text
Prioritize persistent context for the current article/outlet because it removes
a repeated navigation burden and directly supports the user’s interpretation of
the perspective card. Treat the 1:N comparison summary/detail progression as a
design direction requiring consistent treatment across categories. Keep expression
highlighting conservative: the interface should not make weak or conventional
wording differences appear more meaningful than they are. Record source-coverage
and result-density questions as trust/design concerns rather than silently
changing retrieval or analysis behavior.
```

**Verify** — I checked the synthesis against the original tester comments and team discussion before carrying only the bounded publisher-label improvement into my own Android branch. I did not represent every feedback item as completed by me. In particular, broader decisions about comparison-card composition, transition behavior, analysis-rubric presentation, and source-coverage disclosure remained team-level work or required separate implementation ownership.

**Integrate**

- **Kept:** The recurring user problem: readers need local context for the article they are currently reading.
- **Modified:** Converted that problem into the smallest presentation-only change, rather than a new Reader flow or data feature.
- **Discarded:** A blanket rule that all highlighted wording differences should be treated as persuasive or analytically significant.
- **Result:** The UAT synthesis informed the scope of PR #144 and the contract clarification in PR #150.

---

## 4. What Worked Well and What Required Human Verification

### What worked well

- AI was useful for turning free-form tester feedback into a smaller set of distinct user problems and for separating direct implementation candidates from unresolved design questions.
- The explicit “preserve existing data and navigation” constraints kept the publisher-label change local to Reader presentation rather than expanding into a backend or data-model change.
- AI-assisted test drafting helped make the expected label placement, blank-name behavior, dark theme, and large-text behavior concrete.
- Comparing the implementation against the actual Reader contract before drafting the specifications reduced the risk that requirements would describe a previous UI instead of the current one.
- A narrow patch and clear PR scope made it easier to review what the change did not alter.

### What required human verification or correction

| **Task** | **Issue in AI output** | **How it was detected** | **Correction made** |
| --- | --- | --- | --- |
| T1 | AI could turn a long feedback list into an overly broad implementation queue. | I compared each suggestion with the original tester comments and team discussion. | I kept only the current-outlet context problem within my implementation scope and left wider comparison-design decisions as team work. |
| T2 | The AI execution environment could not push to the repository or run the Android build in the same way as my local setup. | The proposed patch existed, but repository write access and Gradle verification had to occur on my machine. | I applied/rebased/pushed the branch myself and ran the focused Gradle test, lint, and debug assembly locally. |
| T3 | The first generated documentation patch was malformed. | `git apply --check` reported a corrupt patch. | I used a corrected patch, repeated `git apply --check`, then ran `git diff --check` before committing. |
| T2/T3 | A clean patch or green deployment check does not prove that a draft PR has been merged or that a stale installed build includes it. | I checked the PR state and branch history. | I kept both PRs explicitly labeled as draft/open and did not claim that they were already in `main` or in every downloaded APK. |
| T2 | Generated prose could overstate an implementation as an analysis improvement. | Final diff review showed the change only reused `article.publisher.name`. | I described the outcome as Reader context/presentation, not as a new bias-analysis feature. |

### Verification practices I used

- [x] Collected and compared feedback from four testers before narrowing the implementation scope
- [x] Reviewed the final diff for the Reader publisher-label change
- [x] Ran `ReaderPerspectiveCardLabelTest` locally
- [x] Ran `:app:lintDebug` and `:app:assembleDebug` locally
- [x] Rebased and pushed the publisher-label branch myself
- [x] Confirmed successful checks shown for PR #144
- [x] Used `git apply --check` and `git diff --check` before committing the documentation patch
- [x] Confirmed successful checks shown for PR #150
- [x] Kept both changes labeled as draft/open rather than representing them as merged

---

## 5. Reflection on How AI Affected My Development Process

**Productivity** — AI shortened the time required to move from qualitative tester comments to a precise, bounded change request. It was particularly useful for drafting a small Compose patch and a matching test plan from a clear interaction problem: the user had useful stance information but could no longer tell which outlet’s article was currently being read. It also sped up the cross-file specification update by identifying where the comparison contract was repeated.

**Quality** — AI improved the structure of the change, but did not determine whether the change was acceptable. The most important quality step was my own scope review: the publisher label had to reuse stored data and remain a presentation-only change. Likewise, the requirements work had to describe the current 1:N comparison behavior rather than turn an old UI expectation into a false rule. Local Gradle output, patch-integrity checks, and PR state were the evidence—not an AI claim that the patch should work.

**Team workflow** — The UAT synthesis gave the team a way to discuss feedback by underlying problem instead of by a long unprioritized list of UI requests. I kept individual ownership clear: this report covers my feedback triage, publisher-context branch, and requirements/specification branch. It does not claim ownership of separate team members’ Reader-comparison implementation, analysis-rubric work, or final integration decisions.

**Learning** — This iteration reinforced that AI-assisted work benefits most from narrow invariants and explicit evidence boundaries. “Show the stored publisher below the card heading; omit blank values; change no data/navigation behavior” was much more reliable than asking broadly to make the Reader clearer. It also reinforced that a patch is not yet a deliverable: it must apply cleanly, build locally, receive reviewable checks, and be described honestly according to its merge state.

### Lessons from this iteration

| **What we learned** | **How it informed final delivery** |
| --- | --- |
| Tester feedback identifies user problems, but not every comment is automatically a completed feature request. | I recorded the underlying problem and ownership boundary before selecting a scoped implementation task. |
| Reader context should remain visible near the interpretation card, not only in the article header. | This directly guided the publisher-context line in Draft PR #144. |
| Requirements can drift when a comparison UI changes from a fixed list into a 1:N summary/detail flow. | I reconciled the product, UI, feature, and testing specifications in Draft PR #150. |
| Generated patches and proposed tests need local evidence. | I used local patch checks, focused Gradle output, and remote PR checks rather than AI claims as verification evidence. |
| Draft PRs and old APKs can create a misleading impression that a change is already integrated. | I state the Draft/open status explicitly and do not represent either change as merged or present in every downloaded APK. |
