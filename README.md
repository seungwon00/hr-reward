# HR Reward

알바 매장과 동네 학원을 위한 **근태 → 보상** 서비스. 매장은 근무표·출퇴근·급여·쿠폰을, 학원은 태블릿 PIN 출석·포인트·보호자 앱을 한곳에서 관리한다.

> 포트폴리오 겸 실제 서비스를 목표로 만들고 있다. 설계 문서와 결정 기록은 [`docs/design`](docs/design)에 있다.

<!-- 스크린샷: docs/images/ 에 넣은 뒤 아래 주석을 푼다 -->
<!-- ![매장 근무표](docs/images/schedule.png) -->
<!-- ![학원 태블릿 출석](docs/images/kiosk.png) -->

## 왜 만들었나

작은 매장과 학원은 출근부·출석부를 종이나 단톡방으로 관리하고, "개근하면 커피 쿠폰", "열 번 오면 간식" 같은 보상은 사장님·원장님 기억에 맡긴다.
기록이 흩어져 있으니 급여 계산과 보상이 늦어지고 틀리기 쉽다. 이 서비스는 **출퇴근·출석 기록을 한곳에 모으고, 그 기록으로 급여와 보상을 자동 계산**한다.

## 주요 기능

### 매장 (사장·매니저·직원)
- **근무표**: 주간·월간·연간 보기, 공휴일 표시, 겹치는 일정 방지, 대타 요청·수락·승인
- **출퇴근**: 일정과 연결되는 출근·퇴근, 지각·조퇴·결근·미퇴근 판정, 직원의 수정 요청과 관리자 승인
- **근태 마감·보상**: 월 마감 스냅샷, 보상 규칙(개근·누적 근무)으로 대상자를 뽑아 쿠폰 지급, 쿠폰함·사용 처리
- **급여**: 기본급·주휴와 연장·야간·휴일 가산을 분 단위로 계산하고 임금명세서 발행(PDF 인쇄). 공제는 3.3% 또는 4대보험 **근사치** 안내(근로소득세 미포함, 세금 신고는 하지 않음)
- **계정**: 초대 코드 가입·승인, 이메일 인증, 비밀번호 재설정, 모든 기기에서 로그아웃

### 학원 (원장·실장·강사·보호자)
- **학생·수업**: 보호자 서면 동의와 함께 등록, 수업 시간표(기간별), 소속 반, 휴원일, 연간 보기
- **태블릿 PIN 출석**: 입구 태블릿에서 학생이 PIN으로 등원·하원, 출석 보드·수정·사유 결석
- **포인트**: 출석 규칙으로 자동 적립, 월 마감 개근 보상, 교환 상품 → 학생 쿠폰
- **보호자 앱**: 연결 코드로 자녀 연결, 출석·포인트·쿠폰·알림 피드, 앱 동의·철회
- **개인정보 파기**: 퇴원 보관 기간·동의 철회 유예가 끝난 학생을 새벽 배치가 지우고 익명 철회 기록만 남김

## 아키텍처

```mermaid
flowchart LR
    subgraph Client
        Web["웹 (React · Vite)<br/>사장·직원·원장·보호자"]
        Kiosk["학원 입구 태블릿<br/>(같은 웹, 태블릿 화면)"]
    end

    subgraph API["Spring Boot API"]
        Jwt["JWT 필터<br/>Authorization: Bearer"]
        KioskF["태블릿 필터<br/>hr_kiosk 쿠키"]
        Csrf["CSRF 헤더 검사<br/>(X-Requested-With)"]
        Domains["도메인 서비스<br/>매장·근태·급여·쿠폰<br/>학생·출석·포인트·보호자"]
        Purge["파기 배치<br/>@Scheduled 03:30"]
    end

    MySQL[("MySQL 8<br/>Flyway")]
    Redis[("Redis<br/>리프레시 토큰·횟수 제한<br/>태블릿 확정 토큰")]
    Mail["메일<br/>SMTP (로컬은 Mailpit)"]

    Web -->|"일반 요청 (Bearer)"| Jwt
    Web -->|"쿠키 쓰는 POST<br/>로그인·재발급·로그아웃"| Csrf
    Kiosk -->|"태블릿 GET"| KioskF
    Kiosk -->|"태블릿 POST"| Csrf
    Csrf --> Jwt
    Csrf --> KioskF
    Jwt --> Domains
    KioskF --> Domains
    Domains --> MySQL
    Domains --> Redis
    Domains -->|"인증 코드·재설정 링크"| Mail
    Purge --> Domains
```

- 사람은 JWT(Access Token은 메모리, Refresh Token은 HttpOnly 쿠키), 학원 태블릿은 원장이 발급한 1회용 코드로 연결한 `hr_kiosk` 쿠키로 인증한다. 두 주체는 경로로 나뉘어 서로의 API에 닿지 않는다
- 백엔드는 도메인별 패키지(`controller / service / repository / domain / dto`)로 나누고, 다른 도메인의 데이터는 그 도메인의 서비스를 통해서만 읽는다

## 기술 스택

| 영역 | 기술 | 고른 이유 |
|---|---|---|
| 백엔드 | Java 21, Spring Boot 4, Spring Security, Spring Data JPA | 트랜잭션·락·권한을 선언적으로 다루기 쉽고, record·패턴 매칭으로 DTO와 도메인 코드를 짧게 쓸 수 있다 |
| DB | MySQL 8 + Flyway | 생성 컬럼 + UNIQUE로 "학생당 열린 방문 1개" 같은 규칙을 DB가 보장한다. 스키마는 마이그레이션 파일로만 바꾼다(`ddl-auto: validate`) |
| 캐시·제한 | Redis | 리프레시 토큰 회전, 로그인·코드 입력 횟수 제한, 태블릿 확정 토큰처럼 TTL이 있는 값 |
| 웹 | React 19, TypeScript, Vite, Tailwind CSS, Radix UI | 화면이 많아서 타입과 공통 컴포넌트가 중요했다. Radix로 다이얼로그·시트의 접근성을 기본으로 챙긴다 |
| 테스트 | JUnit 5 + Testcontainers(MySQL·Redis), Vitest + jsdom | 실제 MySQL에서 락·제약·마이그레이션까지 검증한다 |
| 문서·CI | springdoc-openapi(로컬만), GitHub Actions, gitleaks | API를 바로 써 볼 수 있게, 그리고 PR마다 테스트·빌드·비밀값 검사 |

## 설계에서 신경 쓴 점

1. **동시성** — 같은 학생의 등원·수정·포인트 적립은 학생 행을 `SELECT … FOR UPDATE`로 잠가 한 줄로 세운다. "직원당 열린 출근 기록 1개", "같은 보호자-학생 중복 연결 금지"는 생성 컬럼 + UNIQUE로 DB가 마지막에 막고, 학생당 보호자 최대 4명은 학생 행을 잠근 서비스에서 검사한다. 대타는 여러 명이 같은 요청을 동시에 수락해도 1명만 성공한다: 정해진 잠금 순서(매장 `FOR SHARE` → 직원 행 id 순 `FOR UPDATE`) 뒤에 요청을 다시 읽어 검증하고, 일정당 열린 요청 1개는 생성 컬럼 UNIQUE가 보장한다. ([`attendance-correction.md`](docs/design/attendance-correction.md) 5장, [`shift-swap.md`](docs/design/shift-swap.md) 6장, [`academy.md`](docs/design/academy.md))
2. **급여 엔진** — 근무를 분 단위로 쪼개 그 분의 실제 날짜·시각으로 시급·최저임금·야간·휴일을 정하고, 5인 미만·초단시간 예외와 주휴수당을 법 조항 근거와 함께 계산한다. ([`payroll.md`](docs/design/payroll.md))
3. **아동 개인정보** — 학생 PIN은 HMAC으로만 저장하고, 생년월일은 원장·실장만 보며, 보호자 응답에는 필요한 것만 담는다. 보호자 서면 동의 없이 등록할 수 없다. ([`academy.md`](docs/design/academy.md) 8장)
4. **동의 철회와 파기** — 철회하면 즉시 PIN·적립·조회를 멈추고, 파기 예정일이 지나면 학생 1명씩 트랜잭션으로 9개 표를 FK 순서대로 지운다. 철회 증거는 학생을 알아볼 수 없는 익명 기록으로만 남긴다. ([`academy.md`](docs/design/academy.md) 결정 21~24)
5. **시계 통일** — "지금"은 항상 `Clock`(Asia/Seoul) 빈에서 얻는다. 테스트는 JVM 기본 시간대를 UTC로 두고 시계를 직접 옮겨, 서버 시간대에 기대는 코드를 잡아낸다.
6. **야간 근무** — 자정을 넘기는 근무는 출근한 날의 근무로 묶어 보여 주고, 급여는 분마다 실제 날짜로 나눠 휴일·야간 가산을 정확히 붙인다. ([`payroll.md`](docs/design/payroll.md) 3장)

## 로컬 실행

필요한 도구: JDK 21, Node.js, Docker, (시드 스크립트용) bash·curl

### 1. 환경변수 파일

```bash
cp .env.example .env
```

`.env`는 Git에 올라가지 않는다. 아래 세 비밀값은 기본값이 없어서 비어 있으면 백엔드가 기동하지 않는다.
각각 따로 생성해서 넣는다 (같은 값을 쓰지 않는다).

```bash
openssl rand -base64 32   # → JWT_SECRET
openssl rand -base64 32   # → VERIFICATION_CODE_SECRET (이메일 인증 코드 HMAC 키)
openssl rand -base64 32   # → STUDENT_PIN_SECRET (학원 학생 PIN HMAC 키)
```

로컬 MySQL·Redis 비밀번호도 기본값이 없다. 비어 있으면 `docker compose`가 실패한다. 마찬가지로 각각 생성한다.

```bash
openssl rand -hex 24   # → DB_PASSWORD (앱 계정)
openssl rand -hex 24   # → DB_ROOT_PASSWORD
openssl rand -hex 24   # → REDIS_PASSWORD
```

MySQL 비밀번호는 볼륨을 처음 만들 때만 적용된다. 이미 만든 볼륨의 비밀번호를 바꾸려면 볼륨을 지우고 다시 만들거나 `ALTER USER`로 바꾼다.
compose는 포트를 `127.0.0.1`에만 연다 (같은 네트워크의 다른 기기에서 접속할 수 없다).

### 2. MySQL·Redis·Mailpit

```bash
docker compose up -d
```

### 3. 백엔드 (http://localhost:8080)

```bash
./gradlew bootRun
```

기본 프로필 `local`이 프로젝트 루트의 `.env`를 읽는다. 테이블은 기동 시 Flyway가 만든다.

### 4. 웹 (http://localhost:5173)

```bash
cd web
npm install
npm run dev
```

개발 서버가 `/api` 요청을 백엔드로 넘긴다. 자세한 내용은 [`web/README.md`](web/README.md).

### 5. 메일 확인 (Mailpit, http://localhost:8025)

로컬에서는 메일을 실제로 보내지 않고 Mailpit에 쌓는다. 가입 인증 코드, 비밀번호 재설정 링크를 여기서 확인한다.

앱은 `MAIL_PORT`(로컬 `.env`는 `1025` 그대로)로 보내고, Mailpit의 호스트 포트는 `MAILPIT_SMTP_PORT`(기본 `1025`)로 따로 정한다.
운영에서는 실제 SMTP를 쓴다. 환경변수 목록과 실제 수신 확인 절차는 [`docs/deploy/mail.md`](docs/deploy/mail.md).

### 6. 테스트 계정 (시드 스크립트, ⚠️ 로컬 전용)

```bash
./scripts/seed-local.sh
```

"테스트 카페"와 이번 주 근무 일정, 아래 계정 5개를 만든다(약관 동의·이메일 인증까지). **로컬 개발용 값이며 운영에서는 쓰지 않는다.**

| 계정 | 역할 | 비밀번호 |
|---|---|---|
| `owner@hr-reward.local` | 사장 (OWNER) | `Test1234!` |
| `manager@hr-reward.local` | 매니저 (MANAGER) | `Test1234!` |
| `staff1@hr-reward.local` ~ `staff3@hr-reward.local` | 직원 (EMPLOYEE) | `Test1234!` |

지난달 근무·보상 데이터는 `./scripts/seed-history.sh`. 학원은 로그인 후 "매장·학원 만들기"에서 종류를 학원으로 고르면 된다. 자세한 내용은 [`scripts/README.md`](scripts/README.md).

## API 문서 (로컬)

`local` 프로필에서만 켜진다(운영 기본값은 꺼짐, 꺼져 있으면 문서 경로가 보안 설정에서도 열리지 않는다).

- Swagger UI: http://localhost:8080/swagger-ui/index.html
- OpenAPI JSON: http://localhost:8080/v3/api-docs

API는 도메인별 태그(인증·매장·근무표·출퇴근·급여·쿠폰·학생·태블릿·보호자 …)로 묶여 있고, 모든 4xx는 `ErrorResponse { code, message, errors[] }` 형식이다.

**Swagger로 써 보는 법**
1. `POST /api/v1/auth/login`을 실행해 응답의 `accessToken`을 복사한다 (이 요청에는 `X-Requested-With` 헤더 칸이 있다. 기본값 그대로 둔다)
2. 오른쪽 위 **Authorize** → `bearerAuth`에 토큰을 넣는다. 이후 요청에 `Authorization: Bearer …`가 붙는다
3. 쿠키를 쓰는 POST(재발급·로그아웃, 태블릿 API)는 `X-Requested-With` 헤더가 필요하다. 없으면 403 `A012`

## 테스트와 CI

```bash
./gradlew test              # 백엔드 (Docker 필요: Testcontainers로 MySQL·Redis를 띄운다)
cd web && npm test          # 웹 (Vitest)
cd web && npm run lint      # oxlint (브라우저 기본 창 금지, jsx-a11y 등)
```

- 규모(작성 시점): 백엔드 **1,094개**, 웹 **901개**(89개 파일)
- 백엔드 테스트는 JVM 기본 시간대를 UTC로 두고 돈다(운영 서버와 같게). 끝나면 `N tests, N passed, …` 한 줄 요약을 찍는다
- GitHub Actions(`.github/workflows/ci.yml`)가 PR과 main push마다 네 job을 돌린다
  - `secret-scan`: gitleaks로 전체 히스토리 비밀값 검사
  - `test`: `./gradlew test`
  - `web`: `npm ci` → lint → test → build
  - `e2e`: MySQL·Redis·Mailpit 서비스 컨테이너 + Playwright. 실패하면 리포트·트레이스·스크린샷·백엔드 로그를 artifact(`e2e-report`)로 올린다

### E2E 테스트 (Playwright)

```bash
docker compose up -d && cd web && npm run e2e
```

- 핵심 흐름 4개: 가입·이메일 인증·로그인 / 매장 근무표·출퇴근 / 학원 학생 등록·태블릿 PIN 등원 / 보호자 연결 코드 (`web/e2e/*.e2e.ts`)
- 위 한 줄이 백엔드와 웹을 알아서 띄운다. **개발 환경과 겹치지 않게** 백엔드는 포트 `8081` + 별도 스키마 `hr_reward_e2e`(빈 스키마에 Flyway가 생성), 웹은 빌드 결과를 `vite preview`(4173)로 띄운다. 개발 서버(8080·5173)가 켜져 있어도 된다
- 사전 조건: `.env`(로컬 실행 1단계), `npx playwright install chromium`(처음 한 번)
- 테스트 데이터는 테스트마다 API로 새로 만들고 서로 공유하지 않는다. 시작할 때 로컬 Redis의 요청 횟수 제한 키(`rl:*`)만 지운다(가입 IP 제한에 걸리지 않게)
- 지각·조퇴·야간처럼 시각에 따라 달라지는 판정은 E2E에서 보지 않고 백엔드 테스트(고정 시계)가 맡는다
- 실패하면 `web/test-results`에 트레이스·스크린샷·영상이 남는다. `npx playwright show-report`로 보고, `npm run e2e:ui`로 단계별 실행

## 문서

| 문서 | 내용 |
|---|---|
| [`docs/design/academy.md`](docs/design/academy.md) | 학원 기능 전체 설계: 테이블, 권한, 태블릿, 포인트, 보호자, 개인정보(동의·철회·파기), 결정 기록, 배포 체크리스트 |
| [`docs/design/payroll.md`](docs/design/payroll.md) | 급여 계산 규칙과 법 근거, 경계 상황 |
| [`docs/design/attendance-correction.md`](docs/design/attendance-correction.md) | 출퇴근 수정 요청·승인, 동시성 |
| [`docs/design/shift-swap.md`](docs/design/shift-swap.md) | 대타 요청 흐름 |
| [`docs/design/account-recovery.md`](docs/design/account-recovery.md) | 이메일 인증, 비밀번호 재설정, 요청 횟수 제한 |
| [`docs/design/httponly-cookie.md`](docs/design/httponly-cookie.md) | 리프레시 토큰 HttpOnly 쿠키 전환과 CSRF 방어 |
| [`docs/design/ui-refresh.md`](docs/design/ui-refresh.md) | 화면 구조와 공통 컴포넌트 |
| [`docs/deploy/mail.md`](docs/deploy/mail.md) | 메일 환경변수와 수신 확인 |
| [`scripts/README.md`](scripts/README.md) | 로컬 시드 스크립트 |
| [`web/README.md`](web/README.md) | 웹 환경변수와 개발 서버 |
