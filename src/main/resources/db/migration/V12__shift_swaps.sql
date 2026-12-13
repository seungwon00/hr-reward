-- 대타 구하기: 직원이 못 나가는 근무를 올리면 같은 매장 구성원이 먼저 받아 간다 (docs/design/shift-swap.md)
-- 한 요청은 OPEN → (TAKEN → REVERTED) | CANCELLED | EXPIRED 로 각 사건이 최대 한 번이라, 누가·언제를 행 컬럼으로 남긴다
CREATE TABLE shift_swap_requests
(
    id                  BIGINT      NOT NULL AUTO_INCREMENT,
    store_id            BIGINT      NOT NULL,
    -- 일정이 삭제되면 앱이 NULL로 바꾼다. STORED 생성 열(open_schedule_id)의 기반 컬럼이라 ON DELETE SET NULL을 쓸 수 없다
    schedule_id         BIGINT      NULL,
    shift_start_at      DATETIME(6) NOT NULL COMMENT 'Schedule snapshot at request time',
    shift_end_at        DATETIME(6) NOT NULL,
    shift_break_minutes INT         NOT NULL,
    original_member_id  BIGINT      NOT NULL COMMENT 'Assignee when posted',
    status              VARCHAR(20) NOT NULL COMMENT 'OPEN / TAKEN / CANCELLED / EXPIRED / REVERTED',
    requested_by        BIGINT      NOT NULL,
    requested_at        DATETIME(6) NOT NULL,
    taker_member_id     BIGINT      NULL COMMENT 'New assignee',
    taken_at            DATETIME(6) NULL,
    cancelled_by        BIGINT      NULL COMMENT 'NULL when cancelled by the system',
    cancelled_at        DATETIME(6) NULL,
    cancel_reason       VARCHAR(20) NULL,
    reverted_by         BIGINT      NULL,
    reverted_at         DATETIME(6) NULL,
    expired_at          DATETIME(6) NULL COMMENT 'shift_start_at',
    -- 열린 요청이면 일정 id. UNIQUE로 일정 하나당 열린 요청 1개
    open_schedule_id    BIGINT GENERATED ALWAYS AS (CASE WHEN status = 'OPEN' THEN schedule_id END) STORED,
    created_at          DATETIME(6) NOT NULL,
    updated_at          DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_shift_swap_requests_open_schedule UNIQUE (open_schedule_id),
    INDEX idx_shift_swap_requests_store_status (store_id, status, shift_start_at),
    INDEX idx_shift_swap_requests_store_start (store_id, shift_start_at),
    INDEX idx_shift_swap_requests_schedule (schedule_id),
    INDEX idx_shift_swap_requests_original (original_member_id, shift_start_at),
    INDEX idx_shift_swap_requests_taker (taker_member_id, shift_start_at),
    CONSTRAINT fk_shift_swap_requests_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT fk_shift_swap_requests_schedule FOREIGN KEY (schedule_id) REFERENCES work_schedules (id),
    CONSTRAINT fk_shift_swap_requests_original FOREIGN KEY (original_member_id) REFERENCES store_members (id),
    CONSTRAINT fk_shift_swap_requests_taker FOREIGN KEY (taker_member_id) REFERENCES store_members (id),
    CONSTRAINT fk_shift_swap_requests_requested_by FOREIGN KEY (requested_by) REFERENCES users (id),
    CONSTRAINT fk_shift_swap_requests_cancelled_by FOREIGN KEY (cancelled_by) REFERENCES users (id),
    CONSTRAINT fk_shift_swap_requests_reverted_by FOREIGN KEY (reverted_by) REFERENCES users (id),
    CONSTRAINT ck_shift_swap_requests_status
        CHECK (status IN ('OPEN', 'TAKEN', 'CANCELLED', 'EXPIRED', 'REVERTED')),
    CONSTRAINT ck_shift_swap_requests_range CHECK (shift_end_at > shift_start_at),
    CONSTRAINT ck_shift_swap_requests_taken CHECK (
        (status IN ('TAKEN', 'REVERTED')) = (taken_at IS NOT NULL)
            AND (taker_member_id IS NULL) = (taken_at IS NULL)
            AND (taker_member_id IS NULL OR taker_member_id <> original_member_id)),
    CONSTRAINT ck_shift_swap_requests_cancelled CHECK (
        (status = 'CANCELLED') = (cancelled_at IS NOT NULL)
            AND (cancel_reason IS NULL) = (cancelled_at IS NULL)
            AND (cancelled_by IS NULL OR cancelled_at IS NOT NULL)
            AND (cancel_reason IS NULL OR cancel_reason IN ('USER', 'SCHEDULE_CHANGED', 'SCHEDULE_DELETED', 'MEMBER_LEFT'))),
    CONSTRAINT ck_shift_swap_requests_reverted CHECK (
        (status = 'REVERTED') = (reverted_at IS NOT NULL) AND (reverted_by IS NULL) = (reverted_at IS NULL)),
    CONSTRAINT ck_shift_swap_requests_expired CHECK ((status = 'EXPIRED') = (expired_at IS NOT NULL))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
