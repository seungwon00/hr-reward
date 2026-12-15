-- V20: 학생 포인트(보상 규칙·원장·교환 상품), 쿠폰 받는 사람 일반화, 학생 월 마감 (docs/design/academy.md 3.5절)

-- 출석 보상 규칙. 지표(metric)를 threshold번 채울 때마다 points 적립. 삭제하지 않고 끈다.
-- 지표·횟수·기간은 만든 뒤 바꾸지 않는다 (바꾸면 지난 적립과 맞지 않음 → 새 규칙으로)
CREATE TABLE student_reward_rules
(
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    store_id   BIGINT      NOT NULL,
    name       VARCHAR(50) NOT NULL COMMENT 'Shown on the tablet: "<name>까지 3번 남았어요"',
    metric     VARCHAR(30) NOT NULL COMMENT 'ATTENDANCE_DAYS / PERFECT_MONTH (later: HOMEWORK_DONE ...)',
    threshold  INT         NOT NULL COMMENT 'Award every N counts',
    period     VARCHAR(10) NOT NULL COMMENT 'MONTH (resets monthly) / ALL (cumulative)',
    points     INT         NOT NULL,
    active     BOOLEAN     NOT NULL,
    created_by BIGINT      NOT NULL,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_student_reward_rules_store (store_id, active),
    CONSTRAINT fk_student_reward_rules_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT fk_student_reward_rules_created_by FOREIGN KEY (created_by) REFERENCES users (id),
    CONSTRAINT ck_student_reward_rules_metric CHECK (metric IN ('ATTENDANCE_DAYS', 'PERFECT_MONTH')),
    CONSTRAINT ck_student_reward_rules_period CHECK (period IN ('MONTH', 'ALL')),
    CONSTRAINT ck_student_reward_rules_threshold CHECK (threshold BETWEEN 1 AND 1000),
    CONSTRAINT ck_student_reward_rules_points CHECK (points BETWEEN 1 AND 10000),
    -- 개근은 달마다 1번
    CONSTRAINT ck_student_reward_rules_perfect CHECK (metric <> 'PERFECT_MONTH' OR (threshold = 1 AND period = 'MONTH'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- 포인트 원장 (삽입만). 잔액은 합계이고 students.point_balance는 학생 행 락으로 함께 갱신하는 캐시
CREATE TABLE student_point_ledger
(
    id                 BIGINT       NOT NULL AUTO_INCREMENT,
    store_id           BIGINT       NOT NULL,
    student_id         BIGINT       NOT NULL,
    amount             INT          NOT NULL COMMENT '+ earn / - spend or reversal',
    type               VARCHAR(20)  NOT NULL COMMENT 'EARN_RULE / EARN_MANUAL / ADJUST / SPEND_EXCHANGE / REVERSAL',
    rule_id            BIGINT       NULL,
    period_key         VARCHAR(10)  NULL COMMENT 'EARN_RULE: 2027-03 (MONTH) or ALL',
    award_seq          INT          NULL COMMENT 'EARN_RULE: n-th award of the rule in the period',
    -- 규칙 적립 멱등 키 {ruleId}:{periodKey}:{seq}. 취소된 뒤 다시 채우면 #2, #3을 붙인다
    award_key          VARCHAR(60)  NULL,
    ref_type           VARCHAR(20)  NULL COMMENT 'VISIT / STUDENT_CLOSING / EXCHANGE_ITEM / LEDGER',
    ref_id             BIGINT       NULL,
    memo               VARCHAR(100) NULL,
    created_by         BIGINT       NULL COMMENT 'NULL for system awards',
    -- 취소 행이 가리키는 원장 행. 같은 행을 두 번 취소하지 못하게 유니크
    reversed_ledger_id BIGINT GENERATED ALWAYS AS (CASE WHEN type = 'REVERSAL' THEN ref_id END) STORED,
    created_at         DATETIME(6)  NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_student_point_ledger_award UNIQUE (student_id, award_key),
    CONSTRAINT uk_student_point_ledger_reversal UNIQUE (reversed_ledger_id),
    INDEX idx_student_point_ledger_student (student_id, created_at),
    INDEX idx_student_point_ledger_rule (student_id, rule_id, period_key),
    CONSTRAINT fk_student_point_ledger_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT fk_student_point_ledger_student FOREIGN KEY (student_id) REFERENCES students (id),
    CONSTRAINT fk_student_point_ledger_rule FOREIGN KEY (rule_id) REFERENCES student_reward_rules (id),
    CONSTRAINT fk_student_point_ledger_created_by FOREIGN KEY (created_by) REFERENCES users (id),
    CONSTRAINT ck_student_point_ledger_type CHECK (type IN ('EARN_RULE', 'EARN_MANUAL', 'ADJUST', 'SPEND_EXCHANGE',
                                                            'REVERSAL')),
    CONSTRAINT ck_student_point_ledger_amount CHECK (amount <> 0),
    CONSTRAINT ck_student_point_ledger_rule_award CHECK ((type = 'EARN_RULE') = (award_key IS NOT NULL)
        AND (award_key IS NULL) = (rule_id IS NULL)
        AND (award_key IS NULL) = (period_key IS NULL)
        AND (award_key IS NULL) = (award_seq IS NULL)),
    CONSTRAINT ck_student_point_ledger_earn CHECK (type NOT IN ('EARN_RULE', 'EARN_MANUAL') OR amount > 0),
    CONSTRAINT ck_student_point_ledger_spend CHECK (type NOT IN ('ADJUST', 'SPEND_EXCHANGE') OR amount < 0),
    -- 수동 지급·차감은 사유가 있어야 한다
    CONSTRAINT ck_student_point_ledger_manual CHECK (type NOT IN ('EARN_MANUAL', 'ADJUST')
        OR (memo IS NOT NULL AND created_by IS NOT NULL)),
    CONSTRAINT ck_student_point_ledger_reversal CHECK (type <> 'REVERSAL' OR (ref_type = 'LEDGER' AND ref_id IS NOT NULL)),
    CONSTRAINT ck_student_point_ledger_ref CHECK ((ref_type IS NULL) = (ref_id IS NULL))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- 포인트로 바꿀 수 있는 상품 = 기존 쿠폰 종류 + 필요 포인트
CREATE TABLE point_exchange_items
(
    id                 BIGINT      NOT NULL AUTO_INCREMENT,
    store_id           BIGINT      NOT NULL,
    coupon_template_id BIGINT      NOT NULL,
    price              INT         NOT NULL,
    active             BOOLEAN     NOT NULL,
    created_at         DATETIME(6) NOT NULL,
    updated_at         DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_point_exchange_items_store (store_id, active),
    CONSTRAINT fk_point_exchange_items_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT fk_point_exchange_items_template FOREIGN KEY (coupon_template_id) REFERENCES coupon_templates (id),
    CONSTRAINT ck_point_exchange_items_price CHECK (price BETWEEN 1 AND 1000000)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- 쿠폰 받는 사람 일반화: 직원(store_member_id) 또는 학생(student_id) 중 정확히 하나.
-- 포인트 교환 쿠폰(EXCHANGE)은 차감한 원장 행(ledger_id)을 가리킨다
ALTER TABLE coupons
    MODIFY COLUMN store_member_id BIGINT NULL COMMENT 'Recipient (staff)',
    ADD COLUMN student_id BIGINT NULL COMMENT 'Recipient (academy student)' AFTER store_member_id,
    ADD COLUMN ledger_id  BIGINT NULL COMMENT 'EXCHANGE: the point ledger row that paid for it',
    ADD INDEX idx_coupons_student_status (student_id, status, expires_at),
    ADD CONSTRAINT fk_coupons_student FOREIGN KEY (student_id) REFERENCES students (id),
    ADD CONSTRAINT fk_coupons_ledger FOREIGN KEY (ledger_id) REFERENCES student_point_ledger (id),
    ADD CONSTRAINT uk_coupons_ledger UNIQUE (ledger_id),
    DROP CHECK ck_coupons_source,
    ADD CONSTRAINT ck_coupons_source CHECK (source IN ('MANUAL', 'RULE', 'EXCHANGE')),
    ADD CONSTRAINT ck_coupons_recipient CHECK ((store_member_id IS NULL) <> (student_id IS NULL)),
    ADD CONSTRAINT ck_coupons_exchange CHECK ((source = 'EXCHANGE') = (ledger_id IS NOT NULL)
        AND (source <> 'EXCHANGE' OR student_id IS NOT NULL));

-- 학생 월 마감 (직원 근태 마감 V5와 같은 모양). 취소해도 행을 남기고, 같은 달의 활성 마감은 1개
CREATE TABLE student_attendance_closings
(
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    store_id        BIGINT      NOT NULL,
    period_start    DATE        NOT NULL COMMENT 'First day of the month',
    period_end      DATE        NOT NULL COMMENT 'Last day of the month, inclusive',
    closed_by       BIGINT      NOT NULL,
    closed_at       DATETIME(6) NOT NULL,
    cancelled_by    BIGINT      NULL,
    cancelled_at    DATETIME(6) NULL,
    active_store_id BIGINT GENERATED ALWAYS AS (CASE WHEN cancelled_at IS NULL THEN store_id END) STORED,
    created_at      DATETIME(6) NOT NULL,
    updated_at      DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_student_attendance_closings_active UNIQUE (active_store_id, period_start),
    INDEX idx_student_attendance_closings_store (store_id, period_start),
    CONSTRAINT fk_student_attendance_closings_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT fk_student_attendance_closings_closed_by FOREIGN KEY (closed_by) REFERENCES users (id),
    CONSTRAINT fk_student_attendance_closings_cancelled_by FOREIGN KEY (cancelled_by) REFERENCES users (id),
    CONSTRAINT ck_student_attendance_closings_period CHECK (period_end >= period_start),
    CONSTRAINT ck_student_attendance_closings_cancel CHECK ((cancelled_by IS NULL) = (cancelled_at IS NULL))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- 마감 시점 학생별 출석 요약 (삽입만). 대상: 그달 수업 회차가 1개 이상인 학생
CREATE TABLE student_closing_summaries
(
    id                      BIGINT      NOT NULL AUTO_INCREMENT,
    closing_id              BIGINT      NOT NULL,
    student_id              BIGINT      NOT NULL,
    session_count           INT         NOT NULL,
    attended_count          INT         NOT NULL COMMENT 'PRESENT, LATE, EARLY_LEAVE, PRESENT_OVERRIDE',
    late_count              INT         NOT NULL,
    early_leave_count       INT         NOT NULL,
    absent_count            INT         NOT NULL,
    excused_count           INT         NOT NULL,
    missing_check_out_count INT         NOT NULL,
    attendance_days         INT         NOT NULL COMMENT 'Days counted for ATTENDANCE_DAYS rules',
    perfect                 BOOLEAN     NOT NULL COMMENT 'At least one session and no absence',
    created_at              DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_student_closing_summaries UNIQUE (closing_id, student_id),
    CONSTRAINT fk_student_closing_summaries_closing FOREIGN KEY (closing_id) REFERENCES student_attendance_closings (id),
    CONSTRAINT fk_student_closing_summaries_student FOREIGN KEY (student_id) REFERENCES students (id),
    CONSTRAINT ck_student_closing_summaries_counts CHECK (session_count >= 0 AND attended_count >= 0
        AND late_count >= 0 AND early_leave_count >= 0 AND absent_count >= 0 AND excused_count >= 0
        AND missing_check_out_count >= 0 AND attendance_days >= 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
