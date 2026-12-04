# Iteration 5 Representative Prompt Log - Kim Seungmin

| Field | Value |
| --- | --- |
| Team / contributor | Team 5 - FrameLESS / Kim Seungmin |
| Tool | Codex; exact model/version not consistently retained |
| Work represented | November 21 - December 3, 2026 (KST) |
| Related contribution | [AI collaboration contribution](seungmin.md) |
| Presentation | Edited reconstructions of multi-turn requests; not verbatim session inputs. |

These prompts consolidate actual development discussions while retaining my tone, decisions and revisions. Dates identify work periods, not prompt timestamps. Planning requests ask the agent to investigate and propose details; they do not imply I supplied every final mechanism upfront. Original-input history remains separate for the course submission. Credentials and private data are excluded.

## 1. Specification planning: inspect, define, review, then implement

Recurring across Reader, discovery, loading, security and images; feature/test specifications are linked in the contribution table.

### 1.1 Inspect the system, then refine the specification

```text
일단 코드부터 짜지 말고 현재 구현과 기존 스펙부터 보자. 바꾸려는 사용자 흐름,
유지할 기능, Android·Web·백엔드 중 영향받는 범위를 먼저 정리해줘.

그다음 스펙을 어떤 항목으로 쓸지 계획을 줘. 정상 동작뿐 아니라 상태 전환,
실패·취소·데이터가 없는 경우도 보고, 미결정 사항은 선택지와 영향을 설명해줘.
꼭 내가 정해야 하는 건 물어보면서 맞추자.

계획은 한 번 더 검토하자. 기존 구조로 되는 걸 새 테이블이나 중복 상태로 풀고
있는지 보고, 이번 범위·유지할 계약·DB/API 보장·UI 전환·검증 방법이 연결되게
써줘. 단순하게 하더라도 필수 오류 처리는 챙기고, 기존 문서와 충돌하는 부분을
맞춘 다음 스펙을 다듬고 구현하자.
```

### 1.2 Define observable acceptance criteria

```text
테스트는 구현 모양을 그대로 옮기는 게 아니라 우리가 원한 동작을 잡아야 해.
뒤로 왔을 때 기사와 위치가 유지되는지, 실패가 성공처럼 보이지 않는지,
계정 변경 뒤 이전 개인 상태가 남지 않는지 같은 기준을 먼저 정리해줘.

기준을 실제 테스트와 연결하고, 자동 확인과 기기·배포 확인을 나눠서 기록하자.
아직 확인하지 않은 걸 완료로 쓰거나 통과시키려고 의미 있는 기준을 줄이지는 말고.
```

## 2. Reader annotations: from an idea to an explicit interaction contract

Work: November 21 - December 1. Evidence: commits `0f4de82`, `f10aa06`, `efd11fa`; PRs [#131](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/131) and [#147](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/147).

### 2.1 Explore the reading flow

```text
기사 읽다가 문장을 누르고 아래 설명을 또 누르고 다른 기사를 보고 돌아오는 게
번거로워. 읽는 도중 다른 보도의 표현을 간단히 볼 수 있으면 좋겠어.

특정 높이에 문장이 잠깐 머물면 짧은 설명이 뜨는 방식을 생각했는데, 구현 전에
사용 흐름부터 그려보고 더 자연스러운 방식도 제안해줘. 기사 상단은 유지하고
Android만 대상으로 하자. 기존 비교 기사 이동과 스크랩은 깨지면 안 돼.
```

### 2.2 Refine the fixed dock and selection contract

```text
설명이 본문 위를 따라다니면 불편해 보여. 하단에 얇은 공간을 고정하고 지금
읽을 것 같은 문장의 설명을 주석처럼 보여주자. 여기서는 머무름 없이 스크롤에
바로 반응해야 하고, 문장이 바뀌어도 본문 위치나 하단 높이는 흔들리면 안 돼.

직접 문장을 누르면 그 선택을 유지하다 다음 스크롤 기준이 바뀌는 순간부터
자동 선택하면 돼. 자동 선택·직접 선택·비교 시트 상태를 구분해서 적어줘.

중앙에 가까운 문장을 고르는 규칙 때문에 위·아래에 몰린 표현을 놓치면 안 돼.
같은 줄에 여러 표현이 있어도 끝까지 읽으면 각각 자연스럽게 거칠 수 있게 하고,
맨 위로 돌아올 때 첫 표현으로 돌아오는지도 봐줘. 진동은 실제 선택 변화에 맞춰.
분석이 없거나 비교 없이 설명만 있는 경우도 처리하고, 기존 비교·뒤로 가기와
튜토리얼을 같은 규칙으로 맞추자.
```

### 2.3 Simplify deliberate taps after alpha feedback

```text
이미 선택된 표현을 누르면 아무 일도 없는 것처럼 느껴져. 보라색 표현을 일부러
누른 건 비교를 보겠다는 뜻으로 처리하자. 현재 선택된 표현인지와 상관없이
비교 근거가 있으면 그 finding을 선택하고 기존 비교 시트를 바로 열어줘.

스크롤은 지금처럼 선택과 하단 설명만 바꾸고 시트를 열면 안 돼. 닫으면 읽던
문맥을 유지하고, 분석을 껐거나 비교가 없는 경우까지 억지로 클릭되게 만들지는 마.
튜토리얼도 맞추되 스크롤 하이라이트는 그대로 두는 거야.
```

## 3. Article images: specification before schema and rendering

Work: November 29 - 30. Evidence: PRs [#123](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/123), [#124](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/124), [#125](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/125), [#127](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/127) and [#131](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/131).

### 3.1 Specify image placement and safe registration

```text
기사를 수동으로 넣는 상황이니까 자동 수집 시스템부터 만들 필요는 없어.
기존 DB와 분석 구조를 보고 이미지 스펙부터 써보자. 여러 장일 수 있으니
썸네일뿐 아니라 본문 위치·순서·캡션·출처도 생각해줘.

본문에 이미지용 문자열을 넣어서 분석 위치를 다시 계산하는 방식은 피하자.
원래 기사와 분석을 보존하고 별도 메타데이터로 다루되, 위치를 모르는 사진과
잘못된 입력은 구분해야 해. 빈 목록, 같은 위치의 여러 사진, 현재 기사 버전과
맞지 않는 정보의 처리 기준도 정해줘.

구현과 실제 DB 반영은 분리하자. 대상과 바뀌는 필드를 확인하고 원래 이미지
정보로 복원할 수 있게 준비해. 필요한 구조만 남기도록 스펙을 검토한 뒤 구현하자.
```

### 3.2 Separate detail and list requirements

```text
기사에 들어가면 이미지 정보는 한 번에 같이 받자. 사진마다 API를 호출하지 말고,
목록에는 전체 메타데이터 대신 맨 위 사진을 썸네일로 쓸 정도면 될 것 같아.

주요 뉴스와 전체·분야별 뉴스에도 적용하고, 사진이 없어도 읽기 좋아야 해.
2열 사진에서 홀수 하나가 혼자 크게 남는 건 피하자. 저장 탭은 오른쪽 썸네일이
있고 없으면 없는 기존 행 구조로 가도 돼.
```

### 3.3 Diagnose captions and headline decks without changing reviewed text

```text
사진 설명이 본문과 같은 크기고 구분자도 남아 있어. 그 기사만 지우는 식 말고
본문·사진 설명·부제 중 무엇을 잘못 다루는지 먼저 확인하고 비슷한 기사도 봐줘.

보기 좋게 하려고 저장된 본문을 바꿔 하이라이트 위치를 망가뜨리면 안 돼.
각 요소를 역할에 맞게 표시하고 분석 문장 터치와 스크롤도 계속 맞는지 확인해줘.
```

## 4. Home and discovery: useful features with a small operating model

Work: November 24 - 30. Evidence: [#115](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/115), [#118](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/118), [#128](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/128) and [#134](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/134).

### 4.1 Map the reference to our discovery units

```text
다음 앱 구성에서 우리에게 필요한 것만 가져오자. 홈에는 검색·트렌드·주요 뉴스·
구독한 언론사, 뉴스에는 전체·언론사·정치·사회·경제가 자연스럽게 이어지면 돼.

전체와 분야별 뉴스에서는 같은 주제가 중복되지 않게 하되, 기사 자체를 합치는 건
아니야. 누르면 실제 기사 한 건을 열고, 검색·저장은 특정 기사를 다루는 단위를
유지하자. 대표 기사가 매번 랜덤으로 바뀌거나 다음 페이지에 같은 주제가 다시
나오지 않도록 구독 반영과 선택 기준을 먼저 정해줘.

화면별 단위를 스펙에서 나누고 API·프론트 기준을 맞추자. 로그인·저장·구독·
튜토리얼도 따로 만들고 끝내지 말고, 뒤로 가기까지 이어서 자연스러운지 확인해줘.
```

### 4.2 Refine counting, windows, sparse results and movement

```text
인기순은 최근 몇 시간 동안 많이 본 뉴스라는 아이디어야. 처음 생각은 기사별
시간대 카운터인데 더 효율적인 구조가 있으면 검토해봐. 무엇을 조회로 셀지,
기사별인지 주제별인지, 동률과 데이터 부족을 어떻게 처리할지 먼저 정리하자.

그럼 트렌드는 최근 3시간 주제별로 가자. 같은 사람이 같은 사건의 여러 기사를
읽었다고 그만큼 인기가 늘면 안 돼. 부족한 자리는 최신 주제로 다섯 개를 채우고
표시 숫자는 통일하되, 그게 실제 인기 순위나 상승·하락을 만들지는 않게 해줘.
처음 집계하거나 이전 순위가 없는 경우에도 억지로 변동을 보여줄 필요는 없어.

이슈는 조회수와 별개로 최근 24시간 반응 많은 주제로 하자. 기사별 반응과
주제별 참여자 수, 반응 변경·취소의 차이도 정리해줘. 집계·갱신·보관이 계속
커지지 않게 검토하되 현재 배포 환경에서 운영할 최소 구조로 가자.
```

### 4.3 Keep seeded activity identifiable

```text
테스트 계정으로 최신 기사에도 조회와 반응을 넣어 기능을 확인하자. 기존 일반
사용자 데이터와 분석은 보존하고, 우리가 만든 활동은 실제 알파·베타 결과와
섞지 않도록 기능 확인용 데이터로 분명하게 관리해줘.
```

## 5. Caching and state restoration: performance with an explicit correctness contract

Work: November 24 - 25. Evidence: commits [`efd11fa`](https://github.com/snuhcs-course/swpp-2026-project-team-05/commit/efd11fa), [`c9305c8`](https://github.com/snuhcs-course/swpp-2026-project-team-05/commit/c9305c8); [feature specification](https://github.com/snuhcs-course/swpp-2026-project-team-05/blob/1325225/specs/features/news-loading-cache.md) and [test specification](https://github.com/snuhcs-course/swpp-2026-project-team-05/blob/1325225/specs/testing/news-loading-cache.spec.md).

### 5.1 Review cache ownership before adding mechanisms

```text
목록과 기사 로딩을 최적화하고 싶은데 화면마다 캐시부터 붙이지는 말자.
누가 데이터를 갖고 있고 같은 요청이 어디서 반복되는지, 메모리와 로컬 DB가
각각 뭘 책임지는지 먼저 파악해봐. 재사용·갱신·무효화 기준을 계획으로 적어두고,
새 캐시 서버나 동기화 계층이 정말 필요한지도 따져보자.
```

### 5.2 Specify and test reuse, refresh and late responses

```text
A에서 B로 갔다 돌아오면 데이터를 재사용하고 읽던 위치와 분석 문맥도 살아
있어야 해. 다만 바뀐 본문에 예전 분석을 올리면 안 돼. 새로고침·탭 이동·다음
페이지를 구분하고, 새 첫 페이지에 옛 커서를 이어 붙여도 되는지도 검토해줘.

계정 변경과 저장·구독 수정 뒤 늦은 응답이 상태를 덮지 않아야 해. 한 화면의
취소가 다른 화면의 필요한 읽기까지 취소하는지도 보고, 동시 요청·실패·갱신의
요청 횟수를 테스트하자. 캐시는 제한을 두고 Saved-only 오프라인 정책은 유지해.
체감 속도가 좋아졌다는 말과 실제 측정은 구분해서 기록해줘.
```

## 6. Account entry: compatible security and a coherent UI

Work: November 25 - December 1. Evidence: PRs [#116](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/116), [#141](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/141), [#143](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/143) and [#146](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/146).

### 6.1 Define staged security and identity compatibility

```text
로그인·회원가입의 취약한 부분을 보강하되 필요한 것만 하자. 기존 계정·세션·
클라이언트 저장 방식을 보고 필수와 후속 단계를 나눠 스펙부터 검토해줘.

구글·카카오 로그인과 이메일 인증을 붙이되 기존 계정은 그대로 쓰게 하고,
새 이메일 가입부터 소유 확인을 필수로 하자. 기존·신규·소셜 가입과 계정 연결을
나눠 성공 조건을 정리해줘. 이메일이 같다는 이유로 다른 계정의 개인 데이터가
붙으면 안 돼. 서버 검증과 SDK 역할을 구분하고 세션 구조는 필요한 만큼만 바꾸자.
```

### 6.2 Connect origin, cancellation and correction states

```text
인증 화면도 기존 앱에 자연스럽게 연결하자. 로그인에서 연 회원가입과 직접
들어온 회원가입의 뒤로 가기를 구분하고, 저장·구독에서 시작한 맥락은 유지해.
취소한 요청이 나중에 엉뚱하게 실행되면 안 돼.

코드 오류·만료 때 수정할 입력은 남겨주고, 재전송·중복 클릭·전송 실패·소셜
취소·계정 충돌도 정리하자. 성공한 가입이나 연결이 두 번 반영되지 않게 해.
이 상태를 스펙에서 정한 다음 디자인과 테스트를 맞춰줘.
```

## 7. Missing reverse comparisons: investigate before changing the model

Work: November 30. Evidence: [#142](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/142).

### 7.1 Diagnose the actual stored relationship

```text
보라색 표현은 있는데 설명이 없다고 바로 UI 문제로 단정하지 말자. 실제 DB에서
finding인지 다른 기사의 비교 대상 문장인지, 도착한 기사에 돌아갈 관계가 있는지
구분해봐. 다른 기사들도 보고 기존 구조에서 왜 차이가 생기는지부터 설명해줘.
```

### 7.2 Define evidence-backed repair and rollback

```text
그럼 DB에서 보완할 수 있는 관계만 추가하자. 기존 finding은 재사용하고,
없는 경우에는 그 기사 위치의 분류를 뒷받침하는 근거가 필요해. 단지 비교 대상으로
등장했다고 새 분석을 만들지는 말고 원본 기사와 기존 행은 보존해.

반영 계획·제외 조건·백업·복원을 먼저 검토하자. 조사 후 데이터가 바뀌었으면
멈추고, 중복 실행·겹치는 표현·숨겨진 기사도 처리해야 해. 다시 돌려도 추가가
없어야 하고, 제보된 기사 왕복을 API로 확인해줘. 실제 반영·복원 기록은 코드
테스트와 구분해서 남기자.
```

## 8. Publisher ordering: keep a small requirement consistent end to end

Work: December 2. Evidence: [#148](https://github.com/snuhcs-course/swpp-2026-project-team-05/pull/148).

### 8.1 Specify ordering using the existing relationship

```text
전체 언론사는 가나다순, 구독만 볼 때는 먼저 구독한 순서대로 보여주자.
상단 전환은 기존 앱에 어울리게 과하지 않고 예쁘게 해줘.

서버 응답과 변경 후 상태도 같은 기준이어야 해. 기존 순서는 유지하고 새 구독은
뒤에, 취소 후 재구독은 새로 들어오는 걸로 보자. 기존 구독 시각부터 확인하고,
현재 API·클라이언트에 맞는 방법을 제안해줘. 불필요한 저장 구조는 늘리지 말자.
```

### 8.2 Preserve filter, navigation and confirmed mutation state

```text
뉴스 언론사 목록·구독 관리·홈을 같은 기준으로 맞춰줘. 검색·필터 조합, 각 모드의
스크롤, 상세 갔다 돌아오는 흐름을 보고 필터만 바꿀 때 새 요청이 필요한지도 봐줘.

마지막 구독 취소와 빈 목록도 자연스러워야 해. 요청 중이거나 실패하면 해당
언론사만 반응하고 마지막 확인 상태를 유지해야지 다른 버튼까지 바뀌면 안 돼.
스펙·테스트와 라이트·다크 화면도 함께 확인해줘.
```

## 9. Closing review and evidence boundaries

```text
사용자 흐름으로 마지막 검토하자. 새 기능을 늘리기보다 화면 연결·캐시·계정 상태와
현재 스펙이 맞는지 보고, 실제 실패를 잡는 테스트인지 확인해줘.

자동 테스트, 기기 설치·화면 확인, 운영 서버 확인을 나눠서 기록하자. 메일·소셜
설정과 실제 인증 완료도 구분하고 남은 단계만 정확히 알려줘. 다른 팀원의 분석이나
telemetry를 내 작업으로 묶거나 확인하지 않은 베타 결과를 완료로 쓰지는 말고.
```

This records development through the stated cutoff. Beta evaluation, live provider/inbox-to-signup verification and the Iteration 5 Testing Wiki update are not claimed as completed.
