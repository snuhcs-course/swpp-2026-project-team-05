# 기사 분석 파이프라인: 날짜별 기사 선정부터 DB 반영까지

팀이 이벤트 배치(ps_matrix4 ~ ps_matrix9)를 만들어 공유 DB에 넣을 때 실제로 돌린 순서와 스크립트를 그대로 옮긴 폴더다. 모든 단계는 `python pipeline/run.py <단계>` 하나로 실행하고, 단계마다 결과를 확인한 뒤 다음 단계로 넘어간다.

## 날짜만 넣고 한 번에

```
python pipeline/run.py auto 20261210                 # 분석 결과 파일까지
python pipeline/run.py upload ps_matrix20261210 --yes   # DB에 올리기 (DATABASE_URL 필요)
```

`auto`는 아래 단계를 모두 차례로 돈다. 사람이 하던 판단 네 가지는 모델이 같은 기준으로 대신한다.
- `pick`: 사건과 기준 기사 고르기(`steps/auto_pick.py`). 기준 기사는 코드가 본문 여덟 문장 이상인지 확인한다. `DATABASE_URL`이 있으면 이미 DB에 있는 사건은 고르지 않는다.
- `drop`: 분석이 끝나지 않았거나, `qc` 뒤 비교가 하나도 남지 않았거나, 카드 문장이 실패한 사건을 뺀다.
- `pairs` 검토: `prompts/pair_review.md`.
- 어조 검토: `prompts/tone_review.md`.

배치 이름은 `ps_matrix<날짜>`, 사건 이름은 `p`·`s` + 월일 + 순서 글자(`p1210a`)다. `upload`는 `import` → `patch` → `pairs` → `drop-pairs` → `wording` → `write`다. Codex 같은 에이전트에게 맡길 때의 안내는 `pipeline/AGENTS.md`에 있다.

```
days → pick → analyze → expand → dataset → cards → qc → (drop → dataset) → import → patch
     → pairs → (사람이 읽고 표시) → drop-pairs → wording → (사람이 읽고 표시) → write
```

| 단계 | 하는 일 | 모델 | DB |
| --- | --- | --- | --- |
| `days` | 그날 정치·사회 기사 목록을 받아 여러 언론사가 쓴 사건 묶음을 만든다 | – | – |
| `pick` | 사람이 고른 사건과 기준 기사를 `runs.txt`에 적는다 | – | – |
| `analyze` | 사건마다 다른 언론사 기사 수집(네이버 검색·같은 사건 확인), 쟁점·입장, A–G 하이라이트 | ✔ | – |
| `expand` | 하이라이트마다 독자가 차이를 느끼는 비교를 모두 남기고, 그 비교들끼리 같은 사실인지와 표현마다 어조를 정한다 | ✔ | – |
| `dataset` | 배치를 DB 가져오기 형식으로 만들고 로컬 SQLite에서 가져오기 검사 | – | – |
| `cards` | 기사마다 시각 카드(이 기사가 사건을 어떤 시각으로 다루는지 + 다른 언론사 묶음) | ✔ | – |
| `qc` | 다른 모델 호출이 비교와 카드를 하나씩 읽고 통과/실패를 판정, `--apply`로 실패분 제거 | ✔ | – |
| `drop` | 하이라이트가 없거나 카드가 실패한 사건을 `_failed`로 빼고 `dataset`을 다시 만든다 | – | – |
| `import` | 백업 → 언론사 정렬 → 드라이런 → 가져오기 | – | 쓰기 |
| `patch` | 하이라이트·비교 저장(양방향), 같은 사실끼리 연결, 어조 저장, 시각 카드 저장 | – | 쓰기 |
| `pairs` | 저장된 비교가 모두 같은 내용인지 모델이 판정하고, "다른 사실"로 본 것을 사람이 읽을 목록으로 쓴다 | ✔ | 읽기 |
| `drop-pairs` | 사람이 `"drop": true`로 표시한 비교를 양방향으로 지운다 | – | 쓰기 |
| `wording` | 표현마다 독자가 느끼는 어조를 다시 매기고, 하이라이트마다 기준과 "하고 싶은 말" 묶음을 만든다 | ✔ | 읽기 |
| `write` | 어조와 표현 묶음을 저장하고 API가 내보내는 값을 확인한다 | – | 쓰기 |

## 준비

1. 저장소 루트에서 서버 의존성과 파이프라인 추가 의존성을 설치한다.
   ```
   pip install -r requirements.txt -r pipeline/requirements.txt
   ```
2. 모델: 기본값은 `claude-opus-5-5`이고 Claude Code CLI(`claude -p`)로 호출한다. `claude`가 로그인되어 있어야 한다. 다른 모델은 `FRAMELESS_PIPELINE_MODEL`로 바꾼다(`gemini-*`는 `GEMINI_API_KEY`, `vendor/model`은 OpenRouter `OPENROUTER_API_KEY`).
3. 환경 변수(파일에 적지 않는다):
   - `NAVER_CLIENT_ID`, `NAVER_CLIENT_SECRET`: 비교 기사 검색
   - `DATABASE_URL`: `import`, `patch`에서만. 이 두 단계는 `--yes`가 있어야 실행된다.
4. 작업 폴더 `pipeline/econ_events/`(기사 본문 포함)와 `pipeline/gold2/`는 git에 올리지 않는다.

배치 이름은 `ps_matrix`로 시작해야 한다(`ps_matrix10`, `ps_matrix11` …). 카드·패치 단계가 이 접두어로 배치를 찾는다. 사건 이름은 정치 `p`, 사회 `s`, 경제 `e` + 이전 배치에 이어지는 번호다(`p101`, `s102`).

## 1. 사건 고르기 (`days`, `pick`)

```
python pipeline/run.py days 20261203
```

네이버 정치(264–269)·사회(250–257) 세부 섹션의 그날 기사 목록을 받아, 제목 단어를 공유하는 기사들을 사건 하나로 묶는다. 목록에 세 곳 이상 언론사가 있는 사건만 `S0`, `S1` … 순서로 출력한다. 각 줄 `m0`, `m1` …은 그 사건의 기사다.

고를 때 팀이 지킨 기준:
- 입장이 갈리는 사건(발언 공방, 판결, 단속, 정책 논쟁)을 고른다. 통계 발표·설문·행사 안내는 표현 차이가 약해 하이라이트가 거의 나오지 않는다.
- 언론사 수가 많은 사건을 우선한다(비교 기사 다섯 곳 이상이 필요하다).
- 기준 기사는 본문이 여덟 문장 이상인 스트레이트 기사(사설·칼럼·포토·속보 제외)를 고른다.
- 이미 DB에 있는 사건은 고르지 않는다(가져오기가 기존 클러스터를 덮어쓴다).
- 한 배치는 열 건 안팎이다. 실패한 사건을 대신할 예비 사건을 한두 건 더 고른다.

```
python pipeline/run.py pick 20261203 ps_matrix10 S0.m5=p101 S3.m0=s102
```

`S<사건>.m<기사>=<이름>`마다 `pipeline/econ_events/ps_matrix10/runs.txt`에 `<이름>=<기사 URL>|<POLITICS|SOCIETY>` 한 줄이 추가된다. 경제 사건은 `runs.txt`에 `|ECONOMY`로 직접 적는다.

## 2. 분석 (`analyze`, `expand`)

```
python pipeline/run.py analyze ps_matrix10
python pipeline/run.py expand ps_matrix10
```

- `analyze`는 사건 다섯 개를 동시에 돌린다(사건당 약 100–140초). 사건 폴더마다 다음 파일이 생긴다.
  - `event_matrix.py --lite`: 다른 언론사 기사 수집과 같은 사건 확인, 쟁점·사실 표 → `matrix.json`
  - `issue_positions.py`: 쟁점별 입장과 기사 첫머리 → `issue_positions.json`, `fronts.json`
  - `direct_ag.py --reporter`: 기자가 쓴 표현의 A–G 하이라이트 → `direct_ag.json`
  - 경제 사건이면 `econ_event_lens.py`로 경제 관점도 만든다.
- `<사건>/run.err`, `pos.err`, `ag.err`가 비어 있지 않으면 그 단계가 실패한 것이다. `runs.txt`에 그 사건만 남겨 `analyze`를 다시 돌린다.
- `expand`는 하이라이트마다 다른 언론사 문장 후보를 KR-SBERT(`snunlp/KR-SBERT-V40K-klueNLI-augSTS`)로 찾는다. 이어 사건당 한 번의 모델 호출이 같은 사실인지, 독자가 차이를 느끼는지, 낱말 수준 차이(동의어·관용구·조사·정도 부사 하나·숫자 표기)에 그치는지를 고른다. 느껴지는 짝은 개수 제한 없이 모두 남긴다(직접 짝지은 기사가 맨 앞).
  - 이어서 닫힌 선택지 호출 두 가지를 한다(`server/analysis/staged/wording.py`).
    - 같은 사실: 한 하이라이트에 남은 비교 기사 둘씩 짝지어 같은 사실을 전하는지(`same`) 다른 내용인지(`other`) 고른다(`prompts/same_fact.md`). `same`인 짝은 DB에서 서로 연결되어, 같은 하이라이트로 묶인 언론사 어느 기사에서 열어도 나머지가 모두 뜬다.
    - 어조: 하이라이트와 비교 표현마다 기대·긍정(POS) / 사실 전달(FACT) / 우려·비판(NEG)을 고른다(`prompts/tone.md`).
  - 결과 → `expand_compare2.json`. 이미 판정된 사건 폴더는 기사를 다시 받지 않고 판정을 그대로 쓴다. 처음부터 다시 하려면 `steps/expand_compare2.py`에 `--fresh`를 준다.

## 3. 가져오기 파일과 카드 (`dataset`, `cards`, `qc`)

```
python pipeline/run.py dataset ps_matrix10
python pipeline/run.py cards ps_matrix10
python pipeline/run.py qc ps_matrix10
python pipeline/run.py qc ps_matrix10 --apply
```

- `dataset`은 사건마다 클러스터 키(`pairs-` + 기준 기사 URL 해시)를 정해 `events.json`을 쓰고, `pipeline/econ_events/event_issue_dataset_ps_matrix10.json`을 만든다. 마지막 줄 `import check: …`가 나오면 로컬 SQLite 가져오기가 통과한 것이다. 사건별 줄에서 `(new)`가 아니면 이미 DB에 있는 클러스터다.
  - 이전에 만든 가져오기 파일을 다른 폴더에 두었다면 `FRAMELESS_DATASET_DIRS`에 그 폴더들을 넣는다. 이미 저장된 기사가 원래 클러스터 키를 유지한다.
- `cards`는 이 배치만 들어 있는 임시 폴더(`econ_events/_cards/<배치>`)에서 돈다. 묶음 호출이 이전 사건의 카드를 다시 붙이지 않게 하기 위해서다. 순서: `angle_view` → `angle_kind` → `angle_tone` → `angle_stance` → `angle_owner` → `angle_fix_feed` → `angle_owner` → `view_groups` → `view_card_all`.
- `qc`는 비교 하나하나와 카드 문장을 다른 모델 호출로 읽고 판정한다(다른 내용 / 느껴지는 차이 없음 / 표시한 말에 차이가 없음). 이전 `qc`가 이미 판정한 비교와 카드는 다시 묻지 않는다. 먼저 `--apply` 없이 요약을 본다.
  - 다음 사건은 `drop`으로 뺀다. 그 뒤 `dataset`부터 다시 돌리고, 빈 자리는 예비 사건으로 채운다.
    - 하이라이트가 하나도 남지 않는 사건
    - 카드 문장이 실패한 사건
  ```
  python pipeline/run.py drop ps_matrix10 s102
  ```
  - 통과하면 `--apply`로 실패한 비교와 카드 문장을 지운다. 지우기 전 목록은 `shown_before_qc`에 남는다.

## 4. DB 반영 (`import`, `patch`)

```
python pipeline/run.py import ps_matrix10 --yes
python pipeline/run.py patch ps_matrix10 --yes
```

- `import`: 배치에 이미 있던 클러스터를 백업하고(`event_issue_db/backup_before_ps_matrix10.json`), 기존 언론사 값으로 정렬한 뒤, 드라이런을 거쳐 한 트랜잭션으로 가져온다. 기존 클러스터는 덮어쓴다(`--replace-news`는 쓰지 않는다).
- `patch`:
  - `expand_db_patch.py`가 순서대로 한다.
    - 가져온 A–G를 `expand`와 `qc` 결과로 바꾼다(느껴지는 비교 모두).
    - 모든 비교를 양방향으로 만든다(`mirror_links.py`).
    - 같은 사실로 판정된 비교 기사끼리 양방향으로 연결한다. 설명은 코드가 쓴다: "같은 사실을 JTBC는 '국내에서 인기를 끌면서'로(기대·긍정), 뉴시스는 '국내 판매 증가가'로(사실 전달) 전합니다."
    - 표현마다 어조를 `frame_context["wording_tone"]`에 저장한다. 연결 행 id와 이전 어조는 `backup_before_expand_<배치>_links_journal.json`에 남는다(`server/comparison_links.py`, `specs/testing/comparison-links.spec.md`).
  - `view_card_db_patch.py`: 기사마다 카드를 `frame_context["view_card"]`에 저장한다.
  - 둘 다 백업 파일을 `event_issue_db/`에 쓴다.
  - 읽기는 종류마다 한 번, 쓰기는 묶음(`bulk_create`)이라 원격 DB에서도 배치 전체가 몇 분 안에 끝난다. 각 단계는 한 트랜잭션이라 중간에 멈추면 그 단계는 통째로 되돌려진다.

반영 뒤 운영 API(`/api/v1/articles/<id>/analysis`)에서 새 기사 하나를 열어 하이라이트, 비교, 카드, 어조가 오는지 본다.

## 5. 독자가 보는 비교 다듬기 (`pairs`, `drop-pairs`, `wording`, `write`)

2026-12-06에 DB의 모든 기사에 한 작업을 그대로 단계로 옮긴 것이다. `patch` 뒤에 돌린다. 배치 이름 대신 `all`을 주면 DB의 모든 기사를 대상으로 한다. 작업 파일은 `econ_events/<배치>/_reader/`(또는 `econ_events/_reader_all/`)에 남고, 모델 단계는 이미 받은 답을 다시 묻지 않는다. 실패한 묶음은 다음 실행에서 다시 묻는다.

```
python pipeline/run.py pairs ps_matrix10
python pipeline/run.py drop-pairs ps_matrix10 --yes
python pipeline/run.py wording ps_matrix10
python pipeline/run.py write ps_matrix10 --yes
```

1. `pairs`
   - API가 내보내는 그대로 비교 한 줄씩을 `items.json`에 쓴다.
   - 모델이 비교마다 네 가지를 고른다(`prompts/pair_check.md`): 같은 사실인지, 말한 주체가 같은지, 차이가 느껴지는지, 표시 구절이 차이를 담는지.
   - "다른 사실"로 본 비교만 `pair_review.json`에 모인다.
   - 이어서 모델이 사람 대신 하나씩 다시 읽고(`prompts/pair_review.md`), B가 정말 다른 내용일 때만 `"drop": true`로 둔다.
   - 사람이 직접 보려면 `drop-pairs` 전에 이 값을 고친다.
   - 이 판정은 엄격하다. 12월 6일 피드 판정에서는 "다른 사실" 59건 중 정말 다른 내용은 9건이었고, 같은 쟁점의 다른 측면이 15건, 판정이 지나친 것이 35건이었다.
2. `drop-pairs`
   - 표시한 비교를 양방향으로 지우고, 비교가 하나도 남지 않은 하이라이트도 지운다.
   - 백업은 `_reader/pairs_backup.json`이다. 되돌릴 때는 `python manage.py loaddata <그 파일>`.
3. `wording`: 비교를 다시 읽은 뒤 세 번의 모델 단계를 돈다.
   - `tones`: 한 하이라이트의 표현들을 한꺼번에 보고 기대·긍정 / 사실 전달 / 우려·비판을 고른다(`prompts/tone_reader.md`).
     - 기자 자신의 말이 평가할 때만 우려·비판이나 기대·긍정이다. 딱지, 비꼼, 책임 지우기, 위기를 키우는 틀(좌초 위기, 쇼크)이 여기에 든다.
     - 나쁜 소식을 그대로 전하거나 남의 비판을 전한 것은 사실 전달이다.
     - 저장된 어조와 달라진 것만 `tone_review.json`에 모인다.
     - `tone-review`: 모델이 사람 대신 바뀐 것마다 최종 어조를 고른다(`prompts/tone_review.md`). 저장된 어조로 돌아가면 `"keep": true`가 된다(12월 6일에 사람이 되돌린 건 169건 중 7건이다).
     - 사람이 직접 보려면 `write` 전에 이 값을 고친다.
   - `versions`: 같은 방식으로 쓴 표현을 한 버전으로 묶고, 가장 담담한 버전을 기준으로 고른다(`prompts/wording_versions.md`).
     - 기준이 아닌 버전마다 차이 종류(단어 선택 / 확실성 / 덧붙인 정보·해석, Recasens et al. 2013, BASIL)를 단다.
   - `messages`: 기사 하나에 한 번 호출한다. 기준이 아닌 버전들을 "그래서 무엇을 말하려는가"로 묶는다(`prompts/wording_message.md`).
     - 묶음마다 한 줄 제목과 태도(비판·우려 / 옹호·기대 / 중립, SemEval-2016 Task 6)를 단다. 태도의 대상은 기준 표현의 주인공이다.
     - 표현이 모두 같은 하이라이트에는 묶음을 만들지 않는다.
4. `write`
   - `tone_review.json`에서 `keep`이 아닌 어조를 `frame_context["wording_tone"]`에 쓴다.
   - 표현 묶음을 `frame_context["wording_groups"]`에 쓴다(`server/wording_groups.py`). 모든 표현이 정확히 한 번 들어가지 않은 하이라이트는 빠진다.
   - 쓰기 전 값은 `_reader/write_backup.json`에 남는다. 쓴 뒤 API가 내보내는 묶음을 다시 세어 빠진 기사가 없는지 출력한다.
   - 되돌릴 때는 `python pipeline/steps/reader_polish.py restore <작업 폴더> --yes`.

## 되돌리기

| 되돌릴 것 | 명령 (`DATABASE_URL` 설정 후) |
| --- | --- |
| import | `python pipeline/steps/db_news_v6.py restore pipeline/econ_events/event_issue_db/backup_before_<배치>.json` |
| patch: 하이라이트·연결·어조 | `EXPAND_BATCH=<배치> python pipeline/steps/expand_db_patch.py restore pipeline/econ_events/event_issue_db/backup_before_expand_<배치>.json --yes` (양방향 추가분은 이어서 `python pipeline/steps/mirror_links.py undo pipeline/econ_events/event_issue_db/backup_before_expand_<배치>_mirror_journal.json --yes`) |
| patch: 카드 | `EXPAND_BATCH=<배치> python pipeline/steps/view_card_db_patch.py restore pipeline/econ_events/event_issue_db/backup_before_view_card_<배치>.json --yes` |
| write | `python pipeline/steps/reader_polish.py restore pipeline/econ_events/<배치>/_reader --yes` |
| drop-pairs | `python manage.py loaddata pipeline/econ_events/<배치>/_reader/pairs_backup.json` |

되돌릴 때는 반영한 순서의 역순(write → drop-pairs → patch → import)으로 한다.

## 폴더

```
pipeline/
  run.py              단계 실행기
  steps/              단계 스크립트 (event_matrix, direct_ag, expand_compare2, qc_check, angle_*, db_news_v6, *_db_patch,
                      reader_polish …)
  prompts/            reader_polish의 모델 지시문 (pair_check, tone_reader, wording_versions, wording_message)
  llm_client.py       모델 호출 하나로 (claude CLI / Gemini / OpenRouter), 호출 기록은 작업 폴더에
  gold3_days.py       날짜별 기사 목록 → 사건 묶음
  econ_lens.py, econ_pipeline.py, article/   경제 사건의 경제 관점
  keys.py             필요한 환경 변수가 없으면 알려 준다 (값은 출력하지 않는다)
  econ_events/        작업 폴더 (git 제외): 배치, 가져오기 파일, event_issue_db/ 백업·저널·모델 기록
```
