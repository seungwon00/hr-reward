-- V18: 학원 학생·동의·반·요일 시간표·수강·휴원일·학원 설정 (docs/design/academy.md 3.3절)
-- 학원(stores.type = 'ACADEMY')에서만 쓴다. 학원 여부는 앱(StoreService.requireAcademy)이 확인한다

-- 학원당 1행. 없으면 기본값으로 본다 (처음 바꿀 때 만든다)
CREATE TABLE academy_settings
(
    store_id                          BIGINT      NOT NULL,
    student_late_grace_minutes        INT         NOT NULL DEFAULT 5,
    student_early_leave_grace_minutes INT         NOT NULL DEFAULT 5,
    pin_length                        INT         NOT NULL DEFAULT 4 COMMENT 'Length of newly issued PINs (4 or 6)',
    kiosk_show_points                 BOOLEAN     NOT NULL DEFAULT TRUE,
    retention_days_after_leave        INT         NOT NULL DEFAULT 365 COMMENT 'Days kept after a student leaves',
    created_at                        DATETIME(6) NOT NULL,
    updated_at                        DATETIME(6) NOT NULL,
    PRIMARY KEY (store_id),
    CONSTRAINT fk_academy_settings_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT ck_academy_settings_late CHECK (student_late_grace_minutes BETWEEN 0 AND 30),
    CONSTRAINT ck_academy_settings_early CHECK (student_early_leave_grace_minutes BETWEEN 0 AND 30),
    CONSTRAINT ck_academy_settings_pin_length CHECK (pin_length IN (4, 6)),
    CONSTRAINT ck_academy_settings_retention CHECK (retention_days_after_leave BETWEEN 30 AND 1825)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- 학생. 최소 정보(이름·학년)만 둔다. 생년월일·연락처·사진은 받지 않는다
-- PIN은 HMAC-SHA256(서버 비밀키, store_id:PIN)만 저장하고, ACTIVE일 때만 값이 있다 (비활성이면 번호를 풀어 준다)
CREATE TABLE students
(
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    store_id        BIGINT      NOT NULL,
    name            VARCHAR(50) NOT NULL,
    grade           VARCHAR(10) NOT NULL COMMENT 'E1-E6, M1-M3, H1-H3, ETC',
    status          VARCHAR(20) NOT NULL COMMENT 'PENDING_CONSENT / ACTIVE / LEFT / CONSENT_WITHDRAWN',
    pin_hmac        VARCHAR(64) NULL,
    pin_key_version INT         NULL COMMENT 'Which PIN secret produced pin_hmac',
    pin_issued_at   DATETIME(6) NULL,
    point_balance   INT         NOT NULL DEFAULT 0 COMMENT 'Cache of the point ledger sum (later PR)',
    left_at         DATETIME(6) NULL,
    purge_after     DATE        NULL COMMENT 'Personal data is destroyed after this date',
    created_by      BIGINT      NOT NULL,
    created_at      DATETIME(6) NOT NULL,
    updated_at      DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    -- 같은 학원 학생끼리 PIN 중복 금지 (NULL은 여러 개 허용)
    CONSTRAINT uk_students_store_pin UNIQUE (store_id, pin_hmac),
    INDEX idx_students_store_status (store_id, status, name),
    CONSTRAINT fk_students_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT fk_students_created_by FOREIGN KEY (created_by) REFERENCES users (id),
    CONSTRAINT ck_students_status CHECK (status IN ('PENDING_CONSENT', 'ACTIVE', 'LEFT', 'CONSENT_WITHDRAWN')),
    CONSTRAINT ck_students_grade CHECK (grade IN ('E1', 'E2', 'E3', 'E4', 'E5', 'E6', 'M1', 'M2', 'M3',
                                                  'H1', 'H2', 'H3', 'ETC')),
    CONSTRAINT ck_students_pin CHECK ((status = 'ACTIVE') = (pin_hmac IS NOT NULL)
        AND (pin_hmac IS NULL) = (pin_key_version IS NULL)
        AND (pin_hmac IS NULL) = (pin_issued_at IS NULL)),
    -- 퇴원 후 동의를 철회하면 상태는 CONSENT_WITHDRAWN이 되고 퇴원 시각은 남는다
    CONSTRAINT ck_students_left CHECK (status <> 'LEFT' OR left_at IS NOT NULL),
    CONSTRAINT ck_students_purge CHECK ((status IN ('LEFT', 'CONSENT_WITHDRAWN')) = (purge_after IS NOT NULL))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- 보호자 동의·철회 기록 (삽입만). PAPER = 원장·실장이 서면 동의 수령을 기록, APP = 학부모 앱 동의(후속 PR)
CREATE TABLE student_consents
(
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    student_id       BIGINT       NOT NULL,
    kind             VARCHAR(20)  NOT NULL COMMENT 'GRANT / WITHDRAW',
    method           VARCHAR(20)  NOT NULL COMMENT 'PAPER / APP',
    consent_version  VARCHAR(20)  NOT NULL COMMENT 'Consent form text version',
    guardian_name    VARCHAR(50)  NULL COMMENT 'Legal guardian named on the paper form',
    guardian_user_id BIGINT       NULL,
    recorded_by      BIGINT       NULL COMMENT 'Manager who recorded a paper consent',
    evidence_note    VARCHAR(200) NULL COMMENT 'Where the paper form is kept',
    occurred_at      DATETIME(6)  NOT NULL,
    created_at       DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_student_consents_student (student_id, occurred_at),
    CONSTRAINT fk_student_consents_student FOREIGN KEY (student_id) REFERENCES students (id),
    CONSTRAINT fk_student_consents_guardian FOREIGN KEY (guardian_user_id) REFERENCES users (id),
    CONSTRAINT fk_student_consents_recorded_by FOREIGN KEY (recorded_by) REFERENCES users (id),
    CONSTRAINT ck_student_consents_kind CHECK (kind IN ('GRANT', 'WITHDRAW')),
    CONSTRAINT ck_student_consents_method CHECK (method IN ('PAPER', 'APP')),
    CONSTRAINT ck_student_consents_paper CHECK (method <> 'PAPER'
        OR (guardian_name IS NOT NULL AND recorded_by IS NOT NULL AND guardian_user_id IS NULL)),
    CONSTRAINT ck_student_consents_app CHECK (method <> 'APP'
        OR (guardian_user_id IS NOT NULL AND recorded_by IS NULL))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- 반. 삭제하지 않고 끈다. 켜진 반끼리 이름이 겹치지 않는다
CREATE TABLE classes
(
    id                BIGINT      NOT NULL AUTO_INCREMENT,
    store_id          BIGINT      NOT NULL,
    name              VARCHAR(50) NOT NULL,
    teacher_member_id BIGINT      NULL COMMENT 'Teacher in charge (store member)',
    active            BOOLEAN     NOT NULL,
    active_name       VARCHAR(50) GENERATED ALWAYS AS (CASE WHEN active THEN name END) STORED,
    created_at        DATETIME(6) NOT NULL,
    updated_at        DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_classes_store_active_name UNIQUE (store_id, active_name),
    INDEX idx_classes_teacher (teacher_member_id),
    CONSTRAINT fk_classes_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT fk_classes_teacher FOREIGN KEY (teacher_member_id) REFERENCES store_members (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- 요일별 수업 시간. 바꿀 때는 기존 행을 끝내고(valid_to) 새 행을 더해 지난 판정이 바뀌지 않게 한다
CREATE TABLE class_schedules
(
    id          BIGINT      NOT NULL AUTO_INCREMENT,
    class_id    BIGINT      NOT NULL,
    day_of_week INT         NOT NULL COMMENT '1 = Monday ... 7 = Sunday',
    start_time  TIME        NOT NULL,
    end_time    TIME        NOT NULL,
    valid_from  DATE        NOT NULL,
    valid_to    DATE        NULL COMMENT 'Last valid date (inclusive). NULL = open-ended',
    created_at  DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_class_schedules_class (class_id, day_of_week, valid_from),
    CONSTRAINT fk_class_schedules_class FOREIGN KEY (class_id) REFERENCES classes (id),
    CONSTRAINT ck_class_schedules_day CHECK (day_of_week BETWEEN 1 AND 7),
    CONSTRAINT ck_class_schedules_time CHECK (end_time > start_time),
    CONSTRAINT ck_class_schedules_valid CHECK (valid_to IS NULL OR valid_to >= valid_from)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- 수강. 같은 학생·같은 반의 진행 중 수강은 1개
CREATE TABLE class_enrollments
(
    id                BIGINT      NOT NULL AUTO_INCREMENT,
    class_id          BIGINT      NOT NULL,
    student_id        BIGINT      NOT NULL,
    start_date        DATE        NOT NULL,
    end_date          DATE        NULL COMMENT 'Last day (inclusive). NULL = ongoing',
    active_student_id BIGINT GENERATED ALWAYS AS (CASE WHEN end_date IS NULL THEN student_id END) STORED,
    created_at        DATETIME(6) NOT NULL,
    updated_at        DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_class_enrollments_active UNIQUE (class_id, active_student_id),
    INDEX idx_class_enrollments_student (student_id, end_date),
    CONSTRAINT fk_class_enrollments_class FOREIGN KEY (class_id) REFERENCES classes (id),
    CONSTRAINT fk_class_enrollments_student FOREIGN KEY (student_id) REFERENCES students (id),
    CONSTRAINT ck_class_enrollments_range CHECK (end_date IS NULL OR end_date >= start_date)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- 휴원(class_id NULL = 학원 전체)·휴강. 이 날은 수업 회차가 없어 결석이 아니다
CREATE TABLE academy_holidays
(
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    store_id     BIGINT      NOT NULL,
    holiday_date DATE        NOT NULL,
    class_id     BIGINT      NULL COMMENT 'NULL = whole academy closed',
    reason       VARCHAR(50) NULL,
    class_key    BIGINT GENERATED ALWAYS AS (COALESCE(class_id, 0)) STORED,
    created_at   DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_academy_holidays_day UNIQUE (store_id, holiday_date, class_key),
    CONSTRAINT fk_academy_holidays_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT fk_academy_holidays_class FOREIGN KEY (class_id) REFERENCES classes (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
