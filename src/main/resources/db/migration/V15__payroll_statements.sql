-- V15: 월 마감 때 확정하는 직원별 급여 = 임금명세서 (설계 docs/design/payroll.md 2장 V15)
-- 근로기준법 제48조 제2항, 시행령 제27조의2 기재사항을 명세서 행·계산 방법 줄로 채운다

-- 매장 지급일: pay_month_offset 0 = 그 달, 1 = 다음 달의 pay_day일 (그 달에 없는 날이면 말일)
ALTER TABLE store_pay_settings
    ADD COLUMN pay_day          INT NOT NULL DEFAULT 10 COMMENT 'Day of month (1-31, clipped to month end)' AFTER payroll_visible_to_employees,
    ADD COLUMN pay_month_offset INT NOT NULL DEFAULT 1 COMMENT '0 = same month, 1 = next month' AFTER pay_day,
    ADD CONSTRAINT ck_store_pay_settings_pay_day CHECK (pay_day BETWEEN 1 AND 31),
    ADD CONSTRAINT ck_store_pay_settings_pay_month_offset CHECK (pay_month_offset IN (0, 1));

-- 명세서 1건 = 마감 1건 × 직원 1명. INSERT만 하고 지우지 않는다 (임금대장·명세서 3년 보존, 제42조).
-- 마감이 취소되면 행은 남고, 그 마감의 cancelled_at으로 "취소된 명세서"를 판단한다. 재마감하면 새 마감의 새 행
CREATE TABLE payroll_statements
(
    id                          BIGINT         NOT NULL AUTO_INCREMENT,
    store_id                    BIGINT         NOT NULL,
    closing_id                  BIGINT         NOT NULL,
    store_member_id             BIGINT         NOT NULL COMMENT 'Also shown as the employee number',
    member_name                 VARCHAR(50)    NOT NULL COMMENT 'Name at closing time',
    period_start                DATE           NOT NULL,
    period_end                  DATE           NOT NULL,
    pay_date                    DATE           NOT NULL,
    issued_at                   DATETIME(6)    NOT NULL COMMENT 'Closing time, Asia/Seoul local',
    workforce_size              VARCHAR(20)    NOT NULL,
    deduction_type              VARCHAR(20)    NOT NULL,
    work_minutes                INT            NOT NULL COMMENT 'Including estimated minutes',
    estimated_minutes           INT            NOT NULL COMMENT 'Missing clock-out estimated to schedule end',
    overtime_minutes            INT            NOT NULL,
    night_minutes               INT            NOT NULL,
    holiday_minutes             INT            NOT NULL COMMENT 'Holiday work within 8 hours a day',
    holiday_over8_minutes       INT            NOT NULL,
    weekly_holiday_minutes      DECIMAL(9, 2)  NOT NULL,
    base_pay                    DECIMAL(15, 0) NOT NULL,
    weekly_holiday_pay          DECIMAL(15, 0) NOT NULL,
    overtime_pay                DECIMAL(15, 0) NOT NULL COMMENT 'Premium part only',
    night_pay                   DECIMAL(15, 0) NOT NULL COMMENT 'Premium part only',
    holiday_pay                 DECIMAL(15, 0) NOT NULL COMMENT 'Premium part only',
    gross_pay                   DECIMAL(15, 0) NOT NULL,
    income_tax                  DECIMAL(15, 0) NOT NULL,
    local_income_tax            DECIMAL(15, 0) NOT NULL,
    national_pension            DECIMAL(15, 0) NOT NULL,
    health_insurance            DECIMAL(15, 0) NOT NULL,
    long_term_care              DECIMAL(15, 0) NOT NULL,
    employment_insurance        DECIMAL(15, 0) NOT NULL,
    total_deduction             DECIMAL(15, 0) NOT NULL,
    net_pay                     DECIMAL(15, 0) NOT NULL,
    insurance_rates_provisional BOOLEAN        NOT NULL,
    excluded_items              VARCHAR(200)   NOT NULL COMMENT 'Comma-separated ExcludedItem names, empty if none',
    created_at                  DATETIME(6)    NOT NULL,
    updated_at                  DATETIME(6)    NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_payroll_statements_closing_member UNIQUE (closing_id, store_member_id),
    INDEX idx_payroll_statements_store_period (store_id, period_start),
    INDEX idx_payroll_statements_member_period (store_member_id, period_start),
    CONSTRAINT fk_payroll_statements_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT fk_payroll_statements_closing FOREIGN KEY (closing_id) REFERENCES attendance_closings (id),
    CONSTRAINT fk_payroll_statements_member FOREIGN KEY (store_member_id) REFERENCES store_members (id),
    CONSTRAINT ck_payroll_statements_period CHECK (period_end >= period_start),
    CONSTRAINT ck_payroll_statements_workforce CHECK (workforce_size IN ('UNDER_FIVE', 'FIVE_OR_MORE')),
    CONSTRAINT ck_payroll_statements_deduction
        CHECK (deduction_type IN ('NONE', 'BUSINESS_INCOME', 'SOCIAL_INSURANCE')),
    CONSTRAINT ck_payroll_statements_minutes CHECK (
        work_minutes >= 0 AND estimated_minutes BETWEEN 0 AND work_minutes AND overtime_minutes >= 0
            AND night_minutes >= 0 AND holiday_minutes >= 0 AND holiday_over8_minutes >= 0
            AND weekly_holiday_minutes >= 0),
    CONSTRAINT ck_payroll_statements_amounts CHECK (
        base_pay >= 0 AND weekly_holiday_pay >= 0 AND overtime_pay >= 0 AND night_pay >= 0 AND holiday_pay >= 0
            AND income_tax >= 0 AND local_income_tax >= 0 AND national_pension >= 0 AND health_insurance >= 0
            AND long_term_care >= 0 AND employment_insurance >= 0 AND net_pay >= 0),
    CONSTRAINT ck_payroll_statements_gross
        CHECK (gross_pay = base_pay + weekly_holiday_pay + overtime_pay + night_pay + holiday_pay),
    CONSTRAINT ck_payroll_statements_deduction_total CHECK (total_deduction = income_tax + local_income_tax
        + national_pension + health_insurance + long_term_care + employment_insurance),
    CONSTRAINT ck_payroll_statements_net CHECK (net_pay = gross_pay - total_deduction)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- 명세서 "계산 방법" 줄 (시행령 제27조의2 제5호: 계산 방법과 연장·야간·휴일근로 시간 수).
-- 지급 줄은 minutes·hourly_wage·multiplier, 공제 줄은 base_amount·rate. 같은 항목 줄의 amount 합 = 명세서 항목 금액
CREATE TABLE payroll_statement_lines
(
    id           BIGINT         NOT NULL AUTO_INCREMENT,
    statement_id BIGINT         NOT NULL,
    line_order   INT            NOT NULL,
    item         VARCHAR(30)    NOT NULL,
    minutes      DECIMAL(9, 2)  NULL,
    hourly_wage  DECIMAL(10, 0) NULL,
    multiplier   DECIMAL(4, 2)  NULL,
    base_amount  DECIMAL(15, 0) NULL COMMENT 'Deduction base',
    rate         DECIMAL(7, 5)  NULL COMMENT 'Deduction rate',
    amount       DECIMAL(15, 0) NOT NULL,
    note         VARCHAR(200)   NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_payroll_statement_lines_order UNIQUE (statement_id, line_order),
    CONSTRAINT fk_payroll_statement_lines_statement FOREIGN KEY (statement_id) REFERENCES payroll_statements (id),
    CONSTRAINT ck_payroll_statement_lines_item CHECK (item IN (
        'BASE', 'WEEKLY_HOLIDAY', 'OVERTIME', 'NIGHT', 'HOLIDAY', 'HOLIDAY_OVER8', 'INCOME_TAX', 'LOCAL_INCOME_TAX',
        'NATIONAL_PENSION', 'HEALTH_INSURANCE', 'LONG_TERM_CARE', 'EMPLOYMENT_INSURANCE')),
    CONSTRAINT ck_payroll_statement_lines_amount CHECK (amount >= 0),
    CONSTRAINT ck_payroll_statement_lines_shape CHECK (
        (minutes IS NOT NULL AND hourly_wage IS NOT NULL AND multiplier IS NOT NULL
            AND base_amount IS NULL AND rate IS NULL)
            OR (minutes IS NULL AND hourly_wage IS NULL AND multiplier IS NULL
            AND base_amount IS NOT NULL AND rate IS NOT NULL))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
