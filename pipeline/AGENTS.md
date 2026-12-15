# 기사 분석을 돌리는 에이전트를 위한 안내 (Codex, Claude Code 등)

사용자가 날짜를 주며 기사 분석을 요청하면 아래 순서대로 한다. 분석 방법은 코드와 `pipeline/prompts/`에 고정되어 있다.
에이전트가 기준을 새로 만들거나 지시문을 고치지 않는다.

## 1. 준비 확인 (값은 절대 출력하지 않는다)

1. 저장소 루트에서 의존성 설치: `pip install -r requirements.txt -r pipeline/requirements.txt`
2. 모델 확인
   - `claude --version`이 되고, `claude -p "ok"`가 답하는지 본다.
   - 모든 모델 호출은 Claude Code CLI의 `claude-opus-5-5`로 간다. 우리 결과와 같게 나오려면 모델을 바꾸지 않는다.
   - `FRAMELESS_PIPELINE_MODEL`을 설정하지 않는다.
3. 환경 변수 확인: 있는지만 확인하고 값은 출력하지 않는다.
   - `NAVER_CLIENT_ID`, `NAVER_CLIENT_SECRET`: 없으면 다른 언론사 기사를 모을 수 없다. 사용자에게 요청한다.
   - `DATABASE_URL`: DB에 올릴 때만 필요하다.

## 2. 실행

날짜(YYYYMMDD) 하나로 끝까지 돈다.

```
python pipeline/run.py auto 20261210
```

- 결과는 `pipeline/econ_events/ps_matrix20261210/`에 남는다. DB 가져오기 파일은 `pipeline/econ_events/event_issue_dataset_ps_matrix20261210.json`이다.
- 오래 걸린다(사건 열 개 안팎에 한두 시간). 중간에 멈추면 같은 명령을 다시 돌린다. 모델 단계는 이미 받은 답을 다시 묻지 않는다.
- 단계가 실패하면 `step failed`로 멈춘다. 사건 폴더의 `run.err`, `pos.err`, `ag.err`를 읽고 원인을 사용자에게 알린다.

사용자가 DB에 올리라고 하면(`DATABASE_URL` 필요):

```
python pipeline/run.py upload ps_matrix20261210 --yes
```

처음부터 끝까지 한 번에 하려면 `python pipeline/run.py auto 20261210 --yes`를 쓴다.
`--yes`가 붙은 명령은 공유 DB에 쓴다. 사용자가 DB에 올리라고 분명히 말했을 때만 쓴다.

## 3. 사람이 하던 판단을 대신하는 곳

`auto`와 `upload`는 사람이 하던 네 가지 판단을 모델로 대신한다. 기준은 아래 지시문에 있다.

| 판단 | 지시문 |
| --- | --- |
| 사건과 기준 기사 고르기 | `steps/auto_pick.py` |
| 실패한 사건 빼기 | `steps/auto_pick.py failed` |
| 잘못 연결된 비교 지우기 | `prompts/pair_review.md` |
| 어조 바뀐 것 확인 | `prompts/tone_review.md` |

사용자가 직접 보겠다고 하면 단계별로 나눠 돌린다(`README.md`).
- `pairs` 뒤에 `_reader/pair_review.json`의 `"drop"`을 사람이 고치고 `drop-pairs`로 넘어간다.
- `wording` 뒤에 `_reader/tone_review.json`의 `"keep"`을 사람이 고치고 `write`로 넘어간다.

## 4. 하지 않는 것

- `pipeline/prompts/`나 단계 코드를 고쳐서 결과를 바꾸지 않는다. 고칠 일이 생기면 사용자에게 먼저 묻는다.
- `DATABASE_URL`, API 키, 비밀번호를 출력하거나 파일에 적지 않는다.
- `pipeline/econ_events/`(기사 본문)와 `pipeline/gold2/`는 git에 올리지 않는다.
