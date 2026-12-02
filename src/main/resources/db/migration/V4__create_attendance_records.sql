-- V4: 출퇴근 기록과 매장별 지각·조퇴 허용 시간

ALTER TABLE stores
    ADD COLUMN late_grace_minutes        INT NOT NULL DEFAULT 5 COMMENT 'Clock-in later than start + this is late',
    ADD COLUMN early_leave_grace_minutes INT NOT NULL DEFAULT 5 COMMENT 'Clock-out earlier than end - this is early leave',
    ADD CONSTRAINT ck_stores_late_grace CHECK (late_grace_minutes BETWEEN 0 AND 60),
    ADD CONSTRAINT ck_stores_early_leave_grace CHECK (early_leave_grace_minutes BETWEEN 0 AND 60);

-- 출퇴근 원본 시각(clock_in_at, clock_out_at)은 한 번 기록하면 바꾸지 않는다.
-- 2차 수정 기능은 별도 수정 요청 테이블에 승인된 값을 두고, 원본은 그대로 남긴다.
CREATE TABLE attendance_records
(
    id                  BIGINT      NOT NULL AUTO_INCREMENT,
    store_id            BIGINT      NOT NULL,
    store_member_id     BIGINT      NOT NULL,
    schedule_id         BIGINT      NULL COMMENT 'Linked schedule at clock-in. NULL = unscheduled work',
    clock_in_at         DATETIME(6) NOT NULL COMMENT 'Original, Asia/Seoul local, never updated',
    clock_out_at        DATETIME(6) NULL COMMENT 'Original, set once',
    missed_clock_out_at DATETIME(6) NULL COMMENT 'When the system closed this record as a missed clock-out',
    -- 출근 시점의 매장 허용 시간 스냅샷. 매장 설정을 나중에 바꿔도 이 기록의 지각·조퇴 판정은 바뀌지 않는다
    late_grace_minutes        INT   NOT NULL COMMENT 'Store late grace at clock-in',
    early_leave_grace_minutes INT   NOT NULL COMMENT 'Store early-leave grace at clock-in',
    -- 퇴근 전(열린) 기록이면 store_member_id, 닫히면 NULL.
    -- UNIQUE로 직원당 열린 기록을 최대 1개로 보장한다 (초대 코드 active_store_id와 같은 패턴)
    open_member_id      BIGINT GENERATED ALWAYS AS (
        CASE WHEN clock_out_at IS NULL AND missed_clock_out_at IS NULL THEN store_member_id END) STORED,
    created_at          DATETIME(6) NOT NULL,
    updated_at          DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_attendance_records_open_member UNIQUE (open_member_id),
    -- 일정 하나에는 출근 기록 하나만 연결된다 (일정 외 근무의 NULL은 여러 개 허용)
    CONSTRAINT uk_attendance_records_schedule UNIQUE (schedule_id),
    INDEX idx_attendance_records_store_clock_in (store_id, clock_in_at),
    INDEX idx_attendance_records_member_clock_in (store_member_id, clock_in_at),
    CONSTRAINT fk_attendance_records_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT fk_attendance_records_member FOREIGN KEY (store_member_id) REFERENCES store_members (id),
    -- 출근이 연결된 일정은 DB에서도 삭제할 수 없다
    CONSTRAINT fk_attendance_records_schedule FOREIGN KEY (schedule_id) REFERENCES work_schedules (id),
    CONSTRAINT ck_attendance_records_clock_out CHECK (clock_out_at IS NULL OR clock_out_at >= clock_in_at),
    CONSTRAINT ck_attendance_records_closed_once CHECK (clock_out_at IS NULL OR missed_clock_out_at IS NULL),
    CONSTRAINT ck_attendance_records_late_grace CHECK (late_grace_minutes BETWEEN 0 AND 60),
    CONSTRAINT ck_attendance_records_early_leave_grace CHECK (early_leave_grace_minutes BETWEEN 0 AND 60)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
