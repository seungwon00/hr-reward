# 토큰 HttpOnly 쿠키 전환 설계안 (#13)

- 브랜치: `feat/httponly-cookie` (main 최신에서 생성)
- 상태: 설계 확정 (11장 10개 항목 모두 추천안). PR 1 서버 → PR 2 웹 순서로 구현, 연달아 머지
- 검토 후 추가된 요구 2가지: 시작 시 재발급 실패 처리(9장 "시작 시 재발급 실패 처리"), 한계와 후속 작업(10-1장 "보안 범위", CSP 이슈 #46)
- 목표: 리프레시 토큰을 자바스크립트가 **읽을 수 없게** 만든다. XSS가 생겨도 14일짜리 토큰이 밖으로 새지 않게 (PR #45 세션 세대는 "훔친 뒤 끊기", 이번은 "애초에 못 훔치게")
- 범위 밖: 소셜 로그인(#14), 안드로이드 앱 구현 (6장에서 나눌 방식만 정함)

## 0. 현재 코드에서 확인한 것

- **서버**
  - `AuthController`: `/login`, `/reissue`, `/logout` 모두 리프레시 토큰을 JSON 본문으로 주고받음 (`TokenResponse.refreshToken`, `RefreshTokenRequest`)
  - `/logout`은 인증 필요(액세스 토큰) + 본문 토큰. `/reissue`는 permitAll
  - `RefreshTokenRepository`: `auth:refresh:{sha256}` = `"userId:세대"`, `auth:user:{userId}` = Set. 재발급은 Lua `ROTATE`(GETDEL → 세대 확인 → 새 토큰 저장)로 **일회용**. TTL은 매 재발급마다 14일로 다시 설정(슬라이딩)
  - `SessionService.endAllSessions(userId)`: 세대 올림 + 토큰 전체 삭제. 지금은 비밀번호 재설정에서만 호출
  - `SecurityConfig`: CSRF 비활성, CORS `allowCredentials(false)`, 허용 헤더 `Authorization`·`Content-Type`만
  - ErrorCode `A`계열 마지막: `A011 SESSION_EXPIRED` → 새 코드는 `A012`부터
- **웹**
  - `api/tokenStore.ts`: 액세스 토큰은 메모리, 리프레시 토큰은 로그인 유지면 `localStorage`, 아니면 `sessionStorage` (키 `hr-reward.refreshToken`). 파일에 `TODO: HttpOnly 쿠키로 전환`
  - `api/client.ts`: 401이면 `reissue()` 후 재시도. 탭 안에서는 `reissuing` 프로미스로 한 번만 재발급 (탭 사이는 보호 없음)
  - 로그인 상태 판단 `isLoggedIn()` = 저장소에 리프레시 토큰이 있는가 (동기). `App.tsx RequireAuth`, `LandingPage`, `lib/currentUser.ts:69`가 사용
  - `rememberMe`는 서버로 보내지 않고 저장 위치만 정함 (`api/auth.ts:28`)
  - 로그아웃 버튼은 `components/ui/app-shell.tsx:28`
  - Vite 개발 서버가 `/api`를 `localhost:8080`으로 프록시 → 브라우저 입장에서 같은 출처

## 1. 쿠키 속성

리프레시 토큰 쿠키 (이름 `hr_rt`):

| 속성 | 값 | 이유 |
|---|---|---|
| HttpOnly | 켬 | `document.cookie`로 읽을 수 없음. 이번 작업의 핵심 |
| Secure | 켬 (설정 `app.auth.refresh-cookie.secure`, 기본 true) | HTTPS로만 전송. 로컬 예외는 4장 |
| SameSite | `Strict` | 다른 사이트에서 시작한 요청에는 붙지 않음. 쿠키는 우리 페이지의 `fetch`로만 쓰므로 Lax와 동작 차이가 없고, Lax가 허용하는 "다른 사이트에서 링크로 들어오는 GET"도 이 쿠키엔 필요 없음 → 더 엄격한 쪽 |
| Path | `/api/v1/auth` | 인증 API에만 붙음. 일반 API 요청·로그에 토큰이 실리지 않음. (`/api/v1/auth/password-reset` 등에도 붙지만 읽지 않으므로 무해) |
| Max-Age | 로그인 유지: 14일(`jwt.refresh-token-validity`) / 아니면 **생략**(세션 쿠키) | 재발급마다 새 쿠키로 다시 14일 (지금 Redis TTL과 같은 슬라이딩) |
| Domain | **생략** (호스트 전용) | Domain을 넣으면 하위 도메인 전체로 퍼짐. 웹·API 구성과 무관하게 API 호스트에만 묶는 게 가장 좁음 |

- **이름 접두사**: `__Host-`는 `Path=/`를 강제해 Path를 좁힐 수 없음. `__Secure-`는 로컬에서 `secure=false`로 바꾸면 쿠키가 거부됨 → 접두사 없이 `hr_rt` (정할 것 3)
- **세션 쿠키의 함정**: Chrome·Firefox의 "이전 탭 복원"은 세션 쿠키도 되살린다. 그래서 브라우저를 닫아도 서버 쪽 토큰이 살아 있으면 로그인이 이어질 수 있음 → 로그인 유지가 아닌 토큰은 **서버 TTL을 짧게(유휴 1일, 재발급마다 연장)** 둔다 (정할 것 2)
- **서버가 쿠키 종류를 기억해야 함**: 재발급 요청엔 쿠키 값만 오고 "세션 쿠키였는지"는 안 옴 → Redis 값에 유지 여부를 함께 저장
  - `auth:refresh:{hash}` = `"userId:세대:p"` (`p` = `1` 로그인 유지 / `0` 아님)
  - Lua `ROTATE`가 세 번째 값을 읽어 새 토큰에 그대로 옮기고, TTL도 그에 맞게 (ARGV로 TTL 두 개 전달). 예전 형식 `"userId"`, `"userId:세대"`는 `p=0`으로 읽음
  - 응답: 재발급 결과에 `persistent`를 담아 컨트롤러가 같은 종류의 쿠키를 다시 내려줌

## 2. CSRF 대책

쿠키를 읽는 엔드포인트: `/login`(쿠키 설정), `/reissue`, `/logout`. 나머지 API는 `Authorization` 헤더라 CSRF 대상 아님.

| 방법 | 막는 것 | 못 막는 것 / 비용 |
|---|---|---|
| SameSite=Strict만 | 다른 **사이트**에서 보낸 요청 | 같은 사이트의 다른 출처(형제 하위 도메인, 같은 호스트 다른 포트)에서 온 요청은 "same-site"라 쿠키가 붙음. 홈서버에 다른 앱을 하위 도메인으로 올리면 그 앱의 XSS가 우리 재발급·로그아웃을 시킬 수 있음. 구형 브라우저 |
| + 커스텀 헤더 요구 (`X-Requested-With: XMLHttpRequest`) | 다른 **출처** 전부: 커스텀 헤더가 붙은 교차 출처 요청은 반드시 preflight를 거치고, 허용 출처가 아니면 브라우저가 본 요청을 보내지 않음 | CORS 허용 출처를 잘못 넓히면 뚫림(`*`·패턴 금지). 서버 코드 수십 줄 |
| + CSRF 토큰 (double submit) | 위와 같음 | 토큰 발급·저장·전송 흐름이 추가됨. 폼 제출이 없는 JSON API엔 과함 |
| + Origin 헤더 검사 | 위와 같음 | 허용 목록을 서버가 따로 관리해야 하고, 같은 출처 요청은 Origin을 안 보내는 경우가 있어 예외 처리 필요 |

**추천: SameSite=Strict + 커스텀 헤더 요구.**
- `global/auth/AuthCsrfFilter` (OncePerRequestFilter): 위 세 경로의 POST에 헤더가 없으면 `403 A012`. `SecurityConfig`에서 `JwtAuthenticationFilter` 앞에 추가 (`@Component` 금지 — 기존 주석과 같은 이유)
- 로그인 CSRF(공격자 계정으로 몰래 로그인시키기)도 같은 필터로 막힘
- Spring Security `csrf()`는 계속 비활성 (세션·폼 기반 보호라 맞지 않음)

## 3. 여러 탭 동시 재발급

문제: 쿠키는 탭끼리 공유. 탭 A·B가 동시에 같은 쿠키로 `/reissue` → `GETDEL`이라 하나만 성공, 다른 쪽은 401 → 그 탭이 로그아웃 처리. 새로고침 복원으로 탭 여러 개가 한꺼번에 열릴 때 특히 잘 생김.

| 방법 | 장점 | 단점 |
|---|---|---|
| `navigator.locks.request('hr-reward:reissue', …)` | 같은 브라우저(같은 출처)의 탭 사이에서 재발급이 차례로 실행. 뒤 탭은 앞 탭이 받은 **새 쿠키**로 보내므로 성공. 서버 변경 없음 | 응답을 받기 전에 탭이 닫히면(서버는 이미 교체, 새 쿠키는 못 받음) 세션이 끊김. 보안 컨텍스트 필요(`http://localhost`는 해당) |
| `BroadcastChannel`로 새 액세스 토큰 공유 | 다른 탭은 재발급 자체를 생략 | 락 없이는 "동시에 시작"을 못 막음. 혼자서는 해결책이 아님 |
| 서버 유예 (예: 교체된 토큰을 10초간 "이미 교체됨"으로 기억) | 응답 유실·락 미지원도 커버 | 유예 중 재사용에 새 토큰을 또 주면 탈취 토큰이 갈라질 틈이 생김. 해시만 저장하므로 "같은 새 토큰 다시 주기"는 불가. Lua·상태가 복잡해짐 |

**추천: `navigator.locks` (필수) + `BroadcastChannel`은 로그인·로그아웃 알림에만.**
- `client.ts reissue()`: 탭 안 중복 제거(`reissuing`)는 그대로 두고, 그 안에서 `navigator.locks`로 감싼다. 미지원이면 락 없이 실행
- `BroadcastChannel('hr-reward:auth')`: 한 탭에서 로그아웃·전체 로그아웃하면 다른 탭도 메모리 토큰을 지우고 로그인 화면으로. 로그인하면 다른 탭이 조용한 재발급
- 서버 유예는 지금 넣지 않음. 배포 후 `/reissue` A002가 정상 사용 중에 보이면 그때 "이미 교체됨 → 새 토큰 없이 409, 클라이언트가 한 번 재시도" 방식으로 검토 (새 토큰을 발급하지 않으므로 보안 약화 없음)

## 4. 로컬 개발

- Vite 프록시라 브라우저 기준 출처는 `http://localhost:5173` 하나 → 쿠키는 `localhost` 호스트에 저장, CORS 무관
- **`http://localhost`의 Secure 쿠키**: Chrome·Edge(89+)·Firefox(75+)는 `localhost`를 안전한 출처로 보고 **허용**. Safari는 버전에 따라 거부한 이력이 있음 → 구현 때 실제 확인
- **휴대폰으로 LAN IP(`http://192.168.x.x:5173`) 접속**은 안전한 출처가 아니라 Secure 쿠키가 **저장되지 않음**
- 설정: `application.yaml`에 `app.auth.refresh-cookie.secure: true`. 위 두 경우에만 환경변수 `REFRESH_COOKIE_SECURE=false`로 끔 (`application-local.yaml`은 기본 true 유지 → 로컬도 운영과 같은 조건)
- Vite 프록시는 `Set-Cookie`의 Path·Domain을 바꾸지 않음(Domain 미지정이라 그대로 동작). 프록시 경로를 바꾸면(`/backend` → `/api` 재작성 등) Path가 어긋나므로 지금처럼 경로 그대로 넘김

## 5. 배포 (설계 문서 "배포 시 확인"에 추가할 내용)

| | 같은 출처 (추천) `https://hr.example.com` + `/api` 리버스 프록시 | 다른 출처 `https://app.example.com` ↔ `https://api.example.com` |
|---|---|---|
| CORS | 필요 없음 | `allowCredentials(true)` + 출처 정확히 나열(`*` 금지) + `allowedHeaders`에 `X-Requested-With` |
| fetch | `credentials` 기본값으로 쿠키 전송 | `credentials: 'include'` 필수 |
| 쿠키 | 그대로 | 같은 **사이트**(등록 도메인 같음)여야 SameSite=Strict 통과. 완전히 다른 도메인이면 서드파티 쿠키 차단에 걸려 **동작 안 함** |
| Path | 프록시가 `/api` 경로를 바꾸지 않아야 `Path=/api/v1/auth`가 맞음 | API 호스트 기준 경로 |

- 코드는 두 구성 모두 동작하게: 웹 `fetch`는 항상 `credentials: 'include'`, 서버 CORS `allowCredentials(true)` (같은 출처면 영향 없음)
- 체크리스트 (배포 시 확인):
  - [ ] 웹과 API를 **같은 출처**로 (Nginx/Cloudflare Tunnel이 `/api`를 8080으로, 경로 재작성 없이)
  - [ ] HTTPS 종료 후에도 Secure 쿠키가 나가는지 (`Set-Cookie`는 앱이 쓰므로 프록시 무관. 앱이 http로 받는 건 상관없음)
  - [ ] 다른 출처로 간다면: `CORS_ALLOWED_ORIGINS` 정확한 값, 같은 등록 도메인인지, `exposedHeaders`에 `Retry-After`(account-recovery 13장)
  - [ ] `duckdns.org` 같은 공용 접미사 도메인은 하위 도메인끼리도 다른 사이트 → 다른 출처 구성 불가, 같은 출처만
  - [ ] 개발자 도구에서 `hr_rt` 속성 확인 (HttpOnly·Secure·Strict·Path), `document.cookie`에 안 보이는지
  - [ ] 운영에서 `REFRESH_COOKIE_SECURE`를 끄지 않았는지

## 6. 안드로이드 앱과 나누기 (이번엔 설계만)

앱은 쿠키 저장소보다 **본문 + Android Keystore(EncryptedSharedPreferences)**가 자연스럽다.

| 방법 | 평가 |
|---|---|
| 같은 엔드포인트 + 요청 헤더로 모드 선택 (`X-Client: android`면 본문으로) | **위험**: XSS가 웹에서 헤더만 바꿔 `/reissue`를 부르면 쿠키로 인증받고 본문으로 새 토큰을 받아 감 → HttpOnly 무력화. 막으려면 "쿠키로 들어온 토큰은 쿠키로만 나간다" 규칙을 분기마다 지켜야 함 |
| **별도 엔드포인트** `/api/v1/auth/mobile/{login,reissue,logout}` | 쿠키를 **절대 읽지 않고** 본문만 사용. 웹 경로는 쿠키만. 경계가 코드에 드러남. 서비스(`AuthService`)는 공유 |

**추천: 별도 엔드포인트.** 앱 작업 때 추가하고, 이번 PR은 웹 경로를 쿠키 전용으로 바꾸기만 한다. 이를 위해 `AuthService`는 "토큰 발급 결과(액세스·리프레시·유지 여부)"를 반환하고, 쿠키/본문 변환은 컨트롤러가 담당하게 지금 나눠 둔다.

## 7. 기존 브라우저 토큰 정리

- 배포 전이라 실사용자 없음 → 옛 토큰을 쿠키로 옮기는 교환 API는 만들지 않음 (한 번 다시 로그인)
- 웹 시작 시(`bootstrapSession`) `localStorage`·`sessionStorage`의 `hr-reward.refreshToken`을 지움. 두 줄이라 그대로 두고, 배포 직전 PR에서 지워도 됨
- 서버의 옛 토큰(Redis)은 14일 TTL로 자연 만료. 개발 환경은 `docker compose` Redis 초기화로 충분

## 8. 로그아웃

- `POST /api/v1/auth/logout` → **인증 불필요로 변경** (쿠키 소유 = 증명, CSRF 헤더 필요). 쿠키의 토큰을 Redis에서 삭제하고 `Set-Cookie: hr_rt=; Max-Age=0; Path=/api/v1/auth` 로 지움. 쿠키 없음·무효 토큰도 204 (멱등)
  - 지금은 액세스 토큰 만료 시 "재발급 → 로그아웃" 2단계(`api/auth.ts:64~`)를 했는데 이게 사라짐
- 웹: 서버 호출 결과와 무관하게 메모리 토큰·로그인 표시 삭제, 다른 탭에 알림
- **"모든 기기에서 로그아웃"**: `POST /api/v1/auth/logout-all` (인증 필요 + CSRF 헤더) → `SessionService.endAllSessions(userId)` + 쿠키 삭제. 다른 기기는 다음 요청에서 `A011`
  - **이번에 넣기를 추천**: 서버는 메서드가 이미 있어 엔드포인트 하나, 웹은 `app-shell` 메뉴에 버튼 하나. 쿠키 전환으로 "토큰을 못 훔치게" 했으니 "이미 퍼진 세션 끊기" 수단을 사용자에게 주는 것이 같은 주제

## 9. 변경 목록

### API

| 메서드 | 경로 | 인증 | 요청 | 응답 |
|---|---|---|---|---|
| POST | `/api/v1/auth/login` | 불필요 + CSRF 헤더 | `{ email, password, rememberMe }` (`rememberMe` 생략·null이면 false. Jackson 3는 primitive 누락을 400으로 처리하므로 `Boolean`) | `200 { accessToken, tokenType, accessTokenExpiresIn }` + `Set-Cookie hr_rt` (본문에 `refreshToken` 없음) |
| POST | `/api/v1/auth/reissue` | 불필요 + CSRF 헤더 + 쿠키 | 본문 없음 | 위와 같음 + 새 쿠키(같은 유지 종류). 쿠키 없음·무효 `401 A002`, 세대 불일치 `401 A002`(현행 유지) |
| POST | `/api/v1/auth/logout` | **불필요로 변경** + CSRF 헤더 | 본문 없음 | `204` + 쿠키 삭제 |
| POST | `/api/v1/auth/logout-all` | 필요 + CSRF 헤더 | 없음 | `204` + 쿠키 삭제 |

- 헤더 없음: `403 A012`
- `SecurityConfig`: permitAll에 `/logout` 추가, `AuthCsrfFilter` 등록, CORS `allowCredentials(true)`, `allowedHeaders`에 `X-Requested-With`

### 새 ErrorCode
- `CSRF_HEADER_MISSING(HttpStatus.FORBIDDEN, "A012", "허용되지 않은 요청입니다.")`
- 쿠키 없음은 새 코드 없이 `A002 INVALID_TOKEN` 재사용 (웹 입장에서 처리가 같음: 로그아웃 상태)

### 서버 파일
- 수정: `auth/controller/AuthController.java`, `auth/service/AuthService.java`(발급 결과 반환, `logoutAll`), `auth/repository/RefreshTokenRepository.java`(유지 여부 저장, Lua TTL 분기), `auth/dto/request/LoginRequest.java`(`rememberMe`), `global/auth/SecurityConfig.java`, `global/auth/JwtProperties.java`(세션 토큰 TTL), `global/exception/ErrorCode.java`, `application.yaml`
- 신규: `global/auth/RefreshTokenCookies.java`(ResponseCookie 생성·삭제, 속성 한곳), `global/auth/AuthCsrfFilter.java`, `auth/dto/response/AccessTokenResponse.java`, `auth/service/IssuedTokens.java`(서비스 → 컨트롤러 전달용 record)
- 삭제: `auth/dto/request/RefreshTokenRequest.java`, `auth/dto/response/TokenResponse.java` (쓰는 곳이 없어짐)

### 웹 파일
- `api/tokenStore.ts`: 리프레시 토큰 관련 전부 삭제. 메모리 액세스 토큰 + "세션 있음" 표시(`localStorage` `hr-reward.hasSession = '1'`, 비밀 아님)만
- `api/client.ts`: `credentials: 'include'`, 인증 API에 `X-Requested-With`, `reissue()` 본문 없음 + `navigator.locks`, 401 재시도 조건을 "세션 표시 있음"으로
- `api/auth.ts`: `login`이 `rememberMe`를 서버로 보냄, `logout` 단순화, `logoutAll`, `bootstrapSession()`(옛 키 정리 → 표시가 있으면 조용한 재발급, 401이면 표시 삭제), `isLoggedIn()` = 메모리 액세스 토큰 있음
- `api/authChannel.ts`(신규): BroadcastChannel 송수신
- `main.tsx` + `lib/startApp.ts`(신규): 렌더 전에 `bootstrapSession()`. `'unavailable'`이면 `components/ui/server-unavailable.tsx`(신규) 안내 화면, 다시 시도 성공 시 앱. 다른 탭의 로그인·로그아웃 알림을 받으면 새로고침
- `lib/currentUser.ts:69`: `getRefreshToken()` → `isLoggedIn()`
- `components/ui/app-shell.tsx`: "모든 기기에서 로그아웃" 메뉴
- `api/errorMessage.ts`: 변경 없음 (웹은 CSRF 헤더를 항상 붙이므로 `A012`가 화면에 나올 일이 없음)
- `pages/ResetPasswordPage.tsx`: `tokenStore.clear()` 의미 유지 확인
- 테스트: `api/client.test.ts`, `api/tokenStore.test.ts` 갱신, `api/auth.test.ts`(부트스트랩)
- `web/README.md`: 로컬 쿠키 메모(LAN IP·Safari)

**시작 시 재발급(`bootstrapSession`) 실패 처리** (PR #45 "장애 시 503, 웹은 토큰을 지우지 않는다"와 같은 원칙):

| 결과 | 세션 표시 | 상태 | 화면 |
|---|---|---|---|
| 200 | 유지 | 로그인 | 정상 렌더 |
| 401 (`A002`, `A011`) | **삭제** | 로그아웃 | 정상 렌더 (보호 화면은 로그인으로) |
| 503 (`C009`, Redis 장애) · 네트워크 오류 · 그 밖의 5xx | **유지** | **판단 보류** (`'unavailable'`) | 앱 대신 "서버에 연결할 수 없어요. 잠시 후 다시 시도해 주세요" + 다시 시도 버튼 (다시 시도 = `bootstrapSession` 재실행) |
| 표시 없음 | - | 로그아웃 | 네트워크 호출 없이 렌더 |

- `bootstrapSession()`은 `'authenticated' | 'anonymous' | 'unavailable'`을 반환, `main.tsx`(`startApp`)가 `'unavailable'`이면 `ServerUnavailableScreen`을 렌더
- 평소 401 재발급(`client.ts reissue()`)도 같은 규칙: 401일 때만 표시·메모리 토큰 삭제 (현행 동작 유지)

**"세션 있음" 표시를 두는 이유**: HttpOnly 쿠키는 JS가 존재 여부도 모름. 표시 없이 매번 재발급을 시도하면 비로그인 방문자도 시작할 때마다 401이 남. 표시는 다른 출처 배포에서도 동작(쿠키 표시와 달리). 로그인 유지가 아닌데 브라우저를 닫은 경우엔 표시만 남아 한 번 401 후 지워짐 → 허용

## 10. 테스트 계획

### 서버 (MockMvc + Testcontainers, 기존 `SessionGenerationTest`·`SessionRaceTest`·`PasswordResetControllerTest` 헬퍼를 쿠키 방식으로 바꿈)
- **쿠키 속성**: 로그인 유지 → `Set-Cookie`에 `HttpOnly`, `Secure`, `SameSite=Strict`, `Path=/api/v1/auth`, `Max-Age=1209600`, Domain 없음. 유지 아님 → Max-Age·Expires 없음, Redis TTL ≈ 1일. 본문에 `refreshToken` 키 없음
- **재발급**: 쿠키로 200 + 새 쿠키(값 다름, 유지 종류 같음). 옛 쿠키 재사용 401. 본문에 토큰을 넣어도 무시
- **CSRF**: 세 경로 모두 헤더 없으면 403 A012(토큰 소비 안 됨 확인: 이후 같은 쿠키로 헤더 붙여 200). 허용 안 된 Origin의 preflight(`Access-Control-Request-Headers: x-requested-with`) 거부, 허용 Origin은 `Access-Control-Allow-Credentials: true`
- **동시 재발급**: 같은 쿠키로 동시 2건 → 정확히 하나 200 (현행 `SessionRaceTest` 유지)
- **로그아웃**: 액세스 토큰 없이 204 + `Max-Age=0`, Redis 키 삭제. 쿠키 없이도 204
- **전체 로그아웃**: 기기 2개 로그인 → `logout-all` → 두 쿠키 모두 401, 기존 액세스 토큰 A011, 인증 없으면 401
- **Redis 값 호환**: `"userId"`, `"userId:세대"` 예전 값 재발급 성공 + 새 값은 `p=0`
- `@ConfigurationProperties` secure=false 설정 시 Secure 없음

### 웹 (vitest)
- 로그인·재발급 후 `localStorage`/`sessionStorage`에 토큰 문자열이 **없음**, 요청에 `credentials: 'include'`와 `X-Requested-With`
- `login(..., true/false)` → 요청 본문 `rememberMe` 값
- `bootstrapSession`: 표시 있음 → 재발급 → `'authenticated'` / 401 `A002`·`A011` → 표시 삭제·`'anonymous'` / 503 `C009`·네트워크 오류·500 → **표시 유지**·`'unavailable'` / 표시 없음 → 네트워크 호출 0회·`'anonymous'` / 옛 키 삭제
- 오류 화면: `'unavailable'`이면 안내 문구 렌더, 다시 시도 성공 시 앱 렌더
- 여러 탭: `navigator.locks` 목으로 재발급이 락 안에서 실행되는지, 두 번 호출 시 순서대로 실행, 미지원 환경에서도 동작
- 로그아웃: 서버 실패여도 메모리·표시 삭제, BroadcastChannel 메시지 송신. 수신 탭이 상태를 지움

### 수동 (브라우저, 구현 후)
- 개발자 도구 Application > Cookies에서 속성 확인, 콘솔 `document.cookie`에 `hr_rt` 없음
- 새로고침 후에도 로그인 유지 (로그인 유지 체크·미체크 모두)
- 로그인 유지 미체크 → 브라우저 완전히 종료 후 재실행 → 로그인 화면 (탭 복원 설정이면 서버 1일 TTL로 끊기는지)
- 탭 3개 열고 브라우저 재시작(동시 부트스트랩) → 모두 로그인 유지
- 다른 포트(`python -m http.server 9000`)의 페이지에서 `fetch('http://localhost:8080/api/v1/auth/reissue', {method:'POST', credentials:'include', headers:{'X-Requested-With':'XMLHttpRequest'}})` → preflight 실패

## 10-1. 보안 범위 (한계와 후속 작업)

- **막는 것**: 리프레시 토큰을 훔쳐 **밖에서**(공격자 서버·다른 브라우저) 쓰기. XSS가 끝나거나 페이지를 닫으면 공격자 손에 남는 것은 최대 30분짜리 액세스 토큰뿐 (그것도 "모든 기기에서 로그아웃"·비밀번호 변경 시 세대로 즉시 무효)
- **못 막는 것**: XSS가 페이지 **안에서 실행 중**이면 쿠키가 자동으로 붙으므로 `/reissue`를 불러 새 액세스 토큰을 받거나, 메모리의 액세스 토큰을 읽어 그 순간 사용자인 척 API를 부를 수 있다. CSRF 헤더도 같은 출처 스크립트라 막지 못한다
- **근본 대책**: XSS 자체를 줄이기 — React 기본 이스케이프 유지(`dangerouslySetInnerHTML` 금지), **CSP 헤더**(후속 이슈 #46: 현황 조사·정책 초안·개발/배포 적용)

## 11. 정해야 할 것 (확정: 모두 추천안)

| # | 항목 | 추천 |
|---|---|---|
| 1 | CSRF 방식 | **SameSite=Strict + 커스텀 헤더** (CSRF 토큰은 과함) |
| 2 | 로그인 유지 아닌 토큰의 서버 TTL | **유휴 1일**(재발급마다 연장). 탭 복원으로 세션 쿠키가 되살아나도 하루 안 쓰면 끊김 |
| 3 | 쿠키 이름 | **`hr_rt`** (접두사 없음: `__Host-`는 Path 제한 불가, `__Secure-`는 로컬 secure=false와 충돌) |
| 4 | 여러 탭 | **navigator.locks**, 서버 유예는 보류 |
| 5 | 모든 기기에서 로그아웃 | **이번에 포함** |
| 6 | 안드로이드 구분 | **별도 엔드포인트** `/auth/mobile/*` (앱 작업 때) |
| 7 | 배포 구성 | **같은 출처** (리버스 프록시 `/api`) |
| 8 | 로그인 상태 표시 | **localStorage `hasSession` 표시** (대안: 표시 없이 매번 재발급 시도) |
| 9 | 옛 토큰 이전 | **하지 않음** (재로그인), 웹 시작 시 옛 키만 삭제 |
| 10 | PR 나누기 | 아래 12장 |

## 12. PR 나누기

| PR | 브랜치 | 내용 |
|---|---|---|
| 1 서버 | `feat/httponly-cookie` | 설계 문서, 쿠키 발급·재발급·로그아웃, `AuthCsrfFilter`·A012, Redis 유지 여부·TTL, `logout-all`, CORS credentials, 테스트 |
| 2 웹 | `feat/httponly-cookie-web` | tokenStore·client·auth 전환, 부트스트랩, locks·BroadcastChannel, 전체 로그아웃 메뉴, 테스트, README |

- PR 1이 응답에서 `refreshToken`을 빼므로 머지하면 웹 로그인이 깨짐 → **PR 1·2 연달아 머지** (배포 전이라 허용). 중간 상태를 피하려면 한 PR로 합치는 것도 가능 (변경이 커 리뷰가 어려워짐)

## 13. 배포 시 확인
5장 체크리스트 그대로. 추가로:
- [ ] CSP 헤더 적용 (#46, 10-1장)


