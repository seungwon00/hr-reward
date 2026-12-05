# 출퇴근 기록 수정 설계안

- 브랜치: `feat/attendance-correction` (main 최신에서 생성)
- 상태: 설계 확정. PR 1(백엔드: V9, 도메인, API, 테스트) 구현. PR 2(웹 화면)는 PR 1 머지 후
- 9번 "정해야 할 것" 10개는 모두 추천안으로 확정
- 검토 후 추가된 요구 3가지: [관리자가 확인한 기록](#10-관리자가-확인한-기록은-직원이-바로-수정-불가), [달을 넘기는 요청의 마감 차단](#11-달을-넘기는-요청의-마감-차단), [N+1 방지](#12-n1-방지)

## 0. 현재 코드에서 확인한 것

- **재계산은 대부분 자동으로 따라온다.** 근무 상태·지각·조퇴·근무 시간은 저장하지 않고 조회할 때마다 계산한다.
  - 계산 경로: `AttendanceRecord.toPunch()` → `WorkStatusPolicy.evaluate`
  - 이 결과를 출퇴근 화면, 마감 미리보기·스냅샷(`getRecords` → `AttendanceTally`), 보상 진행(`RewardService.getMyProgress`)이 함께 쓴다.
  - 그래서 `toPunch()`가 "반영된 시각"을 주게 바꾸면 위 화면이 모두 따라온다.
- **`SchedulePeriodLock`이라는 건 없다.** 실제 장치는 두 가지다.
  - 매장 행 잠금: 마감·취소는 배타(X) 잠금, 출근·일정 변경은 공유(S) 잠금을 트랜잭션 첫 조회로 잡는다.
  - 마감 기간 확인 포트: `ClosedPeriodChecker`. 인터페이스는 schedule 패키지에, 구현은 closing에 있다.
  - 둘 다 그대로 재사용할 수 있다.
- **주휴 표시는 출퇴근 기록과 무관하다.** 웹 `lib/schedule.ts`가 근무표의 소정근로시간으로 계산하기 때문이다. 이번 수정으로는 바뀌지 않는다.
- **근무 길이 상한은 기존 규칙을 그대로 쓴다.**
  - 일정 있는 근무: 일정 종료 + 6시간까지 퇴근 가능
  - 일정 외 근무: 출근 + 16시간까지
  - 출근 연결 가능 구간: 일정 시작 60분 전 ~ 종료 전

## 1. 테이블과 Flyway (V9 하나)

### `stores`

| 추가 컬럼 | 내용 |
|---|---|
| `attendance_correction_mode VARCHAR(20) NOT NULL DEFAULT 'IMMEDIATE'` | `IMMEDIATE`(바로 반영) 또는 `APPROVAL`(승인 후 반영). CHECK로 두 값만 허용 |

### `attendance_records`: 원본과 반영값을 따로 둠

| 변경 | 내용 |
|---|---|
| `clock_in_at`, `clock_out_at`, `missed_clock_out_at` | 원본으로 남기고 절대 바꾸지 않는다. `clock_in_at`만 **NULL 허용**으로 바꾼다(직원이 추가한 기록은 원본이 없음) |
| `source VARCHAR(20) NOT NULL DEFAULT 'PUNCH'` | `PUNCH`(버튼으로 찍음) / `MANUAL`(나중에 추가함) |
| `effective_clock_in_at NOT NULL`, `effective_clock_out_at NULL` | **반영된 시각**. 판정·집계는 모두 이 값으로 한다. 기존 행은 원본 값으로 채운 뒤 NOT NULL로 바꾼다 |
| `manager_reviewed_at` | 사장님·매니저가 다른 직원의 이 기록을 직접 고치거나 되돌리거나 추가한 마지막 시각. [10번](#10-관리자가-확인한-기록은-직원이-바로-수정-불가) |
| `voided_at`, `voided_by` | 무효 처리. 행은 지우지 않는다 |
| `open_member_id`(생성 컬럼) | 조건을 바꿔서 다시 만든다: 반영 퇴근 없음 AND 미퇴근 처리 없음 AND 무효 아님 |
| `uk_attendance_records_schedule` | 무효 기록이 일정 재연결을 막지 않게, 생성 컬럼 `active_schedule_id`(무효면 NULL)의 UNIQUE로 바꾼다. schedule FK용 일반 인덱스를 먼저 추가해야 한다 |
| 인덱스 | `(store_id, effective_clock_in_at)`, `(store_member_id, effective_clock_in_at)`로 교체 |

추가 CHECK:
- `PUNCH`면 `clock_in_at`이 있어야 한다.
- `MANUAL`이면 원본 세 컬럼이 모두 NULL이고 반영 퇴근 시각이 있어야 한다.
- 반영 퇴근 > 반영 출근
- 무효 처리는 `MANUAL`에만 가능하다.
- `voided_by`와 `voided_at`은 둘 다 있거나 둘 다 없어야 한다.

"수정됨"은 따로 저장하지 않고 계산한다: `source = MANUAL` 또는 반영값 ≠ 원본값. 그래서 다시 원래 값으로 고치면 표시도 자연스럽게 사라진다.

### `attendance_correction_requests`: 승인 후 반영 모드의 요청

| 컬럼 | 내용 |
|---|---|
| `id`, `store_id`, `store_member_id`(기록 주인) | |
| `type` | `EDIT`(기존 기록 수정) / `ADD`(기록 추가) |
| `attendance_record_id NULL` | EDIT는 대상 기록. ADD는 승인되면 새로 만든 기록 id를 채운다 |
| `schedule_id NULL` | 일정에 연결해서 추가할 때 |
| `requested_clock_in_at`, `requested_clock_out_at` | 둘 다 필수 |
| `attributed_date DATE` | 요청대로 반영됐을 때의 귀속일 |
| `original_attributed_date DATE` | 요청 시점 기록의 귀속일 (ADD는 `attributed_date`와 같음). [11번](#11-달을-넘기는-요청의-마감-차단) |
| `pending_reason` | 왜 승인이 필요했는지: `APPROVAL_MODE`(매장 설정) / `MANAGER_REVIEWED`(관리자가 확인한 기록) |
| `reason_code NULL`, `reason_text VARCHAR(200) NULL` | 사유 (선택) |
| `status` | `PENDING` / `APPROVED` / `REJECTED` / `CANCELLED` |
| `requested_by`, `decided_by`, `decided_at`, `decision_note VARCHAR(200) NULL` | 결정 정보 |
| `pending_record_id`(생성 컬럼) UNIQUE | PENDING일 때만 기록 id → **기록 하나당 대기 요청 1개를 DB가 보장** |
| `pending_schedule_id`(생성 컬럼) UNIQUE | PENDING인 ADD일 때만 일정 id → 같은 일정에 추가 요청 중복 방지 |

- 인덱스: `(store_id, status, attributed_date)`, `(store_id, status, original_attributed_date)`, `(store_member_id, status)`
- CHECK: 결정자와 결정 시각은 둘 다 있거나 둘 다 없다. PENDING이면 둘 다 없다.

### `attendance_record_histories`: 이력 (INSERT만)

| 컬럼 | 내용 |
|---|---|
| `store_id`, `store_member_id` | |
| `attendance_record_id NULL`, `correction_request_id NULL` | 둘 중 하나는 반드시 있다 (CHECK) |
| `action` | `EDITED` / `ADDED` / `REQUESTED` / `APPROVED` / `REJECTED` / `CANCELLED` / `REVERTED` / `VOIDED` |
| `actor_user_id`, `actor_role` | 누가 했는지. 그 시점의 역할 스냅샷(직원/매니저/사장님) |
| `correction_mode` | 그 시점의 수정 방식 스냅샷 |
| 변경 전 출근·퇴근, 변경 후 출근·퇴근 | |
| `reason_code`, `reason_text`, `occurred_at` | |

- 인덱스: `(attendance_record_id, id)`, `(store_id, occurred_at)`
- 엔티티에 수정 메서드를 두지 않는다.

### 겹침 방지

MySQL은 시간 구간 겹침을 제약으로 막을 수 없다. 그래서 일정 겹침 검사와 같은 방식으로 **직원 행을 잠근 뒤 애플리케이션에서 검사**한다.

DB가 막아 주는 것:
- 직원당 열린 기록 1개
- 일정당 유효 기록 1개
- 기록·일정당 대기 요청 1개

사유 빠른 선택은 enum으로 둔다: `FORGOT_CLOCK_IN`("출근 버튼 깜빡함"), `FORGOT_CLOCK_OUT`("퇴근 버튼 깜빡함"), `WRONG_TIME`("시각을 잘못 눌렀음"), `OTHER`("기타"), 그리고 아무것도 안 고름(NULL).

## 2. API

기본 경로는 `/api/v1/stores/{storeId}/attendances`다.

| 메서드 | 경로 | 권한 | 요청 → 응답 |
|---|---|---|---|
| PATCH | `/records/{id}` | EMPLOYEE 이상 | `{clockInAt, clockOutAt, reasonCode?, reasonText?}` → `{result: APPLIED\|PENDING, item, request?}` |
| POST | `/records` | EMPLOYEE 이상 | `{memberId?, scheduleId?, clockInAt, clockOutAt, reason…}` → 201, 응답 모양은 위와 같음. `memberId`가 없으면 본인 |
| GET | `/records/{id}/history` | 본인 기록, 또는 MANAGER 이상 | `{original, effective, source, voided, histories[]}` |
| POST | `/records/{id}/revert` | MANAGER 이상 | → `item` (원본 기록은 원본으로, 추가 기록은 무효로) |
| GET | `/me/correction-requests?from&to` | EMPLOYEE 이상 | 내 요청 목록 |
| POST | `/me/correction-requests/{id}/cancel` | 요청한 본인 (다른 사람 요청이면 404) | → 요청 |
| GET | `/correction-requests` | MANAGER 이상 | 매장의 대기 요청 전체 `{count, requests[]}` (원본·지금 반영·요청 시각, 사유, `pendingReason` 포함) |
| POST | `/correction-requests/{id}/approve` | MANAGER 이상 | → 요청 + 반영된 `item` |
| POST | `/correction-requests/{id}/reject` | MANAGER 이상 | `{note?}` → 요청 (매니저가 본인 요청을 거절하는 것은 막지 않는다. 취소와 같은 결과라서) |

수정·추가에서 누가 하느냐에 따라 처리가 갈린다. 이 분기는 서비스가 결정한다.

| 누가 | 누구의 기록 | 처리 |
|---|---|---|
| OWNER | 본인·다른 직원 모두 | 바로 반영 |
| MANAGER | 다른 직원 | 바로 반영. 단, 사장님 기록은 수정·되돌리기·대신 추가 모두 403 `C005` (매니저끼리는 허용, PR 2에서 추가) |
| MANAGER | 본인 | 직원과 같은 규칙 (매장 모드를 따름) |
| EMPLOYEE | 본인 | 매장 모드를 따름 |
| EMPLOYEE | 다른 직원의 기록 | 404. 다른 직원의 `memberId`로 추가하려 하면 403 `C005` |

기존 응답과 설정도 넓힌다:
- `WorkItemResponse`에 추가: `originalClockInAt`, `originalClockOutAt`, `source`, `corrected`, `managerReviewed`, `pendingRequest`(id, 유형, 요청 시각, `pendingReason`). 기존 `clockInAt`·`clockOutAt`은 반영된 시각이 된다. 일정에 연결한 추가 요청은 그 일정 항목의 `pendingRequest`로 붙는다.
- 수정·추가 응답 `{result, pendingReason, item, request}`: `result`가 `PENDING`이면 `pendingReason`으로 이유를 구분한다.
- 되돌리기 응답 `{attendanceId, voided, item}`: 무효 처리된 일정 외 기록이면 `item`이 null, 일정이 있으면 기록 없는 일정 항목.
- 마감 월 조회 `GET /attendance-closings/{month}`에 `corrections[]`, `pendingCorrectionCount` 추가. 대기 요청이 있으면 `closable=false`. `corrections[]`는 마감 전 달만 채우고(되돌리기는 마감 전에만 되므로), 마감된 달은 빈 목록이다.
- `PATCH /attendance-settings`의 `correctionMode`는 선택이다. 빼면 지금 설정을 유지한다(기존 웹이 그대로 동작).
- `GET/PATCH /stores/{id}/attendance-settings`에 `correctionMode` 추가. PATCH는 지금처럼 OWNER만 가능하다.

## 3. 상태 흐름

**요청 (승인 후 반영 모드)**
```
PENDING ─승인(OWNER/MANAGER, 매니저 본인 요청 제외)→ APPROVED → 기록에 반영
        ─거절(OWNER/MANAGER)──────────────────────→ REJECTED
        ─취소(요청한 본인)─────────────────────────→ CANCELLED
```

**기록**
```
원본 기록(PUNCH): 원본 ─수정→ 수정됨 ─수정→ 수정됨 …
                  수정됨 ─되돌리기→ 원본
추가 기록(MANUAL): 유효 ─수정→ 유효(수정됨) ─되돌리기→ 무효 (끝)
```

- 수정 방식 설정을 바꿔도 대기 요청은 그대로 남는다. 승인·거절·취소는 모드를 확인하지 않는다.
- 승인할 때는 모든 검증(마감, 미래 시각, 겹침, 상한)을 지금 기준으로 다시 한다. 그 사이 조건이 바뀌었으면 409로 거부하고 요청은 PENDING으로 남긴다.
- 추가 요청(ADD)은 승인할 때 기록이 생기므로, 허용 시간 스냅샷은 승인 시점의 매장 설정이다.
- 원본이 퇴근 전(퇴근 가능 시간이 지난 미퇴근)인 기록을 되돌리면 다시 열지 않고 시스템 미퇴근(`missed_clock_out_at`)으로 닫는다. 그 사이 새로 출근했다면 열린 기록이 두 개가 되기 때문이다. 판정은 원래대로 미퇴근이다.
- 수정·추가·되돌리기 대상은 근무 중이 아닌 기록만(9-1). 수정·추가는 출근·퇴근 시각이 둘 다 필요하다.

## 4. 재계산이 영향을 주는 곳

| 곳 | 처리 |
|---|---|
| 지각·조퇴·상태·근무 시간 (`WorkStatusPolicy`) | `toPunch()`가 반영 시각과 기록의 유예 스냅샷을 쓴다. 미퇴근 기록에 퇴근이 들어가면 COMPLETED가 된다 |
| 근무 조회 (오늘 / 내 달력 / 관리자 목록) | 쿼리를 반영 시각 기준으로 바꾸고, 무효 기록은 뺀다 |
| 일정 외 근무의 귀속일 | 반영 출근일 기준. 월을 넘겨 옮기는 수정은 원래 달과 새 달 모두 마감 여부를 확인한다 |
| 출근 시 일정 연결과 열린 기록 조회 | 무효 기록은 빼고, 열린 기록 조건도 새 기준으로 |
| 일정 수정·삭제 차단 (`ScheduleAttendanceChecker`) | 무효 기록과 수정 요청도 일정을 가리키므로(FK) 연결된 것으로 센다 → 일정 수정·삭제가 W005로 막힌다 (9-10) |
| 마감 미리보기, 마감 스냅샷, 보상 후보 | `getRecords` 경유라 자동으로 반영된다 |
| 이번 달 보상 진행 (개근·누적 시간) | 같은 경로라 자동으로 반영된다 |
| 주휴 표시 | 근무표 기반이라 영향 없음 |
| 이미 마감된 스냅샷 | 바꾸지 않는다. 마감 취소 후 다시 마감하면 새 스냅샷에 반영된다 |

유예 시간: 기존 기록은 출근 시점 스냅샷을 그대로 쓰고, 새로 추가한 기록은 추가 시점의 매장 설정을 스냅샷으로 남긴다.

## 5. 동시성

모든 수정 쓰기(수정, 추가, 승인, 거절, 취소, 되돌리기)는 같은 순서로 잠근다.

1. 매장 행 **공유(S) 잠금**을 트랜잭션 첫 조회로 잡는다. 출근·일정 변경과 같다.
   - 마감·마감 취소는 배타(X) 잠금이라 서로 줄을 선다.
   - 쓰기가 먼저 커밋되면 마감은 그 결과로 집계하고, 마감이 먼저 커밋되면 쓰기는 마감된 것을 보고 거부된다.
2. `ClosedPeriodChecker`로 기존 귀속일과 새 귀속일 모두 확인한다.
3. 기록 주인 **직원 행 잠금**. 같은 직원의 출퇴근, 다른 수정, 일정 변경과 줄을 선다. 이 상태에서 겹침을 검사한다(다른 유효 기록 + 대기 요청).
4. 요청·기록 엔티티는 직원 행을 잠근 **뒤에** 읽고 PENDING인지 등을 확인한다. 잠그기 전에는 id만 읽는다(엔티티가 영속성 컨텍스트에 먼저 올라가면 잠근 뒤에도 옛 값을 쓴다).

**격리 수준: 수정 쓰기는 READ COMMITTED로 실행한다.** MySQL 기본(REPEATABLE READ)은 트랜잭션의 첫 일반 조회 시점 스냅샷을 계속 읽는다. 그러면 직원 행 락을 기다리는 동안 먼저 커밋된 다른 수정·출퇴근이 겹침 검사에 보이지 않는다. 겹침은 DB 제약으로 막을 수 없어서 이 경우 겹치는 기록이 둘 다 들어간다. `CorrectionConcurrencyTest.overlappingAddsForSameMemberAreSerialized`는 REPEATABLE READ로 바꾸면 실패하는 것을 확인했다.

나머지:
- **마감:** 배타 잠금 안에서 그달 PENDING 요청 수를 세고, 1건 이상이면 `K007`.
- **수정 방식 변경:** 매장 행 UPDATE라 공유 잠금을 잡은 쓰기들이 끝날 때까지 기다린다. 그래서 쓰기 중간에 모드가 바뀌어 보이는 일이 없다.
- **DB 최후 방어선:** 대기 요청 UNIQUE, 일정당 유효 기록 UNIQUE, 열린 기록 UNIQUE. 걸리면 `DataIntegrityViolationException`을 해당 409로 바꾼다.

## 6. 새 ErrorCode

| 코드 | 이름 | HTTP |
|---|---|---|
| T004 | ATTENDANCE_RECORD_NOT_FOUND | 404 |
| T005 | CORRECTION_INVALID_RANGE (퇴근 ≤ 출근) | 400 |
| T006 | CORRECTION_FUTURE_TIME | 400 |
| T007 | CORRECTION_TOO_LONG (일정 종료 +6시간 / 출근 +16시간 초과, 일정 연결 구간 밖) | 400 |
| T008 | CORRECTION_OVERLAP | 409 |
| T009 | CORRECTION_RECORD_IN_PROGRESS (근무 중인 기록) | 409 |
| T010 | CORRECTION_PENDING_EXISTS | 409 |
| T011 | CORRECTION_REQUEST_NOT_FOUND | 404 |
| T012 | CORRECTION_REQUEST_DECIDED | 409 |
| T013 | CORRECTION_SELF_APPROVAL_FORBIDDEN | 403 |
| T014 | ATTENDANCE_RECORD_NOT_CORRECTED (되돌릴 게 없음) | 409 |
| T015 | SCHEDULE_ALREADY_HAS_ATTENDANCE | 409 |
| K007 | CLOSING_HAS_PENDING_CORRECTIONS ("승인 대기 N건이 있어요") | 409 |

기존 코드도 재사용한다: `K001`(마감된 기간), `M005`, `W001`, `C005`.

## 7. 테스트 계획

**도메인 단위 테스트**
- 반영 시각으로 판정하는지, 기록의 유예 스냅샷을 쓰는지
- 추가 기록은 추가 시점의 매장 설정을 스냅샷으로 남기는지
- 되돌리기: 원본 기록은 원본으로, 추가 기록은 무효로
- "수정됨" 계산

**서비스 통합 테스트**

| 분류 | 확인할 것 |
|---|---|
| 권한 | 직원이 다른 직원 기록 수정 → 404. 직원이 되돌리기·승인 → 403. 매니저가 다른 직원 기록 → 바로 반영. 매니저 본인 기록 + 승인 모드 → PENDING. OWNER 본인 기록 → 바로 반영 |
| 다른 매장 | 기록·요청·직원·일정 id 모두 404 |
| 마감 | 마감된 달의 수정·추가·승인·되돌리기 거부(K001). 일정 외 기록을 마감된 달로 옮기거나 빼내는 것도 거부 |
| 시각 검증 | 미래 시각, 퇴근 ≤ 출근, 상한 초과, 일정 연결 구간 밖, 다른 기록과 겹침, 다른 대기 요청과 겹침, 근무 중인 기록 |
| 요청 | 대기 1개 제한(DB 제약 포함), 본인 취소, 다른 사람 요청 취소 → 404, 이미 결정된 요청 재처리 → 409 |
| 자기 승인 | 매니저가 본인 요청 승인 → T013. OWNER는 승인 가능 |
| 모드 변경 | 승인 모드에서 요청한 뒤 바로 반영 모드로 바꿔도 승인·거절 가능 |
| 재계산 | 지각 → 정상, 미퇴근 → 완료, 근무 분 변화, 보상 진행(개근·누적) 변화, 마감 스냅샷 값 |
| 되돌리기 | 판정이 원래대로, 추가 기록은 무효가 되고 조회에서 빠짐, 이력은 남음, 일정 재추가 가능 |
| 이력 | 행동별 행위자·역할·모드·변경 전/후·사유 기록 |
| 마감 연동 | 대기 요청 있으면 마감 차단(K007), 수정 목록 응답 |
| 동시성 | 마감과 수정을 동시에 실행 → 한쪽만 성공하고 스냅샷이 일관됨. 같은 기록에 대기 요청 동시 2건 → 1건만. 승인과 취소 동시 → 1건만 (기존 동시성 테스트 패턴) |

**쿼리 수 테스트** (`CorrectionQueryCountTest`, [12번](#12-n1-방지))

**웹 순수함수 테스트** (PR 2)
- 수정 폼 검증
- "수정됨" / "승인 대기" 표시 판단
- 사유 라벨

## 8. 화면

- **직원 출퇴근 달력**
  - 기록을 누르면 "기록 수정" 시트를 연다. 사유 빠른 선택 4개와 메모 입력이 있다.
  - 기록 없는 지난 날짜를 누르면 "기록 추가". 그날 결근 일정이 있으면 그 일정에 연결한다.
  - 승인 모드면 "승인 대기" 배지와 취소 버튼을 보여 준다.
- **사장님·매니저 출퇴근 화면**
  - 기록에 "수정됨" 표시, 누르면 원본과 이력을 보여 준다.
  - 직접 수정과 되돌리기 버튼.
  - "승인 대기 N건" 배지와 승인·거절 목록.
- **마감 화면**
  - "직원이 수정한 기록 N건" 목록: 원본 시각, 반영 시각, 사유, 수정한 사람과 되돌리기 버튼.
  - 대기 요청이 있으면 "승인 대기 N건이 있어요"와 마감 버튼 비활성화.
- **매장 설정:** 기존 근태 설정 패널에 수정 방식 선택(바로 반영 / 승인 후 반영) 추가.

## 9. 정해야 할 것 → 모두 추천안(괄호 안)으로 확정

1. **근무 중인 기록도 수정 가능?** (불가. 퇴근 후에 수정) 지금 진행 중인 근무까지 허용하면 대기 요청과 퇴근이 엉키고, 되돌릴 때 열린 기록 충돌 같은 예외가 늘어난다.
2. **근무표 없는 날 기록 추가?** (허용, 일정 외 근무로 처리) 실제 출근 버튼도 일정 없이 찍을 수 있어서 같은 규칙으로 맞추는 게 자연스럽다.
3. **날짜를 넘는 기록(밤샘)?** (허용) 기존 규칙과 같다: 일정 있으면 일정 시작일, 없으면 출근일로 귀속하고 상한은 +6시간 / +16시간.
4. **추가할 때 퇴근 시각 필수?** (필수) 지난 근무만 추가하니까.
5. **얼마나 지난 날까지 수정 가능?** (마감 안 된 달이면 기간 제한 없음) 원하면 "지난달까지" 같은 상한을 둘 수 있다.
6. **기록이 바뀌는 수정에 대기 요청이 있으면?** 매니저 직접 수정이나 되돌리기를 하려는데 대기 요청이 걸려 있는 경우다. (막고 T010으로 "요청을 먼저 처리해 주세요") 대기 요청을 자동 거절하는 방법도 있다.
7. **매니저가 다른 매니저 기록을 바로 수정 / 그 요청을 승인?** (둘 다 허용) OWNER만 가능하게 막을 수도 있다.
8. **퇴사한 직원의 대기 요청과 기록?** (대기 요청은 그대로 두고 관리자가 처리. 관리자는 퇴사자 기록도 수정·되돌리기 가능. 직원 본인은 불가)
9. **마감 화면 수정 목록 범위?** (직원·매니저·사장님이 고친 것 모두, "수정한 사람" 열 포함) 요구는 "직원이 수정한 기록"이라 직원 수정분만 보이게 할 수도 있다.
10. **무효 처리한 추가 기록에 걸린 일정:** FK 때문에 일정 삭제는 계속 막힌다. 지난 일정이라 문제는 없다고 본다. 다만 무효 기록의 일정 연결을 끊어서 삭제할 수 있게 할 수도 있다.

## 범위 밖

푸시 알림, QR/GPS 출근 인증, 기록 삭제, 마감 후 수정.

## 10. 관리자가 확인한 기록은 직원이 바로 수정 불가

- 사장님·매니저가 **다른 직원의** 기록을 직접 수정하거나, 되돌리거나, 대신 추가하면 그 기록에 `manager_reviewed_at`을 남긴다.
- 그런 기록을 직원(또는 매니저 본인 기록)이 고치면 매장 모드가 바로 반영이어도 승인 요청(PENDING)이 된다. `pendingReason = MANAGER_REVIEWED`.
- 승인으로 반영된 수정은 표시하지 않는다(요구가 "직접 수정하거나 되돌린 적"이라서). 대신 추가한 기록은 관리자가 만든 기록이라 확인한 것으로 본다.
- **컬럼으로 둔 이유:** 이력에서 계산하면 목록 조회마다 기록별 이력을 찾는 집계 쿼리가 하나 더 필요하고, 수정 요청 판단도 이력 조회에 기대게 된다. 컬럼이면 기록을 읽을 때 같이 오고(추가 쿼리 0), 직원 행 락 안에서 기록과 함께 최신 값으로 읽힌다. "누가 언제"는 이력에 그대로 남는다.
- 응답: 근무 항목의 `managerReviewed`(수정 전에 미리 안내), 수정 결과·요청의 `pendingReason`(웹 안내 "사장님이 확인한 기록이라 승인이 필요해요").

## 11. 달을 넘기는 요청의 마감 차단

- 요청에 `attributed_date`(요청대로 반영됐을 때)와 `original_attributed_date`(요청 시점 기록)를 둘 다 둔다.
- 대기 건수와 마감 차단(K007)은 둘 중 하나라도 그 달이면 센다. 예: 1/31 밤 일정 외 근무를 2/1 00:10 출근으로 고치는 요청은 1월·2월 마감을 모두 막고, 두 달 마감 화면의 대기 건수에 모두 잡힌다.
- 승인할 때도 두 날짜 모두 마감 전인지 다시 확인한다.

## 12. N+1 방지

- 근무 목록: 기록·일정을 모은 뒤 대기 요청을 `기록 id IN (…) OR 일정 id IN (…)` 한 번으로 읽는다. `corrected`·`managerReviewed`는 기록 컬럼으로 계산해서 추가 쿼리가 없다.
- 마감 화면 `corrections[]`: 수정된 기록들의 마지막 반영 이력을 상관 서브쿼리 한 번으로 읽는다(행위자 join fetch).
- `CorrectionQueryCountTest`: 매장 두 곳에 같은 모양 데이터를 직원 1명분(기록 3건)·4명분(12건)으로 만들고, 관리자 근무 목록과 마감 월 조회의 쿼리 수가 같은지 확인한다.

## 구현 메모 (PR 1)

- 새 클래스: `AttendanceCorrectionService`, `AttendanceCorrectionController`, 엔티티 `AttendanceCorrectionRequest`·`AttendanceRecordHistory`, 순수 검증 `CorrectionPolicy`.
- 마이그레이션: `V9__attendance_corrections.sql`. 기존 기록은 반영 시각 = 원본으로 채운다.
- 기존 일정 쓰기(`ScheduleService`)에도 같은 REPEATABLE READ 스냅샷 문제가 있었다. #32에서 일정 쓰기도 READ COMMITTED로 맞췄다 (`ScheduleConcurrencyTest`).

## 구현 순서

- PR 1: 백엔드(V9, 도메인, API, 테스트) + 이 문서
- PR 2: 웹 화면 (PR 1 머지 후)
