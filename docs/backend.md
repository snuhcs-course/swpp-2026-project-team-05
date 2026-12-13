# Backend development and deployment

FrameLESS의 일반 사용자 경로는 Django `/api/v1`과 PostgreSQL에 저장된 기사·
분석 결과를 사용합니다. Android와 Web은 같은 API와 데이터베이스를 공유하며,
피드·Reader 요청은 LLM이나 외부 기사 수집을 시작하지 않습니다.

기본 운영 주소는 `https://frameless-team05-api.vercel.app`입니다.

## Local setup

Python 3.12를 사용합니다.

```sh
python3.12 -m venv .venv
.venv/bin/pip install -r requirements.txt
```

빈 SQLite 데이터베이스로 API와 테스트를 실행할 때:

```sh
FRAMELESS_USE_SQLITE=1 .venv/bin/python manage.py migrate
FRAMELESS_USE_SQLITE=1 .venv/bin/python manage.py runserver
```

공유 기사 데이터를 사용할 때는 Git에서 제외된 `.env` 또는 셸 환경에
PostgreSQL `DATABASE_URL`을 설정하고 마이그레이션을 적용합니다.

```sh
set -a; source .env; set +a
.venv/bin/python manage.py migrate
.venv/bin/python manage.py runserver
```

비밀번호, 세션 토큰, API 키, 데이터베이스 URL은 저장소나 APK에 넣지 않습니다.

## Current product API

일반 사용자 UI가 사용하는 주요 경로는 다음과 같습니다.

- `POST /api/v1/auth/register`, `POST /api/v1/auth/login`
- `POST /api/v1/auth/logout`, `GET /api/v1/auth/me`
- `POST /api/v1/auth/account/delete`: bearer + explicit confirmation + current password or linked-provider CLOSE proof; see [account deletion](../specs/features/account-deletion.md).
- Operational configuration and private backup rehearsal: [database operations](database-operations.md).
- `GET /api/v1/publishers`, `PUT /api/v1/me/followed-publishers`
- `GET /api/v1/articles`
- `GET /api/v1/stories` (Android의 주제별 피드)
- `GET /api/v1/articles/{id}`
- `GET /api/v1/articles/{id}/analysis`
- `GET /api/v1/saved-articles`
- `PUT|DELETE /api/v1/saved-articles/{id}`
- `POST /api/v1/articles/{id}/view`, `GET /api/v1/trends`
- `GET|PUT|DELETE /api/v1/articles/{id}/reactions`
- `GET /api/v1/home-highlights` — 기존 `issue`와 같은 객체의 상위 0~3개 `issues`를 함께 반환합니다.
  두 필드는 첫 후보를 공유하며, 5초 롤링은 클라이언트가 받은 목록으로만 처리합니다.
- `GET /api/v1/weather`, `GET /api/v1/markets`

공개 피드·검색·언론사·기사·분석·트렌드·반응 조회에는 로그인이 필요하지
않습니다. `FOLLOWING` 조회, 구독 변경, Saved 조회·변경, 반응 변경과 `auth/me`는
유효한 bearer session이 필요합니다. 잘못된 토큰을 보낸 요청은 비로그인 요청으로
전환하지 않습니다. 기사 조회는 이미 저장된 본문·finding·비교 근거를 반환합니다.
자세한 JSON 계약은
[`specs/product/news-app-v1.md`](../specs/product/news-app-v1.md)를 따릅니다.

최근 조회는 별도 게스트 계정 없이 로컬 익명 식별자 또는 로그인 계정으로
집계합니다. 일일 만료 데이터 정리 경로 `/api/internal/trends/cleanup`은
`CRON_SECRET`을 사용하는 운영 전용 경로입니다.

홈 날씨·시장 정보는 계정과 무관한 공개 GET입니다. 날씨는 Open-Meteo의 서울
자료, 시세는 네이버 공개 조회의 KOSPI·원/달러 고시환율·Nasdaq Composite·S&P 500을
사용합니다. 별도 키나 DB 테이블 없이 CDN에서 각각 15분/5분 공유 캐시하며,
일부 시세 실패는 해당 종목만 생략하고 전체 실패는 `503`으로 응답합니다.
자세한 제공자 특성과 실패 처리는 [홈 정보 스펙](../specs/features/home-briefing-data.md)을
따릅니다. 네이버 경로는 계약형 개발자 API가 아니므로 변경 대응이 필요합니다.

## Authentication and database access

계정·세션과 공개 기사 조회는 Django API가 처리합니다. Supabase의 `anon`/
`authenticated` 역할로 테이블을 직접 읽거나 변경하는 방식은 사용하지 않습니다.
`0016_auth_throttle`은 인증 시도 제한 테이블을 추가하고,
`0017_backend_only_tables`는 Django 관리 테이블과 migration 기록의 RLS를
활성화하고 공개 클라이언트 역할의 테이블 권한을 회수합니다. 기존 backend의
테이블 소유자/service 권한은 유지됩니다. 새 테이블도 이 경계를 유지해야 합니다.

공유 IP·계정별 로그인 제한, 가입 제한, `429`의 `Retry-After`, 인증 응답의
`no-store`와 설정 기본값은 [계정 보안 스펙](../specs/features/account-security.md)에
정의되어 있습니다. 제한 저장소 장애는 인증을 우회하지 않고 `503`으로 처리하며
공개 뉴스 읽기는 독립적입니다. 기존 계정·비밀번호는 유지합니다.

현재 Web도 bearer session을 사용합니다. 브라우저 쿠키·CSRF 전환은 보류했으며,
`/api/v1/web/auth/*` 경로는 구현되어 있지 않습니다.

## Reviewed dataset import

현재 일반 import는 `schema_version: 1`의 정규화된 데이터셋을 받습니다.
`publishers`, `clusters`와 그 안의 기사·finding·비교 근거를 검증하며,
오프셋은 저장된 정확한 제목/본문을 기준으로 합니다. 모델 원본 JSON은 먼저
이 스키마로 변환해야 합니다.

```sh
.venv/bin/python manage.py import_news_dataset /path/to/reviewed-news.json --dry-run
.venv/bin/python manage.py import_news_dataset /path/to/reviewed-news.json
```

`--fetch-articles`는 제목이나 본문이 빠진 기사만 수집하는 선택 사항입니다.
명령은 트랜잭션 안에서 import하고 dry run은 롤백합니다. 일반적인 추가·수정에
전체 뉴스 삭제를 사용하지 않습니다. 공개 기사 수는 데이터셋의 visibility/
feed membership으로 결정하며 30개로 제한하지 않습니다.

### Article images

기사 이미지는 일반 분석 데이터셋과 별도의 manifest로 등록합니다.
`0018_article_images`의 자식 테이블에 URL·크기·순서·본문 위치만 저장하며,
기존 기사 본문·해시·분석 오프셋은 바꾸지 않습니다. 파일은 기존 Supabase
Storage의 공개 `article-images` 버킷에서 전달하고 업로드·삭제는 운영자만 합니다.
앱에는 Storage 관리 키를 넣지 않습니다.

```sh
.venv/bin/python manage.py set_article_images /path/to/images.json --dry-run
.venv/bin/python manage.py set_article_images /path/to/images.json \
  --backup /path/to/new-image-backup.json
```

쓰기 전 dry run을 확인하고 새 백업 경로를 지정합니다. 등록은 기사별 전체
이미지 목록을 원자적으로 교체하며, `images: []`는 해당 기사의 이미지만 지웁니다.
복원은 생성된 백업 manifest를 같은 명령으로 등록합니다. 코드 배포가 이미지
수집이나 등록을 자동 실행하지 않습니다.

상세 API는 순서 있는 `images`를 반환하고 목록·주제 대표 기사·언론사 미리보기는
첫 등록 이미지의 `thumbnail_url`만 조회합니다. 본문이나 이미지 배열을 목록
행마다 다시 읽지 않습니다. Android는 이 URL을 사용하고 Web은 현재 텍스트
UI를 유지합니다. 이미지 파일 교체 시 새 URL을 사용하며 영구 오프라인 사진
다운로드는 지원하지 않습니다. manifest 형식과 위치·복원 규칙은
[기사 이미지 스펙](../specs/features/article-images.md)을 따릅니다.

### Legacy gold adapter

`server/fixtures/gold_v5/`에는 30개 source case와 148개 comparison-support
article reference가 보존되어 있습니다. 현재 운영 데이터셋을 뜻하지는 않습니다.
이전 gold adapter는 기사 전문을 수집하고 모든 문장·
marker offset을 검증한 뒤 news-domain row를 교체합니다. 계정, 세션, URL 분석
cache/history는 보존하지만, article과 publisher를 교체하면서 `SavedArticle`과
`UserPublisherFollow` 관계는 cascade로 초기화됩니다.

```sh
.venv/bin/python manage.py import_gold_dataset \
  server/fixtures/gold_v5 --dry-run

.venv/bin/python manage.py import_gold_dataset \
  server/fixtures/gold_v5 --replace-news
```

운영 데이터 교체 전에는 반드시 dry run과 데이터베이스 백업을 확인하고,
저장 기사와 팔로우 설정이 초기화되어도 되는지 확인합니다.

## Legacy URL-analysis path

`/api/analyze`와 `/api/v1/link-analyses`는 운영과 Vercel Preview에서
`404 ANALYSIS_DISABLED`를 반환합니다. 로컬 개발 서버에서 두 HTTP 경로를 쓸
때만 `FRAMELESS_ENABLE_LOCAL_URL_ANALYSIS=1`을 설정합니다. 레거시 v1 엔진은
기존의 별도 로컬 설정도 필요합니다. 모델과 검색 설정은 `.env.example` 및
[link-analysis 스펙](../specs/features/link-analysis.md)을 따릅니다.

`GET /api/health`는 두 경로가 차단된 상태에서도 `status: ok`를 반환하며
`analysis_ready: false`, `missing_configuration: []`를 표시합니다. 저장 기사,
하이라이트와 비교 API는 모델 키나 이 옵션과 독립적으로 동작합니다. 기존
분석 이력 읽기와 CLI 데이터 import도 각각 기존 계약을 따릅니다.

새 서버 배포 후 `/api/health`와 두 경로의 비활성 응답을 API 직접 주소 및
Web 경유 주소에서 확인하고, 아래의 배포 읽기 검증을 실행합니다. 운영과
Preview에 로컬 활성 옵션을 넣지 않습니다. Vercel 환경 식별은
[공식 시스템 환경 변수 안내](https://vercel.com/docs/environment-variables/system-environment-variables)를 참고합니다. 기존 파이프라인의
Iteration 2 구조와 과거 지연 기록은
[`archive/iteration-2/`](archive/iteration-2/)에 보관합니다.

## Verification

```sh
FRAMELESS_USE_SQLITE=1 .venv/bin/python manage.py test
(cd web && npm test && npm run lint && npm run build)
(cd android && ./gradlew :app:jacocoDebugUnitTestReport :app:lintDebug :app:assembleDebug)
```

실제 배포와 데이터베이스를 사용하는 smoke test는 deterministic CI와 분리해
기록합니다. 현재 절차와 결과는
[`testing-documentation.md`](testing-documentation.md)에 있습니다.

## Vercel deployment

`vercel.json`은 Django 함수와 최대 실행 시간을 정의합니다. 배포 전에는 운영
환경변수와 PostgreSQL migration 상태를 확인합니다. 현재 API와 Web 프로젝트는
GitHub `main` 병합에 연결되어 있습니다. CI 성공과 DB 마이그레이션 적용은 별개이며,
자동 배포 전에 필요한 migration을 적용합니다. Web의 `/api` 요청은
`web/vercel.json`을 통해 팀 API로 전달됩니다.

운영에는 `DJANGO_SECRET_KEY`, PostgreSQL `DATABASE_URL`, 서비스 도메인을 담은
`DJANGO_ALLOWED_HOSTS`를 설정합니다. Vercel 운영·Preview 응답은 Django 환경 라벨과
관계없이 디버그 화면을 사용하지 않습니다. DB를 연결한 Preview에는 별도 비밀 키와
별도 DB를 사용합니다. 배포 후 `/api/ready`가 DB의 기사 테이블을 읽고 `200`을
반환하는지 확인합니다. DB 장애 시 해당 경로는 상세 원인 없이 `503`을 반환합니다.
`/api/health`는 기존 프로세스 상태 응답을 유지합니다.

[Production API readiness](../.github/workflows/production-readiness.yml)는
운영 주소를 15분 간격 및 수동 실행으로 확인합니다. 실패는 GitHub Actions에서
확인할 수 있고 알림 수신은 [GitHub 개인 설정](https://docs.github.com/en/actions/concepts/workflows-and-actions/notifications-for-workflow-runs)을
따릅니다. DB 백업과 복원은 [DB 운영 문서](database-operations.md)를 따릅니다.

아래 명령은 별도 수동 배포가 필요할 때의 운영 경로입니다.

```sh
npx vercel link --project frameless-team05-api \
  --scope kim-seungmins-projects
npx vercel deploy --prod
```

배포 후 `/api/health`, 인증, feed, article detail, stored analysis를 차례로
확인합니다. GitHub의 `main` 커밋과 실제 Vercel deployment가 같은 리비전인지
별도로 확인하며, 연결 상태를 확인하지 않고 자동 배포되었다고 가정하지 않습니다.

### 기사 검색과 목록 인덱스

마이그레이션 `0021_article_feed_indexes`는 PostgreSQL `pg_trgm` 인덱스 두 개와
공개 기사 정렬 인덱스를 추가합니다. 운영 DB에서는 `pg_trgm`을 설치할 수 있는
마이그레이션 역할로 실행합니다. 본문 인덱스가 차지할 공간을 확인하고, 짧은
정렬 인덱스 생성 중에는 수동 기사 입력을 잠시 피합니다.

인덱스는 기사·분석 데이터를 재작성하지 않습니다. 일반 기사 입력으로 인덱스가
자동 갱신됩니다. 추가 집계 작업은 필요하지 않습니다. 적용 후 기존 기사와 새로
입력한 기사가 제목·본문 검색과 전체 목록에서 조회되는지 확인합니다.

### Article body presentation ranges

`0019_article_body_formatting` adds one nullable Article JSON field. Detail's
optional `body_formatting` list contains validated SUMMARY/CAPTION code-point
ranges bound to the exact stored content hash. It never rewrites source text or
analysis. Missing/stale/invalid metadata returns an empty list. Regular imports
preserve the value when omitted for unchanged text.

`python manage.py apply_article_body_formatting /private/manifest.json` validates
without writing. Add `--apply --backup /private/new-backup.json` to apply all rows
atomically. The exclusive mode-0600 backup has the same manifest shape and can be
reapplied for rollback. Only `body_formatting` changes. Source quotes, bodies and
credentials do not belong in public manifests. See the
[formatting specification](../specs/features/article-body-formatting.md).
