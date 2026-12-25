-- 익명 철회 기록 (설계 academy.md 8.4, 결정 19·23). 철회한 학생을 파기할 때 같은 트랜잭션에서 남긴다:
-- "이 학원에서 이 방식·문안의 동의 철회를 처리했고 언제 파기했다"는 증거만. 학생·보호자를 알아볼 수 있는 값은 없다
CREATE TABLE consent_withdrawal_records
(
    id           BIGINT      NOT NULL AUTO_INCREMENT,
    store_id     BIGINT      NOT NULL,
    method       VARCHAR(20) NOT NULL COMMENT 'PAPER / APP',
    form_version VARCHAR(20) NOT NULL COMMENT 'Consent form version of the withdrawal record',
    withdrawn_at DATETIME(6) NOT NULL,
    purged_at    DATETIME(6) NOT NULL,
    created_at   DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_consent_withdrawal_records_store (store_id, withdrawn_at),
    CONSTRAINT fk_consent_withdrawal_records_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT ck_consent_withdrawal_records_method CHECK (method IN ('PAPER', 'APP'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
