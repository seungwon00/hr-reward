# 학원 버전 + 출석 인증 설계안

- 브랜치: `feat/academy` (main 최신에서)
- 상태: **설계 확정** (11장 결정 17개 모두 추천안 채택 + 검토 반영: 활성 학생 50명 초과 시 6자리 PIN 안내, 위치기반서비스사업 신고 가정·GPS 기능 플래그, 14장 배포 체크리스트). PR 1(`feat/org-type`) 구현
- 목표: 같은 서비스로 소규모 학원(보습학원·공부방)도 쓴다. 강사는 기존 직원 기능(근무표·출퇴근·대타·급여)을 그대로 쓰고, 학생 출석·출석 보상·학부모 조회를 새로 만든다. 핵심은 **아이가 자기 출석과 보상을 직접 보고 동기 부여를 받는 것**. 알바 매장용 GPS 출근 확인도 "누가 실제로 그 자리에 왔나"라는 같은 문제로 묶어 설계한다
- 범위 밖: 푸시·문자 알림, 수강료 결제, 성적 관리, 숙제 기능(보상 규칙 확장 자리만). 학생 계정은 3.7·4.4·6.5절(V26·V27, 2027-01)
- 표기: **(확인 필요)** = 법 해석·조문 번호를 변호사·개인정보보호위원회·방송통신위원회 자료로 다시 확인해야 하는 곳

> 이 문서의 법 조항은 설계 근거를 남기기 위한 것이고 법률 자문이 아니다.

---

## 1. 현재 코드에서 확인한 것

### 매장·소속 (`stores`·`store_members`·`store_invitations`, V1·V2·V4·V9 · `store` 도메인)
- `stores`: name, business_number, address(문자열만), phone, status(`ACTIVE`/`CLOSED`), 출퇴근 유예(`late_grace_minutes`·`early_leave_grace_minutes`, 0~60), `attendance_correction_mode`. **업종 구분 컬럼 없음, 위도·경도 없음**
- `store_members`: (store_id, user_id) UNIQUE, role `OWNER(3)`/`MANAGER(2)`/`EMPLOYEE(1)`(`StoreRole.isAtLeast`), status `PENDING`/`ACTIVE`/`REJECTED`/`LEFT`. 상태 변경은 도메인 메서드(`approve`, `resign`, `resignBy`, `reapply`, `changeRole`)
- 초대 코드: 8자(혼동 문자 제외 31종, `SecureRandom`), 매장당 활성 1개(`active_store_id` 생성 컬럼 UNIQUE), 역할은 항상 `EMPLOYEE`. **평문 저장**(리프레시·재설정 토큰은 `SecureTokens.sha256` 해시). 학부모 연결 코드는 해시로 저장한다(7.3절)
- → **학원에 그대로 쓰이는 것**: 원장=OWNER, 실장=MANAGER, 강사=EMPLOYEE로 바로 대응. 강사 초대·승인·근무표·출퇴근·대타·급여·마감은 코드 변경 없이 동작
- → **안 맞는 것**: 학생·학부모는 `store_members`가 아니다(로그인 계정이 없거나, 매장 구성원이 아님). 역할 계층에 끼워 넣으면 `@storeAuth.hasRole(#storeId,'EMPLOYEE')`로 열린 직원용 API(근무표·쿠폰·급여 등)가 전부 열리므로 **별도 주체**로 둔다

### 인증·권한 (`global/auth`)
- `SecurityConfig`: stateless, 공개 경로 외 `authenticated()`. `JwtAuthenticationFilter`가 Bearer 토큰을 검증하고 **principal은 `Long userId` 하나뿐**(권한 목록 없음). 컨트롤러는 `@AuthenticationPrincipal Long userId`
- 매장 권한: `StoreAuthService`(빈 이름 `storeAuth`)의 `hasRole(storeId, role)` → `@PreAuthorize`. 실패 시 원인 구분 없이 403(매장 존재 숨김)
- 리프레시 토큰은 HttpOnly 쿠키 `hr_rt`(SameSite=Strict, Path=/api/v1/auth), CSRF는 `AuthCsrfFilter`가 `X-Requested-With` 헤더 확인
- → **안 맞는 것**: 태블릿(사람 아닌 단말)·학부모·학생 주체가 없다. `anyRequest().authenticated()`라서 단말 주체를 그냥 추가하면 직원 API에 닿을 수 있다 → 4장에서 권한(authority)으로 경로를 나눈다

### 속도 제한 (`global/ratelimit`)
- Redis 고정 윈도우. `RateLimiter.check(policy, key)`(모든 호출 계수), `beginFailureAttempt(Limit...)` → `succeeded()`/`notCounted()`(실패만 계수). `RateLimitPolicy` enum에 정책 추가(주석 규칙). 429 + `Retry-After`
- → PIN·페어링·연결 코드 시도 제한에 그대로 재사용

### 출퇴근 (`attendance_records`, V4·V9)
- 원본 `clock_in_at`/`clock_out_at` 불변, 판정은 `effective_*`. `WorkStatusPolicy.evaluate`가 조회 시점에 상태·지각·조퇴·실근무를 계산하는 **순수 함수**(저장 안 함). 열린 기록 1개 제약(`open_member_id` 생성 컬럼), 일정당 유효 기록 1개(`active_schedule_id`)
- 출근 `AttendanceService.clockIn`: 매장 행 공유 락 → 멤버 락 → 연결할 일정(시작 60분 전~종료) 찾기
- → 학생 출석도 같은 패턴(원본 불변·판정은 순수 함수·생성 컬럼으로 열린 기록 1개)을 쓴다. GPS 판정 결과는 `attendance_records`에 컬럼 하나로 붙인다

### 근무표 (`work_schedules`, V3)
- **반복 패턴 없음**, 일정 1건씩 저장(+`copyPreviousWeek`). → 학원 수업은 "요일별 반복"이 본질이라 근무표를 재사용하지 않고 **요일 시간표**를 새로 만든다

### 마감·보상·쿠폰 (V5·V6·V8·V13)
- 마감 `AttendanceClosingService.close`: 끝난 달만, 진행 중 근무가 있으면 `K004`, 승인 대기 수정이 있으면 `K007`, **급여 인원 수 미설정이면 거절**, 직원별 요약 스냅샷 → `AttendanceClosedEvent` → `RewardService.calculateOnClosed`(후보), `PayrollClosingService.issueOnClosed`
- 보상 규칙 `RewardRuleType`: `PERFECT_ATTENDANCE`/`WORK_HOURS`/`SHIFT_COVER`, 판정은 `RewardCondition.isMetBy(AttendanceTally)` 하나. 후보 `reward_candidates`는 **마감×규칙×`store_member_id`**, 사장 승인 후 쿠폰 발급
- 쿠폰: `coupon_templates`(이름·설명·유효일수), `coupons.store_member_id` **NOT NULL**, `source` MANUAL/RULE, 코드로 사용 처리(`redeem`)
- **포인트 원장 없음, 포인트 교환 없음**
- → **재사용 판단**:
  - 마감: 직원 조건(K004·급여 인원 수)이 섞여 있어 강사 없는 공부방은 학생 마감을 못 한다 → **학생 출석 마감은 별도**(같은 모양: 끝난 달만, 스냅샷, 취소는 행 표시)
  - 보상 엔진: 월 배치·사장 승인·직원 집계(`AttendanceTally`)에 묶여 있고, 학생 보상은 **태블릿에서 즉시** 보여야 한다 → 엔진은 재사용하지 않고 **포인트 원장**을 새로 만든다
  - 쿠폰: 템플릿·코드·사용 처리는 그대로 재사용. 받는 사람만 일반화(`coupons.student_id` 추가, 3.5절)

### 웹 (`web/`)
- React 19 + Vite, react-router. **용어 계층 없음**: 화면 문자열 하드코딩. "매장" 약 55개 파일, "사장님" 약 37, "직원" 약 64. 역할 이름만 `web/src/lib/storeRole.ts`의 `ROLE_LABEL`에 모여 있음
- 서버 문자열 중 "매장"이 들어간 사용자 메시지는 `ErrorCode` 6개(S001·S003·M002·M004·Y004·Y007)와 `WageTable`·`WorkSchedule` 예외 메시지 2개 정도
- 출근 버튼: `components/attendance/today-card.tsx` → `api/attendance.ts clockIn(storeId)`
- 랜딩 `pages/LandingPage.tsx`: 히어로 → "사장님의 고민" → 기능 → 사용법 → "직원에게는" → 요금 → FAQ → CTA

### 덧붙여 본 것 (이번 범위에서 고치지 않음)
- `StoreInvitationService`·`StoreMemberService`가 `Clock` 빈 대신 `LocalDateTime.now()` 사용
- `platform_admins` 테이블은 SQL에만 있고 코드 없음

---

## 2. 조직 종류와 용어 (정한 것 1)

### 2.1 비교와 추천

| | A. 종류 컬럼 + 화면 용어 (**추천**) | B. 전면 이름 변경 (store → organization) |
|---|---|---|
| DB | `stores.type` 컬럼 1개 추가 | 테이블·FK·생성 컬럼·제약 이름 15개 마이그레이션에 걸쳐 변경 |
| 코드 | 학원 전용 기능에 `store.isAcademy()` 확인만 | 패키지·클래스·`@storeAuth`·API 경로 `/stores/**`·테스트 전부 |
| 웹 | 용어 함수 1개 + 문자열 교체 | 같은 문자열 교체 + API 경로 변경 |
| 위험 | 낮음 (기존 기능 동작 그대로) | 높음 (리뷰 불가능한 크기의 PR, 기존 사용자 영향) |
| 단점 | 코드의 "store"가 학원도 뜻함 → 용어집으로 해결 | 없음(이름이 정확해짐) |

추천: **A**. 이름 정확성 이득보다 변경 위험이 훨씬 크다. CLAUDE.md에 "store = 조직(매장·학원)" 용어집 한 줄 추가.

### 2.2 규칙
- `stores.type`: `STORE`(기본)/`ACADEMY`. **만든 뒤 바꿀 수 없음**(학생 데이터가 붙은 뒤 STORE로 바뀌면 학원 기능이 사라짐). 바꾸려면 새로 만든다
- 학원 전용 API(학생·반·단말·학부모·포인트)는 `type != ACADEMY`면 **404** (`E008`) — 기능 존재를 숨기는 기존 403/404 정책과 같은 방향
- 강사 기능(근무표·출퇴근·대타·급여·쿠폰)은 두 종류 모두 그대로

### 2.3 용어

| 키 | STORE | ACADEMY |
|---|---|---|
| org | 매장 | 학원 |
| OWNER | 사장님 | 원장님 |
| MANAGER | 매니저 | 실장님 (11장 결정 2) |
| EMPLOYEE | 직원 | 강사 |

- 웹: `web/src/lib/orgTerms.ts`에 `termsFor(storeType)` → `{ org, owner, manager, member, role }`와 조사 함수 `josa()` (약관 동의 `termsAgreement.ts`와 헷갈리지 않게 이름을 `orgTerms`로). `ROLE_LABEL`을 `terms.role`로 대체. 매장 안 화면은 `AppShell storeType`이 `OrgTermsProvider`로 내려 주고 컴포넌트는 `useOrgTerms()`로 쓴다
- 종류를 모르는 화면(퇴사한 곳의 명세서, 임금명세서 단독 화면)은 매장 용어가 기본. 법정 서류·에러 문구의 "매장 규모"는 "사업장 규모"로 중립화
- 매장 밖 화면(로그인·매장 선택·가입)은 중립어("내 일터", "사업장")
- 서버: "매장"이 들어간 메시지 6+2개를 중립어로 바꾼다(예: "매장이 문을 닫았습니다" → "운영을 종료한 곳입니다"). 서버는 종류별 문구를 만들지 않는다
- 학원 안 용어 (화면만, 주소·API·테이블 이름은 그대로): **수업** = 요일·시간·담당 강사가 있는 시간표·출석 단위(`academy_classes`, 예전 화면 이름 "반"), **소속 반** = 출석과 상관없는 분류용 묶음(`student_groups`, 예: 초등부, 7세 해님반). 웹 문구는 `orgTerms.ts`의 `ACADEMY_WORDS` 한 곳에서 정한다
- 학원 포인트 용어 (화면만): **포인트 규칙** = 출석으로 포인트를 주는 규칙(`student_reward_rules`, 받는 건 포인트. 매장의 "보상 규칙"과 다름, 화면에는 이름 대신 "출석 3번마다 +10점"처럼 내용으로 보인다), **교환 상품** = 포인트로 바꾸는 쿠폰(`point_exchange_items` = 쿠폰 종류 + 필요 포인트, 원장은 한 폼에서 만들고 쿠폰 종류 단계는 보이지 않는다). 태블릿·보호자의 다음 목표 안내는 교환 상품 기준

---

## 3. 테이블 (Flyway)

다음 번호는 **V16**. PR 순서(12장)대로 번호를 붙인다. PR 3(학생)·PR 4(태블릿)가 PR 2(GPS)보다 먼저 들어가 V18·V19를 썼으므로, PR 2의 마이그레이션은 V17이 아니라 **머지 시점의 다음 빈 번호**(V20 이후)로 만든다(Flyway는 이미 적용된 번호보다 작은 새 버전을 거부한다). 이후 마이그레이션(GPS, 보호자 포함)도 번호를 미리 예약하지 않고 **머지 시점의 다음 빈 번호**를 쓴다. 모든 표는 InnoDB·utf8mb4, 시각은 `DATETIME(6)`(Asia/Seoul 로컬), 기존처럼 마이그레이션마다 `V{n}MigrationTest`.

### 3.1 V16 `store_type.sql`
| 테이블.컬럼 | 타입 | 설명 |
|---|---|---|
| stores.type | VARCHAR(20) NOT NULL DEFAULT 'STORE' | CHECK IN ('STORE','ACADEMY'). 기존 행은 STORE |

### 3.2 `store_geofence.sql` (번호: 머지 시점의 다음 빈 번호) (알바 GPS, 6.3절·8.6절)
| 테이블.컬럼 | 타입 | 설명 |
|---|---|---|
| stores.latitude | DECIMAL(9,6) NULL | 사업장 위치 (사업장 주소 좌표, 개인위치정보 아님) |
| stores.longitude | DECIMAL(10,6) NULL | |
| stores.geofence_radius_m | SMALLINT NULL | 50~500. CHECK |
| stores.geofence_enabled | BOOLEAN NOT NULL DEFAULT FALSE | 켜려면 위도·경도·반경 모두 필요 (CHECK) |
| attendance_records.presence_method | VARCHAR(20) NULL | `GEOFENCE`(이번), 나중 `KIOSK_PIN`(강사도 태블릿 출근할 때) |
| attendance_records.presence_result | VARCHAR(20) NULL | `INSIDE`/`OUTSIDE`/`UNAVAILABLE`. 기능 꺼진 매장·기존 행은 NULL |
| user_location_consents | 표 | id, user_id(FK), terms_version, agreed_at, withdrawn_at. 최신 행 기준 |

**좌표는 어디에도 저장하지 않는다**(8.6절). 출근 판정 결과만 남긴다.

### 3.3 V18 `academy_students.sql` (학생·반·시간표·동의)
**academy_settings** (학원당 1행, store_id PK)
| 컬럼 | 타입 | 설명 |
|---|---|---|
| store_id | BIGINT PK FK | |
| student_late_grace_minutes | TINYINT NOT NULL DEFAULT 5 | 0~30 |
| student_early_leave_grace_minutes | TINYINT NOT NULL DEFAULT 5 | 0~30 |
| pin_length | TINYINT NOT NULL DEFAULT 4 | 4 또는 6 (11장 결정 3) |
| kiosk_show_points | BOOLEAN NOT NULL DEFAULT TRUE | 태블릿 결과 화면에 포인트 표시 |
| retention_days_after_leave | SMALLINT NOT NULL DEFAULT 365 | 퇴원 후 보관 기간 (11장 결정 14) |

**students**
| 컬럼 | 타입 | 설명 |
|---|---|---|
| id | BIGINT PK | |
| store_id | BIGINT FK | |
| name | VARCHAR(50) | |
| grade | VARCHAR(10) | `E1`~`E6`, `M1`~`M3`, `H1`~`H3`, `ETC` |
| status | VARCHAR(20) | `PENDING_CONSENT` → `ACTIVE` → `LEFT`(퇴원) / `CONSENT_WITHDRAWN`. 파기 시 행 삭제 |
| pin_hmac | CHAR(64) NULL | HMAC-SHA256(pepper, store_id + ":" + PIN). ACTIVE일 때만 값 |
| pin_key_version | TINYINT NULL | pepper 교체 대비 |
| pin_issued_at | DATETIME(6) NULL | |
| point_balance | INT NOT NULL DEFAULT 0 | 원장 합계 캐시, 학생 행 락으로 갱신 |
| left_at | DATETIME(6) NULL | |
| purge_after | DATE NULL | 파기 예정일 (퇴원·철회 시 채움) |
| created_by | BIGINT FK users | |
| created_at, updated_at | | |
- `UNIQUE(store_id, pin_hmac)` — **같은 학원 PIN 중복 금지**. MySQL UNIQUE는 NULL 여러 개 허용 → 비활성 학생은 PIN을 비워 번호를 풀어 준다
- 연락처·주소·사진은 받지 않는다(정한 것 2 "최소 정보"). 생년월일은 **선택 항목**으로 받는다(15장, V21)
- 학생 계정: `user_id BIGINT NULL UNIQUE FK users` — V26에서 추가(11장 결정 16, 3.7절)

**student_consents** (동의 기록, 삽입만)
| 컬럼 | 타입 | 설명 |
|---|---|---|
| id | BIGINT PK | |
| student_id | BIGINT FK | 파기 시 함께 삭제 |
| kind | VARCHAR(20) | `GRANT`/`WITHDRAW` |
| method | VARCHAR(20) | `PAPER`(원장이 서면 수령 기록)/`APP`(학부모 앱 동의) |
| consent_version | VARCHAR(20) | 동의서 문안 버전 |
| guardian_name | VARCHAR(50) NULL | PAPER일 때 동의한 법정대리인 이름 |
| guardian_user_id | BIGINT NULL FK users | APP일 때 |
| recorded_by | BIGINT NULL FK users | PAPER일 때 기록한 원장·실장 |
| evidence_note | VARCHAR(200) NULL | "수강신청서 2026-03 철" 같은 보관 위치 |
| occurred_at | DATETIME(6) | |
- 학생 상태는 최신 GRANT/WITHDRAW로 결정하고 `students.status`에 반영(도메인 메서드 `student.grantConsent()`, `student.withdrawConsent()`)

**classes** (반)
| 컬럼 | 타입 | 설명 |
|---|---|---|
| id, store_id | | |
| name | VARCHAR(50) | 학원 안 활성 반 이름 UNIQUE(생성 컬럼) |
| teacher_member_id | BIGINT NULL FK store_members | 담당 강사 (11장 결정 11) |
| active | BOOLEAN | 삭제 대신 끄기 |

**class_schedules** (요일별 수업 시간)
| 컬럼 | 타입 | 설명 |
|---|---|---|
| id, class_id | | |
| day_of_week | TINYINT | 1(월)~7(일) |
| start_time, end_time | TIME | end > start, 자정 넘김 없음 |
| valid_from | DATE | |
| valid_to | DATE NULL | 시간표 변경 시 **기존 행을 끝내고 새 행 추가** → 지난 판정이 바뀌지 않음 |
- 같은 반·같은 요일·겹치는 유효 기간에서 시간 겹침 금지(서비스 검증 `E006`)

**class_enrollments** (수강)
| 컬럼 | 타입 | 설명 |
|---|---|---|
| id, class_id, student_id | | |
| start_date | DATE | |
| end_date | DATE NULL | 반 이동·퇴원 시 채움 |
- 같은 학생·같은 반 활성 수강 1개(생성 컬럼 UNIQUE)

**academy_holidays** (휴원·휴강)
| 컬럼 | 타입 | 설명 |
|---|---|---|
| id, store_id | | |
| date | DATE | |
| class_id | BIGINT NULL | NULL = 학원 전체 휴원 |
| reason | VARCHAR(50) NULL | |

### 3.4 V19 `kiosk_and_student_visits.sql`
**kiosk_devices**
| 컬럼 | 타입 | 설명 |
|---|---|---|
| id, store_id | | |
| name | VARCHAR(30) | "입구 태블릿" |
| status | VARCHAR(20) | `PAIRING` → `ACTIVE` → `LOCKED`(실패 누적) / `REVOKED` |
| pairing_code_hash | CHAR(64) NULL | SHA-256, 10분 유효, 1회용 |
| pairing_expires_at | DATETIME(6) NULL | |
| token_hash | CHAR(64) NULL UNIQUE | 단말 자격 SHA-256 |
| paired_at, last_seen_at | DATETIME(6) NULL | last_seen은 1분 단위로만 갱신 |
| locked_at, revoked_at | DATETIME(6) NULL | |
| revoked_by | BIGINT NULL FK users | |
| created_by | BIGINT FK users | |

**student_visits** (등원·하원 기록 — 원본 불변)
| 컬럼 | 타입 | 설명 |
|---|---|---|
| id, store_id, student_id | | |
| check_in_at | DATETIME(6) | 원본 |
| check_out_at | DATETIME(6) NULL | 원본 |
| missed_check_out_at | DATETIME(6) NULL | 하원 누락으로 닫힌 시각 |
| effective_check_in_at, effective_check_out_at | DATETIME(6) | 판정용(원장 수정 반영) |
| source | VARCHAR(20) | `KIOSK`/`MANUAL` |
| presence_method | VARCHAR(20) | `KIOSK_PIN`(태블릿) / `MANUAL` |
| device_id | BIGINT NULL FK kiosk_devices | |
| voided_at, voided_by | | 원장 무효 처리 |
| open_student_id | 생성 컬럼 | `CASE WHEN check_out_at IS NULL AND missed_check_out_at IS NULL AND voided_at IS NULL THEN student_id END` UNIQUE → **학생당 열린 방문 1개** |

**student_session_marks** (원장 처리: 사유 결석·출석 인정)
| 컬럼 | 타입 | 설명 |
|---|---|---|
| id, student_id, class_schedule_id, date | | UNIQUE(student_id, class_schedule_id, date) |
| type | VARCHAR(20) | `EXCUSED`(사유 결석)/`PRESENT_OVERRIDE`(출석 인정) |
| memo | VARCHAR(100) NULL | 병결 등 |
| marked_by | BIGINT FK users | |

### 3.5 V20 `student_points.sql`
**student_reward_rules**
| 컬럼 | 타입 | 설명 |
|---|---|---|
| id, store_id | | |
| metric | VARCHAR(30) | `ATTENDANCE_DAYS`, `PERFECT_MONTH`. 나중 `HOMEWORK_DONE` 등 |
| threshold | SMALLINT | 출석 N회. PERFECT_MONTH는 1 |
| period | VARCHAR(10) | `MONTH`(달마다 초기화)/`ALL`(누적) |
| points | INT | 1~10000 |
| name | VARCHAR(50) | "출석 10번 달성" |
| active | BOOLEAN | 삭제 대신 끄기 |

**student_point_ledger** (삽입만)
| 컬럼 | 타입 | 설명 |
|---|---|---|
| id, store_id, student_id | | |
| amount | INT | +적립 / -사용·취소 |
| type | VARCHAR(20) | `EARN_RULE`, `EARN_MANUAL`, `SPEND_EXCHANGE`, `REVERSAL`, `ADJUST` |
| rule_id | BIGINT NULL | |
| award_key | VARCHAR(60) NULL | 규칙 적립 멱등 키: `{ruleId}:{periodKey}:{seq}` (예 `7:2027-03:2`) |
| ref_type, ref_id | | `VISIT`/`STUDENT_CLOSING`/`COUPON`/`LEDGER`(취소 대상) |
| memo | VARCHAR(100) NULL | |
| created_by | BIGINT NULL | 시스템 적립은 NULL |
| created_at | | |
- `UNIQUE(student_id, award_key)` + 취소 행은 `UNIQUE(ref_type='LEDGER', ref_id)`(생성 컬럼) → 같은 보상 두 번 적립·두 번 취소 불가

**point_exchange_items** (교환 상품)
| 컬럼 | 타입 | 설명 |
|---|---|---|
| id, store_id | | |
| coupon_template_id | BIGINT FK coupon_templates | 기존 쿠폰 템플릿 재사용 |
| price | INT | 필요 포인트 |
| active | BOOLEAN | |

**coupons 변경** (받는 사람 일반화)
- `store_member_id` NULL 허용, `student_id BIGINT NULL FK students` 추가
- CHECK: `(store_member_id IS NULL) <> (student_id IS NULL)` — 둘 중 정확히 하나
- `source`에 `EXCHANGE` 추가, `ledger_id`(교환 차감 원장 행) 추가. 기존 RULE 조건 CHECK는 그대로

**student_attendance_closings / student_closing_summaries** (학생 월 마감)
- closing: id, store_id, period_start, period_end, closed_by/at, cancelled_by/at, `active_store_id` 생성 컬럼 UNIQUE(store, period) — 직원 마감(V5)과 같은 모양
- summary: closing_id, student_id, session_count, present, late, early_leave, absent, excused, missing_check_out (스냅샷, 삽입만)

PR 5 구현 메모 (V20):
- 원장에 `period_key`(2027-03 / ALL)·`award_seq`(몇 번째 적립) 컬럼을 더해 규칙·기간별 적립을 바로 찾는다. 같은 적립이 취소된 뒤 다시 채워지면 키에 `#2`, `#3`을 붙인다(유니크 키를 지키면서 다시 적립)
- 수동 지급은 `EARN_MANUAL`(+), 수동 차감은 `ADJUST`(−), 둘 다 사유 필수(CHECK). 교환 차감 행의 출처는 `EXCHANGE_ITEM`(교환 상품), 쿠폰은 `ledger_id`로 그 행을 가리키고 행 하나에 쿠폰 하나(UNIQUE)
- 취소 행 유니크는 생성 컬럼 `reversed_ledger_id`(REVERSAL일 때 ref_id)
- 규칙의 지표·횟수·기간은 만든 뒤 바꾸지 않는다(이름·점수만). 개근 규칙은 횟수 1·달마다로 고정(CHECK)
- summary 컬럼 이름은 `attended_count`(출석·지각·조퇴·출석 인정), `attendance_days`, `perfect`를 더했다

### 3.6 `guardians.sql` (번호: 머지 시점의 다음 빈 번호)
**guardian_links**
| 컬럼 | 타입 | 설명 |
|---|---|---|
| id, student_id, user_id | | |
| status | VARCHAR(20) | `ACTIVE`/`REVOKED`(원장 해제·학부모 해제) |
| linked_at, revoked_at | | |
| last_seen_at | DATETIME(6) NULL | 앱 안 알림 "안 읽음" 계산용 |
| active_key | 생성 컬럼 | ACTIVE일 때 `student_id:user_id` UNIQUE |
- 학생당 활성 연결 최대 4개(서비스 검증 `G004`)

**student_link_codes**
| 컬럼 | 타입 | 설명 |
|---|---|---|
| id, student_id | | |
| code_hash | CHAR(64) UNIQUE | SHA-256. 원문은 발급 응답에만 |
| expires_at | DATETIME(6) | 발급 후 7일 |
| used_at, used_by | | **1회용** |
| revoked_at | | |
| created_by | | |
- 학생당 미사용 코드 1개(생성 컬럼 UNIQUE). 두 번째 보호자는 연결 후 새 코드 발급

### 3.6a V24 `consent_withdrawal_records.sql` (익명 철회 기록, 결정 19·23)
| 컬럼 | 타입 | 설명 |
|---|---|---|
| id | BIGINT | |
| store_id | BIGINT FK stores | 학원 |
| method | VARCHAR(20) | PAPER / APP (CHECK) |
| form_version | VARCHAR(20) | 철회 기록의 동의서 문안 버전 |
| withdrawn_at | DATETIME(6) | 철회 시각 |
| purged_at | DATETIME(6) | 파기 시각 |
- 학생·보호자 id와 이름 등 알아볼 수 있는 값은 없다. 철회한 학생을 파기할 때 같은 트랜잭션에서 마지막 철회 기록을 옮겨 남긴다(삽입만)

### 3.6b V25 `attendance_notices.sql` (보호자 출석 연락, 결정 25)
| 컬럼 | 타입 | 설명 |
|---|---|---|
| store_id, student_id | BIGINT FK | |
| guardian_user_id | BIGINT FK users | 보낸 보호자 |
| type | VARCHAR(20) | `ABSENT`(결석해요) / `LATE`(늦어요) / `EARLY_LEAVE`(일찍 가요) |
| notice_date | DATE | 그날 |
| status | VARCHAR(20) | `PENDING` / `CANCELLED`(보호자 취소) / `CONFIRMED` / `REJECTED` |
| cancelled_at / decided_by·decided_at | | CHECK로 상태와 맞춘다 |
| pending_key | 생성 컬럼 UNIQUE | 같은 학생·날짜·종류의 처리 전 연락 1개 |
- **사유 칸 없음**(결정 25). 학생 파기 대상(8.5 순서의 회차 표시 다음)

### 3.7 학생 계정 — V26 `student_account_auth.sql`, V27 `student_account_management.sql`
학생 계정은 나이와 상관없이 `users.account_type = CHILD`(화면·문구는 "학생 계정"). 만든 주체로 관리 권한을 나눈다
| 만든 주체 `child_origin` | 대상 | 만드는 방법 | 관리 |
|---|---|---|---|
| `GUARDIAN` | 만 14세 미만(생년월일 없음 포함) | 연결된 보호자가 보호자 앱에서 | 그 자녀에 활성 연결된 보호자 누구나 재설정·정지·삭제, 원장·실장은 해제 |
| `SELF` | 만 14세 이상 | 원장·실장이 "만 14세 이상 확인" 후 발급한 학생 연결 코드로 학생 본인이 | 본인(비밀번호 변경·삭제, 후속 PR), 원장·실장 임시 비밀번호 재설정·해제. 보호자는 조회만 |

- **V26 users**: `account_type`(기본 STANDARD), `child_origin`, `login_id`(UNIQUE, `^[a-z0-9]{4,20}$` CHECK, 소문자 저장). email·phone은 STANDARD만. CHILD는 email·phone·`email_verified_at`을 가질 수 없다(CHECK — 인증되면 ROLE_VERIFIED가 되므로). 삭제(WITHDRAWN)한 CHILD는 login_id를 비워 같은 ID를 다시 쓸 수 있다
- **V26 students.user_id** `NULL UNIQUE FK users`: 학생당 계정 1개. 만들 때는 학생 행을 잠그고 확인한다(두 보호자가 동시에 만들면 하나만 201, 나머지 L002)
- **V27 child_account_guardians**(child_user_id, guardian_user_id, student_id, consent_version, agreed_at): GUARDIAN 계정을 만든 보호자의 법정대리인 동의 기록. 삽입만, 계정을 지워도 증빙으로 남고 학생 파기 때 삭제. 관리 권한은 이 행이 아니라 지금의 보호자 연결로 본다
- **V27 student_account_link_codes**: 보호자 연결 코드와 같은 형식·규칙(31자 중 10자, SHA-256, 7일, 1회용, 학생당 미사용 1개) + 발급한 원장의 14세 확인 시각 `age_confirmed_at`. 퇴원·철회 시 미사용 코드 폐기. 생년월일이 있는데 만 14세 미만이면 발급 거부(L005)
- **V27 student_consents `APP_SELF`**: SELF 계정 가입 때 1회(GRANT만). `self_user_id`, 원장 14세 확인 `age_confirmed_by`, 본인 14세 확인 `self_age_confirmed_at`. 학원 동의서가 아니라 계정 동의라 **학원 동의 이력·상태·생년월일 동의 판단에서 뺀다**(`StudentConsent.isAcademyConsent`). 학생 파기 때 함께 삭제
- 학생 계정 동의 문안은 학원 동의서와 별개: 보호자용 `SA-G-1`, 본인용 `SA-S-1`(수집 항목·목적·보관 기간·철회 방법, `StudentAccountConsentText`). 버전이 다르면 L007

---

## 4. 인증·권한

### 4.1 주체(principal) 정리
| 주체 | 인증 | principal | authority | 닿는 경로 |
|---|---|---|---|---|
| 사용자(사장·직원·학부모) | 기존 JWT | `Long userId`(그대로) | `ROLE_USER`(+이메일 인증 시 `ROLE_VERIFIED`) | `/api/v1/kiosk/**`·`/api/v1/me/student/**` 제외 전부 |
| 학생 계정(CHILD) | 기존 JWT (`at=CHILD`) | `Long userId` | `ROLE_CHILD`만 | `/api/v1/me/student/**`, `GET /users/me`, `POST /auth/logout-all` (4.4) |
| 태블릿 단말 | 단말 자격 쿠키 | `KioskPrincipal(deviceId, storeId)` | `ROLE_KIOSK` | `/api/v1/kiosk/**`만 |

- `SecurityConfig`: `/api/v1/kiosk/pair` permitAll(속도 제한), `/api/v1/kiosk/**` → `hasRole("KIOSK")`, `anyRequest()` → `hasRole("USER")`. `JwtAuthenticationFilter`는 `ROLE_USER`를 넣도록 한 줄 변경
- 왜 경로로 나누나: 기존 컨트롤러는 `@AuthenticationPrincipal Long userId`라서 단말 주체가 들어오면 null이 된다. 메서드마다 막는 대신 **필터 체인에서 아예 못 닿게** 한다. 회귀 테스트로 "단말 자격으로 기존 API 전부 403" 확인
- 학부모·학생은 store_members가 아니므로 기존 `@storeAuth.hasRole`에 절대 통과하지 않는다(역할 행이 없음)

### 4.2 단말 자격 (발급·폐기·범위)
1. 원장·실장(MANAGER 이상)이 "태블릿 추가" → 서버가 기기 행(PAIRING) + **페어링 코드 8자**(10분, 1회, 해시 저장)를 만들어 원장 화면에만 보여 준다
2. 태블릿 브라우저에서 `/kiosk` 접속 → 코드 입력 → `POST /api/v1/kiosk/pair` → 서버가 256비트 무작위 토큰 발급, `token_hash`만 저장, 상태 ACTIVE
3. 토큰은 **HttpOnly 쿠키 `hr_kiosk`**(Secure, SameSite=Strict, Path=/api/v1/kiosk, Max-Age 1년). JS가 읽을 수 없어 XSS로 빼가기 어렵다. 요청마다 `X-Requested-With` 필수(기존 `AuthCsrfFilter` 대상에 kiosk 경로 추가)
4. `KioskAuthenticationFilter`: kiosk 경로에서만 동작. `token_hash`로 기기 조회 → ACTIVE이고 매장이 ACTIVE·ACADEMY일 때만 인증. **매 요청 DB 조회**(태블릿 요청량이 적어 캐시 불필요, 폐기가 즉시 반영됨)
5. 범위: 그 학원의 PIN 조회·등원·하원·결과 화면만. 학생 목록·출석 기록 조회 API 없음
6. 폐기: 원장이 "사용 중지" → `REVOKED`, 다음 요청부터 401(`D002`). 재사용하려면 새로 페어링
7. 잠김: PIN 실패 하루 한도 초과 시 `LOCKED`(7.1절) → 원장이 "잠금 해제"
8. 학원이 STORE로 바뀔 수 없고(2.2), 매장 종료(`CLOSED`) 시 모든 단말 자동 무효

### 4.3 학부모 권한 (자녀 데이터만)
- `GuardianAuthService`(빈 이름 `guardianAuth`): `canView(studentId)` = 현재 사용자의 ACTIVE `guardian_links`가 있고, 학생이 ACTIVE 또는 LEFT(퇴원 후 보관기간 중 조회)일 때
- 실패는 원인 구분 없이 **404**(`G003`) — 다른 집 아이의 존재를 숨긴다
- 학부모는 쓰기 권한 없음: 조회, 앱 동의·철회, 연결 해제만
- 한 사람이 강사이면서 학부모일 수 있다(같은 users 계정). 두 권한은 독립

### 4.4 학생 계정 권한
- 로그인은 같은 `/auth/login {email, password}`: 값에 `@`가 없으면 login_id로 찾는다. 식별자는 trim·소문자. 실패 제한은 기존 정책(식별자+IP 등)
- 액세스 토큰 클레임 `at`(계정 종류). `at`이 없는 기존 토큰은 STANDARD, 재발급은 DB에서 읽는다
- `ROLE_CHILD`만 받는다 → `/me/student/**`(CHILD 전용, STANDARD는 403), 내 정보, 모든 기기 로그아웃만. 그 밖(이메일 인증·매장·초대 코드·보호자 API)은 403 `A013`. 매장 가입·보호자 연결은 서비스에서도 거부
- 볼 수 있는 것(후속 PR): 내 출석, 포인트, 다음 보상까지 남은 횟수, 내 쿠폰. 조회 기준은 보호자와 같다(ACTIVE·LEFT이고 보관 기간 안). **등원·하원 API 없음**(태블릿 PIN으로만, 집에서 찍기 방지)
- 재설정·정지·삭제·해제는 세션 세대를 올려 학생 기기를 모두 로그아웃시킨다. 삭제·해제·파기 = 연결 해제 + 익명화(login_id NULL, 이름 "탈퇴한 학생", 비밀번호 NULL, WITHDRAWN)
- 로그인 ID 중복(L003)으로 남의 ID를 알아내지 못하게: 본인 가입은 코드+IP별, 보호자 생성은 보호자별로 L003만 시간당 20회(넘으면 429). 본인 가입의 코드 실패(L001)는 IP별 10회로 따로 센다. 확인 순서는 코드 → 학생 상태(둘 다 L001) → 이미 계정(L002) → 로그인 ID 중복(L003)이라 유효한 코드 없이는 ID 존재 여부가 드러나지 않는다

### 4.5 기존 역할과의 관계 (학원)
| 기능 | OWNER(원장) | MANAGER(실장) | EMPLOYEE(강사) |
|---|---|---|---|
| 학생 등록·수정·퇴원, PIN 재발급 | O | O | X |
| 동의 기록 | O | O | X |
| 반·시간표·휴원일 | O | O | X |
| 출석 보드 조회 | 전체 | 전체 | **담당 반만**(결정 11) |
| 출석 수정·사유 결석 | O | O | X |
| 학생 출석 마감 | O | O | X |
| 포인트 규칙·교환 상품 | O | O | X |
| 포인트 교환·수동 지급 | O | O | X |
| 태블릿 추가·폐기·잠금 해제 | O | O | X |
| 학부모 연결 코드 발급·연결 해제 | O | O | X |
| 학생 연결 코드 발급(14세 확인)·학생 계정 해제·임시 비밀번호(SELF) | O | O | X |
| 학원 종류·GPS 위치 설정 | O | X | X |

---

## 5. 학생 출석 판정

### 5.1 태블릿 흐름
1. 학생이 PIN 입력 → `POST /kiosk/lookup {pin}`
   - 서버: 단말 학원의 `pin_hmac` 조회. 없음 → 실패 계수(단말), 응답은 "번호를 다시 확인해 주세요"(`D005`)
   - 있음 → 학생 ACTIVE 확인, 열린 방문이 있으면 action=`CHECK_OUT`, 없으면 `CHECK_IN`. Redis `kiosk:confirm:{id}`(TTL 30초, deviceId·studentId·action)에 저장, `{confirmId, studentName, action}` 반환
2. 태블릿: "**김민수** 등원할까요?" [맞아요] [아니에요]
3. [맞아요] → `POST /kiosk/confirm {confirmId}` (같은 단말만)
   - 학생 행 락 → 방문 생성/종료 → 포인트 규칙 판정·적립(같은 트랜잭션) → 응답 `{name, action, at, points, nextReward:{ruleName, remaining}, earned:[...]}`
   - 태블릿 결과 화면: 이름, "+10점!", 총 포인트, "다음 간식까지 **3번** 남았어요"를 크게 5초 표시 후 키패드로 복귀
   - PR 4는 포인트 없이 `{studentName, action, at}`만 (결과 화면에 포인트 자리만 남김). 확정 때도 학생 행 락 아래에서 다시 확인해, 다른 태블릿이 먼저 등원시켰으면 `D007`(2분 안) / `D006`
4. [아니에요] → `POST /kiosk/cancel {confirmId}` → **학생 단위 거절 계수**(7.1절)
- 하원 실수 방지: 등원 2분 안에 같은 PIN이면 "방금 등원했어요" 안내만(기록 안 함)
- 수업 없는 날 등원도 기록은 한다(자습). 출석 횟수에는 안 셈(5.4)

### 5.2 판정 규칙 (`StudentSessionPolicy.evaluate` — 조회 시점 순수 함수, 저장 안 함)
수업 회차 = (학생이 그날 수강 중인 반의 `class_schedules` 중 요일·유효기간이 맞는 행, 날짜). 휴원·휴강일 제외.

- 시각은 분 단위로 자른다(기존 `WorkStatusPolicy`와 동일)
- 회차에 연결되는 방문: 무효 아닌 방문 중 `[check_in, check_out(누락이면 수업 종료)]`가 `[수업 시작 - 60분, 수업 종료]`와 겹치는 것. 여러 개면 가장 이른 등원·가장 늦은 하원(중간 외출 무시). 연달은 두 수업은 방문 하나로 둘 다 출석
- 상태:
  - `UPCOMING`: 시작 전, 방문 없음
  - `NOT_ARRIVED`: 수업이 시작됐는데 아직 방문 없음 (PR 4에서 추가: 보드의 "미등원". 끝날 때까지 안 오면 `ABSENT`)
  - `IN_CLASS`: 등원해서 아직 안에 있고 수업이 끝나기 전 (수업 전 일찍 온 경우 포함)
  - `PRESENT`: 연결 방문 있음, 지각·조퇴 아님
  - `LATE`: 첫 등원 > 시작 + 지각 유예
  - `EARLY_LEAVE`: 하원 < 종료 - 조퇴 유예 (하원 누락이면 조퇴 아님)
  - `LATE` + `EARLY_LEAVE`는 플래그 두 개로 동시에 가능
  - `ABSENT`: 종료가 지났는데 연결 방문 없음
  - `EXCUSED`: 원장 표시(결석·지각·조퇴보다 우선)
  - `PRESENT_OVERRIDE`: 원장이 출석 인정(태블릿 고장 등)
  - `missingCheckOut` 플래그: 연결 방문이 하원 누락
- 하원 누락: 등원한 날 **23:59**까지 하원이 없으면 누락. 다음 PIN 입력이나 다음날 첫 조회 시 `missed_check_out_at`을 채워 닫는다(기존 출퇴근의 지연 처리와 같음). 판정은 출석으로 두고 "하원 기록 없음" 표시. 학부모 화면에도 "하원 기록 없음"
- 수강 기간(`class_enrollments`) 밖 날짜는 회차가 아님
- PR 4 구현 메모: 연결 창은 `[시작 − 60분, 종료)` — 종료 시각 이후(종료 시각 포함) 등원은 연결되지 않는다. 아직 안에 있는 방문은 지금까지, 하원 누락 방문은 수업 종료(등원한 날 23:59를 넘지 않음)까지 있었다고 본다. 하원 누락은 읽을 때 판정이 알아서 누락으로 보고, DB의 `missed_check_out_at`(= 등원한 날 23:59)은 그 학생의 다음 태블릿 확정 때 채운다(조회는 쓰지 않음)

### 5.3 원장 수정
- 방문 추가(MANUAL)·시각 수정(`effective_*`만 변경)·무효 처리, 사유 결석·출석 인정 표시
- 마감된 달은 막는다(`E010`, 학생 월 마감과 함께 PR 5)
- PR 4 구현 메모: 방문 추가는 등원·하원 모두 필요(같은 날, 지난 시각). 아직 안에 있는 방문은 시각 수정 대신 무효 처리(`E017`). 출석 인정은 오늘·지난 수업에만, 사유 결석은 미리 표시 가능. 시간표를 바꿔 아직 시작하지 않은 행이 지워지면 그 회차의 표시도 함께 지운다(FK ON DELETE CASCADE)
- 수정으로 출석 횟수가 바뀌면 포인트를 다시 맞춘다(5.4 취소 규칙)

### 5.3a 보호자 출석 연락 (결정 25)
- 보호자(활성 연결 + 자녀 수강 중): 결석해요 / 늦어요 / 일찍 가요 + 날짜(오늘(서울) ~ 30일 뒤, 그 학생 수업이 있는 날). 처리 전에는 연결된 보호자 누구나 취소
- 원장·실장: 오늘 출석 화면·학생 상세에서 확인 또는 반려. 강사는 그날 자기 담당 수업이 있는 학생의 연락만 본다(처리 불가)
- **결석해요 확인 → 그날 그 학생의 모든 회차를 사유 결석(EXCUSED)** — 5.3 표시와 같은 경로(마감된 달 E010, 출석 인정 표시가 있는 회차는 덮지 않음). 확인 뒤 표시를 지워도 연락은 CONFIRMED로 남는다
- **늦어요·일찍 가요 확인 → 판정 그대로**, "미리 연락함"만 남는다 (기존 표시는 사유 결석·출석 인정뿐이라 사유 결석으로 바꾸면 수업을 들은 학생이 결석 처리됨)
- 현재 규칙(바꾸지 않음): 사유 결석은 출석 횟수(포인트)에 안 들고 개근을 깨지 않는다. 지각·조퇴는 출석으로 세고 개근을 깨지 않는다
- 처리 결과(확인·반려)는 보호자 피드 `ATTENDANCE_NOTICE`. 앱 밖 알림(푸시·문자) 없음

### 5.4 포인트·마감 연결
- **출석 횟수**(ATTENDANCE_DAYS) = 기간 안에서 "그날 수업 회차가 1개 이상 있고, 그 회차에 연결된 방문이 있는 날" 수. 지각 포함, `EXCUSED` 제외, `PRESENT_OVERRIDE` 포함 (11장 결정 8)
- **포인트용 출석 횟수에서만 쓰는 규칙 (PR 5 리뷰)**: 학원 안에 있는(열린) 방문은 그날 아직 시작하지 않은 수업에 연결된 것으로 센다. 그래서 수업 60분보다 일찍 와도 등원하는 순간 적립되고 태블릿 결과 화면에 "+점"이 바로 뜬다.
  - 이유: 포인트의 목적은 등원 순간의 동기 부여다. 일찍 와서 기다리는 아이가 "+점"을 못 보고 하원 때나 다음 날에야 받으면 효과가 없다
  - 하원 때 다시 센다: 하원 시각이 그 수업 시작 60분 전보다 이르면(수업에 연결되지 않음) 그 적립은 `REVERSAL`로 취소된다. 시작 60분 전 이후 하원이면 조퇴로 연결돼 유지된다. 하원을 안 찍으면 하원 누락으로 수업 종료까지 있었다고 보므로 유지된다
  - 보드·달력의 판정(`StudentSessionPolicy`)은 바꾸지 않는다: 같은 학생이 보드에는 "학원에 있음 13:00 · 수업 전"으로 보인다. 판정은 "수업에 실제로 있었나"를, 포인트는 "오늘 수업 보러 왔나"를 센다
  - 구현: `AttendanceDaysSource`(포인트 쪽)에서만, 오늘 회차 중 `UPCOMING`이 있고 지금 열린 방문이 있으면 오늘을 출석한 날로 더한다
- 적립 시점: 등원 확정 순간 그날이 처음 출석으로 셈해지면 횟수 +1 → `floor(횟수 / N)`이 이미 적립된 seq보다 크면 `award_key = {rule}:{period}:{seq}`로 적립. 멱등 키라 동시 요청·재시도에도 한 번만
- "다음 보상까지 남은 횟수" = 활성 규칙 중 남은 횟수가 가장 적은 것의 `N - (횟수 % N)`
- 취소: 방문 무효·수정으로 `floor(횟수/N)`이 줄면 가장 큰 seq의 적립에 `REVERSAL` 행 추가. 잔액은 음수가 될 수 있고, 음수면 교환만 막는다
- **개근**(PERFECT_MONTH): 학생 월 마감에서만 판정. 그 달 회차가 1개 이상이고 `ABSENT` 0개(지각·조퇴 허용, `EXCUSED`는 결석 아님 — 결정 9) → 적립, `ref = STUDENT_CLOSING`
- 학생 월 마감: 끝난 달만, 오늘 진행 중 방문이 없을 것, 요약 스냅샷 삽입 → 개근 적립. 취소 시 그 마감의 개근 적립에 `REVERSAL`. 마감된 달은 방문 수정·사유 결석 표시가 막힌다
- 직원 마감과 독립: 강사 근태 마감이 학생 마감을 막지 않고 그 반대도 같다

### 5.5 교환
- 원장·실장 화면에서 학생 선택 → 교환 상품 선택 → 학생 행 락 → 잔액 ≥ 가격 확인(`B001`) → `SPEND_EXCHANGE` 원장 행 + 쿠폰 발급(`student_id`, `source=EXCHANGE`, 유효기간 = 템플릿 `valid_days`) 한 트랜잭션
- 사용은 기존 쿠폰 코드 사용 처리(`redeem`) 그대로. 교환 쿠폰 취소 시 포인트 환불(`REVERSAL`)
- 태블릿에서는 교환하지 않는다(PIN만으로 포인트를 쓰게 하면 친구 PIN 오남용 피해가 커짐)

### 5.6 확장(숙제 등)
- `metric`별로 횟수를 세는 인터페이스 `StudentMetricSource { int count(studentId, period) ; boolean isFinalOnClosing(); }`. ATTENDANCE_DAYS·PERFECT_MONTH 구현만 이번에. 숙제가 생기면 `HOMEWORK_DONE` 구현과 enum 값만 추가하고 적립·멱등·취소 로직은 그대로 쓴다

### 5.7 PR 5 구현 메모
- **적립·취소는 "맞추기" 하나로**: 출석이 바뀔 때마다(태블릿 확정, 방문 추가·수정·무효, 사유 결석·출석 인정) 그 날짜가 속한 기간의 횟수를 다시 세서 `받아야 할 적립 수 = floor(횟수/N)`에 맞춘다. 모자라면 다음 seq를 적립, 많으면 가장 큰 seq부터 `REVERSAL`. 같은 상태에서 몇 번 불러도 결과가 같다(멱등). 학생 행 락 안에서 실행
- 출석 → 포인트는 이벤트(`StudentAttendanceChangedEvent`, 동기·같은 트랜잭션)로 잇는다. 출석 패키지가 포인트를 모르게 하려고. 월 마감·마감 취소도 이벤트(`StudentMonthClosedEvent`, `StudentMonthClosingCancelledEvent`)
- "그날 첫 출석" 판정은 회차 판정을 쓰되, 포인트에서는 열린 방문을 그날 남은 수업에 연결된 것으로 본다(5.4). 일찍 와도 등원 순간 적립, 수업 시작 60분 전보다 이른 하원이면 하원 때 취소
- 누적(ALL) 규칙은 학생 등록일부터 오늘까지 센다
- 태블릿 결과의 "+N점"은 확정 전후 잔액 차이(양수일 때만), "다음 보상까지"는 켜진 규칙 중 남은 횟수가 가장 적은 것. 개근 규칙은 월 마감에서만 판정해 여기엔 안 나온다. 학원 설정 `kiosk_show_points`가 꺼져 있으면 포인트를 통째로 숨긴다
- 학생 월 마감은 그달 수강한 학생 행을 모두 잠그고 READ COMMITTED로 판정한다(잠금을 기다리는 동안 커밋된 수정까지 반영). "진행 중 방문"은 끝난 달이라 판정상 모두 하원 누락이고, 마감 때 DB에서도 닫는다. 이미 마감 `K003`, 마감 없음 `K005`(직원 마감 코드 재사용)
- 출석 수정의 E010 확인은 학생 행 락 뒤 잠금 읽기(`FOR SHARE`)로 해서 마감과 직렬화한다
- 직원 쿠폰 화면(지급 내역·취소)은 학생 교환 쿠폰을 보지도 취소하지도 않는다(환불 없이 취소되면 안 되므로). 사용 처리(코드 입력)는 직원 쿠폰과 같다

---

## 6. API·화면

### 6.1 원장·실장 (`/api/v1/stores/{storeId}/...`, ACADEMY만)
| 메서드·경로 | 권한 | 설명 |
|---|---|---|
| POST `/students` | MANAGER | 이름·학년·반 → PENDING_CONSENT |
| GET `/students?classId&status&q` | MANAGER | |
| GET/PATCH `/students/{id}` | MANAGER | |
| POST `/students/{id}/consents` | MANAGER | 서면 동의 기록(PAPER) → ACTIVE + **PIN 자동 발급, 응답에 1회만** |
| POST `/students/{id}/consents/withdraw` | MANAGER | 철회 기록 (8.4절) |
| POST `/students/{id}/pin` | MANAGER | PIN 재발급(1회 표시) |
| POST `/students/{id}/leave` | MANAGER | 퇴원 |
| GET `/students/{id}/attendance?month` | MANAGER (강사는 담당 반) | 회차별 판정 |
| POST `/students/{id}/link-codes` | MANAGER | 학부모 연결 코드(1회 표시) |
| DELETE `/students/{id}/link-codes/active` | MANAGER | |
| GET `/students/{id}/guardians` / DELETE `.../{linkId}` | MANAGER | |
| GET `/students/{id}/points` | MANAGER | 원장(내역) |
| POST `/students/{id}/points/adjust` | MANAGER | 수동 지급·차감(사유 필수) |
| POST `/students/{id}/exchanges` | MANAGER | 교환 |
| `/classes` CRUD, PUT `/classes/{id}/schedules` | MANAGER | 시간표는 "적용 시작일" 기준 교체 |
| POST/DELETE `/classes/{id}/enrollments` | MANAGER | |
| `/academy-holidays` CRUD | MANAGER | |
| GET/PATCH `/academy-settings` | MANAGER / OWNER | |
| GET `/student-attendance/today` | EMPLOYEE(담당 반)·MANAGER | 오늘 출석 보드 |
| POST `/student-visits`, PATCH/POST `.../{id}`, `.../{id}/void` | MANAGER | 수정 |
| PUT/DELETE `/student-session-marks` | MANAGER | 사유 결석·출석 인정 |
| POST/DELETE/GET `/student-closings/{yearMonth}` | MANAGER | 학생 월 마감 |
| `/student-reward-rules` CRUD + activate/deactivate | MANAGER | |
| `/point-exchange-items` CRUD | MANAGER | |
| POST `/kiosk-devices`, GET, POST `/{id}/pairing-code`, `/{id}/revoke`, `/{id}/unlock` | MANAGER | |
| GET `/consent-form` | MANAGER | 인쇄용 동의서(문안 버전 포함) |

### 6.2 태블릿 (`/api/v1/kiosk/...`)
| 메서드·경로 | 설명 |
|---|---|
| POST `/pair` | 페어링 코드 → 쿠키 발급 (공개, IP 속도 제한) |
| GET `/me` | 학원 이름·기기 이름·PIN 길이 |
| POST `/lookup` | PIN → confirmId·이름·action |
| POST `/confirm` | 등원/하원 확정 → 결과·포인트·남은 횟수 |
| POST `/cancel` | "아니에요" |

### 6.3 알바 GPS (기존 출퇴근 확장)
| 메서드·경로 | 권한 | 설명 |
|---|---|---|
| PUT `/stores/{id}/geofence` | OWNER | 위치(지도에서 핀)·반경·켜기 |
| GET `/stores/{id}/geofence` | EMPLOYEE | 위도·경도·반경 (사업장 위치) |
| POST `/stores/{id}/attendances/clock-in` | EMPLOYEE | 본문에 선택 필드 `presence: "INSIDE"\|"OUTSIDE"\|"UNAVAILABLE"` 추가. 기능 꺼져 있으면 무시 |
| GET/POST/DELETE `/me/location-consent` | USER | 위치 이용 동의·철회 |
- 판정은 **브라우저에서**(결정 13): `navigator.geolocation` 한 번 → 하버사인 거리 → `거리 ≤ 반경 + min(정확도, 50m)`이면 INSIDE. 권한 거부·시간 초과(5초)·동의 안 함 → UNAVAILABLE. 출근은 항상 받는다
- 결과는 신뢰 신호일 뿐 증명이 아니다(위치 조작 가능). 화면 문구도 "위치 확인됨 / 위치 확인 안 됨"으로만
- 이 절 전체는 서버 기능 플래그 `app.features.geofence-enabled`가 켜져 있을 때만 보이고 동작한다(8.6절)

### 6.4 학부모 (`/api/v1/guardian/...`)
| 메서드·경로 | 설명 |
|---|---|
| POST `/links {code}` | 자녀 연결 (속도 제한) |
| GET `/children` | 자녀 목록(이름·학원·오늘 상태·포인트) |
| GET `/children/{studentId}/attendance?month` | 회차별 판정 + 등원·하원 시각 |
| GET `/children/{studentId}/points` | 잔액·내역·다음 보상까지 |
| GET `/children/{studentId}/coupons` | 교환 쿠폰 |
| GET `/feed?before` | 앱 안 알림: 자녀 등원·하원·적립 (방문·원장에서 조회해 만듦, 별도 테이블 없음). 안 읽음 = `last_seen_at` 이후 |
| POST `/feed/seen` | |
| POST `/children/{studentId}/consents` / `.../withdraw` | 앱 동의·철회 |
| DELETE `/children/{studentId}` | 연결 해제 |
| GET·POST `/children/{studentId}/attendance-notices` | 출석 연락 목록(날짜 60일 전부터) · 보내기 `{type, date}` |
| POST `/children/{studentId}/attendance-notices/{noticeId}/cancel` | 처리 전 연락 취소 |

학원 쪽(`/api/v1/stores/{storeId}`): GET `/attendance-notices?date`(강사는 담당 수업 학생만), GET `/students/{studentId}/attendance-notices`, POST `/attendance-notices/{id}/confirm`·`/reject`(원장·실장)

### 6.5 학생 계정 (V27)
보호자(`/api/v1/guardian/children/{studentId}`, 연결된 자녀만, 실패 404 G003)
| API | 설명 |
|---|---|
| GET `/account` | 학생 계정 `{loginId, origin, status, createdAt, manageable}`. 없으면 204. SELF면 `manageable=false` |
| GET `/account/consent-form` | 보호자용 문안(버전 + 본문) |
| POST `/account` `{loginId, password, consentVersion}` | GUARDIAN 계정 생성 + 연결 + 법정대리인 동의 기록. 만 14세 이상 L005, 이미 계정 L002, ID 중복 L003 |
| POST `/account/password` · `/account/suspend` · `/account/resume` · DELETE `/account` | GUARDIAN 계정만(SELF는 403 L004) |

원장·실장(`/api/v1/stores/{storeId}/students/{studentId}`, MANAGER 이상·학원만)
| API | 설명 |
|---|---|
| GET `/account` | 학생 계정 + 미사용 학생 연결 코드(만료 시각만) |
| POST `/account-codes` `{ageConfirmed: true}` | 학생 연결 코드 발급(no-store). 체크 필수 |
| DELETE `/account-codes/active` | 미사용 코드 폐기 |
| POST `/account/password-reset` | SELF 계정 임시 비밀번호 12자(no-store). GUARDIAN은 L004 |
| DELETE `/account` | 연결 해제 + 익명화(두 종류 모두) |

학생 본인(로그인 없이): GET `/api/v1/student-accounts/consent-form`(본인용 문안), POST `/api/v1/student-accounts` `{code, loginId, password, selfAgeConfirmed, consentVersion}` → SELF 계정 + APP_SELF 동의

학생 본인 (`/api/v1/me/student`, CHILD만). 조회 본문은 보호자의 자녀 정보와 같고 볼 수 있는 기준도 같다(수강 중, 퇴원 뒤 보관 기간 안). 철회·보관 기간 지남·계정 연결 해제는 404 E001. 생년월일·보호자·다른 학생 정보 없음

| API | 동작 |
|---|---|
| GET `` | 이름·학원·상태·포인트·오늘 등하원(수강 중만)·`origin`(GUARDIAN/SELF)·`manageable`(SELF면 true) |
| GET `/attendance?month` · `/points` · `/coupons` | 보호자 `/guardian/children/{id}/…`와 같은 본문 (`month` 비우면 이번 달) |
| POST `/password` `{currentPassword, newPassword}` | SELF만(GUARDIAN은 L004). 현재 비밀번호가 틀리면 L008. 성공하면 204 + 모든 기기 로그아웃 + 리프레시 쿠키 만료(로그아웃 API와 같은 Set-Cookie) |
| DELETE `/account` `{password}` | SELF만. 연결 해제 + 익명화(원장 해제와 같음) + 모든 기기 로그아웃 + 리프레시 쿠키 만료. 본인 동의 기록(APP_SELF)은 남는다 |

- 틀린 현재 비밀번호(L008)만 사용자별로 센다: 변경·삭제 합쳐 시간당 10회 (`STUDENT_SELF_PASSWORD_FAILURE_USER`), 넘으면 429
- 변경·삭제는 학생 행을 기본 키로 먼저 잠근다 (원장 해제와 같은 순서). user_id 인덱스로 잠그면 원장 해제와 잠금 순서가 엇갈려 교착된다

### 6.6 화면
| 사용자 | 화면 |
|---|---|
| 원장·실장 | 학생 목록·등록(PIN 1회 표시·인쇄용 PIN 카드), 학생 상세(출석 달력·포인트 내역·보호자·동의 기록·교환), 반·시간표(주간 표), 휴원일, 오늘 출석 보드(반별 등원/미등원/지각), 학생 월 마감, 포인트 규칙·교환 상품, 태블릿 관리(추가·페어링 코드·사용 중지·잠금 해제), 동의서 인쇄 |
| 강사 | 기존 "내 근무" + 담당 반 오늘 출석 보드(조회) |
| 태블릿 `/kiosk` | 페어링, 숫자 키패드(큰 버튼), 이름 확인, 결과(큰 글씨 포인트·남은 횟수·짧은 축하 효과, 5초 후 복귀), 잠김 안내, 연결 끊김 안내 |
| 학부모 | 자녀 연결(코드 입력), 동의 확인, 자녀 홈(오늘 등원·하원, 이번 달 출석 달력, 포인트·다음 보상, 쿠폰), 알림 목록. 매장 선택 화면에 "내 자녀" 영역 |
| 알바(직원) | 출근 버튼 첫 사용 시 위치 이용 동의 모달(거절 가능), 출근 결과 배지. 사장 출퇴근 목록에 "위치 확인 안 됨" 배지, 매장 설정에 위치·반경 |
| 랜딩 | 공통 히어로 → 업종 탭 [알바 매장 \| 학원] (`?for=academy`로 공유 가능) → 탭별 고민·기능·사용법·FAQ, 요금·CTA 공통. 내용은 `lib/landing.ts`에 탭별 객체 |
| 학생 계정 | 내 출석 달력, 포인트·남은 횟수, 내 쿠폰 (웹 후속 PR) |

---

## 7. 보안

### 7.1 PIN 무차별 대입
- 저장: **HMAC-SHA256(pepper, storeId:PIN)**. 왜 bcrypt가 아닌가: PIN이 학생을 식별하는 키라 "어느 학생의 PIN인지"를 찾아야 한다. bcrypt는 학생 수만큼 비교해야 해서(200명 × 100ms) 불가능하고, 해시 없이 평문은 DB 유출 시 바로 노출된다. pepper는 환경변수(`KIOSK_PIN_PEPPER`, DB와 분리)라 DB만 유출되면 4~6자리도 오프라인 대입 불가. `pin_key_version`으로 교체 가능
- PIN 키: 환경변수 `STUDENT_PIN_SECRET`(Base64, 32바이트 이상, 다른 키와 다른 값). 없으면 기동 실패
- PIN은 **서버가 무작위 생성**(원장이 고르지 않음). 원장이 고르게 하면 "이미 사용 중" 응답이 다른 학생 PIN을 알려 준다. 쉬운 번호(0000, 1234, 같은 숫자 반복, 연속) 제외
- 시도 제한(`RateLimitPolicy` 추가, 실패만 계수):
  - `KIOSK_PIN_FAILURE_DEVICE_SHORT`: 단말당 5회/1분 → 1분 대기
  - `KIOSK_PIN_FAILURE_DEVICE`: 단말당 20회/1시간
  - `KIOSK_PIN_FAILURE_DEVICE_DAY`: 단말당 50회/24시간 → 단말 `LOCKED`(DB) + 원장 화면 경고, 원장 해제 전까지 사용 불가
  - `KIOSK_PIN_DENY_STUDENT`: 학생당 "아니에요" 3회/10분 → 그 학생 PIN 10분 정지(남의 PIN을 알아낸 뒤 이름 보고 거절하며 탐색하는 것 차단)
- 계산: 4자리·학생 200명이면 한 번 추측 성공 확률 2%, 시간당 최대 20번 → "아무 학생이나" 맞힐 확률이 높다. 피해는 **가짜 등원 기록 + 그 학생 이름·포인트 노출**이고, 학부모가 가짜 "등원"을 보게 되는 게 가장 큰 문제. 대응: 태블릿은 원장 시야 안에 두기(안내 문구), **활성 학생이 50명을 넘으면 원장 화면에 "6자리 PIN을 권해요" 안내**(설정에서 6자리로 바꾸면 PIN 재발급), 실패가 쌓이면 원장에게 경고. 4자리 기본 여부는 결정 3
- 응답은 실패 이유를 구분하지 않는다("번호를 다시 확인해 주세요")

### 7.2 단말 분실·도난
- 원장 "사용 중지" → 즉시 401(매 요청 DB 확인). 쿠키는 Path=/api/v1/kiosk라 다른 API에 안 붙고, 붙어도 `ROLE_KIOSK`는 다른 경로 403
- 훔친 단말로 할 수 있는 것: PIN 추측(위 제한) 뿐. 학생 목록·기록 조회 API 자체가 없다
- 원장 화면에 기기별 `last_seen_at` 표시 → 학원 밖에서 쓰이는지 의심 가능. IP 고정은 학원 공유기 IP가 바뀌어 운영이 깨지므로 하지 않음
- 페어링 코드: 10분·1회·해시, `KIOSK_PAIR_FAILURE_IP` 10회/1시간

### 7.3 학부모 연결 코드 오남용
- 10자(혼동 문자 제외 31종 ≈ 49비트), SHA-256 저장, 7일, **1회용**, 학생당 미사용 1개
- `GUARDIAN_LINK_FAILURE_USER` 10회/1시간, `GUARDIAN_LINK_FAILURE_IP` 30회/1시간. 실패 응답은 없음·만료·사용됨을 구분하지 않음(`G001`)
- 연결되면 원장 화면 학생 상세에 "보호자 연결됨(이름·이메일·시각)" 표시 → 모르는 연결은 원장이 해제
- 학생당 활성 연결 최대 4개
- 원장에게 "코드는 보호자에게 직접 전달" 안내, 인쇄용 연결 안내문 제공

### 7.4 그 밖
- 태블릿 결과 화면에 학생 이름·포인트가 뒤 학생에게 보인다(요구사항). 출석 기록·다른 학생 정보는 보이지 않는다. 가운데 글자 가리기는 설정 대신 결정 4로
- 학부모 화면의 쿠폰 코드는 자녀 쿠폰만
- 로그: 요청 본문 로깅이 있다면 kiosk PIN·위치 필드를 남기지 않는다(구현 시 확인)

---

## 8. 개인정보·위치정보 법 검토 요약

### 8.1 역할 구분
- 학생·학부모 정보의 **개인정보처리자는 학원**이고 이 서비스는 **수탁자**다(개인정보보호법 제26조 업무위탁). 동의를 받을 의무는 학원에, 기록·보관·파기를 돕는 도구는 서비스에. 이용약관·처리방침에 위탁 관계를 적는다 **(확인 필요: 위탁 계약서 양식)**

### 8.2 만 14세 미만 동의 (정한 것 6)
| | A. 원장이 서면 동의 수령 기록 | B. 학부모가 앱에서 동의 후 활성화 |
|---|---|---|
| 현실성 | 학원은 이미 수강신청서로 동의서를 받는다 | 학부모가 가입하지 않으면 아이가 태블릿을 못 씀 → 서비스가 안 돌아감 |
| 증거력 | 원장 기록 + 종이 보관 위치. 서비스는 실제 서명 여부를 모름 | 이메일 인증된 계정·시각·문안 버전 — 강함 |
| 처리자 의무와 맞음 | 맞음(처리자인 학원이 받음) | 서비스가 대신 받는 구조 → 위탁 범위 확인 필요 |

**추천: A를 활성화 조건으로, B를 보강으로.** 학생 등록 → 원장이 서면 동의 기록(누가·언제·문안 버전·보관 위치) → ACTIVE·PIN 발급. 학부모가 나중에 연결하면 앱에서 같은 문안을 다시 보여 주고 동의 기록(APP)을 추가한다. 인쇄용 동의서 문안은 서비스가 제공해 항목이 빠지지 않게 한다.
- 근거: 개인정보보호법 **제22조의2 제1항**(만 14세 미만 아동 개인정보 처리 시 법정대리인 동의), **제22조의2 제2항**(동의를 받기 위한 법정대리인 최소 정보는 동의 없이 수집 가능), **시행령 제17조의2**(법정대리인 동의 확인 방법: 서면 교부·우편·팩스, 휴대전화 문자, 이메일 등) **(확인 필요: 각 호 내용과 "원장 기록"이 서면 방법을 충족하는지)**
- 14세 이상 학생: 법정대리인 동의 의무는 없지만, 학원은 보통 보호자와 계약한다. 단순하게 **모든 학생에 같은 절차**(보호자 서면 동의)를 쓰고 생년월일을 받지 않는다(결정 6). 14세 이상 학생의 처리 근거를 보호자 동의로 할 수 있는지, 본인 동의가 따로 필요한지 **(확인 필요)**
- 수강 계약 이행에 필요한 처리(제15조 제1항 제4호)를 근거로 동의 없이 출석을 처리할 수 있는지 **(확인 필요)** — 확인 전까지는 동의를 받는 쪽으로 설계

### 8.3 동의 전 저장 범위
- 저장: 이름, 학년, 반 배정(원장이 수강 관리를 위해 이미 가진 정보), 동의 상태
- 하지 않음: PIN 발급, 태블릿 출석, 포인트, 학부모 연결 코드
- 근거: 제22조의2 제2항은 "법정대리인" 정보만 언급하므로 동의 전 아동 이름 저장이 허용되는지 **(확인 필요)**. 보수안: 동의 기록과 학생 등록을 한 화면에서 동시에 처리(등록 = 동의 수령 확인 체크 필수)하면 "동의 전 저장"이 사라진다 → **이 보수안을 기본 흐름으로 추천**하고 PENDING_CONSENT는 "학부모 앱 동의 대기"에만 쓴다

### 8.4 동의 철회
- 철회 기록(PAPER 또는 APP) → 즉시 `CONSENT_WITHDRAWN`: PIN 삭제(`pin_hmac` NULL), 태블릿·학부모 조회 차단, 포인트 적립 중지, 연결 코드 폐기
- `purge_after = 오늘`로 두고 매일 새벽 배치가 파기: students 행과 방문·표시·원장·동의(철회 기록 제외)·연결·학생 쿠폰 삭제. 철회 기록 자체는 "철회를 처리했다"는 증거로 학생 식별정보 없이(학생 이름 제거, 학원 id·시각만) 남긴다
- 근거: 제37조(처리정지·동의 철회), 제21조(파기, 지체 없이) **(확인 필요: 철회 후 파기 기한, 다른 법령상 보존 의무)**
- 학원법상 원생 관련 장부 보존 의무가 출석 기록을 포함하는지 **(확인 필요: 학원의 설립·운영 및 과외교습에 관한 법률 시행규칙 비치 장부)** — 포함되면 그 항목만 보존 기간 동안 분리 보관

### 8.5 퇴원 후
- `LEFT` + `purge_after = 퇴원일 + retention_days_after_leave`(기본 365일, 결정 14). 그동안 원장·학부모 조회만, 이후 같은 배치로 파기 **(확인 필요: 보유 기간을 동의서에 명시)**
- 파기 배치 0단계(학생 계정, V27): 학생 계정 연결 해제 + 익명화, `student_account_link_codes`·`child_account_guardians` 삭제. APP_SELF 동의 행은 8단계(`student_consents`)에서 함께 삭제

### 8.6 위치정보 (알바 GPS)
- 전제: 직원 브라우저 좌표는 **개인위치정보**다(위치정보의 보호 및 이용 등에 관한 법률 제2조). 제2조의 위치기반서비스사업 정의상 **판정을 단말에서 하든 서버에서 하든** 위치정보를 이용한 서비스로 볼 수 있다. 그래서 "단말 안 판정이면 의무가 줄어든다"는 기대에 기대지 않고, **위치기반서비스사업 신고(제9조)를 하는 것으로 가정**한다
- 신고 시점: 소상공인·1인 창조기업 특례(**제9조의2**)로 사업 개시 후 1개월 안에 신고할 수 있다. 그래도 순서는 14장 배포 체크리스트대로 **신고 → 기능 켜기**로 한다
- 신고 사업자에게 따라오는 의무(약관 명시·이용 동의 제19조, 이용·제공 사실 확인자료 기록 제16조 등)는 신고 준비 때 조문 원문으로 다시 정리한다 **(확인 필요: 신고 서류와 확인자료 기록 범위)**
- **좌표 미저장 설계는 유지한다.** 브라우저가 사업장 좌표(사업장 주소, 개인위치정보 아님)를 받아 단말 안에서 거리를 계산하고 서버에는 `INSIDE/OUTSIDE/UNAVAILABLE`만 보낸다. 서버는 좌표를 받지도·저장하지도·로그하지도 않는다. 목적은 의무 회피가 아니라 **최소 수집**과 유출 시 피해 축소
  - 한계: 결과 조작이 쉽다. 서버 판정도 브라우저 좌표 조작에 똑같이 약하므로 실제 보안 차이는 작다
- **기능 플래그**: 서버 설정 `app.features.geofence-enabled`(기본 `false`)
  - 꺼져 있으면: 매장 위치 설정 화면, 위치 이용 동의 모달, 출근 시 presence 계산·전송을 웹에서 **모두 숨긴다**(웹은 공개 설정 API로 플래그를 읽음). 서버는 `clock-in`의 `presence`를 **무시**(저장 안 함)하고 위치 설정·동의 API는 404
  - 켜는 조건: 14장 체크리스트 1번(신고 완료)
- 동의 화면: **넣는다**. 근로자가 거부할 수 있어야 한다(거부해도 출근은 받고 "위치 확인 안 됨"만). 동의 기록 `user_location_consents`(문안 버전·시각·철회)
- 근로자 위치 확인이 근로자 개인정보 처리로서 사업주 쪽 고지·동의가 필요한지 **(확인 필요: 개인정보보호법 제15조, 근로자참여법 등)** — 사장 설정 화면에 "직원에게 미리 알려 주세요" 안내
- 알바가 만 14세 미만인 경우는 근로기준법상 사실상 없음(제64조, 15세 미만 원칙 금지) — 위치정보법상 아동 조항 검토 생략

### 8.7 확인 필요 목록 (한곳에)
1. 개인정보보호법 시행령 제17조의2 각 호와 "원장의 서면 수령 기록"이 법정대리인 동의 확인 방법으로 충분한지
2. 동의 전 아동 이름·학년 저장 허용 여부 (제22조의2 제2항 범위)
3. 14세 이상 학생 처리 근거(보호자 동의로 충분한지)
4. 수강 계약 이행(제15조 제1항 제4호)을 출석 처리 근거로 쓸 수 있는지
5. 동의 철회 후 파기 기한과 학원법상 장부 보존 의무
6. 위탁 관계(제26조) 문서화 방식
7. 위치정보법: 위치기반서비스사업 신고 서류, 신고 사업자의 약관·동의·확인자료 기록 의무 범위 (신고는 하는 것으로 가정, 8.6절)
8. 근로자 위치 확인에 대한 사업주의 고지·동의 의무

---

## 9. 새 ErrorCode
기존 접두어 A, C, I, K, M, P, R, S, T, U, W, Y. 새로 **D(단말), E(학생·반), G(보호자), B(포인트), N(동의)**. 학생 계정(V26·V27)에서 **L(학생 계정)** 추가.

| 코드 | 이름 | 상태 | 메시지 |
|---|---|---|---|
| D001 | KIOSK_PAIRING_CODE_INVALID | 400 | 연결 코드가 맞지 않거나 만료되었습니다. |
| D002 | KIOSK_DEVICE_UNAUTHORIZED | 401 | 이 태블릿은 연결이 끊겼습니다. 원장님께 문의해 주세요. (PR 4: 사용 중지·다시 연결·학원 종료 모두 같은 응답) |
| D003 | KIOSK_DEVICE_LOCKED | 423 | 잘못된 입력이 많아 잠겼습니다. 원장님께 문의해 주세요. |
| D004 | KIOSK_DEVICE_NOT_FOUND | 404 | 태블릿을 찾을 수 없습니다. |
| D005 | KIOSK_PIN_NOT_MATCHED | 400 | 번호를 다시 확인해 주세요. |
| D006 | KIOSK_CONFIRM_EXPIRED | 409 | 시간이 지났어요. 번호를 다시 입력해 주세요. |
| D007 | KIOSK_TOO_SOON | 409 | 방금 등원했어요. |
| D008 | KIOSK_DEVICE_STATE_INVALID | 409 | 지금 태블릿 상태에서는 할 수 없습니다. (PR 4: 잠기지 않은 태블릿 잠금 해제, 사용 중지한 태블릿 다시 연결 등) |
| E001 | STUDENT_NOT_FOUND | 404 | 학생을 찾을 수 없습니다. |
| E002 | STUDENT_CONSENT_REQUIRED | 409 | 보호자 동의가 기록된 학생만 사용할 수 있습니다. |
| E003 | STUDENT_NOT_ACTIVE | 409 | 수강 중인 학생이 아닙니다. |
| E004 | PIN_GENERATION_FAILED | 503 | PIN을 만들지 못했습니다. 다시 시도해 주세요. |
| E005 | CLASS_NOT_FOUND | 404 | 반을 찾을 수 없습니다. |
| E006 | CLASS_SCHEDULE_OVERLAP | 409 | 같은 반의 수업 시간이 겹칩니다. |
| E007 | ENROLLMENT_DUPLICATE | 409 | 이미 이 반에 등록된 학생입니다. |
| E008 | ACADEMY_ONLY | 404 | 학원에서만 쓸 수 있는 기능입니다. |
| E009 | STUDENT_VISIT_NOT_FOUND | 404 | 출석 기록을 찾을 수 없습니다. |
| E010 | STUDENT_PERIOD_CLOSED | 409 | 마감된 달의 학생 출석은 바꿀 수 없습니다. |
| E011 | STUDENT_CLOSING_NOT_ALLOWED | 409 | 아직 마감할 수 없는 달입니다. 끝난 달만 마감할 수 있습니다. |
| E012 | CLASS_NAME_DUPLICATE | 409 | 같은 이름의 반이 이미 있습니다. (PR 3에서 추가) |
| E013 | ENROLLMENT_NOT_FOUND | 404 | 이 반에 등록된 학생이 아닙니다. (PR 3) |
| E014 | ACADEMY_HOLIDAY_DUPLICATE | 409 | 같은 날 같은 대상의 휴원·휴강이 이미 있습니다. (PR 3) |
| E015 | ACADEMY_HOLIDAY_NOT_FOUND | 404 | 휴원·휴강 기록을 찾을 수 없습니다. (PR 3) |
| E016 | CLASS_INACTIVE | 409 | 운영을 멈춘 반입니다. (PR 3) |
| E017 | STUDENT_VISIT_IN_PROGRESS | 409 | 아직 하원하지 않은 기록은 고칠 수 없습니다. 하원 후에 고치거나 무효 처리해 주세요. (PR 4) |
| E018 | STUDENT_SESSION_NOT_FOUND | 404 | 그날 이 학생의 수업이 없습니다. (PR 4: 사유 결석·출석 인정 대상 확인) |
| E019 | SESSION_MARK_NOT_FOUND | 404 | 결석·출석 처리 기록을 찾을 수 없습니다. (PR 4) |
| E020 | STUDENT_VISIT_VOIDED | 409 | 무효 처리된 출석 기록입니다. (PR 4) |
| E021 | STUDENT_GROUP_NOT_FOUND | 404 | 소속 반을 찾을 수 없습니다. (15장) |
| E022 | STUDENT_GROUP_NAME_DUPLICATE | 409 | 같은 이름의 소속 반이 이미 있습니다. (15장) |
| E023 | STUDENT_GROUP_CLOSED | 409 | 닫은 소속 반입니다. (15장) |
| E024 | STUDENT_BIRTH_DATE_INVALID | 400 | 생년월일은 오늘보다 이전이어야 합니다. (15장) |
| E025 | STUDENT_BIRTH_DATE_CONSENT_REQUIRED | 400 | 새 동의서를 받은 뒤 입력할 수 있어요. (15장) |
| G001 | LINK_CODE_INVALID | 400 | 연결 코드가 맞지 않거나 만료되었습니다. |
| G002 | ALREADY_LINKED | 409 | 이미 연결된 자녀입니다. |
| G003 | CHILD_NOT_FOUND | 404 | 자녀 정보를 찾을 수 없습니다. |
| G004 | GUARDIAN_LIMIT_EXCEEDED | 409 | 보호자는 4명까지 연결할 수 있습니다. |
| B001 | INSUFFICIENT_POINTS | 409 | 포인트가 부족합니다. |
| B002 | STUDENT_REWARD_RULE_NOT_FOUND | 404 | 보상 규칙을 찾을 수 없습니다. |
| B003 | EXCHANGE_ITEM_UNAVAILABLE | 409 | 지금 교환할 수 없는 상품입니다. (꺼진 상품 또는 꺼진 쿠폰 종류) |
| B004 | EXCHANGE_ITEM_NOT_FOUND | 404 | 교환 상품을 찾을 수 없습니다. (PR 5) |
| E026 | ATTENDANCE_NOTICE_NOT_FOUND | 404 | 출석 연락을 찾을 수 없습니다. |
| E027 | ATTENDANCE_NOTICE_DATE_INVALID | 400 | 오늘부터 30일 안의 날짜만 보낼 수 있어요. |
| E028 | ATTENDANCE_NOTICE_DUPLICATE | 409 | 같은 날 같은 연락을 이미 보냈어요. |
| E029 | ATTENDANCE_NOTICE_ALREADY_CLOSED | 409 | 이미 처리되었거나 취소된 연락입니다. |
| N001 | CONSENT_ALREADY_GRANTED | 409 | 이미 동의가 기록되어 있습니다. |
| N002 | CONSENT_NOT_GRANTED | 409 | 철회할 동의가 없습니다. |
| A013 | CHILD_ACCOUNT_RESTRICTED | 403 | 학생 계정으로는 이용할 수 없습니다. (V26) |
| L001 | STUDENT_ACCOUNT_CODE_INVALID | 400 | 학생 연결 코드가 맞지 않거나 만료되었습니다. (없음·만료·사용·폐기·학생 비활성 구분 없음) |
| L002 | STUDENT_ACCOUNT_EXISTS | 409 | 이미 학생 계정이 있습니다. |
| L003 | LOGIN_ID_DUPLICATED | 409 | 이미 사용 중인 로그인 ID입니다. |
| L004 | STUDENT_ACCOUNT_NOT_MANAGEABLE | 403 | 이 학생 계정을 관리할 권한이 없습니다. |
| L005 | STUDENT_ACCOUNT_AGE_MISMATCH | 409 | 학생 나이에 맞지 않는 방법입니다. |
| L006 | STUDENT_ACCOUNT_NOT_FOUND | 404 | 학생 계정을 찾을 수 없습니다. |
| L007 | STUDENT_ACCOUNT_CONSENT_OUTDATED | 409 | 학생 계정 안내가 변경되었습니다. |
| L008 | STUDENT_PASSWORD_MISMATCH | 400 | 현재 비밀번호가 올바르지 않습니다. (401이 아님: 웹이 토큰 재발급·로그아웃으로 처리하지 않게) |
| (위치) | 기존 C001 INVALID_INPUT | 400 | 반경 범위 밖·좌표 누락 |

---

## 10. 테스트 계획

### 단위 (Spring 없음)
- `StudentSessionPolicyTest`: 정시·지각 경계(유예 = 같음/넘음)·조퇴·지각+조퇴·결석·하원 누락·중간 외출·연달은 두 수업·시작 60분 전 등원·수업 후 등원(결석)·휴강·수강 기간 밖·EXCUSED/PRESENT_OVERRIDE 우선
- `PinHasherTest`: 같은 PIN 다른 학원 → 다른 값, pepper 버전
- `PinGeneratorTest`: 길이, 쉬운 번호 제외
- `PointProgressTest`: 남은 횟수, seq 계산, 감소 시 취소 대상
- `StudentTest`·`KioskDeviceTest`·`GuardianLinkTest`: 상태 전이 도메인 메서드
- 웹: `geofence.test.ts`(하버사인·정확도 보정·권한 거부/시간 초과 → UNAVAILABLE), `terms.test.ts`, 랜딩 탭 상태, 태블릿 화면 상태 기계

### 통합 (Testcontainers MySQL·Redis, `*ApiTestSupport` 패턴)
- 권한 분리: 단말 쿠키로 기존 API(근무표·쿠폰·급여 등 대표 경로) 403, 사용자 JWT로 kiosk 경로 403, 폐기 단말 401, 다른 학원 단말로 다른 학원 PIN 실패
- 페어링: 1회용·만료·속도 제한
- PIN: 학원 안 중복 충돌 시 재생성, 실패 한도(단기·하루 → LOCKED), 학생 거절 3회 → 정지
- 등원·하원 토글, 2분 안 재입력, 하원 누락 지연 처리, 동시 확정(같은 confirmId 두 번 → 1건)
- `StudentCheckInConcurrencyTest`: 같은 학생 두 단말 동시 등원 → 열린 방문 1개
- 포인트: N번째 등원에 1회 적립, 동시 요청 멱등, 방문 무효 → 취소, 교환 잔액 부족, 교환 쿠폰 취소 → 환불
- 학생 월 마감: 끝난 달만, 개근 적립, 취소 → 취소 행, 마감 후 수정 E010
- 학부모: 코드 1회용·만료·속도 제한·실패 응답 동일, 다른 자녀 404, 연결 해제 후 404, 4명 제한
- 동의: 동의 없으면 PIN 없음·태블릿 실패, 철회 → 즉시 차단, 파기 배치 후 행 삭제(철회 증거 행만 남음)
- STORE 종류에서 학원 API 404, 강사 담당 반만 조회
- GPS: presence 저장, 꺼진 매장은 무시, 잘못된 값 400
- 마이그레이션: 학원 마이그레이션마다(V16, V18~V20, 이후 보호자 등은 머지 시점 번호) 각각 `V{n}MigrationTest`(기본값·CHECK·생성 컬럼 UNIQUE), `EntitySchemaTest`

---

## 11. 결정 (17개 모두 추천안 채택)
| # | 결정 | 채택 (추천안) |
|---|---|---|
| 1 | 조직 종류 방식 | **종류 컬럼 + 화면 용어** (2.1) |
| 2 | 학원의 MANAGER 이름 | **실장님** (대안: 부원장님) |
| 3 | PIN 길이 | **기본 4자리**, 설정으로 6자리. 활성 학생이 **50명을 넘으면** 원장 화면(학생 목록·학원 설정)에 "6자리 PIN을 권해요" 안내 |
| 4 | 태블릿 이름 표시 | **전체 이름** (요구대로). 대안: 가운데 가리기 "김*수" |
| 5 | 보호자 동의 방식 | **원장 서면 기록 = 활성화 조건, 학부모 앱 동의 = 보강**, 등록과 동의 기록을 한 화면에서 (8.2·8.3) |
| 6 | 만 14세 판별 | **모든 학생 보호자 동의** (절차는 그대로). 15장에서 생년월일을 선택으로 받게 바꿨고, 없으면 만 14세 미만으로 본다 |
| 7 | 학부모 연결 승인 | **코드 입력 즉시 연결 + 원장 화면 표시** (대안: 원장 승인 후 연결) |
| 8 | 출석 횟수 기준 | **수업 있는 날 등원 1일 = 1회, 지각 포함, 사유 결석 제외** |
| 9 | 개근 기준 | **결석 0(사유 결석은 결석 아님), 지각·조퇴 허용** |
| 10 | 포인트 교환 처리자 | **원장·실장 화면에서만** (태블릿 교환 없음) |
| 11 | 강사의 학생 열람 범위 | **담당 반만** (`classes.teacher_member_id` 1명) |
| 12 | 학생 마감 | **직원 마감과 별도** |
| 13 | GPS 판정 위치 | **브라우저 판정, 서버엔 결과만** (좌표 미저장). 위치기반서비스사업 신고 가정, 기능 플래그 `app.features.geofence-enabled` 기본 꺼짐 |
| 14 | 퇴원 후 보관 기간 | **365일 후 파기** (법 확인 후 조정) |
| 15 | 단말 자격 저장 | **HttpOnly 쿠키** |
| 16 | 학생 계정 컬럼 | **후속 PR에서 추가** (지금은 자리만 설계) |
| 17 | 서버 메시지의 "매장" | **중립어로 교체** (종류별 문구는 웹에서만) |
| 18 | PR 6 나누기 (2026-12-24 확정) | **3개**: 6a-1 백엔드(연결 코드·학부모 API·앱 동의/철회·포인트 적립 구멍 2곳·원장 API, V23) → 6b 웹 → 6a-2 파기 배치 |
| 19 | 철회 증거 (2026-12-24 확정) | **새 익명 테이블 `consent_withdrawal_records`** (학원 id·방식·문안 버전·철회 시각·파기 시각, 학생 식별정보 없음). 6a-2에서 |
| 20 | 학부모 앱 철회 (2026-12-24 확정) | **즉시 사용 중지**(PIN·포인트 적립·학부모 상세 조회) + 생년월일 비우기 + 미사용 연결 코드 폐기. `purge_after` = 앱 철회는 철회일 + 3일, 원장 서면 철회는 당일. 유예 중 원장이 서면 동의를 다시 기록하면 `purge_after`를 비우고 ACTIVE로(새 PIN 1회 표시). 원장 화면에 "앱 철회: 누가·언제·파기 예정일", 연결된 다른 보호자 피드에 철회 알림. 학부모 자녀 목록에는 "동의 철회됨 · 파기 예정일"만, 상세 API는 404 |
| 21 | 파기 배치 (2026-12-24 확정) | **6a-2에서**. cron 설정 운영 기본값 `-`(꺼짐), 개발(local)에서만 켬(매일 03:30). 테스트도 꺼 둔다(2026-12-25 변경: 진짜 시계로 배치가 돌아 테스트 행을 지우면 가끔만 실패하는 테스트가 생김. 등록 여부는 스케줄 테스트에서만 켜서 확인). 14장 배포 체크리스트에 "학원법 장부 보존 의무 확인 후 켜기"와 "철회 후 파기 기한" 법 검토를 6a-2와 함께 더한다 |
| 22 | 동의서 v3 (2026-12-25 확정) | 동의 철회 문구를 실제 동작에 맞춘다: "요청하면 즉시 출석 PIN 사용과 정보 처리를 멈추고, 학원에 서면으로 철회하면 다음 날, 보호자 앱으로 철회하면 {graceDays}일이 지난 뒤 파기"(배치는 `purge_after < 오늘`이라 서면 철회는 다음 날 새벽, 앱 철회는 4일째 새벽에 지운다). `CURRENT_VERSION = 2026-12-v3`. 유예 일수는 동의서 응답 `graceDays`로 내려 웹 상수를 없앤다. **기존 v2 동의는 그대로 유효**(재동의 강제 없음): 수집 항목·목적·보유 기간이 같고 바뀐 것은 처리자가 지킬 파기 시점 안내뿐이다. 생년월일 입력 조건(`coversBirthDate`)은 버전 목록의 순서로 비교하므로 v2·v3 모두 허용. v2에 앱으로 동의한 보호자에게는 다시 동의할 수 있게 보이지만(선택) 학생 이용은 막지 않는다 |
| 23 | 익명 철회 기록 시점 (2026-12-25 확정) | **파기 직전, 같은 트랜잭션에서** 마지막 철회 기록의 방식·문안 버전·철회 시각을 옮긴다(`purged_at` = 파기 시각). 철회할 때 남기지 않는 이유: 유예 중 되살리면 그 기록을 지우거나 취소 표시해야 하고, 파기 전까지는 `student_consents`에 증거가 그대로 있어 비는 시간이 없다. 되살린 학생은 대상이 아니므로 익명 기록도 없다. 퇴원 뒤 보관 기간이 끝나 파기되는 학생은 남기지 않는다. 파기 순서(FK): coupons → student_point_ledger → student_closing_summaries → student_session_marks → attendance_notices → student_visits → class_enrollments → student_link_codes·guardian_links → (익명 기록) student_consents → students. 학생 1명 = 트랜잭션 1개, 학생 행 잠금, 모두 쿼리로 삭제 |
| 24 | 원장 화면 "파기 대기" (2026-12-25 확정) | 파기 예정일이 지난 학생은 배치가 꺼져 있어 행이 남아도 **이미 파기된 것으로 본다**: 학생 목록에서 빠지고 원장용 학생 API는 404(E001, 학부모 쪽 `GuardianAuthService`와 같은 기준 `Student.isRetainedOn`). 학생 화면 위에 "보관 기간이 끝난 학생 N명 · 파기 대기"만 안내(`GET /students/purge-pending`, 이름 없음). 마감 결과·쿠폰·연간 보기 같은 이력 화면의 이름은 배치가 돌 때 함께 사라진다 |
| 25 | 보호자 출석 연락 (2026-12-27 확정) | 보호자 → 학원 방향, 종류(결석·지각·조퇴)와 날짜만. **사유 칸 없음**: 자유 입력 사유에 건강 정보(민감정보, 제23조)가 들어올 수 있고, 종류·날짜만이면 동의서의 출석 관리 목적 안이라 **동의서 v4 없이** 진행. 파일럿에서 사유가 필요하면 v4와 함께 추가. 결석 확인만 사유 결석으로 반영, 지각·조퇴 확인은 판정 그대로. 연락 기록은 학생 파기 대상 |

---

## 12. PR 나누기
각 PR은 백엔드·웹을 더 쪼갤 수 있다(기존 관례: `-backend`/`-web`).

1. **PR 1 `feat/org-type`** — V16, `stores.type`(만들 때 선택), 웹 `termsFor`·`ROLE_LABEL` 교체, 서버 메시지 중립어, 랜딩 업종 탭
2. **PR 2 `feat/geofence-clock-in`** — 머지 시점의 다음 빈 번호, 기능 플래그 `app.features.geofence-enabled`(기본 꺼짐), 사업장 위치·반경 설정, 브라우저 판정, 출근 presence, 위치 동의 모달, 사장 목록 배지 (학원과 독립, 먼저 내도 됨)
3. **PR 3 `feat/academy-students`** — V18, 학생·반·시간표·수강·휴원일·설정·동의 기록·PIN 발급(해시), 원장 화면, 동의서 인쇄
4. **PR 4 `feat/kiosk-attendance`** — V19, 단말 인증 필터·페어링·폐기·잠금, PIN 조회·확정, 학생 방문, `StudentSessionPolicy`, 출석 보드·수정·사유 결석, 태블릿 화면(포인트 없이 이름·등원 시각)
5. **PR 5 `feat/student-points`** — V20, 보상 규칙·포인트 원장·교환 상품·쿠폰 받는 사람 일반화·학생 월 마감·개근, 태블릿 결과 화면에 포인트·남은 횟수
6. **PR 6 보호자** — 셋으로 나눈다 (결정 18):
   - **6a-1 `feat/guardian-backend`** — V23(`guardian_links`·`student_link_codes`), 연결 코드 발급·연결·해제, `GuardianAuthService`, 학부모 API(6.4 전부 + 앱 동의 화면용 `consent-form`), 앱 동의·철회(결정 20), 알림 피드, 원장용 보호자 목록·해제, 속도 제한(`GUARDIAN_LINK_FAILURE_USER/IP`), 철회 학생 포인트 적립 구멍 2곳(방문 수정·월 마감)
   - **6b `feat/guardian-web`** — 학부모 화면(`pages/guardian/*`), 원장 학생 상세 "보호자" 섹션, 학부모 첫 화면
   - **6a-2** — 둘로 나눔(파일 45개 초과): ① `feat/consent-form-v3`(#86, 동의서 v3·graceDays, 결정 22) → ② `feat/guardian-purge`(V24 익명 철회 기록 + 철회·보관 기간 파기 배치 `studentpurge`, 원장 화면 파기 대기, 결정 21·23·24)
7. **후속 `feat/student-account`** — `students.user_id`, CHILD 계정(학부모가 생성), 14세 이상 본인 가입·동의, 학생 화면 (별도 설계 확정 후)

---

## 13. 새 파일·수정 파일 (예상)
- 새 패키지: `student`(학생·동의·학원 설정·반·시간표·수강·휴원일 — 학생과 반이 서로를 참조해 한 도메인으로 묶음, PR 3), 포인트 원장은 후속 PR, `kiosk`(단말·인증 필터·PIN), `studentattendance`(방문·판정·마감), `guardian`(연결·조회) — 각 controller/service/repository/domain/dto
- PR 5 구현 메모: 포인트는 `studentpoint` 패키지(규칙·원장·교환 상품·지표 구현). 학생 월 마감은 출석 판정과 붙어 있어 `studentattendance`에 둔다. 쿠폰의 학생 받는 사람은 `Coupon.student`(학생 엔티티 연관)
- PR 4 구현 메모: 태블릿 인증 필터는 `global/auth/KioskAuthenticationFilter`이고, 단말 확인은 `KioskDeviceAuthenticator` 인터페이스로 `kiosk` 도메인(`KioskDeviceService`)에 맡긴다(global이 도메인에 직접 기대지 않게). 회차 계산(수강 × 시간표 − 휴원)은 `student`의 `SessionPlanService`, 판정은 `studentattendance`. `PresenceMethod`는 GPS(PR 2)가 같은 개념을 쓸 때 공통 패키지로 옮긴다. **새 환경변수 없음**: `hr_kiosk` 쿠키의 Secure는 리프레시 토큰 쿠키 설정(`app.auth.refresh-cookie.secure`)을 따른다
- `global/presence/PresenceMethod`, `PresenceResult` enum (직원·학생 공통 "그 자리에 왔나")
- 수정: `SecurityConfig`, `JwtAuthenticationFilter`(ROLE_USER), `AuthCsrfFilter`(kiosk 경로), `RateLimitPolicy`, `ErrorCode`, `Store`(type·geofence), `AttendanceService.clockIn`(presence), `Coupon`·`CouponService`(학생 받는 사람)
- 웹: `lib/orgTerms.ts`, `lib/useOrgTerms.ts`, `components/ui/org-terms-provider.tsx`, `lib/storeRole.ts`, `lib/landing.ts`, `pages/LandingPage.tsx`, `components/attendance/today-card.tsx`, 새 `pages/kiosk/*`, `pages/academy/*`, `pages/guardian/*`

---

## 14. 배포 체크리스트
1. **GPS 출근 확인**: 사업자 등록 → 위치기반서비스사업 신고(위치정보법 제9조, 제9조의2 특례면 사업 개시 후 1개월 안) → 신고 완료 후 `app.features.geofence-enabled=true`. 신고 전에는 플래그를 켜지 않는다
2. **보호자 서면 동의**: 개인정보보호법 시행령 제17조의2 원문의 각 호와 대조해, "원장이 서면 동의를 받고 기록" 흐름이 법정대리인 동의 확인 방법에 맞는지 확인하고 동의서 양식·원장 안내 문구를 맞춘다
3. **동의서 문안**: 보유 기간(퇴원 후 365일, 철회 시 파기)을 동의서에 명시하고 `consent_version`을 올린다
4. **철회 후 파기 기한**: 서면 철회는 다음 날 새벽, 앱 철회는 유예 3일이 지난 뒤 새벽에 파기하는 것이 개인정보보호법 제37조("지체 없이")에 맞는지 확인한다
5. **동의서 v3 문안 법 검토**: 철회 문구(결정 22)를 포함한 v3 문안 전체를 파일럿 전에 검토받는다
6. **공휴일 데이터**: `public_holidays`에 다음 해 공휴일을 매년 추가한다(2028년분은 2027년 11월까지). 마이그레이션으로 넣는다
7. **파기 배치 켜기**: 학원법상 장부(출석부) 보존 의무가 출석 기록(`student_visits` 등)을 포함하는지 확인한 뒤 운영에서 `STUDENT_PURGE_CRON`(예: `0 30 3 * * *`)을 켠다. 포함되면 그 항목을 분리 보관하도록 고친 뒤 켠다
8. **파일럿 시작 조건**: 운영에서 파기 배치를 켜기 전에는 파일럿(실제 학생 등록)을 시작하지 않는다 (동의서 v3가 파기 시점을 약속하므로)

---

## 15. 학년 확장·소속 반·생년월일 (`feat/student-groups-birthdate`, V21)
원장님 요청: 유치부 학생도 받고, 수업 반과 따로 "소속 반"(예: 초등부·중등부, 1관·2관)으로 묶고, 나이를 확인할 수 있게 생년월일을 적고 싶다.

### 15.1 학년 확장
| 코드 | 화면 | 기준 |
|---|---|---|
| `KINDER_5` | 5세 | 유치부. 학원 관례인 **한국식 나이**(학년도 연도 − 출생연도 + 1) |
| `KINDER_6` | 6세 | 〃 |
| `KINDER_7` | 7세 | 〃 |
| `E1`~`E6`, `M1`~`M3`, `H1`~`H3`, `ETC` | 초1 … 기타 | 기존 그대로 |
- 저장은 나이 숫자가 아니라 코드. 목록 맨 앞(5세 → 6세 → 7세 → 초1 …)
- `ck_students_grade` CHECK를 다시 만들어 세 코드를 허용한다(V21). 컬럼 길이(VARCHAR(10))는 그대로 충분

### 15.2 생년월일 (선택)
- `students.birth_date DATE NULL`. 기존 학생은 NULL. 오늘이나 미래 날짜는 거절(E024)
- **입력·조회는 원장·실장만**(MANAGER 이상인 학생 API). 강사 화면(오늘 출석 보드·반 학생·학생 달력), 태블릿, 포인트 응답에는 넣지 않는다. 응답 DTO를 나눠 두고(`StudentResponse`만 생년월일을 가진다) 테스트로 확인한다

| 응답 | 받는 사람 | 생년월일·만 나이 |
|---|---|---|
| `StudentResponse` (학생 목록·상세·등록·수정) | 원장·실장 | 있음 |
| `TodayBoardResponse`, `ClassStudentResponse`, `StudentAttendanceResponse` | 강사 포함 | 없음 (소속 반 이름만) |
| 태블릿(`kiosk`), 포인트 잔액 | 태블릿·원장·실장 | 없음 |

- 화면 표시: **"2019년생 · 만 7세"**. 만 나이는 서버 시계(Asia/Seoul) 오늘 기준으로 서버가 계산해 응답에 넣는다(생일 당일부터 한 살 더)
- **만 14세 미만 판정** `Student.isUnder14(today)`: 생년월일이 없으면 **미만으로 본다**(안전한 기본값 — 법정대리인 동의가 필요한 쪽). PR 6 보호자 기능이 쓸 수 있게 도메인에 둔다. 절차는 지금처럼 모든 학생 보호자 서면 동의(11장 결정 6)
- **학년 추천**(입력 도우미, 원장님이 바꿀 수 있음): 학년도는 3월 1일 시작(1~2월은 전 학년도). 초등 학년 = 학년도 연도 − 출생연도 − 6
  - 1~6 → 초1~초6, 7~9 → 중1~중3, 10~12 → 고1~고3, 13 이상 → 기타
  - 1보다 작으면 한국식 나이(학년도 연도 − 출생연도 + 1)가 5·6·7 → 5세·6세·7세, 4세 이하는 추천 없음
  - 예: 2026년 3월~2027년 2월에 2019년생 = 초1, 2020년생 = 7세
- **파기**: 보호자 동의 철회 때 생년월일을 바로 비운다(철회 = 즉시 사용 중지). 퇴원 후 보관 기간이 지난 파기와 철회 파기는 행 삭제(PR 6 배치)라 생년월일도 함께 지워진다
- **동의서**: 수집 항목에 "생년월일(선택)", 이용 목적에 "나이 확인 및 보호자 동의 필요 여부 확인"을 더하고 `ConsentForm.CURRENT_VERSION`을 `2026-12-v2`로 올린다
- **예전 동의서(v1)로 동의한 학생**: 생년월일 항목이 없던 동의라 생년월일을 입력·수정할 수 없다(E025 "새 동의서를 받은 뒤 입력할 수 있어요", 비우기는 가능). 기준은 가장 최근 동의(GRANT) 기록의 문안 버전(`ConsentForm.coversBirthDate`, 모르는 버전은 아님). 새 동의서를 받으면 `POST /students/{id}/consents`(서면 동의 다시 기록, 지금 문안 버전)로 기록한 뒤 입력한다. 신규 등록은 등록 때 지금 문안(v2)으로 동의를 기록하므로 바로 입력할 수 있다. 학생 상세 응답의 `birthDateConsented`로 화면이 칸을 막고 안내한다

### 15.3 소속 반 (수업 반과 별개)
수업 반(`classes`)은 시간표·출석 판정 단위, 소속 반은 학원 안의 묶음(초등부·중등부 등)이다. 학생은 소속 반 0~1개.

**student_groups**
| 컬럼 | 타입 | 설명 |
|---|---|---|
| id | BIGINT PK | |
| store_id | BIGINT FK | |
| name | VARCHAR(50) | |
| sort_order | INT | 화면 순서 (작을수록 앞) |
| closed_at | DATETIME(6) NULL | 닫은 시각. 지우지 않고 닫는다 |
| open_name | 생성 컬럼 | 열린 반일 때만 name. `UNIQUE(store_id, open_name)` — 열린 반끼리 이름 중복 금지(닫은 반 이름은 다시 쓸 수 있다, `classes`와 같은 방식) |
| created_at, updated_at | | |

- `students.group_id BIGINT NULL FK student_groups`, 인덱스 `(store_id, group_id)`
- 원장·실장: 만들기(맨 뒤에), 이름 바꾸기, 순서 바꾸기(전체 id 순서를 보내 다시 매김), 닫기. 닫으면 소속 학생은 "소속 없음"이 되고, 소속 학생이 있으면 화면이 확인 다이얼로그로 몇 명인지 알린다
- 학생 등록·수정에서 소속 반을 고른다(선택). 닫은 반·다른 학원 반은 거절(E021/E023)
- 학생 목록: 소속 반 필터(`groupId`)와 표시. 오늘 출석 보드: 학생마다 소속 반 이름, 화면에서 소속 반 필터(강사도 이름만 본다)
- 다른 학원의 소속 반·학생에는 접근할 수 없다(404)

### 15.4 V21 `student_groups_birthdate.sql`
1. `student_groups` 만들기
2. `students`에 `birth_date`, `group_id`(FK, 인덱스) 추가
3. `ck_students_grade` 드롭 후 `KINDER_5`·`KINDER_6`·`KINDER_7` 포함해 다시 만들기

### 15.5 API
| 메서드 | 경로 | 권한 | 설명 |
|---|---|---|---|
| GET | `/stores/{id}/student-groups` | MANAGER | 열린 소속 반(순서대로) + 소속 학생 수 |
| POST | `/stores/{id}/student-groups` | MANAGER | 만들기 `{name}` |
| PATCH | `/stores/{id}/student-groups/{groupId}` | MANAGER | 이름 바꾸기 |
| PUT | `/stores/{id}/student-groups/order` | MANAGER | `{groupIds: [...]}` 열린 반 전체 순서 |
| POST | `/stores/{id}/student-groups/{groupId}/close` | MANAGER | 닫기 (소속 학생 해제) |
| POST | `/stores/{id}/students/{studentId}/consents` | MANAGER | 새 동의서를 받아 서면 동의 다시 기록 (지금 문안 버전) |
- 학생 등록·수정 요청에 `birthDate`(선택), `groupId`(선택). 학생 응답에 `birthDate`, `age`, `group{groupId, name}`. 목록 `?groupId=`
- 오늘 출석 보드 학생에 `groupId`, `groupName`

### 15.6 테스트
- `V21MigrationTest`: 유치부 학년 허용·모르는 학년 거절, 열린 소속 반 이름 중복 거절·닫은 반 이름 재사용, 소속 반 FK
- `EntitySchemaTest`에 `StudentGroup`
- 도메인: 만 나이, 만 14세 경계(14번째 생일 전날 = 미만, 당일 = 아님, 생년월일 없음 = 미만), 철회 시 생년월일 비움
- API: 소속 반 만들기·중복·순서·닫기(학생 해제), 다른 학원 404, 강사 403. 학생 생년월일·소속 반 저장·필터. **강사 응답(보드·반 학생·달력)에 생년월일·만 나이 없음**
- 웹: 학년 추천(2월/3월 학년도 경계, 유치부, 4세 이하, 기타), "2019년생 · 만 7세" 표시, 등록 폼, 동의서 문구, 소속 반 닫기 확인
