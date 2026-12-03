-- V6: 매장 쿠폰 (매장 혜택: 음료, 식사 등). 현금성 보상은 급여로 지급하므로 쿠폰으로 다루지 않는다.

-- 쿠폰 종류. 지급된 쿠폰이 참조하므로 삭제하지 않고 사용 중지(active = false)만 한다
CREATE TABLE coupon_templates
(
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    store_id    BIGINT       NOT NULL,
    name        VARCHAR(30)  NOT NULL,
    description VARCHAR(200) NULL,
    valid_days  INT          NOT NULL COMMENT 'Valid for N days including the issue date',
    active      BOOLEAN      NOT NULL COMMENT 'false = deactivated, cannot be issued',
    created_by  BIGINT       NOT NULL,
    created_at  DATETIME(6)  NOT NULL,
    updated_at  DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_coupon_templates_store_active (store_id, active),
    CONSTRAINT fk_coupon_templates_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT fk_coupon_templates_created_by FOREIGN KEY (created_by) REFERENCES users (id),
    CONSTRAINT ck_coupon_templates_valid_days CHECK (valid_days BETWEEN 1 AND 365)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- 지급된 쿠폰 1장.
-- name·description은 발급 시점 스냅샷이라 템플릿을 고치거나 중지해도 바뀌지 않는다.
-- 만료는 저장하지 않는다: status가 ISSUED이고 expires_at이 지났으면 조회 시 만료로 판정한다.
-- 보상 규칙(다음 단계)은 source = RULE로 지급하고, 그때 closing_id·reward_rule_id 컬럼을 추가한다.
CREATE TABLE coupons
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    store_id        BIGINT       NOT NULL,
    template_id     BIGINT       NOT NULL,
    store_member_id BIGINT       NOT NULL COMMENT 'Recipient',
    code            CHAR(10)     NOT NULL COMMENT 'Shown to the recipient, used for redemption',
    name            VARCHAR(30)  NOT NULL COMMENT 'Template name at issue time',
    description     VARCHAR(200) NULL COMMENT 'Template description at issue time',
    source          VARCHAR(20)  NOT NULL COMMENT 'MANUAL, RULE',
    reason          VARCHAR(100) NULL COMMENT 'Why it was issued. Required for MANUAL',
    status          VARCHAR(20)  NOT NULL COMMENT 'ISSUED, USED, CANCELLED (expiry is derived from expires_at)',
    issued_by       BIGINT       NOT NULL,
    issued_at       DATETIME(6)  NOT NULL COMMENT 'Asia/Seoul local time',
    expires_at      DATETIME(6)  NOT NULL COMMENT 'Expired from this moment: 00:00 (Seoul) the day after the last valid day',
    used_by         BIGINT       NULL,
    used_at         DATETIME(6)  NULL,
    cancelled_by    BIGINT       NULL COMMENT 'NULL when cancelled by the system (member left)',
    cancelled_at    DATETIME(6)  NULL,
    cancel_reason   VARCHAR(100) NULL,
    created_at      DATETIME(6)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_coupons_code UNIQUE (code),
    INDEX idx_coupons_member_status (store_member_id, status, expires_at),
    INDEX idx_coupons_store_status (store_id, status, issued_at),
    CONSTRAINT fk_coupons_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT fk_coupons_template FOREIGN KEY (template_id) REFERENCES coupon_templates (id),
    CONSTRAINT fk_coupons_member FOREIGN KEY (store_member_id) REFERENCES store_members (id),
    CONSTRAINT fk_coupons_issued_by FOREIGN KEY (issued_by) REFERENCES users (id),
    CONSTRAINT fk_coupons_used_by FOREIGN KEY (used_by) REFERENCES users (id),
    CONSTRAINT fk_coupons_cancelled_by FOREIGN KEY (cancelled_by) REFERENCES users (id),
    CONSTRAINT ck_coupons_status CHECK (status IN ('ISSUED', 'USED', 'CANCELLED')),
    CONSTRAINT ck_coupons_source CHECK (source IN ('MANUAL', 'RULE')),
    CONSTRAINT ck_coupons_manual_reason CHECK (source <> 'MANUAL' OR reason IS NOT NULL),
    CONSTRAINT ck_coupons_expiry CHECK (expires_at > issued_at),
    -- 사용 정보는 USED일 때만, 취소 정보는 CANCELLED일 때만 있다
    CONSTRAINT ck_coupons_used CHECK ((status = 'USED') = (used_at IS NOT NULL)
        AND (used_at IS NULL) = (used_by IS NULL)),
    CONSTRAINT ck_coupons_cancelled CHECK ((status = 'CANCELLED') = (cancelled_at IS NOT NULL)
        AND (cancelled_at IS NULL) = (cancel_reason IS NULL)
        AND (cancelled_by IS NULL OR cancelled_at IS NOT NULL))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
