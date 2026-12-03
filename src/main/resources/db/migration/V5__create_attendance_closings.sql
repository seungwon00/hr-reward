-- V5: 근태 마감과 마감 시점 직원별 요약 스냅샷
-- 마감 1건 = 행 1개. 취소해도 행을 지우지 않고 cancelled_*를 채운다 → 이 테이블이 곧 마감·취소 이력이다.
-- 재마감하면 새 행과 새 스냅샷이 생긴다. 보상(다음 단계)은 closing id를 참조한다.

CREATE TABLE attendance_closings
(
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    store_id        BIGINT      NOT NULL,
    period_start    DATE        NOT NULL COMMENT 'First day of the closed period (month: day 1)',
    period_end      DATE        NOT NULL COMMENT 'Last day of the closed period, inclusive',
    closed_by       BIGINT      NOT NULL,
    closed_at       DATETIME(6) NOT NULL COMMENT 'Asia/Seoul local time',
    cancelled_by    BIGINT      NULL,
    cancelled_at    DATETIME(6) NULL,
    -- 취소되지 않은 마감이면 store_id, 취소되면 NULL.
    -- UNIQUE(active_store_id, period_start)로 같은 기간의 활성 마감을 1개로 보장한다 (초대 코드 active_store_id와 같은 패턴)
    active_store_id BIGINT GENERATED ALWAYS AS (CASE WHEN cancelled_at IS NULL THEN store_id END) STORED,
    created_at      DATETIME(6) NOT NULL,
    updated_at      DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_attendance_closings_active_period UNIQUE (active_store_id, period_start),
    INDEX idx_attendance_closings_store_period (store_id, period_start),
    CONSTRAINT fk_attendance_closings_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT fk_attendance_closings_closed_by FOREIGN KEY (closed_by) REFERENCES users (id),
    CONSTRAINT fk_attendance_closings_cancelled_by FOREIGN KEY (cancelled_by) REFERENCES users (id),
    CONSTRAINT ck_attendance_closings_period CHECK (period_end >= period_start),
    CONSTRAINT ck_attendance_closings_cancel CHECK ((cancelled_by IS NULL) = (cancelled_at IS NULL))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- 마감 시점의 직원별 근태 요약. INSERT만 하고 바꾸지 않는다. 보상 판정의 입력이다.
-- 대상: 그 기간에 귀속된 근무 항목(일정 또는 일정 외 출근)이 1건 이상인 직원 (퇴사자 포함)
CREATE TABLE attendance_closing_summaries
(
    id                      BIGINT      NOT NULL AUTO_INCREMENT,
    closing_id              BIGINT      NOT NULL,
    store_member_id         BIGINT      NOT NULL,
    member_status           VARCHAR(20) NOT NULL COMMENT 'store_members.status at closing',
    schedule_count          INT         NOT NULL COMMENT 'Schedules starting in the period',
    work_day_count          INT         NOT NULL COMMENT 'Distinct attributed days with a clock-in',
    work_minutes            INT         NOT NULL COMMENT 'Sum of work minutes of completed items (incl. unscheduled)',
    late_count              INT         NOT NULL,
    early_leave_count       INT         NOT NULL,
    absent_count            INT         NOT NULL,
    missing_clock_out_count INT         NOT NULL,
    unscheduled_count       INT         NOT NULL COMMENT 'Unscheduled clock-ins',
    created_at              DATETIME(6) NOT NULL,
    updated_at              DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_attendance_closing_summaries_member UNIQUE (closing_id, store_member_id),
    CONSTRAINT fk_attendance_closing_summaries_closing FOREIGN KEY (closing_id) REFERENCES attendance_closings (id),
    CONSTRAINT fk_attendance_closing_summaries_member FOREIGN KEY (store_member_id) REFERENCES store_members (id),
    CONSTRAINT ck_attendance_closing_summaries_counts CHECK (
        schedule_count >= 0 AND work_day_count >= 0 AND work_minutes >= 0 AND late_count >= 0
            AND early_leave_count >= 0 AND absent_count >= 0 AND missing_clock_out_count >= 0
            AND unscheduled_count >= 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
