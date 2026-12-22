# 계정 복구·이메일 인증·약관 동의 설계안

- 브랜치: `feat/account-recovery` (main 최신에서 생성)
- 상태: 설계 확정. PR 1(백엔드: 메일, 요청 제한, 비밀번호 재설정) 구현
- 11장 "정해야 할 것" 13개는 모두 추천안으로 확정
- 검토 후 추가된 요구 2가지: 인증 코드 해시를 처음부터 HMAC-SHA256으로([3장](#3-redis-키-설계)), [배포 시 확인](#13-배포-시-확인) 절과 클라이언트 IP 처리 한곳 모으기(`ClientIpResolver`)
- 범위: 비밀번호 재설정, 이메일 인증(6자리 코드), 약관·개인정보 동의, 개발용 메일(Mailpit), 공통 요청 횟수 제한
- 범위 밖: 토큰 HttpOnly 쿠키 전환(#13), 소셜 로그인(#14), 실제 메일 서비스 연동(배포 때)

## 0. 현재 코드에서 확인한 것

- **리프레시 토큰 저장 방식** (`auth/repository/RefreshTokenRepository`)
  - `auth:refresh:{sha256(token)}` = userId, `auth:user:{userId}` = Set{tokenHash}
  - 사용자 전체 로그아웃 메서드는 아직 없다 → `deleteAllByUserId` 추가 필요
  - 토큰 생성(`SecureRandom` 32바이트 → Base64URL)과 `hash()`(SHA-256 hex)가 `AuthService` 안에 private/static으로 있다 → `global.auth.SecureTokens`로 꺼내 재사용
- **계정 존재 숨기기 선례**: `UserService.authenticate`가 없는 이메일에도 더미 BCrypt 비교를 한다. 같은 원칙을 재설정 요청에 적용
- **가입 API는 이미 계정 존재를 드러낸다**: `POST /auth/signup` → `409 U002 EMAIL_DUPLICATED`. 재설정만 숨겨도 의미는 있지만 완전하지 않음 (정할 것 6)
- **비밀번호 규칙**: `SignUpRequest`에 8~64자, `^[\x21-\x7E]+$`(BCrypt 72바이트 제한). 재설정에서도 같은 규칙 → 합성 애너테이션 `@ValidPassword`로 추출해 둘 다 사용
- **없는 것**: 메일 의존성, `@EnableAsync`, 클라이언트 IP 추출, 429 처리, `users.email_verified_at`
- **웹**: 로그인 화면에 "비밀번호 찾기" 링크가 이미 있고 `console.log`만 한다 (`web/src/pages/LoginPage.tsx:45`). 가입 성공 시 로그인 화면으로 이동(자동 로그인 없음)
- **테스트**: `TestcontainersConfiguration`이 MySQL·Redis 컨테이너를 띄운다. 리프레시 토큰 테스트는 `StringRedisTemplate`으로 직접 키를 확인
- `ClockConfig`의 `Clock` 빈이 있어 시각은 이걸로 (테스트에서 고정 가능)
- 최신 마이그레이션: V9 → 이번 변경은 **V10 하나**

## 1. API 목록

| 메서드 | 경로 | 인증 | 요청 | 응답 |
|---|---|---|---|---|
| POST | `/api/v1/auth/password-reset/request` | 불필요 | `{ email }` | **항상** `202` 빈 본문. 429만 예외 |
| POST | `/api/v1/auth/password-reset/confirm` | 불필요 | `{ token, newPassword }` (`@ValidPassword`) | `204`. 토큰 무효 `400 A004` |
| POST | `/api/v1/auth/signup` (변경) | 불필요 | 기존 + `agreedTerms: [{ type, version }]` | 기존과 같음 `201 { userId }`. 커밋 후 인증 코드 메일 발송 |
| POST | `/api/v1/auth/email-verification/send` | 필요 | 없음 | `202`. 이미 인증 `409 A005`, 제한 `429` |
| POST | `/api/v1/auth/email-verification/verify` | 필요 | `{ code }` (`^\d{6}$`) | `204`. 불일치 `400 A006`, 만료·횟수 초과 `400 A007`, 이미 인증 `409 A005` |
| GET | `/api/v1/terms` | 불필요 | - | `200 [{ type, version, title, required, effectiveAt }]` (현재 시행 중인 약관) |
| GET | `/api/v1/users/me` (변경) | 필요 | - | 기존 + `emailVerified: boolean` |

- `SecurityConfig` permitAll에 `POST /api/v1/auth/password-reset/**`, `GET /api/v1/terms` 추가
- 재설정 요청은 **조회부터 메일 발송까지 전부 비동기**로 넘기고 바로 202를 준다 (요청 제한 검사만 동기). 그래서 계정 유무에 따른 DB·Redis 작업 차이가 응답 시간에 전혀 나타나지 않는다
- 토큰은 항상 POST 본문으로 받는다 (쿼리스트링 금지 → 서버 접근 로그에 안 남음)

### 처리 흐름

**재설정 요청**
1. 이메일별·IP별 요청 제한 검사 (초과 시 429. 계정 유무와 무관하게 똑같이 적용되므로 정보 노출 없음)
2. `BackgroundTaskRunner`에 작업 제출 후 즉시 202
3. (비동기) `UserService`로 ACTIVE 사용자 조회 → 없으면 종료(로그 debug, 이메일 원문은 로그에 안 남김)
4. 토큰 생성 → Lua 스크립트로 원자적으로: 이전 토큰 삭제 + 새 토큰 저장 + 사용자 포인터 갱신
5. 메일 발송: `{WEB_BASE_URL}/reset-password#token=...` (6-3 토큰 유출)

**재설정 확인**
1. IP별 요청 제한
2. `GETDEL auth:pwreset:{hash}` → 없으면 `400 A004` (검증은 `@Valid`가 먼저 하므로 비밀번호 규칙 위반이면 토큰을 소비하지 않음)
3. 트랜잭션: ACTIVE 사용자 로드 → `user.changePassword(encoded)`, 미인증이면 `user.verifyEmail(now)` (링크를 받았다 = 이메일 소유 증명)
4. 같은 메서드 안에서(커밋 전) 사용자 포인터 키 삭제 + `refreshTokenRepository.deleteAllByUserId(userId)`
   - 커밋 전에 지우는 이유: DB 커밋이 실패해도 결과는 "로그아웃만 됨"으로 안전한 쪽. 반대 순서면 비밀번호는 바뀌고 기존 세션이 살아남을 수 있다
5. 커밋 후 "비밀번호가 변경되었어요" 알림 메일 (정할 것 5)

**이메일 인증**
- 가입 트랜잭션 커밋 후 코드 메일 발송 (가입이 롤백되면 안 나감)
- 재발송: 새 코드로 덮어씀(시도 횟수도 초기화) → 이전 코드 자동 무효
- 확인: Lua 스크립트로 원자적 비교 (동시 오답 요청이 시도 횟수를 건너뛰지 못하게)
  - 키 없음 → A007 / 일치 → 키 삭제, OK / 불일치 → `attempts+1`, 5 도달 시 키 삭제 → A006 (5번째면 A007)
- 성공 시 `user.verifyEmail(now)`

## 2. DB 변경과 Flyway (`V10__account_recovery.sql`)

### `users`
| 변경 | 내용 |
|---|---|
| `email_verified_at DATETIME(6) NULL` 추가 | NULL = 미인증 |
| 백필 | `UPDATE users SET email_verified_at = created_at` — 기존 계정(로컬 테스트 계정)은 인증된 상태로 |

엔티티 도메인 메서드: `verifyEmail(LocalDateTime)`(이미 인증이면 `A005`), `changePassword(String encoded)`, `isEmailVerified()`

### `terms` (약관 버전 목록)
| 컬럼 | 내용 |
|---|---|
| `id` | PK |
| `type VARCHAR(30)` | `SERVICE`(이용약관), `PRIVACY`(개인정보 수집·이용) |
| `version VARCHAR(20)` | 시행일 형식 `2026-12-15` (읽기 쉬움, 정렬 가능) |
| `title VARCHAR(100)` | |
| `required BOOLEAN` | 이번엔 둘 다 true |
| `effective_at DATETIME(6)` | 시행 시각. 현재 약관 = 타입별 `effective_at <= now` 중 최신 |
| `created_at` | |
| 제약 | `UNIQUE(type, version)` |

V10에서 두 약관 v1을 INSERT. 약관 개정 = 새 마이그레이션으로 새 버전 INSERT.

### `user_terms_agreements`
| 컬럼 | 내용 |
|---|---|
| `id`, `user_id FK`, `terms_id FK` | |
| `agreed_at DATETIME(6)` | `Clock` 기준 |
| 제약·인덱스 | `UNIQUE(user_id, terms_id)`, `INDEX(terms_id)` |

- "어떤 버전에 언제 동의했나" = 행 하나. 버전마다 행이 쌓이므로 이력이 남는다
- 재동의 구조: 사용자별로 "현재 필수 약관 중 동의 행이 없는 것"을 조회하면 미동의 목록. 이번엔 테이블과 조회 메서드까지만, 재동의 API·화면은 첫 개정 때 (정할 것 3)
- 패키지: 새 도메인 `terms` (controller/service/repository/domain/dto). 가입 시 `AuthService.signUp` → `TermsService.recordSignUpAgreements(userId, agreedTerms)` 호출 (같은 트랜잭션)
- 가입 검증: 현재 필수 약관 각각에 대해 같은 type+version이 `agreedTerms`에 있어야 함
  - 타입 누락 → `400 A009`
  - 버전 불일치(가입 화면을 열어둔 사이 약관 개정) → `409 A010`, 웹은 약관 다시 불러오기
- 기존 사용자: 동의 행을 만들지 않는다 (동의를 꾸며내지 않음). 기존 계정은 전부 로컬 테스트 데이터이고 운영 DB는 새로 시작하므로 영향 없음

## 3. Redis 키 설계

| 키 | 값 | TTL | 용도 |
|---|---|---|---|
| `auth:pwreset:{sha256(token)}` | userId | 30분 | 재설정 토큰. `GETDEL`로 1회용 |
| `auth:pwreset:user:{userId}` | tokenHash | 30분 | 이전 토큰 무효화용 포인터. 새 요청 시 Lua로 이전 토큰 키 삭제 |
| `auth:email-verify:{userId}` | Hash `{ codeHash, attempts }` | 10분 | 인증 코드. 재발송 시 덮어씀 |
| `auth:refresh:*`, `auth:user:{userId}` | (기존) | (기존) | 비밀번호 변경 시 `auth:user` Set의 토큰 전부 + Set 삭제 (Lua 원자 처리) |
| `rl:{policy}:{sha256(id)}` (policy 이름에 기준 포함, 예: `password_reset_request_email`) | 카운터 | 윈도 길이 | 요청 제한. 이메일·IP 원문을 키에 안 남기려고 해시 |

- 코드 해시: **`HMAC-SHA256(key = VERIFICATION_CODE_SECRET, msg = userId + ":" + code)`**, 비교는 `MessageDigest.isEqual`
  - 6자리 코드는 10^6가지라 평문 SHA-256이면 Redis가 유출됐을 때 1초 안에 역산된다. 서버 비밀키가 없으면 역산할 수 없게 HMAC으로 처음부터 저장
  - 키는 새 환경변수 `VERIFICATION_CODE_SECRET`(Base64, 디코딩 후 32바이트 이상). JWT 비밀키와 분리(한 키가 새도 다른 용도는 안전). 기본값 없음: 미설정 시 기동 실패 (`JWT_SECRET`과 같은 방식)
  - 테스트는 `src/test/resources/config/application.yaml`에 테스트 전용 더미 키
  - `.env.example`에는 항목 이름만. 로컬 값 생성 방법(`openssl rand -base64 32`)은 README에 (루트 README가 아직 없어 PR 3에서 만든다)
  - 키 교체 시 그 순간 발급돼 있던 코드(최대 10분)만 무효가 되고 사용자는 재발송하면 되므로, 키 버전 관리는 두지 않음
- 재설정 토큰: 256비트라 SHA-256만으로 충분 (리프레시 토큰과 동일)

## 4. 메일 발송

- 의존성: `spring-boot-starter-mail`
- `docker-compose.yml`에 Mailpit 추가
  ```yaml
  mailpit:
    image: axllent/mailpit:latest
    container_name: hr-reward-mailpit
    restart: unless-stopped
    ports:
      - "${MAIL_SMTP_PORT:-1025}:1025"
      - "${MAILPIT_UI_PORT:-8025}:8025"
  ```
- 설정 (`application.yaml`, 값은 환경변수)
  ```yaml
  spring.mail:
    host: ${MAIL_HOST:localhost}
    port: ${MAIL_PORT:1025}
    username: ${MAIL_USERNAME:}
    password: ${MAIL_PASSWORD:}
    properties.mail.smtp: { auth: ${MAIL_SMTP_AUTH:false}, starttls.enable: ${MAIL_STARTTLS:false}, connectiontimeout: 5000, timeout: 5000, writetimeout: 5000 }
  app:
    mail:
      from: ${MAIL_FROM:HR Reward <no-reply@hr-reward.local>}
      web-base-url: ${WEB_BASE_URL:http://localhost:5173}
    async.enabled: true   # 테스트는 false
  ```
  `.env.example`에 `MAIL_HOST, MAIL_PORT, MAIL_USERNAME, MAIL_PASSWORD, MAIL_SMTP_AUTH, MAIL_STARTTLS, MAIL_FROM, WEB_BASE_URL` 항목만 추가 (값 비움/로컬 기본값만)
- 구조 (`global.mail`)
  - `MailMessage` record (to, subject, html). `toString()`에서 본문 제외 (토큰·코드가 로그에 안 찍히게)
  - `EmailSender` 포트 → `SmtpEmailSender`(JavaMailSender, `MimeMessageHelper` UTF-8 HTML). Spring의 `MailSender`와 이름이 겹치지 않게 `EmailSender`
  - `MailDispatcher.send(MailMessage)`: 트랜잭션이 활성이면 `TransactionSynchronization.afterCommit`에서, 아니면 즉시 `BackgroundTaskRunner`에 제출. 예외는 잡아서 `log.warn`(수신자 마스킹 `h***@gmail.com`) — 사용자 응답에 영향 없음
  - `global.async.BackgroundTaskRunner`: 내부 `ThreadPoolTaskExecutor`(core 2, max 4, queue 100, 거부 시 로그 후 버림, 종료 시 10초 대기). 스레드 풀을 빈으로 노출하지 않는다: `Executor` 빈이 있으면 Spring Boot 기본 `applicationTaskExecutor`가 만들어지지 않기 때문. `app.async.enabled=false`면 호출 스레드에서 바로 실행
  - 템플릿: `MailTemplates` 클래스에 Java 텍스트 블록 + `HtmlUtils.htmlEscape(name)`. 템플릿 엔진 의존성은 추가 안 함
  - 메일 3종: 비밀번호 재설정 링크 / 인증 코드 / 비밀번호 변경 알림 (한국어, 간단 HTML, "본인이 요청하지 않았다면 무시하세요")
- 테스트: `TestcontainersConfiguration`에 메모리에 쌓는 `RecordingEmailSender`(@Primary), 테스트 설정 `app.async.enabled=false` → 실제 SMTP 없이, 대기 없이 검증. `SmtpEmailSender` 자체는 GreenMail로 한 번 검증 (정할 것 8)

## 5. 요청 횟수 제한 (공통 구조, `global.ratelimit`)

- `RateLimitPolicy` enum: `(limit, window)` 보유
- `RateLimiter.check(policy, key)`: 고정 윈도. Lua `INCR` → 처음이면 `PEXPIRE` → 초과 시 `PTTL`로 남은 시간 계산 → `RateLimitExceededException(retryAfterSeconds)` (BusinessException 하위)
- `GlobalExceptionHandler`: `429 C008` + `Retry-After` 헤더
- 클라이언트 IP: **`global.web.ClientIpResolver` 한 곳에서만** 구한다. 컨트롤러는 이걸로 IP를 구해 서비스에 넘기고, 다른 곳에서 `getRemoteAddr()`·`X-Forwarded-For`를 직접 읽지 않는다
  - 구현은 `request.getRemoteAddr()`만 반환. 프록시 뒤에서 실제 IP로 바꾸는 일은 Tomcat `RemoteIpValve`(`server.forward-headers-strategy=native` + 신뢰 프록시 목록)가 맡는다 → 배포 때 **설정만** 바꾸면 된다 ([13장](#13-배포-시-확인))
  - `X-Forwarded-For`를 코드에서 직접 파싱하지 않는 이유: 아무 클라이언트나 이 헤더를 보낼 수 있어서, 신뢰할 프록시에서 온 요청인지 확인하지 않고 쓰면 IP를 마음대로 바꿔 제한을 피할 수 있다
  - 나중에 Cloudflare 전용 헤더(`CF-Connecting-IP`) 같은 다른 방식이 필요해도 이 클래스나 설정만 바뀐다
- 키는 `rl:{policy}:{sha256(값)}`, 값은 소문자·trim 후 해시. 기준(이메일·IP·사용자)은 정책 이름에 넣는다(`PASSWORD_RESET_REQUEST_EMAIL`, `..._IP`)

| 정책 | 이메일/사용자별 | IP별 |
|---|---|---|
| `PASSWORD_RESET_REQUEST` | 이메일당 3회/1시간 | 20회/1시간 |
| `PASSWORD_RESET_CONFIRM` | - | 20회/1시간 |
| `EMAIL_CODE_SEND` | 사용자당 1회/60초 + 5회/1시간 | 20회/1시간 |
| `EMAIL_CODE_VERIFY` | 사용자당 10회/1시간 | 50회/1시간 |
| `SIGN_UP` | - | 10회/1시간 (가입도 임의 주소로 메일을 보내므로) |

- 같은 정책에 윈도가 둘(60초+1시간)이면 정책을 두 개로 나눠 둘 다 검사
- **#12 적용 추천: 이번 범위 밖, 바로 다음 작은 PR.** 이번 구조로 `STORE_JOIN` 정책 하나 + `StoreMemberService.join`에서 호출 + 테스트면 끝나므로 재사용성 검증용으로 좋고, 이번 PR 리뷰 범위는 계정 기능에 집중시킨다. "연속 I004 실패 기준 차단"도 같은 리미터(실패 시에만 카운트)로 가능

## 6. 보안 고려사항

### 6-1. 계정 열거
- 재설정 요청: 항상 같은 202 + 처리 전체 비동기 → 본문·상태코드·응답 시간 모두 동일
- 요청 제한은 계정 유무와 무관하게 이메일 키로 적용 → 429도 정보가 아님
- 재설정 확인 에러는 토큰에 대한 것뿐 (`A004` 하나로 통일: 없음·만료·사용됨 구분 안 함)
- 남는 구멍: 가입 API의 `409 U002`. 이번엔 유지하고 `SIGN_UP` IP 제한으로 대량 확인만 완화 (정할 것 6)

### 6-2. 무작위 대입
- 재설정 토큰 256비트: 대입 불가능. 그래도 IP 제한
- 인증 코드 10^6: 코드당 5회 → 코드 무효, 재발송 5회/시간, 확인 10회/시간 → 시간당 최대 10번 추측 (성공 확률 0.001%)
- Redis 유출 시 오프라인 역산: 코드 해시가 HMAC이라 `VERIFICATION_CODE_SECRET` 없이는 불가능 (3장)
- IP별 제한은 프록시 뒤에서 실제 IP를 구해야 의미가 있다 ([13장](#13-배포-시-확인))
- 로그인 자체의 대입 제한은 이번 범위 밖 (같은 리미터로 후속 가능, 이슈로 남김)

### 6-3. 토큰 유출 (재설정 페이지)
추천 조합:
1. **링크를 프래그먼트로**: `/reset-password#token=...` — 프래그먼트는 브라우저가 서버로 보내지 않으므로 웹 서버·CDN·프록시 접근 로그와 `Referer`에 절대 안 들어간다 (정할 것 1: 요청서는 `?token=`이었음)
2. 페이지 진입 즉시 토큰을 메모리(React state)와 `sessionStorage`(새로고침 대비, 탭 닫으면 삭제)로 옮기고 `history.replaceState(null, '', '/reset-password')`로 주소창·방문 기록에서 제거. 성공·실패 시 `sessionStorage` 삭제
3. `index.html`에 `<meta name="referrer" content="no-referrer">` (SPA 전체. 외부 링크로 우리 주소가 새지 않음). 배포 시 웹 서버에도 `Referrer-Policy: no-referrer` 헤더
4. 재설정 페이지는 외부 리소스(외부 폰트·분석 스크립트) 없이 렌더. 구현 때 현재 폰트 로딩 경로 확인
5. API는 토큰을 POST 본문으로만 받음. 서버는 요청 본문을 로그에 남기지 않음 (`MailMessage.toString()`도 본문 제외)
6. 메일함에 링크가 남는 위험 → 30분 만료 + 1회용 + 새 요청 시 이전 토큰 무효로 제한

- `?token=`을 유지한다면 2~5는 같고, 1 대신 "서버 접근 로그에서 `/reset-password` 쿼리 마스킹"이 배포 설정에 추가로 필요

### 6-4. 메일 폭탄
- 재설정: 이메일 키 기준 3회/시간 → 피해자 주소로 보낼 수 있는 양이 IP를 바꿔도 제한됨
  - 대가: 누군가 남의 이메일로 3번 요청하면 그 사람은 1시간 동안 재설정을 요청할 수 없다. 이미 받은 메일의 마지막 링크는 유효하므로 수용
- 인증 코드: 로그인한 본인 주소로만, 60초 쿨다운 + 5회/시간
- 가입: 임의 주소로 1통 보낼 수 있음 → IP당 10회/시간. 같은 주소는 unique 제약으로 1번만
- 실패한 발송은 재시도하지 않음 (사용자가 재요청)

### 6-5. 그 밖
- 비밀번호 변경 시 모든 리프레시 토큰 삭제. ~~액세스 토큰은 최대 30분 유효로 남음~~ → 이슈 #39에서 세션 세대(`users.session_generation` + Redis `auth:gen:{userId}`)로 리프레시·액세스 토큰 모두 즉시 무효 (정할 것 4)
- 탈퇴(`WITHDRAWN`) 사용자는 없는 계정과 똑같이 처리
- 인증 코드·토큰 비교는 상수 시간 비교 (`MessageDigest.isEqual`) — 토큰은 해시 키 조회라 해당 없음

## 7. 새 ErrorCode

| 코드 | 이름 | 상태 | 메시지 |
|---|---|---|---|
| C008 | `TOO_MANY_REQUESTS` | 429 | 요청이 너무 많습니다. 잠시 후 다시 시도해 주세요. (+`Retry-After`) |
| A004 | `INVALID_RESET_TOKEN` | 400 | 비밀번호 재설정 링크가 만료되었거나 이미 사용되었습니다. 다시 요청해 주세요. |
| A005 | `EMAIL_ALREADY_VERIFIED` | 409 | 이미 인증된 이메일입니다. |
| A006 | `VERIFICATION_CODE_MISMATCH` | 400 | 인증 코드가 올바르지 않습니다. |
| A007 | `VERIFICATION_CODE_EXPIRED` | 400 | 인증 코드가 만료되었거나 입력 횟수를 초과했습니다. 새 코드를 받아 주세요. |
| A008 | `EMAIL_NOT_VERIFIED` | 403 | 이메일 인증 후 이용할 수 있습니다. |
| A009 | `TERMS_AGREEMENT_REQUIRED` | 400 | 필수 약관에 동의해 주세요. |
| A010 | `TERMS_VERSION_OUTDATED` | 409 | 약관이 변경되었습니다. 새 약관을 확인하고 다시 동의해 주세요. |

## 8. 미인증 사용자 이용 범위

| 안 | 내용 | 평가 |
|---|---|---|
| A. 전부 차단 | 인증 전 로그인 불가 | 알바생 첫 출근에 부담. 메일 지연 시 출근 기록 못 함 |
| B. 직원 기능 허용, 매장 생성만 차단 | 가입 신청·출퇴근·쿠폰 조회 가능, **매장 생성**은 인증 필요 + 배너 안내 | **추천** |
| C. 전부 허용 + 배너 | 인증은 권유만 | 가장 편하지만 잘못된 이메일의 사장님 계정이 생김 → 비밀번호 분실 시 매장 데이터 복구 불가 |
| D. 유예 기간 | 가입 N일 후 차단 | 서버 시간 기준 상태 관리 필요, 지금 규모엔 과함 |

B 추천 이유: 이메일이 실제로 필요한 곳은 "계정 복구"이고, 복구 실패의 피해가 큰 쪽은 매장 데이터를 가진 사장님. 사장님은 가입 직후 바로 출근할 일이 없어 1분 인증이 부담이 적다. 구현은 `StoreService.create`에서 `UserService.isEmailVerified` 확인 → `403 A008`.

### 8.1 변경 (PR #76): 가입 → 인증 → 이용

B안을 버리고 **인증을 마치기 전에는 서비스를 쓸 수 없게** 바꿨다 (로그인은 된다: 인증 코드 입력 화면을 보려면 로그인 상태가 필요). 잘못된 이메일로 만든 계정이 매장·직원 데이터를 쌓기 전에 막는다.

| 구분 | 인증 전 허용 | 그 밖 |
|---|---|---|
| 서버 | `GET /api/v1/users/me`, `/api/v1/auth/email-verification/**`(코드 발송·확인), 로그인·재발급·로그아웃·`logout-all`, 약관 조회, 비밀번호 재설정 | 모든 사용자 API `403 A008` (학원 태블릿 `/api/v1/kiosk/**`는 대상 아님) |
| 웹 | `/verify-email`(로그인만 확인), 로그인 전 화면 | `/stores` 아래 모든 화면 → `/verify-email?next=<원래 주소>` |

- **판단 방식**: 액세스 토큰의 `ev`(이메일 인증 여부) 클레임. `login`·`reissue`가 DB에서 읽어 넣고, `JwtAuthenticationFilter`가 `ev=true`일 때만 `ROLE_VERIFIED`를 준다. `ROLE_USER`만 있는 사용자가 막히면 `JwtAuthenticationEntryPoint`가 `A008`로 응답. 요청마다 DB·Redis를 조회하지 않는다
- **클레임 없는 토큰은 미인증**. 인증은 `false → true`로만 바뀌므로 낡은 토큰은 더 막는 쪽으로만 틀린다
- **웹 복구**: API가 `403 A008`이면 한 번 재발급하고 한 번만 다시 보낸다 (다른 탭에서 인증한 경우 등). 그래도 `A008`이면 사용자 정보를 다시 불러와 라우트 가드(`RequireVerifiedEmail`)가 인증 화면으로 보낸다. 인증 화면은 인증 성공 직후 재발급한다
- **가입 화면**: 성공하면 바로 로그인(로그인 유지 끔)해 인증 화면으로. 자동 로그인이 실패하면 로그인 화면
- `StoreService.create`의 인증 검사, 미인증 배너, 매장 만들기 화면의 인증 안내는 삭제

## 9. 화면 목록 (웹)

| 경로 | 화면 | 내용 |
|---|---|---|
| `/forgot-password` | 비밀번호 찾기 | 이메일 입력 → "입력한 주소로 가입된 계정이 있으면 재설정 메일을 보냈어요. 30분 안에 링크를 눌러 주세요" (항상 같은 문구). 429면 "N분 후 다시" |
| `/reset-password` | 비밀번호 재설정 | 프래그먼트 토큰 처리(6-3) → 새 비밀번호 + 확인 → 성공 시 `/login`(state `passwordReset`) "비밀번호가 바뀌었어요. 모든 기기에서 로그아웃되었어요". `A004`면 "링크 만료" + 다시 요청 버튼. 토큰 없이 진입해도 같은 안내 |
| `/verify-email` | 인증 코드 입력 (RequireAuth) | 6자리 입력(`inputMode="numeric"`, `autoComplete="one-time-code"`), 재발송 버튼(60초 카운트다운), ~~"나중에 하기" → `/stores`~~ → "다른 계정으로 로그인"(로그아웃 후 `/login`, 8.1) |
| `/signup` (변경) | 약관 체크 | "전체 동의" + 필수 2개 체크박스 + "보기" 링크(새 탭, 입력 중인 폼 유지). 필수 미체크면 제출 비활성. `GET /terms`로 받은 버전을 그대로 전송. 성공 시 ~~로그인 화면에 "인증 코드를 메일로 보냈어요"~~ → 바로 로그인해 `/verify-email`로 (8.1) |
| `/terms`, `/privacy` | 약관·개인정보 처리방침 | 정적 페이지. 상단 "법률 검토 전 초안입니다" 배너, 버전·시행일 표시. 내용은 서비스 정의·회원 의무·책임 제한 / 수집 항목(이름·이메일·휴대폰·출퇴근 기록, 요청 제한용 IP 해시 단기 보관)·목적·보유 기간·위탁(메일 발송, 배포 시 확정)·이용자 권리 |
| 앱 공통 | ~~미인증 배너~~ | ~~`AppShell` 상단 "이메일 인증이 필요해요 [인증하기]"~~ → 삭제. 인증 전이면 `/stores` 아래 화면에 들어갈 수 없다 (8.1) |
| `/login` (변경) | 링크 연결 | "비밀번호 찾기" → `/forgot-password`, 재설정 완료 안내 |
| 공통 | 429 처리 | `errorMessage.ts`에서 `Retry-After`로 "N분 후 다시 시도해 주세요" |

## 10. 테스트 계획

**백엔드** (Testcontainers MySQL·Redis, `RecordingEmailSender`, `app.async.enabled=false`, 고정 `Clock`)
- 재설정 요청
  - 있는 계정: 메일 1통, 링크에 토큰, Redis에는 해시 키만 있고 원문 없음, TTL ≈ 30분
  - 없는 계정·탈퇴 계정: 메일 0통, 응답 본문·상태 동일 (컨트롤러 테스트)
  - 두 번 요청 → 첫 토큰으로 confirm 실패, 두 번째는 성공
- 재설정 확인
  - 비밀번호 변경되어 새 비밀번호로 로그인 성공, 기존 비밀번호 실패
  - 그 사용자의 리프레시 토큰 전부 reissue 실패, `auth:user:{id}` 삭제, 다른 사용자 토큰은 유지
  - 같은 토큰 두 번 → 두 번째 `A004`. 동시 2요청 → 한 건만 성공
  - 규칙 위반 비밀번호 → 400이고 토큰은 남아 있음
  - 미인증 사용자면 `email_verified_at` 기록, 변경 알림 메일
- 이메일 인증
  - 가입 커밋 후 코드 메일. 가입 실패(중복 이메일) 시 메일 없음
  - 맞는 코드 → 인증됨. 오답 5회 → 이후 맞는 코드도 `A007`. 만료(키 TTL) → `A007`
  - 재발송 → 이전 코드 무효. 60초 안 재발송 → 429
  - 동시 오답 10건 → attempts 정확히 집계 (Lua 원자성)
  - Redis에 저장된 해시가 평문 SHA-256(userId:code)와 다르고, 같은 코드라도 키가 다르면 해시가 달라짐 (HMAC 적용 확인)
  - ~~미인증 사용자 매장 생성 → `403 A008`, 인증 후 성공~~ → 8.1: 인증 전 허용 API는 통과, 나머지 `403 A008`, 재발급 후 통과 (`EmailVerificationGateTest`)
- 약관: 필수 누락 `A009`, 옛 버전 `A010`, 정상 가입 시 행 2개 + `agreed_at` = 고정 Clock
- 요청 제한: 한도 경계(N번째 통과, N+1번째 429), 짧은 윈도 정책으로 만료 후 초기화, 이메일·IP 키 분리, 응답에 `Retry-After`
- `ClientIpResolver`: `forward-headers-strategy=native` + 신뢰 프록시 설정에서 신뢰 프록시가 보낸 `X-Forwarded-For`는 반영되고, 신뢰하지 않는 주소가 보낸 헤더는 무시되는지 (MockMvc `remoteAddr` 조작)
- 메일: 트랜잭션 롤백 시 미발송, `EmailSender` 예외 시 API 응답 정상 + 로그, `SmtpEmailSender` GreenMail로 UTF-8 제목·HTML 본문 확인
- `RefreshTokenRepository.deleteAllByUserId` 단위 테스트
- 기존 테스트 영향: 테스트에서 만든 사용자가 매장을 만드는 경우 인증 상태가 필요 → 테스트 픽스처에서 `verifyEmail` 호출

**웹** (vitest)
- 프래그먼트 토큰 추출 + 주소 정리 함수
- 약관 체크 상태(전체 동의 ↔ 개별) 로직
- `Retry-After` → 문구 변환
- 6자리 코드 입력 정리(숫자만, 붙여넣기)

**수동**: `docker compose up -d` → bootRun → 웹에서 가입 → Mailpit(http://localhost:8025)에서 코드 확인 → 인증 / 비밀번호 찾기 → 링크 → 변경 → 다른 브라우저 세션 로그아웃 확인

**시드 스크립트**: 가입 후 Mailpit API(`/api/v1/search?query=to:...`)에서 코드를 읽어 인증 호출. 약관 동의 필드 추가. 재실행 시 이미 인증이면 `409 A005` 허용 (정할 것 7)

## 11. 정해야 할 것 (모두 추천안으로 확정)

| # | 항목 | 결정 |
|---|---|---|
| 1 | 재설정 링크 형식 | **`#token=` 프래그먼트**. `?token=`은 접근 로그 마스킹이 추가로 필요 |
| 2 | 미인증 사용자 범위 | ~~B: 매장 생성만 인증 필요 + 배너~~ → **인증 전엔 내 정보·인증 코드·로그인/로그아웃류만** (PR #76, 8.1) |
| 3 | 기존 사용자 약관 | **동의 행 백필 안 함**. 재동의 API·화면은 첫 약관 개정 때 (그때 동의 행 없는 사용자도 함께 처리됨) |
| 4 | 비밀번호 변경 후 액세스 토큰 | ~~30분 잔존 수용~~ → **즉시 무효로 변경 (이슈 #39)**. `iat` 비교 대신 세션 세대를 토큰에 담아 요청마다 비교 (`SessionService`) |
| 5 | 비밀번호 변경 알림 메일 | **보냄** (탈취 시 본인이 알아챌 수 있게) |
| 6 | 가입 API의 이메일 중복 409 | **이번엔 유지** + 가입 IP 제한. 완전히 막으려면 "이메일 인증 먼저, 가입은 나중" 흐름이 필요해 범위가 커짐 |
| 7 | 시드 계정 인증 | **Mailpit API로 코드 읽기** (운영에 개발용 우회 API를 만들지 않음). 대안: `docker exec mysql UPDATE` |
| 8 | GreenMail 테스트 의존성 | **추가** (testImplementation만, SMTP 발송 코드 실제 검증) |
| 9 | #12 적용 | **다음 작은 PR로 분리** |
| 10 | 재설정 성공 시 이메일 인증 처리 | **인증됨으로 기록** (링크 수신 = 소유 증명) |
| 11 | 요청 제한 수치 | 5장 표대로 |
| 12 | 약관 동의 시 IP·UA 저장 | **저장 안 함** (수집 항목 최소화. 필요하면 컬럼 추가 마이그레이션) |
| 13 | 가입 후 흐름 | **지금처럼 로그인 화면으로** + 안내 문구. 자동 로그인은 #13 쿠키 전환 때 함께 검토 |

## 12. PR 나누기

| PR | 브랜치 | 내용 |
|---|---|---|
| 1 백엔드 | `feat/account-recovery` | 설계 문서, Mailpit·메일 기반(`global.mail`), 요청 제한(`global.ratelimit`, C008, Retry-After), `SecureTokens` 추출, `@ValidPassword`, 비밀번호 재설정 API, 전체 로그아웃, `ClientIpResolver`. DB 변경 없음. `.env.example` 추가 항목은 PR 본문에 적고 사용자가 직접 넣음 |
| 2 웹 | `feat/account-recovery-web` | 비밀번호 찾기·재설정 화면, 로그인 링크 연결, 429 안내, referrer 메타 |
| 3 백엔드 | `feat/email-verification` | V10(email_verified_at·terms·user_terms_agreements), 가입 API 약관 필드, 이메일 인증 API, `/users/me` emailVerified, 매장 생성 인증 확인, 가입 IP 제한, 시드 스크립트, 코드 HMAC 키 `VERIFICATION_CODE_SECRET`, 루트 README(로컬 실행·비밀값 생성 방법) |
| 4 웹 | `feat/email-verification-web` | 가입 약관 체크, `/terms`·`/privacy`, `/verify-email`, 미인증 배너·매장 생성 안내 |

- PR 3은 가입 API가 `agreedTerms` 필수로 바뀌어 기존 웹 가입이 깨진다 → **PR 3과 4는 연달아 머지** (또는 PR 4 웹을 먼저 머지: Jackson이 모르는 필드를 무시하므로 서버보다 먼저 보내도 안전. 다만 `GET /terms`가 없으니 PR 3 머지 전엔 웹 가입 화면이 약관을 못 불러옴 → 연달아 머지가 단순)
- 이후: #12 (`STORE_JOIN` 정책) 작은 PR

## 13. 배포 시 확인

홈서버 앞에 Cloudflare Tunnel이나 Nginx를 둘 예정이다. **그대로 두면 앱이 보는 접속 주소(`getRemoteAddr()`)가 모두 프록시 주소(예: `127.0.0.1`)가 된다.** 그러면 IP별 요청 제한이 전체 사용자를 한 IP로 세어, 한 사람이 한도를 채우면 모두가 429를 받는다.

체크리스트:
- [ ] **신뢰할 프록시에서 온 `X-Forwarded-For`만 쓰도록 설정한다.** 앱 코드는 바꾸지 않고 설정만 추가한다 (`ClientIpResolver`는 `getRemoteAddr()`만 읽고, 그 값을 Tomcat `RemoteIpValve`가 바꿔 준다)
  ```yaml
  # application-prod.yaml (예시)
  server:
    forward-headers-strategy: native
    tomcat:
      remoteip:
        # 바로 앞 프록시 주소만 정규식으로. 이 주소에서 온 요청의 X-Forwarded-For만 믿는다
        internal-proxies: '127\.0\.0\.1|0:0:0:0:0:0:0:1'
        remote-ip-header: x-forwarded-for
        protocol-header: x-forwarded-proto
  ```
  - `RemoteIpValve`는 `X-Forwarded-For`를 오른쪽부터 읽어 신뢰 프록시가 아닌 첫 주소를 클라이언트 IP로 쓴다. 클라이언트가 헤더에 가짜 주소를 넣어도 맨 왼쪽에 붙을 뿐이라 무시된다
- [ ] **Cloudflare Tunnel**: `cloudflared`가 같은 호스트에서 앱에 접속하면 바로 앞 주소는 `127.0.0.1`. Cloudflare가 `X-Forwarded-For`와 `CF-Connecting-IP`에 방문자 IP를 넣는다. 실제 값을 로그로 한 번 확인하고, 필요하면 `remote-ip-header: cf-connecting-ip`로 바꾼다 (`cloudflared`가 다른 컨테이너면 그 네트워크 대역을 `internal-proxies`에 추가)
- [ ] **Nginx**: `proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;`, `proxy_set_header X-Forwarded-Proto $scheme;`. Nginx가 Docker 컨테이너면 Docker 네트워크 대역(예: `172\.18\.\d+\.\d+`)을 `internal-proxies`에 넣는다. 넓은 대역(`10.*` 전체 등)은 넣지 않는다
- [ ] **앱 포트(8080)는 외부에 직접 열지 않는다.** 프록시를 거치지 않고 들어오는 경로가 있으면 그 경로의 IP 판단이 틀어진다
- [ ] 확인 방법: 배포 후 두 네트워크(예: 휴대폰 LTE, 집 Wi‑Fi)에서 재설정 요청을 보내 `rl:*:ip:*` 키가 서로 다르게 생기는지 `redis-cli --scan --pattern 'rl:*'`로 확인. 같은 키 하나만 늘면 설정이 안 먹은 것
- [ ] **웹과 API 주소(출처)가 다르면 CORS `exposedHeaders`에 `Retry-After` 추가.** `Retry-After`는 CORS 기본 노출 헤더가 아니라서, 추가하지 않으면 브라우저가 값을 읽지 못해 429 안내가 "N분 후" 대신 "잠시 후 다시"로만 나온다 (`SecurityConfig.corsConfigurationSource`에 `config.setExposedHeaders(List.of(HttpHeaders.RETRY_AFTER))`). 같은 출처(리버스 프록시로 `/api`를 넘기는 구성)면 필요 없다
- [ ] 그 밖의 배포 항목: 실제 SMTP(`MAIL_*`), `MAIL_FROM` 도메인 SPF·DKIM, `WEB_BASE_URL`을 배포 주소로, `VERIFICATION_CODE_SECRET`·`JWT_SECRET` 운영 값 별도 생성, 웹 서버 `Referrer-Policy: no-referrer` 헤더

## 주요 파일 (구현 시)
- 수정: `auth/service/AuthService.java`, `auth/repository/RefreshTokenRepository.java`, `auth/dto/request/SignUpRequest.java`, `user/domain/User.java`, `user/service/UserService.java`, `user/dto/response/UserMeResponse.java`, `global/exception/ErrorCode.java`, `GlobalExceptionHandler.java`, `global/auth/SecurityConfig.java`, `store/service/StoreService.java`, `build.gradle`, `docker-compose.yml`, `.env.example`, `application.yaml`, `scripts/seed-local.sh`, `web/index.html`, `web/src/App.tsx`, `web/src/pages/LoginPage.tsx`, `web/src/pages/SignUpPage.tsx`, `web/src/components/ui/sign-up.tsx`, `web/src/api/errorMessage.ts`
- 신규: `global/mail/*`, `global/ratelimit/*`, `global/web/ClientIpResolver.java`, `README.md`, `global/auth/SecureTokens.java`, `auth/service/PasswordResetService.java`, `auth/service/EmailVerificationService.java`, `auth/repository/PasswordResetTokenRepository.java`, `auth/repository/EmailVerificationCodeRepository.java`, `terms/**`, `V10__account_recovery.sql`, 웹 페이지 5개
