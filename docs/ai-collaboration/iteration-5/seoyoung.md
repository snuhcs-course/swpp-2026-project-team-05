# AI Collaboration Contribution — Iteration 5

|                     |                                                                    |
| ------------------- | ------------------------------------------------------------------ |
| **Team**            | Team 5 — FrameLESS                                                 |
| **Iteration**       | Iteration 5 — Alpha Testing and Beta Preparation (PM)              |
| **Period**          | November 21, 2026 – December 4, 2026                               |
| **Iteration goals** | Run the team as PM through the 11/25 TA meeting, the 11/30 alpha test and the beta plan; turn TA and tester feedback into tracked work. |
| **Authors**         | Doh Seoyoung — Individual contribution (Iteration 5 PM)            |

---

## 1. Summary of AI Usage

As PM, I used Claude (claude.ai) for coordination work rather than app code:

- the 11/25 TA meeting deck;
- the alpha tester notice and the alpha feedback tracker;
- meeting logs and the 11/27 methodology summary;
- a testing-gap list built from the TA's feedback.

In each case Claude read the team repository, the Wiki and the sheets, then produced a draft that I checked, cut down and edited before sharing.

**Deliberately not used:**

- **Alpha test.** The test on 11/30 (4 testers, 20/20 scenarios, SUS 74.4) was run and scored by people.
- **Tester quotes.** Feedback was copied verbatim from the sheet and never rewritten.
- **TA meeting notes.** I took these by hand.
- **Decisions.** The team made the decisions: dropping link analysis, moving from expression strength toward differences readers notice, and the beta scope.

### AI tools used

| **Tool** | **Model / version** | **Used by** | **Main purpose** |
| --- | --- | --- | --- |
| Claude (claude.ai, incl. Claude Docs) | Not recorded | Doh Seoyoung | TA deck, alpha notice and feedback tracker, meeting logs, methodology summary, testing-gap list |

---

## 2. Major Tasks Where AI Contributed

| **#** | **Task** | **Related deliverable** | **AI role** | **Contribution level** | **Human owner** |
| --- | --- | --- | --- | --- | --- |
| T1 | Build the TA meeting deck from the repo and Wiki and compare it with Iteration 4; add UAT Cycle 2 results; shorten; translate to English | TA meeting deck (11/25) | Read repo/Wiki, ran tests, drafted slides | High (draft), I edited the final | Doh Seoyoung |
| T2 | Write the alpha tester notice; organize 22 feedback items by area with verbatim quotes; track their status against merged PRs until 12/4 | Slack notice (11/30); alpha feedback tracker (team doc) | Drafted, quoted the sheet, checked commits | High | Doh Seoyoung |
| T3 | Turn meeting transcripts into Wiki log entries; summarize the 11/27 methodology meeting | Daily Standup Meeting Log (11/17, 11/19, 11/24; posted 11/25); methodology doc | Drafted entries and summary | High (draft) | Doh Seoyoung |
| T4 | Compare the TA's 11/25 feedback with the current testing state and list gaps | Testing-gap list (.md, 12/3) | Analysis, draft | Medium | Doh Seoyoung |
| T5 | Explain alpha vs. beta and telemetry; list deadlines from course notices; install the APK on an emulator | Background for T1–T2 | Explained | Low | — |

---

## 3. Representative Prompts and Outputs

Prompts are quoted verbatim.

### Example 1 — TA meeting deck (T1)

**Prompt**

```text
내가 지금 팀프로젝트 iteration 5의 PM인데, 오늘 저녁에 ta meeting 발표가 있어. 다음의 템플릿 내용(첨부했어)에 맞추어 내용을 준비해야 해.

현재 깃헙(https://github.com/snuhcs-course/swpp-2026-project-team-05)에 올라와있는 레포지토리를 기준으로, 내용을 작성해줘. 특히 iter 4의 ta meeting 발표 자료(첨부했어)를 줄테니, 이와 비교해서 어떤 부분이 달라졌는지/개선되었는지를 알려줘
```

**Output** — A 10-slide deck built from `main`, the Wiki and the standup log:

- an "Iteration 4 feedback → Iteration 5 change" table;
- test counts;
- an AI-module slide;
- UAT Cycle 2 results (113/113 accepted).

**Verify** — Two revisions came from me:

```text
아 그리고 너무 디테잃한 레벨까지는 다룰 필요 없어. 디테일한 기능 같은 것들은 멘션만 해도 될 거 같아
```

```text
다만 이 부분은 Iter 4나 iter 5에서는 하지 않은 내용인데 여기에서 다뤄도 괜찮아 ?
```

The second prompt caught a real problem. The AI slide showed the 77% human-agreement score as if it were current, but it had been measured in Iteration 3.

**Integrate**

- Each metric now carries its measurement date ("Iter 3" / "Iter 4").
- The slide says plainly that no new human evaluation was done in Iteration 5.
- I edited the deck myself, and Claude translated my version to English.
- Claude also checked the deck against the course's beta rules. It found that crash reporting and an in-app problem report were still missing. Both were added on 11/29 (#121, #122).

### Example 2 — Alpha feedback tracker (T2)

**Prompt**

```text
그 testing doc 이전에, 그냥 alpha testing feedback 정리용으로 만들고 싶어. (1) 각 항목들을 'UI/UX', '분석', 'DB/데이터', 'DB/백엔드'로 분석하고, (2) 각 항목 내용을 어떤 tester가 언급했는지 있는대로 적어주고, (3) 실제 테스터가 작성한 내용을 표현 그대로 인용해서 적어줘.
```

**Output** — A shared document with:

- 22 items, each listing the tester who raised it and the tester's own words;
- four items that were in the sheet but missing from the team's summary table.

**Verify**

- I asked for a table in the team's own categories: "아니 글 말고, 표로 정리해줘. 참고로 항목들 분류는 이 캡처를 따라서 해줘".
- I then had Claude re-check `main` after each round of merges (11/30, 12/2, 12/3, 12/4): "좋아 그러면 이제 최신 깃헙 내역을 바탕으로, 기존의 피드백들 중 추가로 완료된 항목들이 있는지 점검해줘".
- Each status change cites a PR. Claude did not mark an item done when the PR was still open (#144) or when live checks were missing (email and social sign-in, #141/#146).

**Integrate** — Status of the 22 items by 12/4:

| Status | Items | Evidence |
| --- | --- | --- |
| Done | 12 | #141, #142, #145, #147, #148, #151 |
| Partly done | 3 | #148, #149 |
| Implemented, live check pending | 2 | Email and social sign-in |
| Out of scope | 2 | — |
| Open (analysis quality) | 3 | Category meaning, synonyms, weak comparisons |

The data cause of "highlight without explanation" was one-way links. It was confirmed in the tracker and fixed by #142.

### Example 3 — Meeting logs and the 11/27 methodology (T3)

**Context** — Clova transcripts in which speakers appear only as "참석자 1–4".

**Verify**

- I questioned Claude's speaker mapping for the 11/9 entry. Claude kept its mapping and quoted lines that would contradict mine ("진솔아 우리 둘은…"). I checked and agreed: "아니야 너 말이 맞았어."
- During the 11/27 meeting I asked Claude live: "텍스트를 점수화해서 평가하는 메트릭이나 지표 ? 방법론이 있는지 알려줘 (가령 하나의 대상에 대한 서로 다른 입장의 기사를 분석한다고 했을 때, 문장 레벨에서 입장 차이를 비교하고 싶어)". I read the answer to the team.
- When summarizing the meeting, Claude flagged that a numeric stance score would contradict our rubric spec's earlier decisions to drop scores (D2, D6, D9).

**Integrate**

- I posted three log entries on 11/25 (wiki commit `a611232`).
- The methodology doc was shared with the team. The final direction (Junseo's "이 기사의 시각" view card) did not adopt a numeric stance score.

---

## 4. What Worked Well and What Required Human Verification

### What worked well

- **Evidence-linked tracking.** Every status change in the alpha tracker points to a PR, and tester wording stays verbatim. This made the feedback auditable for the team and the TA.
- **Checks against course rules.** Claude found gaps in the beta plan (crash reporting, problem report, tester count, 7-day period) and in the testing docs (no alpha results, UAT Cycle 2 missing from the Wiki).
- **Holding a correct answer.** On the speaker mapping, Claude gave evidence instead of agreeing with my wrong correction.

### What required human verification or correction

| **Task** | **Issue in AI output** | **How it was detected** | **Correction made** |
| --- | --- | --- | --- |
| T2 | The first alpha notice was written without repo access, from older notes (e.g., login needed to read, mock weather data, no problem report). | Claude marked uncertain items; I had it read the current repo | Six facts corrected before posting |
| T1 | An Iteration 3 metric (77%) was presented as current. | My question | Measurement dates added; "no new measurement in Iteration 5" stated |
| T1 | Too much detail for an 8-minute meeting. | My review | Shortened to feature names and key numbers |
| T1 | Google Sheets did not load through web fetch. | Claude reported it | I uploaded the UAT sheet as .xlsx |
| T1 | The English deck used a guessed spelling for Kim Seungmin (commits show only Korean). | Claude flagged it | Left for me to confirm |
| T3 | Speaker names in transcripts were inferred. | Claude's "확인 필요" list | Checked by me before posting |

### Verification practices I used

- [x] Compared every status change with the merged PR on `main`
- [x] Kept tester feedback verbatim, with the source cell noted
- [x] Labeled each metric with the iteration in which it was measured
- [x] Edited the final deck and posted documents myself
- [ ] Recorded the alpha results in the Wiki Testing Documentation [CONFIRM: done before submission?]

**AI markers.** I wrote no app code in Iteration 5, so there are no in-code markers. The Beta Testing Plan Wiki page (11/29) was posted from my account. 

---

## 5. Reflection on How AI Affected Our Development Process

**Productivity** — As PM, most of my work was reading: the repo, the Wiki, sheets and transcripts. Claude did that reading quickly enough that the tracker could be refreshed after every merge. 

**Quality** — Claude's drafts were only as current as the sources it read. The alpha notice and the deck both needed a fresh look at `main`, and the Iteration 3 number needed a date before it could be shown.

**Team workflow** — The tracker turned 22 tester comments into one shared list with owners and PR links. My handwritten TA notes asked for several outlets per highlight, a threshold for meaningful differences, and LLM-human agreement. Junseo worked on the first two during this iteration. LLM-human agreement is still not measured.

### Lessons and plan for the final iteration

| **What I learned** | **What I will change** |
| --- | --- |
| Drafts from chat memory go stale within days. | Point the model at `main` and the Wiki at the start of every request. |
| Old numbers look current on a slide. | Put the measurement date next to every metric. |
| Status claims need proof. | Mark items done only with a merged PR, never with an open PR or an untested feature. |
| Human evaluation of the analysis is still missing. | Run the 2-person labeling and the LLM-human agreement check before the final report. |
