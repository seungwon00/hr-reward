-- V27: student account management (V26 added the accounts and sign-in).

-- Legal guardian consent for a student account a guardian made (child_origin = GUARDIAN). Insert only:
-- who made it, with which consent text, when. Kept as evidence after the account is deleted, removed when the student is purged
CREATE TABLE child_account_guardians
(
    id               BIGINT      NOT NULL AUTO_INCREMENT,
    child_user_id    BIGINT      NOT NULL,
    guardian_user_id BIGINT      NOT NULL,
    student_id       BIGINT      NOT NULL,
    consent_version  VARCHAR(20) NOT NULL COMMENT 'Student account consent text (guardian) version',
    agreed_at        DATETIME(6) NOT NULL,
    created_at       DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_child_account_guardians_student (student_id),
    INDEX idx_child_account_guardians_child (child_user_id),
    CONSTRAINT fk_child_account_guardians_child FOREIGN KEY (child_user_id) REFERENCES users (id),
    CONSTRAINT fk_child_account_guardians_guardian FOREIGN KEY (guardian_user_id) REFERENCES users (id),
    CONSTRAINT fk_child_account_guardians_student FOREIGN KEY (student_id) REFERENCES students (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- Student account link code: a student aged 14+ makes their own account (child_origin = SELF) with it.
-- Same shape as student_link_codes, plus when the issuing manager confirmed the student is 14+
CREATE TABLE student_account_link_codes
(
    id               BIGINT      NOT NULL AUTO_INCREMENT,
    student_id       BIGINT      NOT NULL,
    code_hash        CHAR(64)    NOT NULL,
    expires_at       DATETIME(6) NOT NULL,
    used_at          DATETIME(6) NULL,
    used_by          BIGINT      NULL COMMENT 'Student account created with this code',
    revoked_at       DATETIME(6) NULL,
    created_by       BIGINT      NOT NULL COMMENT 'Manager who issued it and confirmed the student is 14+',
    age_confirmed_at DATETIME(6) NOT NULL COMMENT 'When the manager confirmed 14+',
    -- One open (neither used nor revoked) code per student. Issuing a new one revokes the old one
    open_student_id  BIGINT GENERATED ALWAYS AS (CASE
        WHEN used_at IS NULL AND revoked_at IS NULL THEN student_id END) STORED,
    created_at       DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_student_account_link_codes_hash UNIQUE (code_hash),
    CONSTRAINT uk_student_account_link_codes_open UNIQUE (open_student_id),
    INDEX idx_student_account_link_codes_student (student_id),
    CONSTRAINT fk_student_account_link_codes_student FOREIGN KEY (student_id) REFERENCES students (id),
    CONSTRAINT fk_student_account_link_codes_used_by FOREIGN KEY (used_by) REFERENCES users (id),
    CONSTRAINT fk_student_account_link_codes_created_by FOREIGN KEY (created_by) REFERENCES users (id),
    CONSTRAINT ck_student_account_link_codes_used CHECK ((used_at IS NULL) = (used_by IS NULL)),
    CONSTRAINT ck_student_account_link_codes_closed CHECK (used_at IS NULL OR revoked_at IS NULL)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- APP_SELF: consent of a student aged 14+ to their own student account (once, at sign-up, GRANT only).
-- Records both 14+ confirmations: the manager's (when issuing the code) and the student's own.
-- This is consent to the account, not the academy's consent form: academy consent logic ignores these rows
ALTER TABLE student_consents
    ADD COLUMN self_user_id          BIGINT      NULL COMMENT 'APP_SELF: the student account' AFTER guardian_user_id,
    ADD COLUMN age_confirmed_by      BIGINT      NULL COMMENT 'APP_SELF: manager who confirmed 14+ when issuing the code' AFTER self_user_id,
    ADD COLUMN self_age_confirmed_at DATETIME(6) NULL COMMENT 'APP_SELF: when the student confirmed 14+' AFTER age_confirmed_by,
    MODIFY COLUMN method VARCHAR(20) NOT NULL COMMENT 'PAPER / APP / APP_SELF',
    DROP CHECK ck_student_consents_method;

ALTER TABLE student_consents
    ADD CONSTRAINT ck_student_consents_method CHECK (method IN ('PAPER', 'APP', 'APP_SELF')),
    ADD CONSTRAINT fk_student_consents_self_user FOREIGN KEY (self_user_id) REFERENCES users (id),
    ADD CONSTRAINT fk_student_consents_age_confirmed_by FOREIGN KEY (age_confirmed_by) REFERENCES users (id),
    ADD CONSTRAINT ck_student_consents_app_self CHECK (method <> 'APP_SELF'
        OR (kind = 'GRANT' AND self_user_id IS NOT NULL AND age_confirmed_by IS NOT NULL
            AND self_age_confirmed_at IS NOT NULL AND guardian_user_id IS NULL AND recorded_by IS NULL)),
    ADD CONSTRAINT ck_student_consents_self_fields CHECK (method = 'APP_SELF'
        OR (self_user_id IS NULL AND age_confirmed_by IS NULL AND self_age_confirmed_at IS NULL));
