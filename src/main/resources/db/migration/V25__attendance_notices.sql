-- 보호자 출석 연락 (보호자 → 학원). 결석해요 / 늦어요 / 일찍 가요 + 날짜. 사유 칸은 없다(결정 25: 민감 정보 가능성, 동의서 v4 없이 출석 관리 목적 안)
-- 원장·실장이 확인하면 결석은 그날 회차를 사유 결석(student_session_marks EXCUSED)으로, 지각·조퇴는 판정을 바꾸지 않고 "미리 연락함" 표시만.
-- 학생 파기 대상 (학생 행보다 먼저 지운다)
CREATE TABLE attendance_notices
(
    id               BIGINT      NOT NULL AUTO_INCREMENT,
    store_id         BIGINT      NOT NULL,
    student_id       BIGINT      NOT NULL,
    guardian_user_id BIGINT      NOT NULL COMMENT 'Guardian who sent the notice',
    type             VARCHAR(20) NOT NULL COMMENT 'ABSENT / LATE / EARLY_LEAVE',
    notice_date      DATE        NOT NULL,
    status           VARCHAR(20) NOT NULL COMMENT 'PENDING / CANCELLED / CONFIRMED / REJECTED',
    cancelled_at     DATETIME(6) NULL,
    decided_by       BIGINT      NULL COMMENT 'Manager who confirmed or rejected',
    decided_at       DATETIME(6) NULL,
    -- 같은 학생·날짜·종류의 처리 전 연락은 1개
    pending_key      VARCHAR(60) GENERATED ALWAYS AS (CASE
        WHEN status = 'PENDING' THEN CONCAT(student_id, ':', notice_date, ':', type) END) STORED,
    created_at       DATETIME(6) NOT NULL,
    updated_at       DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_attendance_notices_pending UNIQUE (pending_key),
    INDEX idx_attendance_notices_store_date (store_id, notice_date),
    INDEX idx_attendance_notices_student (student_id, notice_date),
    INDEX idx_attendance_notices_decided (student_id, decided_at),
    CONSTRAINT fk_attendance_notices_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT fk_attendance_notices_student FOREIGN KEY (student_id) REFERENCES students (id),
    CONSTRAINT fk_attendance_notices_guardian FOREIGN KEY (guardian_user_id) REFERENCES users (id),
    CONSTRAINT fk_attendance_notices_decided_by FOREIGN KEY (decided_by) REFERENCES users (id),
    CONSTRAINT ck_attendance_notices_type CHECK (type IN ('ABSENT', 'LATE', 'EARLY_LEAVE')),
    CONSTRAINT ck_attendance_notices_status CHECK (status IN ('PENDING', 'CANCELLED', 'CONFIRMED', 'REJECTED')),
    CONSTRAINT ck_attendance_notices_cancelled CHECK ((status = 'CANCELLED') = (cancelled_at IS NOT NULL)),
    CONSTRAINT ck_attendance_notices_decided CHECK ((status IN ('CONFIRMED', 'REJECTED')) = (decided_at IS NOT NULL)
        AND (decided_at IS NULL) = (decided_by IS NULL))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
