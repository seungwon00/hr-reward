-- V19: 학원 태블릿(단말)·학생 등원/하원 기록·회차 처리 (docs/design/academy.md 3.4절)

-- 출석 태블릿. 페어링 코드와 단말 자격(쿠키 토큰)은 SHA-256 해시만 저장한다
-- PAIRING → ACTIVE → LOCKED(PIN 실패 누적, 원장이 해제) / REVOKED(사용 중지, 끝)
CREATE TABLE kiosk_devices
(
    id                 BIGINT      NOT NULL AUTO_INCREMENT,
    store_id           BIGINT      NOT NULL,
    name               VARCHAR(30) NOT NULL,
    status             VARCHAR(20) NOT NULL COMMENT 'PAIRING / ACTIVE / LOCKED / REVOKED',
    pairing_code_hash  CHAR(64)    NULL COMMENT 'SHA-256 of the one-time pairing code',
    pairing_expires_at DATETIME(6) NULL,
    token_hash         CHAR(64)    NULL COMMENT 'SHA-256 of the device credential (cookie)',
    paired_at          DATETIME(6) NULL,
    last_seen_at       DATETIME(6) NULL COMMENT 'Updated at most once a minute',
    locked_at          DATETIME(6) NULL,
    revoked_at         DATETIME(6) NULL,
    revoked_by         BIGINT      NULL,
    created_by         BIGINT      NOT NULL,
    created_at         DATETIME(6) NOT NULL,
    updated_at         DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_kiosk_devices_pairing_code UNIQUE (pairing_code_hash),
    CONSTRAINT uk_kiosk_devices_token UNIQUE (token_hash),
    INDEX idx_kiosk_devices_store (store_id, status),
    CONSTRAINT fk_kiosk_devices_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT fk_kiosk_devices_revoked_by FOREIGN KEY (revoked_by) REFERENCES users (id),
    CONSTRAINT fk_kiosk_devices_created_by FOREIGN KEY (created_by) REFERENCES users (id),
    CONSTRAINT ck_kiosk_devices_status CHECK (status IN ('PAIRING', 'ACTIVE', 'LOCKED', 'REVOKED')),
    -- 페어링 코드는 PAIRING일 때만 있다 (1회용: 연결되면 지운다)
    CONSTRAINT ck_kiosk_devices_pairing CHECK ((status = 'PAIRING') = (pairing_code_hash IS NOT NULL)
        AND (pairing_code_hash IS NULL) = (pairing_expires_at IS NULL)),
    -- 자격은 연결된 단말(ACTIVE·LOCKED)에만 있다
    CONSTRAINT ck_kiosk_devices_token CHECK ((status IN ('ACTIVE', 'LOCKED')) = (token_hash IS NOT NULL)),
    CONSTRAINT ck_kiosk_devices_locked CHECK ((status = 'LOCKED') = (locked_at IS NOT NULL)),
    CONSTRAINT ck_kiosk_devices_revoked CHECK ((status = 'REVOKED') = (revoked_at IS NOT NULL))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- 학생 등원·하원 기록. check_in_at·check_out_at은 원본(바꾸지 않음), 판정은 effective_* (원장 수정 반영)
CREATE TABLE student_visits
(
    id                     BIGINT      NOT NULL AUTO_INCREMENT,
    store_id               BIGINT      NOT NULL,
    student_id             BIGINT      NOT NULL,
    check_in_at            DATETIME(6) NOT NULL,
    check_out_at           DATETIME(6) NULL,
    missed_check_out_at    DATETIME(6) NULL COMMENT 'Closed without check-out (end of the check-in day)',
    effective_check_in_at  DATETIME(6) NOT NULL,
    effective_check_out_at DATETIME(6) NULL,
    source                 VARCHAR(20) NOT NULL COMMENT 'KIOSK / MANUAL',
    presence_method        VARCHAR(20) NOT NULL COMMENT 'KIOSK_PIN / MANUAL',
    device_id              BIGINT      NULL,
    created_by             BIGINT      NULL COMMENT 'Manager who added a manual visit',
    corrected_by           BIGINT      NULL COMMENT 'Manager who last changed the effective times',
    voided_at              DATETIME(6) NULL,
    voided_by              BIGINT      NULL,
    -- 학생당 열린(등원만 한) 방문은 1개
    open_student_id        BIGINT GENERATED ALWAYS AS (CASE
        WHEN check_out_at IS NULL AND missed_check_out_at IS NULL AND voided_at IS NULL THEN student_id END) STORED,
    created_at             DATETIME(6) NOT NULL,
    updated_at             DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_student_visits_open UNIQUE (open_student_id),
    INDEX idx_student_visits_student (student_id, effective_check_in_at),
    INDEX idx_student_visits_store (store_id, effective_check_in_at),
    CONSTRAINT fk_student_visits_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT fk_student_visits_student FOREIGN KEY (student_id) REFERENCES students (id),
    CONSTRAINT fk_student_visits_device FOREIGN KEY (device_id) REFERENCES kiosk_devices (id),
    CONSTRAINT fk_student_visits_created_by FOREIGN KEY (created_by) REFERENCES users (id),
    CONSTRAINT fk_student_visits_corrected_by FOREIGN KEY (corrected_by) REFERENCES users (id),
    CONSTRAINT fk_student_visits_voided_by FOREIGN KEY (voided_by) REFERENCES users (id),
    CONSTRAINT ck_student_visits_source CHECK (source IN ('KIOSK', 'MANUAL')),
    CONSTRAINT ck_student_visits_presence CHECK (presence_method IN ('KIOSK_PIN', 'MANUAL')),
    CONSTRAINT ck_student_visits_kiosk CHECK (source <> 'KIOSK' OR device_id IS NOT NULL),
    CONSTRAINT ck_student_visits_manual CHECK (source <> 'MANUAL' OR created_by IS NOT NULL),
    CONSTRAINT ck_student_visits_out CHECK (check_out_at IS NULL OR check_out_at >= check_in_at),
    CONSTRAINT ck_student_visits_missed CHECK (missed_check_out_at IS NULL
        OR (check_out_at IS NULL AND missed_check_out_at >= check_in_at)),
    CONSTRAINT ck_student_visits_effective CHECK (effective_check_out_at IS NULL
        OR effective_check_out_at >= effective_check_in_at),
    CONSTRAINT ck_student_visits_void CHECK ((voided_at IS NULL) = (voided_by IS NULL))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- 원장 처리: 사유 결석(EXCUSED)·출석 인정(PRESENT_OVERRIDE). 학생·수업(요일 시간표 행)·날짜당 1개
CREATE TABLE student_session_marks
(
    id                BIGINT       NOT NULL AUTO_INCREMENT,
    student_id        BIGINT       NOT NULL,
    class_schedule_id BIGINT       NOT NULL,
    session_date      DATE         NOT NULL,
    type              VARCHAR(20)  NOT NULL COMMENT 'EXCUSED / PRESENT_OVERRIDE',
    memo              VARCHAR(100) NULL,
    marked_by         BIGINT       NOT NULL,
    created_at        DATETIME(6)  NOT NULL,
    updated_at        DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_student_session_marks UNIQUE (student_id, class_schedule_id, session_date),
    CONSTRAINT fk_student_session_marks_student FOREIGN KEY (student_id) REFERENCES students (id),
    -- 시간표를 바꾸면 아직 시작하지 않은(오늘 포함) 행은 지워진다 → 그 회차의 처리도 함께 지운다
    CONSTRAINT fk_student_session_marks_schedule FOREIGN KEY (class_schedule_id) REFERENCES class_schedules (id)
        ON DELETE CASCADE,
    CONSTRAINT fk_student_session_marks_marked_by FOREIGN KEY (marked_by) REFERENCES users (id),
    CONSTRAINT ck_student_session_marks_type CHECK (type IN ('EXCUSED', 'PRESENT_OVERRIDE'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
