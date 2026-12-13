# 대타 구하기 설계안

- 브랜치: `feat/shift-swap` (main 최신에서)
- 상태: 설계 확정 (11장 모두 추천안). PR 1a 머지(#49), PR 1b 구현 중
- 검토 후 수정: FK `ON DELETE SET NULL` 제거(2장), 받기·취소 시 만료는 저장 없이 `W009`(4장), `W008` 문구, 마감 일괄 만료 근거(4장), PR 3개로 나눔(12장)
- 목표: 같은 매장 안에서 "이 근무 대신 나갈 사람?"을 올리고, 먼저 누른 사람이 바로 가져간다
- 범위 밖: 외부 구인, 다른 매장 직원, 푸시 알림, 근무 교환(맞바꾸기)

## 1. 현재 코드에서 확인한 것

### 일정 (`work_schedules`, V3)
- `WorkSchedule`: `store`, `member`(store_member_id), `startAt`, `endAt`, `breakMinutes`. 근무는 **시작한 날**에 속함 (Asia/Seoul)
- 인덱스 `(store_id, start_at)`, `(store_member_id, start_at)`. 겹침 금지는 **DB 제약 없이 앱에서만** (`WorkScheduleRepository.existsOverlap`, 반열린 구간 → 09–13·13–18은 안 겹침, 매장 무관 직원 단위)
- 담당자를 바꾸는 메서드 없음 (`reschedule`은 시간만)

### 일정 쓰기 잠금 (`ScheduleService`)
- 모든 쓰기 `@Transactional(isolation = READ_COMMITTED)`: RR이면 직원 락을 기다리는 동안 커밋된 일정이 스냅샷에 안 보여서
- 순서: `storeService.lockForShare(storeId)`(매장 행 `FOR SHARE`, **트랜잭션 첫 쿼리**) → `requireNotClosed` → `storeMemberService.lockActiveMember` / `lockMembers`(id 순 `FOR UPDATE`, 교착 방지) → 겹침 검사
- 마감·마감 취소는 매장 행 `FOR UPDATE` → 일정 쓰기·출근과 배타
- **주의**: `update`/`delete`는 일정 엔티티를 **직원 락 전에** 읽고 그 `member`를 잠근다. 지금은 담당자가 안 바뀌어서 문제없지만, 대타로 담당자가 바뀌면 낡은 직원을 잠글 수 있음 → 6장에서 보완
- `copyPreviousWeek`: 원본 일정의 **현재 담당자**로 복사. `handleMemberLeft`: 퇴사자의 시작 전·출근 미연결 일정 삭제

### 출근 연결
- `ScheduleAttendanceChecker.hasAttendance`: 출근 기록(무효 포함) 또는 수정 요청(상태 무관)이 일정을 가리키면 true → 일정 수정·삭제 시 `W005 SCHEDULE_HAS_ATTENDANCE`
- `AttendanceService.clockIn`: 매장 S락 → **본인 직원 행 `FOR UPDATE`** → `findClockInCandidates(memberId, now)`(시작 60분 전부터 끝 전까지) 중 미연결 가장 이른 일정에 연결. 격리 수준은 기본(RR). 락이 모두 잠금 읽기라 첫 일관 읽기(후보 조회)는 락 획득 뒤 → 앞선 대타 커밋이 보임
- 출퇴근 수정 `add`는 `schedule.member == 요청 직원`만 허용 → 대타 후엔 받은 사람만 그 일정에 수정 가능 (그대로 맞음)

### 마감
- `ClosedPeriodChecker.isClosed` → `K001 ATTENDANCE_PERIOD_CLOSED`. 일정 시작일 기준
- `attendance_closing_summaries`(V5): 직원별 스냅샷(insert-only). 일정 1건 이상 있는 직원만 행 생성
- 마감 시 `AttendanceClosedEvent` → `RewardService.calculateOnClosed`(같은 트랜잭션) → `reward_candidates`

### 보상 규칙 (`reward_rules`, V8)
- `RewardRuleType`: `PERFECT_ATTENDANCE`(`min_schedule_count`), `WORK_HOURS`(`min_work_minutes`). 종류별 nullable 컬럼 + CHECK(`ck_reward_rules_type`, `ck_reward_rules_params`), 자바에서 `RewardCondition` 재검사
- 개근 = 지각·조퇴·결근·퇴근 누락 0 **그리고** `scheduleCount >= min`. 일정 수는 `work_schedules.store_member_id` 기준(`AttendanceTally`) → 담당자를 옮기면 일정 수·결근 위험이 자동으로 받은 사람에게 감
- 누적 진행(`getMyProgress`)은 저장 없이 이번 달 실시간 계산

### 지각·결근 판정
- `WorkStatusPolicy.evaluate`: 조회 때 계산. 지각 = 출근(분 단위) > 일정 시작 + 유예(출근 시 기록에 스냅샷). 결근 = 일정 있음 + 출근 없음 + 일정 종료 지남

### 주휴·52시간
- 서버에 없음. 웹 `lib/schedule.ts`의 `WEEKLY_HOLIDAY_ALLOWANCE_MINUTES = 15*60`, `lib/scheduleExpand.ts weekWorkMinutes`(월~일, 일정 `workMinutes` 합). 52시간 검사는 어디에도 없음

### 기타
- `@Scheduled`·ShedLock 없음. 결근·퇴근 누락도 조회 시 계산하는 방식 (배치 없음)
- 요청형 테이블 선례: `attendance_correction_requests`(상태 + 생성 열 `pending_schedule_id` UNIQUE로 "대상당 대기 1건"), 이력 선례: `attendance_record_histories`
- ErrorCode 일정 그룹 `W`, 마지막 `W005`. 다음 마이그레이션 `V12`

## 2. 테이블 변경 (V12__shift_swaps.sql)

### `shift_swap_requests` (새 테이블)
| 컬럼 | 타입 | 설명 |
|---|---|---|
| `id` | BIGINT PK | |
| `store_id` | BIGINT FK stores | |
| `schedule_id` | BIGINT NULL FK work_schedules (기본 RESTRICT) | 일정이 삭제되면 앱이 NULL로 바꿈 (아래) |
| `shift_start_at`, `shift_end_at`, `shift_break_minutes` | DATETIME(6), INT | 올릴 때 일정 시간 스냅샷 (만료 판단·이력 표시·일정 삭제 후 표시) |
| `original_member_id` | BIGINT FK store_members | **원래 담당자** (올릴 때의 담당자) |
| `status` | VARCHAR(20) | `OPEN`, `TAKEN`, `CANCELLED`, `EXPIRED`, `REVERTED` |
| `requested_by`, `requested_at` | FK users, DATETIME(6) | 올린 사람(본인 또는 관리자) |
| `taker_member_id`, `taken_at` | FK store_members, DATETIME(6) NULL | 받은 사람 = **바뀐 담당자** |
| `cancelled_by`, `cancelled_at` | NULL | 취소한 사람. 일정 수정·삭제·퇴사로 **자동 취소면 `cancelled_by` NULL**(시스템), 원인은 `cancel_reason` |
| `cancel_reason` | VARCHAR(20) NULL | `USER`, `SCHEDULE_CHANGED`, `SCHEDULE_DELETED`, `MEMBER_LEFT` |
| `reverted_by`, `reverted_at` | NULL | 되돌린 관리자 |
| `expired_at` | NULL | 만료 시각 = `shift_start_at` (처리 시각이 아니라 정해진 시각) |
| `open_schedule_id` | 생성 열 `CASE WHEN status='OPEN' THEN schedule_id END` STORED | **UNIQUE** `uk_shift_swap_requests_open_schedule` → 일정당 열린 요청 1개를 DB가 보장 (NULL은 중복 허용) |
| `created_at`, `updated_at` | | `BaseTimeEntity` |

- 인덱스: `(store_id, status, shift_start_at)`(열린 목록), `(store_id, shift_start_at)`(마감·내역), `(taker_member_id, shift_start_at)`
- CHECK:
  - `status IN (...)`
  - `(status IN ('TAKEN','REVERTED')) = (taken_at IS NOT NULL)`, `(taker_member_id IS NULL) = (taken_at IS NULL)`
  - `(status='CANCELLED') = (cancelled_at IS NOT NULL)`, `(cancel_reason IS NULL) = (cancelled_at IS NULL)`
  - `(status='REVERTED') = (reverted_at IS NOT NULL)`, `(reverted_by IS NULL) = (reverted_at IS NULL)`, `(status='EXPIRED') = (expired_at IS NOT NULL)`
  - `taker_member_id IS NULL OR taker_member_id <> original_member_id`, `shift_end_at > shift_start_at`
- **`schedule_id` FK는 기본(RESTRICT)**: MySQL은 STORED 생성 열(`open_schedule_id`)의 기반 컬럼에 `ON DELETE SET NULL/CASCADE`를 허용하지 않는다. 그래서 일정 삭제 경로(`ScheduleService.delete`, `handleMemberLeft`)가 직접 처리한다:
  1. 그 일정의 OPEN 요청 자동 취소 (`SCHEDULE_DELETED` / `MEMBER_LEFT`)
  2. 그 일정을 가리키는 **모든** 요청의 `schedule_id`를 NULL로 (내역은 스냅샷 시간으로 남음)
  3. 일정 삭제
  - 1·2는 JPQL 일괄 UPDATE(`flushAutomatically`). 다른 경로로 일정을 지우면 FK가 막아 준다
  - V12가 실제 MySQL에 적용되는지 `V12MigrationTest`(Testcontainers)로 확인
- **이력**: 한 요청은 `OPEN → (TAKEN → REVERTED) | CANCELLED | EXPIRED`로 각 사건이 최대 한 번 → 사건별 누가·언제를 행 컬럼으로 남기면 별도 이력 테이블 불필요. 되돌린 뒤 다시 올리면 **새 행** (정할 것 2)
- 원래 담당자 보존: `original_member_id`는 변경 불가(`updatable=false`). 현재 담당자는 `work_schedules.store_member_id`

> 아래 두 테이블 변경은 PR 1b의 `V13`에서 한다 (V12는 `shift_swap_requests`만)

### `attendance_closing_summaries` (컬럼 추가)
- `swap_sent_count INT NOT NULL DEFAULT 0`: 이 달 확정(TAKEN) 대타 중 원래 담당자였던 건수
- `swap_taken_count INT NOT NULL DEFAULT 0`: 받은 건수
- `swap_covered_count INT NOT NULL DEFAULT 0`: 받은 대타 중 퇴근까지 마친(COMPLETED) 건수 → 보상 계산
- 스냅샷 행 생성 조건을 "근무 항목 1건 이상 **또는 대타 건수 1 이상**"으로 넓힘 (근무를 다 넘긴 직원도 보낸 횟수가 보이게)
- CHECK `ck_attendance_closing_summaries_swaps`: 셋 다 0 이상, `swap_covered_count <= swap_taken_count`
- 세는 기준 (PR 1b에서 확정, `AttendanceClosingService.tally`):
  - 대상: 그 기간에 귀속된 일정(일정 시작일)의 `TAKEN` 요청. `REVERTED`·`EXPIRED`·`CANCELLED`는 세지 않음
  - 삭제된 일정의 요청(`schedule_id` NULL)은 근무 항목이 없어 세지 않음 (내역에는 보임)
  - 받은 사람이 다시 넘긴 연쇄(A→B→C)는 요청마다 셈: A 보냄 1, B 받음 1·보냄 1, C 받음 1
  - 완료는 **일정당 1회**, 그 일정의 지금 담당자가 그 일정의 `TAKEN` 요청을 받은 사람이고 근무가 `COMPLETED`일 때. 처음 원래 담당자가 되받아 마친 경우(A→B→A)는 자기 근무라 세지 않음
  - 누적 진행(`getMyProgress`)도 같은 계산

### `reward_rules` (종류 추가)
- `type`에 `SHIFT_COVER`("대타 N회"), 컬럼 `min_cover_count INT NULL` (1~31)
- CHECK 두 개 교체: `SHIFT_COVER`면 `min_cover_count` 만 NOT NULL
- `reward_candidates`에도 `min_cover_count` 스냅샷 컬럼 추가 (기존 min 값 복사 방식과 같게)
- 기존 마감 행은 V13 적용 시 대타 건수 0 (`V13MigrationTest`: V12까지 올린 DB에 마감 행을 넣고 V13 적용)

## 3. 상태 흐름

```
           take (선착순, 시작 전)
  OPEN ──────────────────────────▶ TAKEN ──revert (관리자, 시작 전)──▶ REVERTED
   │  cancel (올린 사람·관리자, 일정 수정·삭제, 퇴사)
   ├──────────────────────────────▶ CANCELLED
   │  시작 시각 도달
   └──────────────────────────────▶ EXPIRED
```

| 전이 | 일정 담당자 | 조건 |
|---|---|---|
| 올리기 → OPEN | 그대로 | 시작 전, 마감 안 됨, 출근 연결 없음, 열린 요청 없음 |
| OPEN → TAKEN | **받은 사람으로 즉시 변경** | 시작 전, 마감 안 됨, 출근 연결 없음, 받는 사람 ACTIVE·본인 아님·겹침 없음 |
| OPEN → CANCELLED | 그대로 | 언제든 (OPEN이기만 하면) |
| OPEN → EXPIRED | 그대로 | `now >= shift_start_at` |
| TAKEN → REVERTED | **원래 담당자로 복원** | 관리자, 시작 전, 마감 안 됨, 출근 연결 없음, 원래 담당자 ACTIVE·겹침 없음, **일정의 현재 담당자 == 이 요청의 받은 사람** |

- 받은 사람이 다시 올릴 수 있다 (A→B 확정 뒤 B가 올려 B→C). 이때 되돌릴 수 있는 건 마지막 확정(B→C, B로 복원)뿐이고, 앞의 A→B는 현재 담당자가 B가 아니라 `W011`
- "원래 담당자"(지난주 복사 기준)는 그 일정의 TAKEN 요청 중 가장 먼저 만든 요청의 `original_member_id` (위 예에서 A)

## 4. 자동 만료

**확정: 스케줄러 없이 "조회 시 계산 + 마감 때 일괄 확정".** 지금 결근·퇴근 누락을 처리하는 방식과 같다.
- 응답의 `status`는 `effectiveStatus`: DB가 `OPEN`이어도 `now >= shift_start_at`이면 `EXPIRED`로 보여줌. 열린 목록 조회는 `status='OPEN' AND shift_start_at > now`
- **받기·취소**에서 시작 시각이 지났으면 DB에 쓰지 않고 `W009`만 던진다 (예외로 트랜잭션이 롤백되어 저장해도 남지 않으므로)
- **DB에 EXPIRED 확정은 마감 때만** (PR 1b): 그 기간의 `status='OPEN' AND shift_start_at <= now`를 일괄 `EXPIRED`, `expired_at = shift_start_at`. 마감은 매장 X락이라 대타 쓰기(매장 S락)와 경합 없음
  - 근거: `AttendanceClosing.closeMonth`가 `!month.isBefore(YearMonth.from(now))`면 `K002 CLOSING_PERIOD_NOT_ENDED` → **기간이 끝난 달만 마감**된다. 그래서 그 기간의 OPEN은 모두 `shift_start_at < 기간 끝 다음 날 0시 <= now`라 조건 `shift_start_at <= now`는 항상 참이다. 조건은 혹시 규칙이 바뀌어도 시작 전 요청을 만료시키지 않게 남겨 둔 안전장치
- 만료돼도 담당자는 원래 그대로라 일정 쪽은 할 일이 없음 → "언제 확정하느냐"가 결과에 영향 없음. 마감 전에 반드시 확정되므로 스냅샷·이력도 정확
- 서버 여러 대에서 안전: 별도 실행 주체가 없고 모든 쓰기가 기존 DB 락 안에서 일어남
- 대안 비교: `@Scheduled`는 여러 대면 ShedLock(또는 DB 락) 필요, 1분 주기 지연, 실패 재시도 고민 → 얻는 것 없음 (만료가 다른 상태를 바꾸지 않으므로)

## 5. API

공통: `/api/v1/stores/{storeId}`, 모든 쓰기 READ COMMITTED. 권한 표기는 기존 `@storeAuth.hasRole`.

| 메서드 | 경로 | 권한 | 요청 | 응답 |
|---|---|---|---|---|
| POST | `/schedules/{scheduleId}/swap-requests` | EMPLOYEE (직원은 본인 근무만, OWNER·MANAGER는 아무 직원) | 없음 | `201 SwapResponse` |
| GET | `/swap-requests/open` | EMPLOYEE | - | `List<OpenSwapResponse>` (시작 시각순) |
| GET | `/swap-requests/{id}/take-preview` | EMPLOYEE | - | `TakePreviewResponse` |
| POST | `/swap-requests/{id}/take` | EMPLOYEE | 없음 | `200 SwapResponse` |
| POST | `/swap-requests/{id}/cancel` | EMPLOYEE (올린 사람·원래 담당자 본인 또는 관리자) | 없음 | `200 SwapResponse` |
| POST | `/swap-requests/{id}/revert` | MANAGER | 없음 | `200 SwapResponse` |
| GET | `/swap-requests/me` | EMPLOYEE | `?from&to` | 내가 올린·받은 내역 |
| GET | `/swap-requests` | MANAGER | `?from&to` (최대 42일) | 매장 내역 |

- `SwapResponse(swapId, scheduleId, shiftStartAt, shiftEndAt, workMinutes, status(effective), originalMemberId, originalMemberName, takerMemberId, takerMemberName, requestedByName, requestedAt, takenAt, cancelledByName, cancelledAt, cancelReason, revertedByName, revertedAt, expiredAt)`
- `OpenSwapResponse` = 위 요약 + `takeable`(boolean) + `blockReason`(`OWN_SHIFT`, `OVERLAP`) → 겹치는 요청도 목록엔 보이되 버튼 비활성. 배지 숫자 = `takeable` 건수
- `TakePreviewResponse(weekStart, weekMinutesBefore, weekMinutesAfter, warnings[])`, `warnings` ∈ `NEW_WEEKLY_HOLIDAY`(전 < 15h ≤ 후), `OVER_52_HOURS`(후 > 52h). 계산은 서버 새 도메인 `WeeklyWorkMinutes`(월~일, 일정 시작일 기준, `workMinutes` 합 — 웹 `weekWorkMinutes`와 같은 규칙). **이 매장 일정만** 합산(정할 것 9). 받기 자체는 막지 않음
- 기존 응답 확장:
  - `ScheduleResponse`에 `swap: { swapId, status, originalMemberName } | null` (OPEN 또는 TAKEN인 요청)
  - `ClosingMonthResponse.summaries`에 `swapSentCount`, `swapTakenCount`, `swapCoveredCount`, 그리고 `swaps: List<SwapResponse>`(그 달 TAKEN·REVERTED 내역)
  - `RewardRuleRequest`에 `minCoverCount`, `RewardProgressResponse`에 `minCoverCount`, `coverCount`, `remainingCovers`

## 6. 동시성

**원칙: 요청의 모든 상태 전이는 "그 일정의 현재 담당자 행 락" 안에서 일어난다.** 올리기·취소는 현재 담당자, 받기는 원래+받는 사람, 되돌리기는 받은 사람+원래, 일정 수정·삭제·출근도 현재 담당자를 잠근다 → 같은 일정에 대한 모든 쓰기가 한 줄로 선다.

공통 순서 (기존 규약 그대로): 매장 `lockForShare` → `lockMembers(ids)`(id 순 `FOR UPDATE`) → **락 뒤에 요청·일정을 다시 읽어** 검증(READ COMMITTED라 최신 커밋이 보임) → 변경.

받기 (`ShiftSwapService.take`):
1. `lockForShare(storeId)`
2. 요청의 `original_member_id`와 받는 사람 멤버 id를 **엔티티를 읽지 않고 id만** 조회 (엔티티를 미리 읽으면 영속성 컨텍스트에 남아 락 뒤에도 옛 값이 보인다). 본인 근무면 `W010`
3. `lockMembers({original, taker})` — 받는 사람 ACTIVE 확인(`M001`)
4. 요청·일정을 이때 처음 엔티티로 읽어 검증: `status == OPEN`(아니면 `W008`), `now < shift_start`(아니면 저장 없이 `W009`), 일정의 현재 담당자 == original(아니면 `W013`), `requireNotClosed`, `requireNoAttendance`, `existsOverlap(taker, null, start, end)`(`W003`)
5. `schedule.reassignTo(taker)`, `request.take(taker, now)`

| 경합 | 막는 방법 |
|---|---|
| **N명이 같은 대타를 동시에 받기** | 모두 원래 담당자 행 락에서 줄 섬. 첫 번째가 TAKEN 커밋 → 뒤 사람은 락 획득 후 다시 읽은 `status`가 TAKEN → `W008`. 받는 사람들끼리는 서로 다른 행이고 id 순 잠금이라 교착 없음 |
| **받기 ↔ 취소** | 둘 다 원래 담당자 행 락. 먼저 커밋된 쪽이 이김, 뒤쪽은 `W008` |
| **받기 ↔ 원래 담당자의 출근** | 출근도 본인 행 `FOR UPDATE`. 출근 먼저 → 받기가 `requireNoAttendance`로 `W005`. 받기 먼저 → 출근 후보 조회(락 뒤 첫 일관 읽기)에서 일정 담당자가 바뀌어 연결 안 됨. 받는 사람의 출근은 받는 사람 행 락으로 같은 방식. 출근은 RR이지만 락이 모두 잠금 읽기라 성립 → **이 근거를 테스트로 고정**(출근을 READ COMMITTED로 바꾸는 건 범위 밖, 정할 것 10) |
| **받기 ↔ 받는 사람에게 다른 일정 추가** | 일정 추가도 받는 사람 행 락 → 줄 섬. 뒤쪽이 `existsOverlap`에서 앞 커밋을 보고 `W003` |
| **받기 ↔ 관리자 일정 수정·삭제** | 보완: `ScheduleService.update/delete`가 락 전에 일정 엔티티를 읽고 그 담당자를 잠그던 것을, **담당자 id만 읽고 → 잠그고 → 일정 엔티티를 읽어 담당자가 달라졌으면 `W013 SCHEDULE_CHANGED`**로 바꿈. 수정·삭제 시 열린 요청은 자동 CANCELLED(`SCHEDULE_CHANGED`/`SCHEDULE_DELETED`) |
| 올리기 ↔ 올리기 | 같은 일정 현재 담당자 락 + `uk_..._open_schedule` UNIQUE → `W007` |
| 되돌리기 ↔ 받은 사람 출근 / 원래 담당자 일정 추가 | 받은 사람+원래 담당자 행 락, 락 뒤 `requireNoAttendance`, 원래 담당자 `existsOverlap` |
| 모든 쓰기 ↔ 마감 | 마감은 매장 X락, 대타 쓰기는 매장 S락 → 배타. 락 뒤 `requireNotClosed` |

## 7. 기존 기능 영향

| 기능 | 영향 | 변경 |
|---|---|---|
| 근무표 | 담당자가 바뀐 일정은 받은 사람 행에 표시, 주간 합계·주휴 배지도 자동 이동 | `ScheduleResponse.swap`으로 "대타(원래: 홍길동)" / "대타 구함" 표시 |
| 일정 수정·삭제 | 담당자 재확인(6장), 열린 요청 자동 취소. TAKEN 대타 일정도 관리자가 수정·삭제 가능(삭제 시 요청 행은 `schedule_id NULL`, 스냅샷 시간으로 내역 유지, 건수에선 제외) | `ScheduleService` |
| 지난주 복사 | 지금은 현재 담당자로 복사 → 대타가 다음 주 정규 근무로 굳음 | **TAKEN 대타 일정은 원래 담당자로 복사**(원래 담당자 ACTIVE·겹침 없을 때, 아니면 건너뜀) |
| 퇴사 처리 | 퇴사자 미래 일정 삭제 시 그 일정의 OPEN 요청 자동 취소(`MEMBER_LEFT`). 퇴사자가 받은 대타도 지금처럼 삭제(원래 담당자 자동 복원 안 함, 정할 것 7) | `handleMemberLeft` |
| 출퇴근(일정 연결) | 변경 없음. 후보 조회가 `member_id` 기준이라 받은 사람에게 연결 | 테스트만 |
| 지각 판정 | 변경 없음. 받은 사람의 출근 기준, 유예도 받은 사람 기록 | - |
| 주휴 표시 | 웹 계산이 `memberId` 기준이라 자동 | - |
| 개근 | 보낸 사람: 일정이 없어져 결근 아님, 대신 "최소 N회"에서 빠짐(규칙 7 A). 받은 사람: 그 근무에 결근·지각하면 개근 실패, 일정 수에 포함 | 코드 변경 없음. 근거만 문서화·테스트 |
| 누적 보상 진행 | `SHIFT_COVER` 진행 추가 (이번 달 받은 대타 중 COMPLETED 수) | `RewardService.progress` |
| 월 마감 스냅샷 | 대타 3개 컬럼, 행 생성 조건 확대, 마감 시 OPEN 일괄 EXPIRED | `AttendanceClosingService.close` |
| 보상 후보 | `RewardCondition`에 `SHIFT_COVER: tally.coverCount() >= minCoverCount` (개근 같은 "문제 없음" 조건 없음) | `RewardCondition`, `AttendanceTally` |
| 출퇴근 수정 | 변경 없음. `add`가 현재 담당자만 허용 → 받은 사람만 그 일정 기록 추가 가능. 수정 요청이 생기면 `requireNoAttendance`로 대타 동작 막힘 | - |

"퇴근까지 마침" = 대타 일정의 근무 상태가 `COMPLETED`(지각해도 퇴근했으면 1회, 퇴근 누락 `MISSING_CLOCK_OUT`은 0회, 정할 것 5).

## 8. 화면

- **직원 근무 화면 (`WorkPage`)**
  - 상단 "대타 구해요 N건" 배지(받을 수 있는 건수) → 펼치면 목록: 날짜·시간·원래 담당자·[받기]. 겹치면 비활성 + "이 시간에 근무가 있어요"
  - [받기] → `take-preview` → 확인 창 ("6/12(목) 18:00–22:00 근무를 가져옵니다" + 경고 있으면 "이번 주 15시간을 넘어 주휴수당 대상이 돼요" / "이번 주 52시간을 넘어요") → `take`. `W008`이면 "이미 다른 분이 받았어요" 후 목록 새로고침
  - 내 일정 목록 각 근무: [대타 구하기] / 올린 상태면 "대타 구하는 중" + [취소] / 받은 근무엔 "대타" 표시
  - "내 대타 내역" (올린·받은 내역, 상태)
- **근무표 (`SchedulePage`)**: 칩에 "대타 구함"(OPEN), "대타 · 원래 OOO"(TAKEN) 표시. 편집 팝오버에 [대타 올리기(대신)], [요청 취소], [원래 담당자로 되돌리기](TAKEN·시작 전·마감 전만)
- **월 마감 (`closing-panel`)**: 요약 표에 "대타 보냄 / 받음(완료)" 열, 아래 "대타 내역" 표(날짜·시간·원래 → 받은 사람·상태·올린 사람)
- **보상 규칙 설정 (`reward-rule-panel`)**: 종류 "대타 N회" + 횟수 입력, 설명 "받은 대타 근무를 퇴근까지 마친 횟수"
- **보상 진행 카드**: "대타 2/3회"

## 9. 새 ErrorCode (W 그룹 이어서)

| 코드 | 상태 | 이름 | 메시지 |
|---|---|---|---|
| W006 | 404 | `SWAP_NOT_FOUND` | 대타 요청을 찾을 수 없습니다. |
| W007 | 409 | `SWAP_ALREADY_OPEN` | 이미 대타를 구하고 있는 근무입니다. |
| W008 | 409 | `SWAP_NOT_OPEN` | 이미 처리된 대타 요청입니다. (받힘·취소·만료·되돌림) |
| W009 | 409 | `SWAP_SHIFT_STARTED` | 이미 시작한 근무입니다. |
| W010 | 409 | `SWAP_OWN_SHIFT` | 본인 근무는 받을 수 없습니다. |
| W011 | 409 | `SWAP_NOT_TAKEN` | 현재 확정된 대타만 되돌릴 수 있습니다. |
| W012 | 403 | `SWAP_CANCEL_FORBIDDEN` | 요청한 사람이나 관리자만 취소할 수 있습니다. |
| W013 | 409 | `SCHEDULE_CHANGED` | 일정이 방금 바뀌었습니다. 새로고침 후 다시 시도해 주세요. |

재사용: 겹침 `W003`, 출근 연결 `W005`, 마감 `K001`, 비활성 직원 `M001`, 남의 근무 올리기(직원) `W001 SCHEDULE_NOT_FOUND`(존재 숨김, 수정 기능과 같은 방식). 웹 `errorMessage.ts`에 W006~W013 문구.

## 10. 테스트 계획

### 서버 (Testcontainers MySQL, 기존 동시성 테스트의 `ExecutorService` + `CountDownLatch` 패턴)
- **동시 받기**: 직원 10명이 같은 요청을 동시에 `take` → 정확히 1명 200, 9명 `W008`, 일정 담당자 = 성공자, 요청 TAKEN 1건. 반복 실행(`@RepeatedTest(5)`)
- **받기 ↔ 취소** 동시 → 한쪽만 성공, 최종 상태 일관(TAKEN이면 담당자 변경, CANCELLED면 그대로)
- **받기 ↔ 원래 담당자 출근** 동시(시작 30분 전) → 둘 중 하나만: 출근이 이기면 받기 `W005`, 받기가 이기면 출근은 일정 없는 출근(또는 다른 일정)으로 연결되고 대타 일정엔 연결 안 됨
- **받기 ↔ 받는 사람 일정 추가(겹침)** 동시 → 하나만 성공
- **받기 ↔ 관리자 일정 수정** 동시 → 수정이 `W013` 또는 받기가 `W008`(자동 취소), 겹침 위반 없음
- **올리기 동시 2건** → 1건 201, 1건 `W007`
- 규칙: 직원이 남의 근무 올리기 `W001`, 관리자 대신 올리기, 본인 받기 `W010`, 비활성 직원 받기 `M001`, 지난 근무·마감 기간·출근 연결 올리기/받기 거부, 시작 시각 이후 받기·취소 시도 시 `W009`(DB는 OPEN 그대로), 조회 시 EXPIRED, 취소 권한(올린 사람·관리자·다른 직원 `W012`), 되돌리기(관리자만, 시작 전, 원래 담당자 겹침 `W003`), 되돌린 뒤 다시 올리기 가능
- 영향: 일정 수정·삭제 시 OPEN 자동 취소, TAKEN 일정 삭제 후 내역 유지, 지난주 복사가 원래 담당자로, 퇴사 시 OPEN 취소
- 마감: 스냅샷 보냄·받음·완료 건수, 근무를 모두 넘긴 직원도 행 생성, 마감 시 OPEN → EXPIRED, 개근(보낸 사람 일정 수 감소, 받은 사람 결근 시 실패), `SHIFT_COVER` 후보(COMPLETED만, 퇴근 누락 제외)
- `take-preview`: 14h→18h `NEW_WEEKLY_HOLIDAY`, 50h→54h `OVER_52_HOURS`, 주 경계(월요일 시작)
- 보상 규칙: `SHIFT_COVER` 생성·검증(1~31), DB CHECK
- 마이그레이션: `V12MigrationTest`(실제 MySQL에 적용, 일정당 OPEN 1개 UNIQUE, CHECK, 요청이 가리키는 일정은 FK로 삭제 불가), 1b `V13` 기존 마감 행 기본값 0

### 웹 (vitest)
- `api/swap.ts` 요청 형식, 배지 건수(`takeable`만), 받기 확인 창 경고 문구 분기, `W008` 시 목록 새로고침, 근무표 칩 표시(OPEN/TAKEN), 마감 대타 내역 표, 보상 규칙 폼 "대타 N회"

### 수동
- 두 브라우저(직원 2명)로 같은 대타 동시에 받기, 근무표 반영, 마감 화면 건수

## 11. 정해야 할 것 (확정: 모두 추천안 채택)

| # | 항목 | 결정 |
|---|---|---|
| 1 | 자동 만료 방식 | **조회 시 계산 + 마감 때 일괄 확정** (스케줄러 없음, 받기·취소는 `W009`만) |
| 2 | 이력 저장 | **요청 행 컬럼**(사건별 누가·언제). 되돌린 뒤 재요청은 새 행. 별도 이력 테이블은 만들지 않음 |
| 3 | 관리자가 일정 수정·삭제 시 열린 요청 | **자동 취소**. TAKEN 일정 삭제는 허용하고 내역은 시간 스냅샷으로 유지 |
| 4 | 지난주 복사 | **원래 담당자로 복사** (대타가 정규 근무로 굳지 않게) |
| 5 | 대타 보상 1회 기준 | **COMPLETED**(지각해도 퇴근했으면 인정, 퇴근 누락은 불인정) |
| 6 | 받기 마감 시각 | **근무 시작 전**(요구대로). 시작 60분 전부터는 원래 담당자가 출근하면 그 순간 막힘 |
| 7 | 받은 사람이 퇴사 | **지금처럼 미래 일정 삭제**(원래 담당자 자동 복원 안 함, 근무표에 빈칸 → 관리자가 처리) |
| 8 | 목록에 겹치는 요청 | **보이되 비활성 + 이유** (배지 숫자엔 제외) |
| 9 | 주휴·52시간 계산 범위 | **이 매장 일정만**(같은 사람이 다른 매장에도 있으면 합산 안 함), 소정근로(일정) 기준 |
| 10 | 출근 트랜잭션 격리 | **그대로(RR)**, 대타와의 경합을 테스트로 고정. READ COMMITTED 통일은 별도 이슈 |
| 11 | 대타 사유 입력 | **없음** (요구에 없음. 필요하면 나중에 100자 메모) |
| 12 | PR 나누기 | 아래 12장 |

## 12. PR 나누기

| PR | 브랜치 | 내용 |
|---|---|---|
| 1a 대타 핵심 | `feat/shift-swap` | 설계 문서, V12(`shift_swap_requests`), `shiftswap` 도메인(올리기·열린 목록·take-preview·받기·취소·되돌리기·내 내역·매장 내역), `ScheduleService` 보완(담당자 재확인 `W013`·자동 취소·삭제 시 연결 해제·지난주 복사·퇴사), `ScheduleResponse.swap`, ErrorCode W006~W013, 동시성·규칙 테스트 |
| 1b 마감·보상 연동 | `feat/shift-swap-closing` (1a 위) | V13(마감 스냅샷 대타 컬럼, `reward_rules`·`reward_candidates`의 `SHIFT_COVER`/`min_cover_count`), 마감 때 OPEN 일괄 EXPIRED, 마감 화면 대타 건수·내역, `SHIFT_COVER` 후보·진행 |
| 2 웹 | `feat/shift-swap-web` | `api/swap.ts`, 근무 화면 배지·목록·받기, 근무표 표시·되돌리기, 마감 대타 내역, 보상 규칙·진행 카드, `errorMessage.ts`, 테스트 |

- 1a·1b는 응답 필드를 **추가만** 해서 웹이 깨지지 않음 → 각각 따로 머지 가능
- 1a만 머지된 상태: 대타는 동작하고, 마감 때 OPEN이 DB에 OPEN으로 남지만 조회는 EXPIRED로 보임(1b에서 확정)

## 새 파일·수정 파일
- 1a 새: `shiftswap/{controller,service,repository,domain,dto}` (`ShiftSwapRequest`, `ShiftSwapStatus`, `ShiftSwapCancelReason`, `WeeklyWorkLimits`, `ShiftSwapService`, `ShiftSwapScheduleAdapter`, `ShiftSwapController`), 일정 쪽 포트 `schedule/service/ScheduleSwaps`(일정 → 대타 의존을 끊음, `ClosedPeriodChecker`와 같은 방식), `ScheduleSwapResponse`, `db/migration/V12__shift_swaps.sql`
- 1a 수정: `ScheduleService`, `WorkSchedule`(`reassignTo`, `copyAfterDays(days, assignee)`), `WorkScheduleRepository`, `ScheduleResponse`, `ErrorCode`
- 1b 수정 (예상): `AttendanceClosingService`, `AttendanceClosingSummary`, `AttendanceTally`, `ClosingMonthResponse`, `RewardRuleType`, `RewardRule`, `RewardCondition`, `RewardCandidate`, `RewardService`, `RewardRuleRequest`, `RewardProgressResponse`, `ErrorCode`
- 웹: `api/swap.ts`(새), `api/schedule.ts`, `api/closing.ts`, `api/reward.ts`, `api/errorMessage.ts`, `pages/WorkPage.tsx`, `pages/SchedulePage.tsx`, `components/attendance/closing-panel.tsx`, `components/coupon/reward-rule-panel.tsx`, `components/attendance/reward-progress-card.tsx`, `components/schedule/swap-*.tsx`(새)

---
