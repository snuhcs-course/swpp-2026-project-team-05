# **AI Collaboration Report — Iteration 5 (Junseo Heo)**

|  |  |
| ----- | ----- |
| **Team** | Team 5 — *FrameLESS* |
| **Iteration** | Iteration 5 — Multi-outlet Comparisons, View Card, Telemetry and Alpha Feedback |
| **Period** | 2026.11.21 – 2026.12.04 |
| **Iteration goals** | 1. Show several outlets per highlight, and only differences a reader notices (TA feedback)<br>2. Add the "이 기사의 시각" card for politics, society and economy<br>3. Add telemetry and a release build for the alpha and beta tests, then fix the analysis issues found in the alpha test |
| **Authors** | Junseo Heo |

---

## **1\. Summary of AI Usage**

I used Claude Code (Claude Opus 5.5) for design, code, experiments, DB patches and pull requests. Claude Opus 5.5 was also called inside the offline analysis scripts, always with a JSON schema of fixed options. It was used for:
* same-content and difference judgments;
* view cards;
* quality checks.

I decided what to show in the app, read the results before every DB change, and approved each deletion step.

Human evaluation this iteration was the team's alpha test on 11/30: 4 testers, 20/20 scenarios completed, SUS 74.4. It was run without AI. No human labels were collected for comparison pairs. All accuracy figures below are against Opus judgments, or between two Opus calls.

### **AI tools used**

| Tool | Model / version | Used by | Main purpose |
| ----- | ----- | ----- | ----- |
| Claude Code | Claude Opus 5.5 | Junseo Heo | Design, code, experiments, DB patches, PRs |
| Offline analysis scripts | Claude Opus 5.5 | `eval/opus2_tools` | Closed-option judgments, view cards, quality checks |
| sentence-transformers (CPU) | `snunlp/KR-SBERT-V40K-klueNLI-augSTS`, `BAAI/bge-m3`, `BAAI/bge-reranker-v2-m3` | Junseo Heo | Candidate search and matching experiments |

---

## **2\. Major Tasks Where AI Contributed**

| \# | Task | Related deliverable | AI role | Contribution level | Human owner |
| ----- | ----- | ----- | ----- | ----- | ----- |
| T1 | Economic lens: position toward the event (FAVOR / AGAINST / CONCERN / OPTIMISM / NEUTRAL) and a one-line summary | [#113](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/113); 111 economy articles in the DB | Drafted, Generated code, Generated annotations | High | Junseo Heo |
| T2 | Telemetry (Analytics, Crashlytics, Performance), release signing, launcher icon, problem report | [#114](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/114), [#121](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/121), [#122](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/122); ONE Store 1.0.0 | Generated code, Guided console setup | High | Junseo Heo |
| T3 | New events analysed and imported, including 20 on 11/25 and 10 on 11/30 | Shared DB (feed 59 → 79 events on 11/25) | Collected, Generated annotations, Checked | High | Junseo Heo |
| T4 | Several outlets per highlight, kept only when the difference is noticed | `expand_compare2.py`, `expand_db_patch.py`; shared DB (81 events) | Generated code, Experiments, Judged | High | Junseo Heo |
| T5 | "이 기사의 시각" card: the article's focus and the other outlets grouped by side | [#129](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/129), [#132](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/132), [#133](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/133), [#151](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/151); 62 + 16 feed articles | Drafted, Generated code, Generated annotations | High | Junseo Heo |
| T6 | Data integrity and cleanup: cross-cluster links, two-way links, a category and reason per pair, removal of low-level pairs | [#138](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/138), [#149](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/149); shared DB | Generated code, Judged | High | Junseo Heo |

---

## **3\. Representative Prompts and Outputs**

Prompts are verbatim. Article text is left out, except for short phrases that the app itself shows.

### **Example 1 — Several outlets per highlight (T4)**

**Define**

The TA said one compared article per highlight is too few, and that how different two phrases are matters more than the A–G code. I counted the feed: 257 of 267 highlights (96%) had exactly one comparison, although each event had about ten outlets. Claude Code traced this to three causes in our pipeline:
* `direct_ag.py` pairs articles two at a time, and each pair becomes one highlight;
* the prompt forced every article into at least two pairs;
* nothing measured how large a difference was.

Acceptance criteria:
* a highlight lists every outlet that wrote the same content differently (up to three shown);
* a pair is shown only if the difference changes how the event comes across.

**Context provided** — `matrix.json` of each event (ten articles, facts and issues with each outlet's sentence), the existing pairs, and the TA feedback.

**Prompts**

```
지금 만약 10개를 비교했으면 그래도 같은 문장을 작성하고 다르게 표현한 기사가 몇개는 있을 텐데 그게 지금 한개씩만 떠서 문제인것 같아. 이게 여러개가 뜰만한 것들도 안뜬 것을 해결하고 그리고 또한 지금 비교쌍이 적절하지 않은 것들은 같이 걸러낼 수 있나?
```

```
그리고 이게 다른것도 다른건데 사용자가 이 다른 것을 보고 기사의 시각이 다르다, 전하는게 다르다가 느껴지는 것을 표시로 해줬으면 해. 아장아장 걸었다. 걸었다. 이건 아무리봐도 느낌에서 받는 차이가 없지만 
실언을 했다. 전했다. 이건 느껴지니깐 이런것들은 하고 하는식으로 했으면 좋겠어
```

**Output (excerpt)** — The pipeline after this change:

```
direct_ag.py       Opus, 1 call per event          -> pairs (phrase in A ↔ phrase in B)
expand_compare2.py candidates per highlight, KR-SBERT cosine
                     fact highlight: each outlet's sentence on that fact, cos >= 0.5
                     issue highlight: best sentence of each other article (title + body), cos >= 0.6
                     at most 6 extra candidates per highlight
                   Opus, 1 call per event, every field an enum:
                     same  {same fact/issue, related but other content, unrelated}
                     felt  {felt, not felt}   (Recasens et al., ACL 2013: framing / epistemological bias)
                     kind  {evaluative, certainty/reporting, act strength, naming, degree, focus}
                     b_phrase (must be a substring of the candidate sentence)
                   keep = same ∧ felt ∧ b_phrase found; show <= 3, the original pair first, no repeated wording
                   output cached by prompt hash; 6 events in parallel
expand_db_patch.py re-find every offset in the stored text (unique match), replace in one transaction,
                   backup JSON, restore
```

```
82 events, 674 articles                  before   after
highlights per article                    3.38    2.49
comparisons per highlight                 1.00    1.72
noticed comparisons per article            -      4.3
articles with no highlight                 -      58 (8.6%)
```

**Verify**

I first wanted a number that does not depend on an LLM, and asked:

```
이 diff라는게 주관적인것 같은데 사건에 대한 입장차이를 embedding해서 수치적으로 다르다를 정량화할 수 있나
```

I tested KR-SBERT and bge-m3 on three events. Same quotes and same facts scored 0.92–0.99. Short or context-dependent sentences scored low, for example 0.26 for «위헌 논란도 넘어야 할 산이다» against its own issue. Of 328 pairs Opus had matched, 37% were below cosine 0.6.

I then asked for numbers that show whether the analysis can be trusted. Claude Code gave the reranker's recall at 90% precision, and I questioned it:

```
아니 이거를 숫자로 보일 수 가 있냐고 이거를 quantative한 양으로 정의해서 계산해서 하고 싶다고. 지금은 59퍼센트밖에 안되잖아
```

That number measured how much an embedding method recovers, not whether shown pairs are right. What we measured in the end (all against Opus labels, no extra LLM calls):

| Check | Method | Result |
| ----- | ----- | ----- |
| Finding same-content sentences, 2,566 pairs | ROC AUC | cosine 0.67, char-bigram idf 0.73, bge-reranker 0.80 |
| Same, at 90% precision | share of Opus-matched pairs recovered | cosine 37%, reranker 59% |
| Order invariance | judge (a, b) and (b, a) separately | same answer 154 / 160 (96%) |
| Agreement with an independent signal | felt rate by the two outlets' issue positions (415 pairs) | different positions 78%, same 54%, one side fact-only 45% |
| Shown pairs vs random pairs in the same event (permutation baseline) | AUC; share with ≥ 2 event-specific nouns | 0.82; 30.2% vs 5.2% |
| Rule baseline (v6 lexicon: report verbs, evaluative and degree words) | precision / recall on "felt" | 62% / 45% |

* The rule baseline is too weak to replace the Opus judgment.
* The embedding and reranker are good enough for candidate search, but they miss pairs that need context (for example «카드빚 5조» / «판매 신용 잔액 5조원 늘어»).
* Accuracy of the shown pairs needs human labels. A 150-pair sheet was proposed and not done.

**Integrate**
* Kept: Embedding candidates plus one Opus call per event.
* Modified: I kept borderline strength pairs (경고했다/예고했다, 직격/반박, 금지/제한) as felt, to keep the counts up. This was reversed in Example 3.
* Discarded:
  * Embeddings or the reranker as the judge.
  * A bundle alignment with Best–Worst Scaling (Kiritchenko & Mohammad, ACL 2017): it was started on three events and stopped.
* Result: 81 events in the shared DB: highlights 2,172 → 1,601, comparisons 2,187 → 2,770. Pairs whose offsets could not be found again were dropped (8 highlights, 10 comparisons). Backup, apply and restore were rehearsed on SQLite first, and the restored API output was identical.

### **Example 2 — The view card (T5, T1)**

**Define** — On top of each article, show how it reads the event compared with the other outlets of the same event. The app does not decide which outlet is right.

**Context provided** — The issue table per event (issues, each outlet's position, quoted or reporter's own), and the 63 politics and society feed articles.

**Prompts** — The first version gave each article a label of 우호적 / 중립 / 비판적 toward a target. After reading it I asked for a different summary:

```
새만금공항, 2심도 제동 (국민일보)
제목·첫 문단에 실린 말: 재판부 «조류충돌 위험 등 검토 부실»
다른 언론사: 재판부 4 · 정의당 1 · 인용 없음 3
이것보다는 그래서 뭘말하고 싶은거고 이기사가 뭘집중하는지로 하고 싶은데

그래서 금리를 내린것을 집값 상승으로 보는 기사가 있거나 아니면 소비 활성화로 보는것이있는것처럼 이런식으로 정리가 되면 좋겟는데
```

```
~에 대해 초점을 이렇게 두어서 옹호를 앞세웠어요.
다른 언론사: 비판을 앞세움2 사실전달3 
이런형식처럼 가능한가?
```

**Output (excerpt)** — Every version was checked by code (is the quoted text in the article) and by a second Opus call that did not see the first answer:

| Version | Check | Result |
| ----- | ----- | ----- |
| Label from the issue table | vs Opus reading the body | 35 / 49 agree (71%) |
| Label from reading the body | second blind call | 38 / 50 agree (76%) |
| Who is quoted in the headline and lead | quote found verbatim | 33 / 33 |
| "Reporter's evaluation" phrase | found in the article | 0 / 11 (all paraphrases by the model) |
| Focus (Entman, 1993: which aspect is made salient) | second call; evidence verbatim | 486 / 522 (93.1%); 522 / 522 |

The focus version builds the card in these steps:
* `angle_view.py` reads the ten headlines and leads of an event and names 2–4 focuses.
* It assigns each article to one focus, with an evidence sentence.
* `angle_stance.py` keeps a 옹호 / 비판 side only when two calls agree.
* `angle_owner.py` records whose view it is (the reporter, or a quoted party such as 국민의힘).
* `view_groups.py` groups the other outlets by side relative to the open article, in code.
* The result is stored in `Article.frame_context["view_card"]`, and `server/view_card.py` adds it to the analysis API.

**Verify**
* The three-way label gave straight news a position. I found 한겨레 «드론작전사 해체…국방드론본부 창설» labelled favourable while it only reports the decision.
* The "reporter's evaluation" field looked like quotes but was not article text, so it would have put words in an outlet's mouth.
* The 93.1% is not fully independent. The second call received the focus list that the first call made.
* Before the 11/30 import, an Opus check rejected 4 of 10 new cards:
  * a view filed as a detail;
  * a quoted word taken from another article;
  * "우려" on a fact-only article.

  Those events were replaced.

**Integrate**
* Kept: The focus sentence and the other outlets by side ([#129](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/129)).
* Modified:
  * A teammate suggested side groups with outlet logos that open the article ([#132](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/132), [#133](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/133)).
  * 53 official logos were added (Naver press page or site icon, sources in `sources.json`).
* Discarded: The three-way label and the "reporter's evaluation" field.
* Economy (T1):
  * On 11/23 I found an editorial urging the 재건축 levy labelled 우려. The economic lens then got a position based on SemEval-2016 Task 6 (favour / against / none toward a target), with 우려 / 기대 for developments, and a one-line summary ([#113](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/113)). The 111 articles came out as 중립 55, 우려 35, 기대 12, 찬성 9.
  * In the alpha test, a tester asked why the economy page compares outlets at the bottom and politics at the top. So the 16 economy feed events went through the same card pipeline: with `CARD_CATEGORIES=ECONOMY`, a favourable view of a development reads 기대를 instead of 옹호를. The card replaced the lens and the bottom table was removed ([#151](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/151)).
* Result:
  * Cards are on 62 of 63 politics/society and 16 of 16 economy feed articles. Of the economy cards, 7 have a focus sentence and 9 read "사실 전달 위주". One has a doubled particle, and one has a group labelled only "다른 초점".
  * In the alpha test, one tester named this card the most useful part of the app.

### **Example 3 — Removing low-level pairs after the alpha test (T6)**

**Define** — Two testers said synonyms (저항해 / 맞서) and stock phrases («여권의 사법부 압박이 거세지면서») were being compared, and that this lowered their trust in the highlights. Remove these pairs from the DB and stop generating them.

**Context provided** — The alpha feedback summary, the shown pairs in the DB, and `expand_compare2.py`.

**Prompts**

```
지금 우리가 하고 있는거 너무 low level은 반영하지 않고 있는건가?너무 유사하다는 피드백이 C:\Users\LG\Desktop\소개원실 팀플\FrameLESS Alpha Testing 피드백 정리 (Team 5).md 여기 있어서 그래
```

```
db는 건드리지말고 이렇게 했을 때의 예시들이 괜찮은지 봐보자
```

```
«증가 ↔ 급증», «요청 ↔ 촉구»는 지울 쪽 이런것도 지우는게 나을려나?
```

```
그럼 분류해봐. 무조건 지울 것들만 지워보자
```

**Output (excerpt)** — `strict_filter.py` (read-only, Opus, 40 pairs per call, 5 threads) labelled the 1,799 shown pairs:
* A pair is kept if the difference changes the reader's judgment of the actor or event (naming, evaluation, reporting verb, a different kind of act, focus).
* Paraphrase follows the MRPC definition.

```
keep 983 | low level 692 | different content 67 | marker on the wrong words 55
low level: synonym 236, degree adverb 194, detail 122, stock phrase 107, number format 33
```

Synonym and degree-adverb pairs were split again (`refine_lowlevel.py`). The 249 left on the border were judged twice by `strength_split.py`, in shuffled order; a pair was removed only when both passes said "same act". Each stage removed both directions of a pair and any highlight left with no comparison:

| Stage | Removed | Highlights | Comparisons | Feed articles with highlights |
| ----- | ----- | ----- | ----- | ----- |
| Before | — | 2,108 | 3,388 | 80 |
| Detail, stock phrase, number format, different content | 329 pairs | 1,753 | 2,774 | 74 |
| One added adverb, same outlook, particle, same meaning | 150 pairs | 1,601 | 2,493 | 71 |
| Same act told stronger (both passes agree) | 175 of 249 | 1,402 | 2,163 | 69 |

For the 55 misplaced markers, `respan_apply.py` worked in two steps:
* Plan: Opus proposes new words, a second Opus call checks them, and code checks that they do not overlap another highlight.
* Apply: each move is one of three kinds:
  * moving the marker in place, when the finding has no other comparison;
  * cloning the finding;
  * reusing a finding that already sits on those words.

**Verify**
* I read examples of every category before each deletion, and approved the stages one by one.
* In the second pass, 54 pairs were "judgment changes" both times and 20 were split, and all of these stayed.
* The first respan apply failed on the unique constraint (article, scope, marker_start, marker_end). Two pairs were moving onto the same new words in one run. The transaction rolled back, and the reuse case was added before rerunning.
* Result of the respan:
  * 24 moved;
  * 17 rejected by the check and deleted, including the testers' «운영위원회 논의를 거쳐» ↔ «압박이 거세지면서»;
  * 14 skipped for overlap, which are still in the DB.
* Generation now applies the same bar. `expand_compare2.py` has a `low` enum (synonym, stock phrase, particle, one adverb, same act stronger, number format, same outlook, detail, quote vs reporter, difference outside the marker), and a pair is kept only when it is "none". The `direct_ag.py` prompt lists what not to pick.
* On a copy of one event, the new generation kept 29 of 30 pairs. It also dropped «직격했다 ↔ 라고 물었다», which should stay.

**Integrate**
* Kept: The staged removal, the respan, and the generation bar.
* Modified: The borderline rule of Example 1 is reversed.
* Discarded: 654 pairs, plus the 17 rejected moves.
* Before this, two other changes had already been made. Both used backups and journals.
  * Two Opus checks of all shown pairs had removed 419 and then 166 pairs (different content, quote vs reporter, marker misses the difference).
  * [#149](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/149) had added a category and one-line reason per pair (3,326 rows).
  * #149 also lifted the API's three-publisher cap.
  * `mirror_links.py` had made every link two-way, after a tester found an article whose highlight had no explanation.
  * `group_links.py` had linked outlets inside one highlight's group (307 comparisons after an Opus check). The share of highlights with one comparison went from 66% to 58%.

### **Example 4 — Telemetry and release for the alpha test (T2)**

**Define** — The course requires crash and ANR reporting, feature usage, response time, and metrics specific to our app before the alpha. Nothing may identify the reader or what they read.

**Context provided**
* Tutorial 09 and the course starter repository `SWPP-2026-Telemetry-Practice`.
* The alpha and beta checklist.
* The Android code (`NewsViewModel`, `NewsReaderScreen`).

**Prompts**

```
C:\Users\LG\Desktop\소개원실 팀플\Tutorial 09 (Misc).pdf 이 파일을 읽고 우리의 이 앱에도 telemetry를 적용할 수 있어?
```

```
firebase와 연결해서 쓰자. 새브런치에서 만들자
```

```
그러면 어떤거 추가할거야? 이 6개 전부 반영한다는거지? 진행해줘
```

**Output (excerpt)**

```
Gradle      google-services, Crashlytics and Perf plugins applied only if app/google-services.json exists
            (git-ignored) -> CI and teammates build with Telemetry.None
Stability   Crashlytics: crashes, ANRs, keys screen/where; non-fatal only for failures other than NETWORK_ERROR
Speed       Perf: app start, every API request, custom trace analysis_display (result = cache | network | error)
Events      19 events, e.g. article_open(source), analysis_view(findings, with_comparison, publisher, ms),
            comparison_open(pages), comparison_page, original_open(from), search_result(bucket), offline_mode
Privacy     parameters are codes, counts, buckets, durations, flags or a publisher code; no user id is set
Metrics     task completion and time on task per user story; comparison engagement = comparison_open / article_open
```

Release signing reads a properties file outside the repository. The problem report (MY → 문제 신고) opens a mail draft with the app version, build type, device and Android version, and adds nothing about the account or the articles read ([#122](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/122)).

**Verify**
* Firebase Performance plugin 2.0.1 failed on AGP 9.3.3 (removed Transform API), so we moved to 2.0.2.
* A debug-only test crash under MY reached Crashlytics. Performance data appeared later than Analytics.
* The merge of #114 conflicted with Seungmin Kim's reader changes in `NewsReaderScreen.kt` and `NewsViewModel.kt`. His behaviour was kept, and only the telemetry calls were added.
* I also asked Claude Code to check the beta test plan written by a teammate against the app. It found:
  * a task that needs sign-in, while the plan said sign-in is not needed;
  * a test crash step that only works in debug builds;
  * the need to freeze the server data during the beta.

**Integrate**
* Kept: All of the above ([#114](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/114), [#121](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/121)); spec `specs/features/telemetry.md`.
* Modified: Firebase versions copied from the course starter repository (BOM 34.10.0).
* Result: FrameLESS 1.0.0 was approved on ONE Store. The crash/ANR reporting (#121) and the problem report (#122) were merged after that build.

---

## **4\. What Worked Well and What Required Human Verification**

### **What worked well**

* Every model output that refers to article text is checked by code: highlight offsets, the compared words, card evidence and quoted speakers. A pair or card that fails is dropped before import.
* The model answers fixed-option questions in a JSON schema. Thresholds, selection and wording are in code, so a rerun with the same input gives the same output (prompt-hash cache).
* Every DB change ran in one transaction, with a backup file or an insert journal and a restore or undo command. The large patch was rehearsed on SQLite first.
* Judgments that decide a deletion were run twice, and only agreement led to deletion.

### **What required human verification or correction**

| Task | Issue in AI output | How it was detected | Correction made |
| ----- | ----- | ----- | ----- |
| T4 | 96% of highlights had one comparison | TA feedback, then a count | Candidates from every outlet (Example 1) |
| T4 | Recall and AUC figures were offered as proof of quality | I asked why it was 59% | Reported only as method comparisons. Shown-pair accuracy needs human labels (not collected) |
| T4, T6 | Borderline strength pairs kept to keep counts up | Alpha testers | 175 removed after two passes |
| T5 | Three-way labels gave straight news a position | My reading (한겨레 드론작전사) | Replaced by focus |
| T5 | "Reporter's evaluation" phrases were not in the articles | Code check, 0 / 11 | Field removed |
| T3, T5 | 4 of 10 new cards failed (wrong category, word from another article, 우려 on a fact-only article) | Opus check before import | Events replaced |
| T1 | An editorial urging the levy labelled 우려 | My reading | Position toward the event |
| T6 | Highlights with no 다른 보도: an import moved shared articles into another cluster, and the API dropped cross-cluster comparisons | I saw it in the app | Same-cluster rule removed from `_valid_comparison` and `FindingComparison.clean` ([#138](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/138)); links re-added both ways |
| T6 | One-way links: no explanation on one side | A tester | `mirror_links.py`, now run after every DB patch |
| T6 | Two moves onto the same words broke a unique constraint | Transaction error | Reuse case added |
| T6 | New generation drops «직격했다 ↔ 라고 물었다» | My reading of a test | Not fixed |
| T6 | 14 markers could not move without overlap | Code check | Not fixed, still in the DB |

### **Verification practices we used**

* [ ] Code review by another team member before merge (my PRs were merged after CI without a teammate's review)
* [x] Ran / built the code and tested on real articles (APK for each merged change; SQLite rehearsal of the DB patch and restore; production API counts after each DB change)
* [x] Wrote or ran tests for AI-generated code (CI on every PR; server tests for the economic position; web tests for the view card on economy articles; ViewModel tests for telemetry events)
* [x] Checked output against the requirements / design spec (`specs/features/economic-lens.md`, `specs/features/telemetry.md`)
* [x] Cross-checked facts with official documentation (Firebase Crashlytics and Performance setup; the papers named above)
* [x] Other: team alpha test with four testers, run without AI

---

## **5\. Reflection on How AI Affected Our Development Process**

**Productivity** — With one Opus call per event and six events in parallel, rerunning all 82 events took about an hour. A new card rule could be tried on the whole feed the same day. Some time went into things I had not asked for, such as HTML result pages and long test runs. I asked for results as text in the session and for tests of only the changed parts.

**Quality**
* What I can show: every phrase, marker and quote in the app is found in the stored article, and repeated judgments mostly agree (96% order invariance, 93.1% on focus).
* What I cannot show yet: the accuracy of the pairs readers see, because there are no human labels.
* The alpha test showed the gap. Comparisons per highlight had gone up, but testers still found many differences meaningless. After the cleanup, feed articles with highlights went from 80 to 69.

**Team workflow**
* Seungmin Kim's repair script for one-way links ([#142](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/142)) needed a per-pair explanation, so #149 added one to every pair.
* The grouped card with logos came from a teammate's suggestion.
* The alpha feedback summary assigned the low-level issue to my prompts, which started Example 3.
* I changed the shared DB directly, with backups, and merged my PRs without a teammate's review. This changed what the team and the testers saw.

**Learning** — I measured success by counts (comparisons per highlight, highlights per article), and these were easy to raise. Whether a reader notices a difference was what mattered, and only the testers' feedback showed that the counts had gone the wrong way. I also learned that code checks on quotes catch a kind of error that a second model call does not: the second call accepted the paraphrased "reporter's evaluation", and the substring check did not.

**Lessons and plan for next iteration**

| What we learned | What we will change next iteration |
| ----- | ----- |
| Counts went up while the testers' judgment of quality went down | Label 150 shown and dropped pairs by two people; report accuracy and κ |
| One Opus pass is unstable on borderline pairs | Two passes or a human check before keeping or deleting borderline categories |
| A model asked for a stance makes one up for straight news | Show what an article focuses on; show a stance only when the article takes one |
| DB changes affected the testers' data | Freeze server data during the beta, and agree on DB changes with the DB owner |
| The analysis scripts are outside the repository | Move `expand_compare2`, the card scripts and the cleanup tools into the repository with tests |
