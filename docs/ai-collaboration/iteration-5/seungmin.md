# AI Collaboration Contribution - Iteration 5

| Field | Value |
| --- | --- |
| Team | Team 5 - FrameLESS |
| Author | Kim Seungmin - individual contribution |
| Work represented | November 21 - December 3, 2026 (KST) |
| Iteration focus | Prepare the Android reading experience for release and respond to alpha feedback without disrupting stored analysis or existing accounts. |
| Tool | Codex; exact model/version was not consistently retained across the development sessions. |
| Evidence cutoff | Main commit `1325225`; my latest included feature is [PR #148](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/148). |
| Related prompts | [Edited representative prompt log](seungmin-prompt-log.md) |

This is my individual source material for the PM's Iteration 5 report and prompt-log consolidation. It extends my [Iteration 4 contribution](https://github.com/snuhcs-course/swpp-2026-project-team-05/blob/e7dafabc43b32c62c434268bb44f6808d2fef2aa/docs/ai-collaboration/iteration-4/seungmin.md); the earlier report and original-input log are unchanged. The final team report should select and combine findings from each member rather than reproduce this entire contribution.

## 1. Summary of AI usage

I used Codex for the Reader, news discovery, images, authentication, data repair and publisher subscriptions. I set the behavior and reviewed the plan; Codex investigated the code, proposed mechanisms, and drafted specifications, implementation and tests. Exact model versions were not consistently retained.

My recurring workflow was **inspect the existing system → resolve open decisions → draft and refine specifications → implement → verify**. Before coding, I asked the agent to make three things explicit:

- **Scope and invariants:** affected clients/API/data, existing behavior to preserve, and infrastructure to leave out. Examples include immutable article text and analysis coordinates, account-owned state, and topic-level discovery versus article-level search/Saved.
- **Transitions and failure:** automatic versus deliberate selection; pending, success, cancellation and return behavior; cache refresh/invalidation; delayed responses and guest/offline boundaries.
- **Observable acceptance:** restored reading context, one confirmed mutation, preserved rows, and avoided duplicate reads. Feature, UI and test specifications had to agree when the product decision changed.

The decisions evolved through use: floating explanations became a fixed dock, and selection-only taps later became direct comparison entry. I supplied device observations and references, challenged incomplete plans, and accepted the final behavior. The agent proposed details within that direction, including cache mechanisms and reuse of subscription timestamps. This record distinguishes those contributions and the evidence actually collected.

## 2. Where AI contributed

| Work | AI contribution | My decisions and corrections | Evidence |
| --- | --- | --- | --- |
| Reader interaction and navigation | Traced selection/layout state; implemented the fixed dock, scroll coverage and direct comparison entry; updated tutorial and regression contracts. | Defined automatic versus explicit selection, the lifetime of a manual selection, fixed geometry, top/bottom and same-line coverage, and comparison/back behavior. | [Reader scroll coverage #131](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/131), [direct taps #147](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/147); commit `0f4de82` |
| Discovery, images and presentation | Built the portal UI, image registration/rendering and list previews; revised light/dark styling and empty states. | Specified topic deduplication versus article-level search/Saved, multiple positioned images, preservation of reviewed text, and photo/text layouts with no awkward lone card. | [Portal #115](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/115), [images #123](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/123), [previews #125](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/125), [Home utilities #128](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/128) |
| Cached reads and state restoration | Extended repository reuse, concurrent-read sharing, invalidation and Reader restoration; tested delayed responses and viewer transitions. | Required an architecture review before optimization; kept refresh, personalized state and the established Saved-only offline policy explicit rather than treating every cached response as eligible content. | Commit [`c9305c8`](https://github.com/snuhcs-course/swpp-2026-project-team-05/commit/c9305c8), [loading specification](https://github.com/snuhcs-course/swpp-2026-project-team-05/blob/1325225/specs/features/news-loading-cache.md); commit `efd11fa` |
| Trends and reaction-based Issues | Implemented topic aggregation, bounded ranking refresh/retention, reaction state and regression cases. | Refined the counting unit, rolling windows, sparse-result fill, ties and movement semantics; separated readership from reactions and kept the operating model small. | [PR #115](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/115), commits `cac7ca3`, `64d9019`, `175a73f`; [numbering #118](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/118) |
| Authentication | Drafted staged specifications; implemented ownership proof, provider-token verification, compatibility rules and account-entry UI. | Set the legacy/new-account boundary and staged scope; required explicit identity linking and coherent origin, back, cancellation and retry behavior across account-entry screens. | [Security #116](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/116), [verified/social auth #141](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/141), [entry flow #146](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/146) |
| Missing reciprocal analysis | Investigated stored relationships; prepared an offline repair planner, guarded transaction and regression coverage. | Asked for an actual DB-level explanation before changing the Reader; limited repair to evidence already present in the dataset. | [Repair #142](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/142) |
| Publisher discovery and release checks | Carried ordering through the API/client state; added local filters, independent scroll state and tests; checked CI, installation and production projection. | Requested 가나다 order for all publishers, subscription order within subscribed outlets, and a restrained, theme-consistent toggle. | [Publisher directory #148](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/148) |

The analysis pipeline, new pair-specific editorial explanations, Firebase telemetry and the team's aggregate user-study findings are separate team contributions. They are not claimed here as work I independently authored or evaluated.

## 3. Representative prompts, outputs and revisions

These excerpts consolidate the development conversation; they are edited reconstructions, not verbatim inputs or original timestamps. The [companion log](seungmin-prompt-log.md) retains the detailed prompts and refinements. Original-input history remains separate for the course submission.

### A. Reader: distinguish automatic selection from deliberate intent

I first explored a dwell-triggered explanation near a reading height. After reviewing it, I changed the contract:

```text
설명이 본문 위를 따라다니면 읽는 게 더 불편한 것 같아. 하단에 얇은 공간을
고정하고 주석처럼 보여주자. 머무름 없이 스크롤에 바로 반응하고, 문장을 직접
누르면 그 문장으로 바뀌게 해. 자동·직접 선택이 언제 적용되는지 스펙으로 정리하고,
맨 위·맨 아래·같은 줄의 표현도 접근할 수 있게 해줘. 본문 위치와 하단 높이는 유지해.
```

Alpha feedback then showed that an already-selected expression could appear unresponsive to a tap:

```text
보라색 표현을 일부러 누른 건 비교를 보겠다는 뜻으로 처리하자. 이미 선택된
표현인지와 상관없이 기존 비교 시트를 바로 열고, 스크롤은 선택과 하단 설명만
바꾸게 둬. 닫으면 읽던 문맥을 유지하고 튜토리얼도 같은 동작을 설명하게 해줘.
```

Codex updated the Reader and tutorial together. The event source became a testable rule: scrolling updates the annotation; an eligible marker tap opens comparison. PR #147 records 12 physical Galaxy S22 regressions and 267 JVM tests while retaining scroll scheduling, haptics and dock height.

### B. Images: specify preservation and placement before rendering

```text
기사 이미지는 여러 장일 수 있으니까 썸네일뿐 아니라 본문 위치도 생각하자.
기존 본문과 finding 위치를 보존하고, 이미지 정보는 별도로 둘 수 있게 먼저
스펙을 써줘. 위치를 모르는 경우와 잘못된 입력도 구분하고, 등록·복원 기준을
정한 다음 DB, API, 화면을 구현하자. 목록에는 필요한 썸네일만 받으면 돼.
```

The [image specification](https://github.com/snuhcs-course/swpp-2026-project-team-05/blob/987319e/specs/features/article-images.md) separates URLs, positions, captions and order from reviewed article text. During review, Codex worked out exact-body coordinates, content-hash validation and rejection of mismatched placement. Summary updates must also preserve richer Reader image metadata. These invariants prevented a visual feature from silently shifting analysis offsets.

My later observations about oversized captions, separators and headline decks led to presentation fixes while preserving the stored article. This extended the specification through actual layout problems rather than rewriting reviewed text to make the screen look cleaner.

### C. Missing explanations: repair only what stored evidence supports

```text
보라색 표현이 있는데 설명이 안 뜬다고 바로 UI 문제로 단정하지 말자. finding이
있는 건지, 다른 기사에서 비교 대상으로만 들어온 표현인지 실제 관계부터 봐.
기존 항목 재사용, 관계 추가, 근거 부족으로 제외할 경우를 나누고 원본은 보존해.
반영 전에 계획·백업·복원을 확인하고, 다시 실행해도 중복이 생기지 않게 해줘.
```

Incoming comparison evidence does not automatically establish a classified finding in the destination article. Codex required pair-specific A-G evidence and exact locations rather than generating a new reverse judgment. PR #142 records 746 findings, 746 propositions and 917 return comparisons added, original rows preserved, and an empty second proposal. The offline planner, production repair and rollback rehearsal are distinct records; merging the code does not rerun the repair.

### D. Authentication: define compatibility and origin behavior

```text
기존 계정은 그대로 쓰고 새 이메일 가입부터 인증을 필수로 하자. 현재 세션을
굳이 바꾸지 말고 기존·신규·소셜 가입과 연결의 성공 조건부터 스펙으로 잡아줘.
인증 실패·만료·취소·계정 충돌도 보고, 저장이나 구독에서 시작한 맥락으로
돌아오게 해. 뒤로 가면 입력과 대기 중인 동작을 어떻게 처리할지도 정리하자.
```

Codex retained the session model, added ownership proof and server-verified provider identities, and prevented email-only account merging. I specified legacy compatibility and the account-entry flow; the agent worked out the verification mechanisms. These changes and their automated/device-fixture checks are recorded in PRs #141 and #146. Live provider and inbox-to-signup validation remain separate, as noted in §4.

### E. Publisher order: carry one rule through API and UI

```text
전체는 가나다순, 구독은 먼저 구독한 순서대로 보여주자. 검색·필터와 상세 복귀도
같은 기준으로 보고, 요청 중이거나 실패하면 해당 언론사만 반응해야 해.
기존 구독 데이터부터 확인하고 새 저장 구조를 불필요하게 늘리지는 말자.
```

The existing `followed_at` supported a derived order. Codex preserved it through the API/client mutation result and Home, without another ordering table or column. PR #148 records 273 Android tests, a 553-test Django run with 14 existing environment-specific skips, all three Verify jobs and production API confirmation. The directory retained its two-query/no-article-body budget. The shared compact filter, independent scroll positions and confirmed mutation state connect the visual requirement to the data contract.

### F. Caching: establish correctness before optimizing reads

```text
캐시부터 여기저기 붙이지 말고 누가 어떤 데이터를 갖고 있는지 구조부터 봐.
같은 요청은 재사용하되 새로고침은 서버를 다시 보고, A에서 B 갔다 돌아오면
읽던 위치가 살아 있어야 해. 계정 변경과 저장·구독 수정 뒤 늦은 응답이 상태를
덮지 않도록 갱신·무효화 기준을 정리하자. Saved-only 오프라인 정책은 유지해.
```

The [loading contract](https://github.com/snuhcs-course/swpp-2026-project-team-05/blob/1325225/specs/features/news-loading-cache.md) defines bounded repository reuse, viewer/query/version keys, shared in-flight reads and mutation invalidation. Tests check request counts, delayed results, refresh/cursor continuity and article/analysis hashes. I supplied correctness conditions; Codex proposed the concrete policy.

### G. Rankings: define counting, windows and sparse results

```text
무엇을 한 번 본 걸로 셀지, 기사별인지 주제별인지부터 정하자. 트렌드는 최근
3시간 주제별로 보고, 부족하면 최신 주제로 채우되 인기 순위·변동과 구분해줘.
동률과 이전 순위가 없는 경우도 정리하자. 이슈는 반응 기준 최근 24시간으로
별도로 보고, 집계와 보관이 계속 커지지 않는 단순한 구조로 스펙부터 검토해.
```

The specification distinguishes article reads from topic-level distinct viewers, active article reactions from Issue participation, and displayed positions from popularity movement. This refined the initial hourly-counter idea into explicit rules; Codex then selected storage, refresh and cleanup mechanisms.

## 4. What worked well, errors and human intervention

AI was useful for tracing one requirement across the data, API, Android/Web, specifications and tests. The most important human corrections were to the contract, before generated code and tests could make an incomplete assumption look settled.

| Issue | Detection and correction |
| --- | --- |
| Early UI proposals missed reading details despite satisfying the broad feature description. | My observations about floating explanations, repeated taps and layout changes became explicit scroll/tap/back rules and revised regression tests. |
| Happy-path behavior left ownership, refresh or pagination ambiguous. | I reviewed account changes, delayed responses and return navigation; the accepted transitions became test oracles. |
| A compared passage could be mistaken for its own complete finding. | DB inspection led to an additive, evidence-backed repair instead of invented semantic judgments. |
| The agent assumed an Android window-capture helper worked unchanged in host tests. | A real-window redraw timeout exposed the environment mismatch. The capture mechanism changed while interaction/layout assertions remained. |

Codex wrote the patches. My work was specification direction/review, scope decisions, references, device observations and acceptance, not independently hand-typing those patches. The mechanism proposals and measured results remain attributable to their actual sources.

**Evidence boundaries:** device-fixture tests and SMTP configuration do not establish live Google/Kakao sign-in or inbox-to-signup success; those checks are unconfirmed here. PR #148's light/dark host renderings and installed APK were checked, but final interactive phone inspection was blocked by the device lock. There is no measured time saving or production latency gain, new editorial-accuracy result, security-audit claim or beta satisfaction result. Seeded views/reactions are test activity. The analysis pipeline, pair-specific editorial explanations, core Firebase telemetry and aggregate user research remain separate team contributions.

## 5. Reflection

The most effective prompt asked for a reviewable design before a patch: explain the existing flow, identify open decisions, define invariants and failure behavior, then connect accepted rules to checks. This exposed text-coordinate, evidence-ownership, account-state and pagination dependencies before changes spread across files. It also made scope reductions deliberate: reuse existing storage/session models and defer infrastructure the release did not need.

My role was to refine the goal through the result. Floating explanations became a fixed dock, and selection-only taps later became direct comparison entry. Recording why each version changed is more useful than pretending the final design was obvious initially. For beta preparation, I will keep intended behavior, automated checks, device observations and user findings as distinct evidence.
