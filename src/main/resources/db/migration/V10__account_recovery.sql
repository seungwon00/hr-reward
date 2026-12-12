-- V10: email verification, terms and terms agreements

ALTER TABLE users
    ADD COLUMN email_verified_at DATETIME(6) NULL COMMENT 'NULL = not verified' AFTER status;

-- Existing accounts (local test data only) are treated as verified
UPDATE users
SET email_verified_at = created_at;

-- Terms versions. Current terms = latest effective_at <= now per type.
-- A revision is a new row added by a new migration
CREATE TABLE terms
(
    id           BIGINT       NOT NULL AUTO_INCREMENT,
    type         VARCHAR(30)  NOT NULL COMMENT 'SERVICE, PRIVACY',
    version      VARCHAR(20)  NOT NULL COMMENT 'Effective date, e.g. 2026-12-01',
    title        VARCHAR(100) NOT NULL,
    required     BOOLEAN      NOT NULL,
    effective_at DATETIME(6)  NOT NULL,
    created_at   DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_terms_type_version UNIQUE (type, version),
    CONSTRAINT ck_terms_type CHECK (type IN ('SERVICE', 'PRIVACY'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- One row per (user, terms version). Rows accumulate per version, so the history is kept
CREATE TABLE user_terms_agreements
(
    id        BIGINT      NOT NULL AUTO_INCREMENT,
    user_id   BIGINT      NOT NULL,
    terms_id  BIGINT      NOT NULL,
    agreed_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_user_terms_agreements_user_terms UNIQUE (user_id, terms_id),
    INDEX idx_user_terms_agreements_terms (terms_id),
    CONSTRAINT fk_user_terms_agreements_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_user_terms_agreements_terms FOREIGN KEY (terms_id) REFERENCES terms (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO terms (type, version, title, required, effective_at, created_at)
VALUES ('SERVICE', '2026-12-01', '서비스 이용약관', TRUE, '2026-12-01 00:00:00', NOW(6)),
       ('PRIVACY', '2026-12-01', '개인정보 수집·이용 동의', TRUE, '2026-12-01 00:00:00', NOW(6));
