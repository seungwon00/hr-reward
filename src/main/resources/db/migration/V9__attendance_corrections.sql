-- V9: 출퇴근 기록 수정 (원본 보존 + 반영 시각, 승인 요청, 이력)

-- 직원이 자기 기록을 고칠 때: IMMEDIATE(바로 반영) / APPROVAL(승인 후 반영)
ALTER TABLE stores
    ADD COLUMN attendance_correction_mode VARCHAR(20) NOT NULL DEFAULT 'IMMEDIATE'
        COMMENT 'How an employee correction of their own record is applied',
    ADD CONSTRAINT ck_stores_attendance_correction_mode
        CHECK (attendance_correction_mode IN ('IMMEDIATE', 'APPROVAL'));

-- 1) 조건이 바뀌는 생성 컬럼과, 무효 기록을 고려해야 하는 일정 유니크를 먼저 걷어 낸다.
--    일정 FK가 쓰던 유니크 인덱스를 지우기 전에 일반 인덱스를 둔다
ALTER TABLE attendance_records
    ADD INDEX idx_attendance_records_schedule (schedule_id);

ALTER TABLE attendance_records
    DROP INDEX uk_attendance_records_schedule,
    DROP INDEX uk_attendance_records_open_member,
    DROP COLUMN open_member_id;

-- 2) 원본(clock_in_at, clock_out_at)은 그대로 두고 반영 시각을 따로 둔다.
--    나중에 추가한 기록(MANUAL)은 원본이 없어서 clock_in_at을 NULL 허용으로 바꾼다
ALTER TABLE attendance_records
    MODIFY clock_in_at DATETIME(6) NULL COMMENT 'Original punch, Asia/Seoul local, never updated. NULL for MANUAL',
    ADD COLUMN source                 VARCHAR(20) NOT NULL DEFAULT 'PUNCH' COMMENT 'PUNCH (button) / MANUAL (added later)',
    ADD COLUMN effective_clock_in_at  DATETIME(6) NULL COMMENT 'Applied clock-in used for evaluation',
    ADD COLUMN effective_clock_out_at DATETIME(6) NULL COMMENT 'Applied clock-out used for evaluation',
    ADD COLUMN manager_reviewed_at    DATETIME(6) NULL COMMENT 'Last time an OWNER/MANAGER corrected, reverted or added this record of another member',
    ADD COLUMN voided_at              DATETIME(6) NULL COMMENT 'MANUAL record reverted. Row and history are kept',
    ADD COLUMN voided_by              BIGINT      NULL;

UPDATE attendance_records
SET effective_clock_in_at  = clock_in_at,
    effective_clock_out_at = clock_out_at;

-- 3) 반영 시각 기준으로 열린 기록·일정 연결 유니크를 다시 만들고, 조회 인덱스를 반영 시각으로 옮긴다
ALTER TABLE attendance_records
    MODIFY effective_clock_in_at DATETIME(6) NOT NULL COMMENT 'Applied clock-in used for evaluation',
    -- 퇴근 전(열린) 유효 기록이면 store_member_id. UNIQUE로 직원당 열린 기록 1개
    ADD COLUMN open_member_id BIGINT GENERATED ALWAYS AS (
        CASE WHEN effective_clock_out_at IS NULL AND missed_clock_out_at IS NULL AND voided_at IS NULL
                 THEN store_member_id END) STORED,
    -- 무효가 아니면 schedule_id. UNIQUE로 일정당 유효한 기록 1개 (무효 기록이 있어도 다시 추가할 수 있다)
    ADD COLUMN active_schedule_id BIGINT GENERATED ALWAYS AS (
        CASE WHEN voided_at IS NULL THEN schedule_id END) STORED,
    ADD CONSTRAINT uk_attendance_records_open_member UNIQUE (open_member_id),
    ADD CONSTRAINT uk_attendance_records_active_schedule UNIQUE (active_schedule_id),
    ADD INDEX idx_attendance_records_store_effective_in (store_id, effective_clock_in_at),
    ADD INDEX idx_attendance_records_member_effective_in (store_member_id, effective_clock_in_at),
    ADD CONSTRAINT fk_attendance_records_voided_by FOREIGN KEY (voided_by) REFERENCES users (id),
    ADD CONSTRAINT ck_attendance_records_source CHECK (source IN ('PUNCH', 'MANUAL')),
    -- 버튼 기록은 원본 출근이 있고, 추가 기록은 원본이 하나도 없고 반영 퇴근이 있다
    ADD CONSTRAINT ck_attendance_records_original CHECK (
        (source = 'PUNCH' AND clock_in_at IS NOT NULL)
            OR (source = 'MANUAL' AND clock_in_at IS NULL AND clock_out_at IS NULL AND missed_clock_out_at IS NULL
            AND effective_clock_out_at IS NOT NULL)),
    -- 애플리케이션은 퇴근 > 출근만 허용한다. 출근 직후 퇴근한 기존 원본이 있을 수 있어 DB는 >=
    ADD CONSTRAINT ck_attendance_records_effective_out CHECK (
        effective_clock_out_at IS NULL OR effective_clock_out_at >= effective_clock_in_at),
    ADD CONSTRAINT ck_attendance_records_voided CHECK (
        (voided_at IS NULL) = (voided_by IS NULL) AND (voided_at IS NULL OR source = 'MANUAL'));

-- 기존 인덱스는 새 인덱스가 생긴 뒤에 지운다 (매장·직원 FK가 첫 컬럼 인덱스를 쓴다)
ALTER TABLE attendance_records
    DROP INDEX idx_attendance_records_store_clock_in,
    DROP INDEX idx_attendance_records_member_clock_in;

-- 직원의 수정·추가 요청. 승인되기 전까지 기록은 바뀌지 않는다
CREATE TABLE attendance_correction_requests
(
    id                       BIGINT       NOT NULL AUTO_INCREMENT,
    store_id                 BIGINT       NOT NULL,
    store_member_id          BIGINT       NOT NULL COMMENT 'Owner of the record (requester)',
    type                     VARCHAR(10)  NOT NULL COMMENT 'EDIT / ADD',
    attendance_record_id     BIGINT       NULL COMMENT 'EDIT: target record. ADD: record created on approval',
    schedule_id              BIGINT       NULL COMMENT 'Schedule of the record (EDIT) or to link (ADD)',
    requested_clock_in_at    DATETIME(6)  NOT NULL,
    requested_clock_out_at   DATETIME(6)  NOT NULL,
    attributed_date          DATE         NOT NULL COMMENT 'Attributed day if applied',
    original_attributed_date DATE         NOT NULL COMMENT 'Attributed day of the record at request time (ADD: same)',
    reason_code              VARCHAR(30)  NULL,
    reason_text              VARCHAR(200) NULL,
    status                   VARCHAR(20)  NOT NULL COMMENT 'PENDING / APPROVED / REJECTED / CANCELLED',
    pending_reason           VARCHAR(20)  NOT NULL COMMENT 'APPROVAL_MODE / MANAGER_REVIEWED',
    requested_by             BIGINT       NOT NULL,
    requested_at             DATETIME(6)  NOT NULL,
    decided_by               BIGINT       NULL,
    decided_at               DATETIME(6)  NULL,
    decision_note            VARCHAR(200) NULL,
    -- 대기 중이면 기록 id / 일정 id. UNIQUE로 기록 하나·일정 하나당 대기 요청 1개
    pending_record_id        BIGINT GENERATED ALWAYS AS (
        CASE WHEN status = 'PENDING' THEN attendance_record_id END) STORED,
    pending_schedule_id      BIGINT GENERATED ALWAYS AS (
        CASE WHEN status = 'PENDING' AND type = 'ADD' THEN schedule_id END) STORED,
    created_at               DATETIME(6)  NOT NULL,
    updated_at               DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_attendance_correction_requests_pending_record UNIQUE (pending_record_id),
    CONSTRAINT uk_attendance_correction_requests_pending_schedule UNIQUE (pending_schedule_id),
    -- 마감 차단: 두 귀속일 어느 쪽으로든 그 달의 대기 요청을 센다
    INDEX idx_attendance_correction_requests_attributed (store_id, status, attributed_date),
    INDEX idx_attendance_correction_requests_original (store_id, status, original_attributed_date),
    INDEX idx_attendance_correction_requests_member (store_member_id, status),
    CONSTRAINT fk_attendance_correction_requests_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT fk_attendance_correction_requests_member FOREIGN KEY (store_member_id) REFERENCES store_members (id),
    CONSTRAINT fk_attendance_correction_requests_record FOREIGN KEY (attendance_record_id) REFERENCES attendance_records (id),
    CONSTRAINT fk_attendance_correction_requests_schedule FOREIGN KEY (schedule_id) REFERENCES work_schedules (id),
    CONSTRAINT fk_attendance_correction_requests_requested_by FOREIGN KEY (requested_by) REFERENCES users (id),
    CONSTRAINT fk_attendance_correction_requests_decided_by FOREIGN KEY (decided_by) REFERENCES users (id),
    CONSTRAINT ck_attendance_correction_requests_type CHECK (type IN ('EDIT', 'ADD')),
    CONSTRAINT ck_attendance_correction_requests_status
        CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED', 'CANCELLED')),
    CONSTRAINT ck_attendance_correction_requests_pending_reason
        CHECK (pending_reason IN ('APPROVAL_MODE', 'MANAGER_REVIEWED')),
    CONSTRAINT ck_attendance_correction_requests_reason
        CHECK (reason_code IS NULL OR reason_code IN ('FORGOT_CLOCK_IN', 'FORGOT_CLOCK_OUT', 'WRONG_TIME', 'OTHER')),
    CONSTRAINT ck_attendance_correction_requests_range CHECK (requested_clock_out_at > requested_clock_in_at),
    -- EDIT는 늘 기록이 있고, ADD는 승인됐을 때만 기록이 있다
    CONSTRAINT ck_attendance_correction_requests_record CHECK (
        (type = 'EDIT' AND attendance_record_id IS NOT NULL)
            OR (type = 'ADD' AND (status = 'APPROVED') = (attendance_record_id IS NOT NULL))),
    CONSTRAINT ck_attendance_correction_requests_decision CHECK (
        (decided_by IS NULL) = (decided_at IS NULL) AND (status = 'PENDING') = (decided_at IS NULL))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- 출퇴근 기록 수정 이력. INSERT만 하고 바꾸지 않는다
CREATE TABLE attendance_record_histories
(
    id                    BIGINT       NOT NULL AUTO_INCREMENT,
    store_id              BIGINT       NOT NULL,
    store_member_id       BIGINT       NOT NULL COMMENT 'Owner of the record',
    attendance_record_id  BIGINT       NULL,
    correction_request_id BIGINT       NULL,
    action                VARCHAR(20)  NOT NULL,
    actor_user_id         BIGINT       NOT NULL,
    actor_role            VARCHAR(20)  NOT NULL COMMENT 'Role of the actor at that time',
    correction_mode       VARCHAR(20)  NOT NULL COMMENT 'Store correction mode at that time',
    before_clock_in_at    DATETIME(6)  NULL COMMENT 'Applied times before (NULL if no record)',
    before_clock_out_at   DATETIME(6)  NULL,
    after_clock_in_at     DATETIME(6)  NULL COMMENT 'Applied or requested times after (NULL if voided)',
    after_clock_out_at    DATETIME(6)  NULL,
    reason_code           VARCHAR(30)  NULL,
    reason_text           VARCHAR(200) NULL,
    occurred_at           DATETIME(6)  NOT NULL COMMENT 'Asia/Seoul local time',
    created_at            DATETIME(6)  NOT NULL,
    updated_at            DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_attendance_record_histories_record (attendance_record_id, id),
    INDEX idx_attendance_record_histories_request (correction_request_id),
    INDEX idx_attendance_record_histories_store (store_id, occurred_at),
    CONSTRAINT fk_attendance_record_histories_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT fk_attendance_record_histories_member FOREIGN KEY (store_member_id) REFERENCES store_members (id),
    CONSTRAINT fk_attendance_record_histories_record FOREIGN KEY (attendance_record_id) REFERENCES attendance_records (id),
    CONSTRAINT fk_attendance_record_histories_request
        FOREIGN KEY (correction_request_id) REFERENCES attendance_correction_requests (id),
    CONSTRAINT fk_attendance_record_histories_actor FOREIGN KEY (actor_user_id) REFERENCES users (id),
    CONSTRAINT ck_attendance_record_histories_target
        CHECK (attendance_record_id IS NOT NULL OR correction_request_id IS NOT NULL),
    CONSTRAINT ck_attendance_record_histories_action CHECK (action IN
        ('EDITED', 'ADDED', 'REQUESTED', 'APPROVED', 'REJECTED', 'CANCELLED', 'REVERTED', 'VOIDED')),
    CONSTRAINT ck_attendance_record_histories_actor_role CHECK (actor_role IN ('OWNER', 'MANAGER', 'EMPLOYEE')),
    CONSTRAINT ck_attendance_record_histories_mode CHECK (correction_mode IN ('IMMEDIATE', 'APPROVAL')),
    CONSTRAINT ck_attendance_record_histories_reason
        CHECK (reason_code IS NULL OR reason_code IN ('FORGOT_CLOCK_IN', 'FORGOT_CLOCK_OUT', 'WRONG_TIME', 'OTHER'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
