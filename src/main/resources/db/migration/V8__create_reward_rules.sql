-- V8: 보상 규칙과 보상 후보. 마감 스냅샷으로 대상자를 계산하고, 사장님이 승인하면 쿠폰(source = RULE)을 지급한다.

-- 보상 규칙. 후보가 참조하므로 삭제하지 않고 끄기만 한다
CREATE TABLE reward_rules
(
    id                 BIGINT      NOT NULL AUTO_INCREMENT,
    store_id           BIGINT      NOT NULL,
    type               VARCHAR(30) NOT NULL COMMENT 'PERFECT_ATTENDANCE, WORK_HOURS',
    name               VARCHAR(30) NOT NULL COMMENT 'Shown to employees and used as the coupon reason',
    min_schedule_count INT         NULL COMMENT 'PERFECT_ATTENDANCE: at least N schedules in the month',
    min_work_minutes   INT         NULL COMMENT 'WORK_HOURS: at least N minutes of work in the month',
    coupon_template_id BIGINT      NOT NULL,
    quantity           INT         NOT NULL COMMENT 'Coupons per person',
    active             BOOLEAN     NOT NULL,
    created_by         BIGINT      NOT NULL,
    created_at         DATETIME(6) NOT NULL,
    updated_at         DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_reward_rules_store_active (store_id, active),
    CONSTRAINT fk_reward_rules_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT fk_reward_rules_template FOREIGN KEY (coupon_template_id) REFERENCES coupon_templates (id),
    CONSTRAINT fk_reward_rules_created_by FOREIGN KEY (created_by) REFERENCES users (id),
    CONSTRAINT ck_reward_rules_type CHECK (type IN ('PERFECT_ATTENDANCE', 'WORK_HOURS')),
    -- CHECK는 NULL이면 통과하므로 IS NOT NULL을 명시한다.
    -- 일정 수 상한은 100: 분할 근무가 있으면 한 달 31회를 넘을 수 있다
    CONSTRAINT ck_reward_rules_params CHECK (
        (type = 'PERFECT_ATTENDANCE' AND min_schedule_count IS NOT NULL AND min_schedule_count BETWEEN 1 AND 100
            AND min_work_minutes IS NULL)
            OR (type = 'WORK_HOURS' AND min_work_minutes IS NOT NULL AND min_work_minutes > 0
            AND min_schedule_count IS NULL)),
    CONSTRAINT ck_reward_rules_quantity CHECK (quantity BETWEEN 1 AND 10)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- 보상 후보: 마감 × 규칙 × 직원 1건. 판정 근거는 summary_id(불변 스냅샷).
-- 계산 시점의 규칙 조건과 쿠폰(이름·설명·유효 일수·장수)을 복사해 두어, 규칙·쿠폰 종류를 고쳐도 결과는 그대로다.
-- 마감이 취소되면 지우지 않고 VOIDED로 남긴다
CREATE TABLE reward_candidates
(
    id                 BIGINT       NOT NULL AUTO_INCREMENT,
    store_id           BIGINT       NOT NULL,
    closing_id         BIGINT       NOT NULL,
    reward_rule_id     BIGINT       NOT NULL,
    store_member_id    BIGINT       NOT NULL,
    summary_id         BIGINT       NOT NULL,
    status             VARCHAR(20)  NOT NULL COMMENT 'PENDING, APPROVED, EXCLUDED, VOIDED',
    rule_type          VARCHAR(30)  NOT NULL,
    rule_name          VARCHAR(30)  NOT NULL,
    min_schedule_count INT          NULL,
    min_work_minutes   INT          NULL,
    coupon_template_id BIGINT       NOT NULL,
    coupon_name        VARCHAR(30)  NOT NULL,
    coupon_description VARCHAR(200) NULL,
    coupon_valid_days  INT          NOT NULL,
    quantity           INT          NOT NULL,
    decided_by         BIGINT       NULL COMMENT 'Who approved or excluded. NULL for system decisions',
    decided_at         DATETIME(6)  NULL,
    exclude_reason     VARCHAR(100) NULL COMMENT 'System exclusion reason, e.g. left the store',
    created_at         DATETIME(6)  NOT NULL,
    updated_at         DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_reward_candidates_closing_rule_member UNIQUE (closing_id, reward_rule_id, store_member_id),
    INDEX idx_reward_candidates_closing_status (closing_id, status),
    CONSTRAINT fk_reward_candidates_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT fk_reward_candidates_closing FOREIGN KEY (closing_id) REFERENCES attendance_closings (id),
    CONSTRAINT fk_reward_candidates_rule FOREIGN KEY (reward_rule_id) REFERENCES reward_rules (id),
    CONSTRAINT fk_reward_candidates_member FOREIGN KEY (store_member_id) REFERENCES store_members (id),
    CONSTRAINT fk_reward_candidates_summary FOREIGN KEY (summary_id) REFERENCES attendance_closing_summaries (id),
    CONSTRAINT fk_reward_candidates_template FOREIGN KEY (coupon_template_id) REFERENCES coupon_templates (id),
    CONSTRAINT fk_reward_candidates_decided_by FOREIGN KEY (decided_by) REFERENCES users (id),
    CONSTRAINT ck_reward_candidates_status CHECK (status IN ('PENDING', 'APPROVED', 'EXCLUDED', 'VOIDED')),
    CONSTRAINT ck_reward_candidates_quantity CHECK (quantity BETWEEN 1 AND 10),
    CONSTRAINT ck_reward_candidates_valid_days CHECK (coupon_valid_days BETWEEN 1 AND 365),
    -- 승인은 반드시 사람(사장님)이 한다
    CONSTRAINT ck_reward_candidates_approved CHECK (status <> 'APPROVED' OR (decided_by IS NOT NULL AND decided_at IS NOT NULL))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- 규칙 지급 쿠폰의 출처. 수동 지급(MANUAL)이면 셋 다 NULL, 규칙 지급(RULE)이면 셋 다 있다.
-- 한 후보에 쿠폰이 여러 장(quantity) 연결될 수 있다
ALTER TABLE coupons
    ADD COLUMN closing_id          BIGINT NULL COMMENT 'RULE: the attendance closing judged',
    ADD COLUMN reward_rule_id      BIGINT NULL COMMENT 'RULE: the reward rule',
    ADD COLUMN reward_candidate_id BIGINT NULL COMMENT 'RULE: the approved candidate',
    ADD INDEX idx_coupons_closing (closing_id),
    ADD CONSTRAINT fk_coupons_closing FOREIGN KEY (closing_id) REFERENCES attendance_closings (id),
    ADD CONSTRAINT fk_coupons_reward_rule FOREIGN KEY (reward_rule_id) REFERENCES reward_rules (id),
    ADD CONSTRAINT fk_coupons_reward_candidate FOREIGN KEY (reward_candidate_id) REFERENCES reward_candidates (id),
    ADD CONSTRAINT ck_coupons_rule_source CHECK ((source = 'RULE') = (reward_candidate_id IS NOT NULL)
        AND (closing_id IS NULL) = (reward_candidate_id IS NULL)
        AND (reward_rule_id IS NULL) = (reward_candidate_id IS NULL));
