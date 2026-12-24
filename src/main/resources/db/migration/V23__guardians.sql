-- 보호자(학부모) 연결 (설계 academy.md 3.6). 학부모는 store_members가 아니다: 자녀와의 연결로만 조회한다

-- 보호자 연결. 학생당 활성 연결 최대 4개는 서비스가 학생 행 락 안에서 확인한다 (G004)
CREATE TABLE guardian_links
(
    id            BIGINT      NOT NULL AUTO_INCREMENT,
    student_id    BIGINT      NOT NULL,
    user_id       BIGINT      NOT NULL,
    status        VARCHAR(20) NOT NULL COMMENT 'ACTIVE / REVOKED',
    linked_at     DATETIME(6) NOT NULL,
    revoked_at    DATETIME(6) NULL,
    revoke_source VARCHAR(20) NULL COMMENT 'GUARDIAN (guardian unlinked) / ACADEMY (manager removed)',
    revoked_by    BIGINT      NULL COMMENT 'Manager who removed the link',
    last_seen_at  DATETIME(6) NULL COMMENT 'In-app feed: newer events are unread',
    -- 같은 학생·같은 보호자의 활성 연결은 1개 (해제한 뒤 다시 연결할 수 있다)
    active_key    VARCHAR(41) GENERATED ALWAYS AS (CASE
        WHEN status = 'ACTIVE' THEN CONCAT(student_id, ':', user_id) END) STORED,
    created_at    DATETIME(6) NOT NULL,
    updated_at    DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_guardian_links_active UNIQUE (active_key),
    INDEX idx_guardian_links_user (user_id, status),
    INDEX idx_guardian_links_student (student_id, status),
    CONSTRAINT fk_guardian_links_student FOREIGN KEY (student_id) REFERENCES students (id),
    CONSTRAINT fk_guardian_links_user FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT fk_guardian_links_revoked_by FOREIGN KEY (revoked_by) REFERENCES users (id),
    CONSTRAINT ck_guardian_links_status CHECK (status IN ('ACTIVE', 'REVOKED')),
    CONSTRAINT ck_guardian_links_revoke_source CHECK (revoke_source IN ('GUARDIAN', 'ACADEMY')),
    CONSTRAINT ck_guardian_links_revoked CHECK ((status = 'REVOKED') = (revoked_at IS NOT NULL)
        AND (status = 'REVOKED') = (revoke_source IS NOT NULL)),
    -- 원장·실장이 해제했으면 누가 했는지 남는다
    CONSTRAINT ck_guardian_links_revoked_by CHECK ((revoke_source = 'ACADEMY') = (revoked_by IS NOT NULL))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- 보호자 연결 코드. 원문은 발급 응답에만 있고 SHA-256만 저장한다. 7일, 1회용
CREATE TABLE student_link_codes
(
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    student_id      BIGINT      NOT NULL,
    code_hash       CHAR(64)    NOT NULL,
    expires_at      DATETIME(6) NOT NULL,
    used_at         DATETIME(6) NULL,
    used_by         BIGINT      NULL,
    revoked_at      DATETIME(6) NULL,
    created_by      BIGINT      NOT NULL,
    -- 학생당 미사용(쓰지도 폐기하지도 않은) 코드는 1개. 새로 발급하면 이전 코드를 폐기한다 (만료된 코드 포함)
    open_student_id BIGINT GENERATED ALWAYS AS (CASE
        WHEN used_at IS NULL AND revoked_at IS NULL THEN student_id END) STORED,
    created_at      DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_student_link_codes_hash UNIQUE (code_hash),
    CONSTRAINT uk_student_link_codes_open UNIQUE (open_student_id),
    INDEX idx_student_link_codes_student (student_id),
    CONSTRAINT fk_student_link_codes_student FOREIGN KEY (student_id) REFERENCES students (id),
    CONSTRAINT fk_student_link_codes_used_by FOREIGN KEY (used_by) REFERENCES users (id),
    CONSTRAINT fk_student_link_codes_created_by FOREIGN KEY (created_by) REFERENCES users (id),
    CONSTRAINT ck_student_link_codes_used CHECK ((used_at IS NULL) = (used_by IS NULL)),
    CONSTRAINT ck_student_link_codes_closed CHECK (used_at IS NULL OR revoked_at IS NULL)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
