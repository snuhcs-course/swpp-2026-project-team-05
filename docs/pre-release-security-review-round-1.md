# FrameLESS 출시 전 보안 검토 · 1차 결과

| 항목 | 내용 |
| --- | --- |
| 확인일 | 2026-12-06 21:20–21:23 KST |
| 기준 | `main` `69057f818fd6c3cb14b16c5ce8703b4c21dec132`, Django API 및 Web 공개 운영 주소 |
| 범위 | 서버 권한·인증·남용 방지·DB 경계(SEC-01~05), Web 응답·운영 설정의 공개 신호(SEC-07~09 일부) |
| 판정 | **현재 구성 그대로 공개 출시 보류 권고.** 미사용 분석 API의 운영 접근을 정리하고, 계정 출시 조건과 실제 서명 APK 검증을 마친 뒤 재판정한다. |

[검토 계획](pre-release-security-review-plan.md)의 기준으로 코드, 기존 테스트, 운영 주소의 읽기 전용 응답을 대조했다. 운영 테스트에는 실제 계정, 신규 가입, 기사 URL 제출, 유료 호출, 권한 변경을 사용하지 않았다. P0는 해당 범위의 출시 조건, P1은 출시 전 우선 수정·확인, P2는 출시 직후 보강 후보를 뜻한다.

## P0 · 공개 전에 처리

### R1-01 · 미사용 공개 분석 API의 운영 접근 제한

**확인된 상태.** 두 분석 경로에 대한 운영 GET은 각각 `405`와 `Allow: POST`를 반환했다. `/api/health`는 레거시 분석 전제 설정이 준비됐다고 보고했다. 서버 코드에서 레거시 분석은 로그인 없이 분석 단계에 도달할 수 있고, 실행 잠금은 프로세스 내부에 있다. 앱 전체의 비용을 제한하는 장치가 이 경로에 없다. 신규 링크 분석에는 호출자별·전체 일일 한도가 있지만 실행 전에 읽고 실행 후 기록하는 구조라 다중 워커에서 원자적으로 예약되지 않는다. 이 제한은 레거시 분석과도 공유되지 않는다.

**영향.** 비로그인 사용자의 모델·외부 조회 비용이 뉴스 읽기 서비스에 영향을 줄 수 있다. 운영의 실제 유료 호출 성공이나 과금은 확인하지 않았다. `405`는 경로가 POST 메서드를 받도록 연결돼 있다는 증거다.

**권고.** 출시 앱이 이 기능을 제공하지 않으므로 두 분석 경로의 운영 실행을 서버에서 기본 차단한다. 내부 운영에서 꼭 필요하면 명시적 접근 권한과 공용 비용 한도를 별도로 설계한다. 저장된 뉴스·하이라이트·비교의 읽기 API는 독립적으로 회귀 확인한다. 호환 로그인·이력이 쓰이는지 출시 담당이 확인하고, 예전 설치 식별자에 따른 이력 이전은 남아 있는 데이터와 함께 별도로 판단한다.

**완료 기준.** 게스트·일반 계정이 분석을 실행할 수 없고, 종료된 경로가 운영·Preview 양쪽에서 모델이나 외부 요청까지 도달하지 않는다. 기능을 유지하기로 하면 권한과 워커 공용 한도에 대한 별도 검토가 통과해야 한다. 일상 기사 읽기·분석 보기·비교가 그대로 동작한다. 담당 제안은 API·운영.

근거는 [URL 라우팅](../server/urls.py), [레거시 분석 진입점](../server/views.py#L247), [링크 분석 사용량 및 실행](../server/api_v1.py#L563), [기존 분석 테스트](../tests/test_link_analysis.py), [링크 분석 호환 계약](../specs/features/link-analysis.md)이다.

**후속 · 2026-12-06.** 검토 브랜치에서 차단 코드를 구현했다. 운영과 Vercel Preview는 로컬 활성 옵션이 있더라도 두 경로에 `404 ANALYSIS_DISABLED`를 반환한다. Preview 설정을 모의한 로컬 HTTP 서버에서 두 경로의 404와 `no-store`를 확인했고, 저장된 기사 본문·하이라이트·비교 대상 읽기 점검도 통과했다. 전체 Django SQLite 560개 중 546개 통과·PostgreSQL 전용 14개 건너뜀, 별도 PostgreSQL 69개 통과, Web 48개·lint·빌드 통과. 실제 운영 판정은 배포본에서 별도로 진행한다. [차단 및 읽기 회귀 기준](../specs/testing/link-analysis.spec.md#deployment-boundary)

### R1-02 · 공개 가입의 개인정보 안내와 계정 삭제 경로

**확인된 상태.** 제품 스펙은 계정 삭제를 구현 범위 밖으로 두고 있다. 검토한 Android MY, Web 화면, Django 라우트에 사용자용 계정 삭제 진입점과 API를 찾지 못했다. 기존 계정 데이터는 모델마다 삭제 관계가 다르다. 조회 집계는 계정과 직접 연결된 외래 키 대신 파생된 식별값을 쓰므로 계정 행 삭제만으로 정리 여부를 판단할 수 없다. 스토어에 등록된 안내와 운영팀의 별도 수동 삭제 절차는 미확인이다.

**완료 기준.** 출시 채널의 기준에 맞는 개인정보 안내와 삭제 요청 절차를 공개하고, 본인 확인·세션 폐기·개인 데이터 삭제 또는 보유 사유를 명시한다. 실제 데이터를 대신할 합성 계정으로 삭제 요청 완료와 영향 범위를 확인한다. Google Play에서 앱 내 계정 생성을 제공하면 인앱과 외부 웹에서 삭제를 요청할 수 있어야 한다. 원스토어의 적용 요건은 개발자 센터의 검수 안내로 따로 확인한다. 공개 가입을 유지할 경우 출시 담당자가 먼저 충족 여부를 판정한다. 담당 제안은 출시·API.

근거는 [계정 계약](../specs/product/news-app-v1.md#L214), [계정 및 조회 모델](../server/models.py), [조회 식별자](../server/trends.py#L32), [텔레메트리 수집 범위](../specs/features/telemetry.md), [Google Play 계정 삭제 안내](https://support.google.com/googleplay/android-developer/answer/13327111)다.

## P1 · 출시 전에 수정하거나 실제 배포본으로 확인

| ID | 실제 확인한 상태 | 완료 기준 및 담당 제안 |
| --- | --- | --- |
| R1-03 · 계정 응답 캐시 | 운영의 저장 목록 게스트 응답은 API와 Web rewrite 모두 `401`이지만 `public, max-age=0, must-revalidate`였다. 코드에서도 저장 목록 성공 응답에 명시적 `private, no-store`/인증별 `Vary`가 누락돼 있고, 기사·피드·구독표시 등 일부 개인화 응답은 `Vary: Authorization`만 설정한다. 반응·트렌드 및 `auth/me`에는 명시적 보호가 있다. 이 증거로 타인 응답 노출이 발생했다고 판단할 수는 없다. | 개인 응답에 `private, no-store`를 일관되게 적용하고, 인증에 따라 달라지는 응답 및 관련 오류를 목록화한다. 두 합성 계정으로 API·Web 프록시·기기 전환을 재확인한다. 계정 혼입이 관찰되면 P0. API·Web·Android. |
| R1-04 · Web 로그인 토큰 | Web은 만료형 bearer를 `localStorage`에 저장하고, 부트스트랩에서 검증한다. 운영 홈페이지 관측 응답에 CSP와 프레이밍 방지 헤더가 없었다. HSTS는 있었다. 저장소에서 토큰 탈취나 스크립트 삽입이 확인된 것은 아니다. | 공개 로그인 범위를 결정한다. 유지하면 실제 사용 중인 스크립트·스타일·이미지 출처에 맞는 CSP와 프레이밍 방지를 검증하고, 브라우저 영속 토큰을 줄이는 방안과 일정 또는 남는 위험의 수용을 기록한다. HttpOnly로 바꾸면 기존 보류안의 CSRF·로그아웃 검증을 함께 진행한다. Web. |
| R1-05 · 실제 가입·복구·소셜 로그인 | 운영 옵션에서 메일 활성, Google/Kakao 설정 표시를 확인했다. 로컬의 코드 1회 사용, 계정 충돌·연결, 미인증 기존 계정, 세션 폐기 검사는 통과했다. 이전 메일 발송 수락과 디버그 APK 근거는 최종 스토어 서명본 검증을 대신할 수 없다. | 출시 서명본에서 메일 수신 → 가입, 분실 복구 → 이전 세션 무효화, Google/Kakao 외부 사용자 로그인, 취소와 명시적 연결을 확인한다. 활성화된 경로가 중대하게 실패하면 해당 기능을 제한하거나 출시 보류. Android·인증 운영. |
| R1-06 · 운영 DB·스토리지·비밀 | 로컬 PostgreSQL에서 클라이언트 역할을 먼저 만든 후 RLS·권한 검사를 통과했다. 공개 기사 이미지는 운영 Storage 정책을 별도로 확인해야 한다. 기준 Git 트리에서 비밀 설정·키 파일명 패턴 0건을 확인했다. 파일명 점검은 이력·파일 내용·로그·APK 전체의 비밀 검사로 볼 수 없다. | 운영 DB 마이그레이션 `0017`~`0020`, 실제 테이블 grants/RLS, DB 역할 분리, DB 인증서 검증 수준, 공개 버킷 쓰기 제한, Cron 동작, Vercel Preview 비밀 범위를 운영 소유자가 확인한다. 유출된 비밀 또는 공개 쓰기가 확인되면 P0. 운영·DB. |

R1-03·04의 코드 근거는 [API 응답 정책](../server/api_v1.py#L128), [저장 목록 API](../server/api_v1.py#L542), [Web 세션](../web/src/auth/AuthProvider.tsx#L7), [기존 Web 인증 전환안](../specs/features/account-security.md), [Web 배포 설정](../web/vercel.json)이다. R1-05·06은 [인증 배포 기록](authentication-setup.md), [Android manifest](../android/app/src/main/AndroidManifest.xml), [DB 권한 테스트](../tests/test_auth_security_postgres.py#L53)에서 추적한다.

## P2 · 후속 검토

- **조회 집계 남용과 보존.** 같은 조회자의 반복은 DB에서 중복을 제거한다. 게스트 식별값의 형식을 검증하지만 신뢰 기반 신원 확인은 하지 않으므로 트렌드는 참고 신호로 다룬다. 이상 급증과 보존 작업 실패를 확인할 담당자를 두고, 운영 Cron 지연·실패 시 보유기간에 미치는 영향을 확인한다. [조회 구현](../server/trends.py#L32)
- **이전 데이터·계정 운영.** 데모 시드의 계정은 코드상 일반 역할이며 로그인용 비밀번호가 없다. 운영에 남은 데모 활동은 개인 읽기 데이터와 구분하고, 베타 지표에 포함할지 정한다. 저장소 이력, 공개 번들, 서명 APK, 운영 로그의 비밀 값 및 실제 의존성 버전 검토는 최종 후보에서 마친다. [데모 데이터 계약](../specs/testing/demo-activity.spec.md)

## 1차 검증 기록

| 범위 | 확인 결과 | 남은 증거 |
| --- | --- | --- |
| SEC-01 · 계정 격리 | 로컬 서버 테스트에서 저장 격리, 구독 응답 분리, 반응 소유권, 레거시 이력 접근, 세션 상태를 확인했다. 운영 계정·저장 목록은 비로그인 시 `401`, 공개 기사 목록은 `200`이었다. 구독 변경 엔드포인트는 GET에 `405`였다. | 두 로그인 계정의 실제 운영 응답과 최종 APK 오프라인 전환, 캐시 헤더 보완. |
| SEC-02 · 인증 | 기존 가입·복구·소셜·세션 폐기 테스트 통과. PostgreSQL에서 가입 증명의 동시 사용과 중복 소셜 연결 검증 통과. | 운영 실수신과 실제 서명 APK 인증. |
| SEC-03 · 인증 제한 | SQLite에서 제한, 프록시 IP 해석, 장애 처리를 확인했고 PostgreSQL에서 다중 요청의 원자적 예약을 확인했다. | 현재 배포 구성의 프록시 신뢰 설정과 메일량 확인. |
| SEC-04 · 분석 API | 두 경로의 운영 라우팅 존재와 레거시 준비 응답을 확인했다. 기존 테스트에서 분석 결과, 횟수 제한과 외부 조회 경계를 가짜 응답으로 확인했다. | 미사용 경로를 어떤 범위에서 비활성화할지 결정 및 차단 검증. |
| SEC-05 · 권한 및 Cron | 격리 PostgreSQL 18.3의 `anon`·`authenticated` 권한 및 모든 Django 관리 테이블 RLS 검사 통과. 로컬 Cron 비밀 확인·정리 테스트 통과. | 운영 DB 역할·RLS와 Storage 쓰기 정책, 실제 Cron 실행 기록. |
| SEC-06~09 · 부분 확인 | 출시 APK는 이번에 새로 서명하거나 설치하지 않았다. Web 운영 헤더, 저장소상 Android Keystore·백업 규칙, 공개 인증 상태, 계정 삭제 진입점 유무를 점검했다. | 최종 APK·콘솔·스토어 고지·실제 SDK 수집 확인. |

로컬 실행은 격리된 환경에서 수행했다. SQLite로 `test_auth_security`, `test_auth_ownership`, `test_news_api`, `test_api`, `test_reactions`, `test_trends`, `test_link_analysis`, `test_v2_network_boundaries` **191개 통과**. 임시 PostgreSQL 18.3에 합성 역할을 만들고 `test_auth_security_postgres`, `test_reactions_postgres`, `test_trends_postgres`, `test_article_images_postgres` **14개 통과**. Web **48개 통과**, lint와 프로덕션 번들 빌드 통과. 최신 main의 Django·Web·Android GitHub Actions도 모두 통과했다. [확인한 CI 실행](https://github.com/snuhcs-course/swpp-2026-project-team-05/actions/runs/47648386448)

운영 확인은 [API](https://frameless-team05-api.vercel.app/api/health), [Web](https://frameless-team05-web.vercel.app/), [Web 경유 인증](https://frameless-team05-web.vercel.app/api/v1/auth/me), [Web 경유 저장 목록](https://frameless-team05-web.vercel.app/api/v1/saved-articles)의 HTTP 상태와 의도된 헤더만 기록했다. [기준 API Vercel 배포](https://vercel.com/kim-seungmins-projects/frameless-team05-api/64fj1gJ7HHLphBqxXFfp1e3rE4jR)와 [기준 Web Vercel 배포](https://vercel.com/kim-seungmins-projects/frameless-team05-web/4rrto1VkRxBtUF4zxSbzmLY8tLDT)는 GitHub에서 성공으로 확인했다.

수정 순서는 **미사용 분석 실행 차단 → 개인정보·삭제의 출시 범위 확정 → 계정 응답 캐시 보호 및 최종 로그인 확인**을 제안한다. 이번 브랜치의 변경은 검토 문서와 문서 색인이다.
