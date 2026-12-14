-- V14: 예상 급여 설정 (설계 docs/design/payroll.md 2장)
-- 플랫폼 표: 최저임금·공휴일·4대보험 요율 (매년 새 행은 마이그레이션으로 추가)
-- 매장·직원 설정: 매장 급여 설정, 시급 이력, 직원 급여 설정

-- 연도별 시간급 최저임금 (최저임금법 제6조, 제10조: 매년 1월 1일 효력)
CREATE TABLE minimum_wages
(
    year           INT           NOT NULL,
    hourly_wage    DECIMAL(10, 0) NOT NULL,
    effective_from DATE          NOT NULL,
    PRIMARY KEY (year),
    CONSTRAINT ck_minimum_wages_wage CHECK (hourly_wage > 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO minimum_wages (year, hourly_wage, effective_from)
VALUES (2026, 10320, '2026-01-01'),
       (2027, 10700, '2027-01-01');

-- 휴일 가산용 관공서 공휴일 (근로기준법 제55조 제2항). 2026 법 개정으로 노동절(5/1)·제헌절(7/17)도 관공서 공휴일
-- kind: STATUTORY 법정 / SUBSTITUTE 대체 / ELECTION 선거 / TEMPORARY 임시. source_note: 출처 메모 ("확인 필요" 포함)
-- 임시공휴일 지정·정정은 이 파일을 고치지 않고 새 마이그레이션(V16 이후)으로 추가한다 (설계 문서 2장)
CREATE TABLE public_holidays
(
    holiday_date DATE         NOT NULL,
    name         VARCHAR(50)  NOT NULL,
    kind         VARCHAR(20)  NOT NULL COMMENT 'STATUTORY / SUBSTITUTE / ELECTION / TEMPORARY',
    source_note  VARCHAR(200) NOT NULL COMMENT 'Where the date comes from, incl. unverified marks',
    PRIMARY KEY (holiday_date),
    CONSTRAINT ck_public_holidays_kind CHECK (kind IN ('STATUTORY', 'SUBSTITUTE', 'ELECTION', 'TEMPORARY'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO public_holidays (holiday_date, name, kind, source_note)
VALUES ('2026-01-01', '신정', 'STATUTORY', '한국천문연구원 2026 월력 자료(astro.kasi.re.kr)'),
       ('2026-02-16', '설날 연휴', 'STATUTORY', '한국천문연구원 2026 월력 자료(astro.kasi.re.kr)'),
       ('2026-02-17', '설날', 'STATUTORY', '한국천문연구원 2026 월력 자료(astro.kasi.re.kr)'),
       ('2026-02-18', '설날 연휴', 'STATUTORY', '한국천문연구원 2026 월력 자료(astro.kasi.re.kr)'),
       ('2026-03-01', '3·1절', 'STATUTORY', '한국천문연구원 2026 월력 자료(astro.kasi.re.kr)'),
       ('2026-03-02', '대체공휴일(3·1절)', 'SUBSTITUTE', '한국천문연구원 2026 월력 자료(astro.kasi.re.kr)'),
       ('2026-05-01', '노동절', 'STATUTORY', '2026 공휴일 법 개정으로 관공서 공휴일 지정'),
       ('2026-05-05', '어린이날', 'STATUTORY', '한국천문연구원 2026 월력 자료(astro.kasi.re.kr)'),
       ('2026-05-24', '부처님오신날', 'STATUTORY', '한국천문연구원 2026 월력 자료(astro.kasi.re.kr)'),
       ('2026-05-25', '대체공휴일(부처님오신날)', 'SUBSTITUTE', '한국천문연구원 2026 월력 자료(astro.kasi.re.kr)'),
       ('2026-06-03', '전국동시지방선거', 'ELECTION', '한국천문연구원 2026 월력 자료(astro.kasi.re.kr) (공직선거법 선거일)'),
       ('2026-06-06', '현충일', 'STATUTORY', '한국천문연구원 2026 월력 자료(astro.kasi.re.kr)'),
       ('2026-07-17', '제헌절', 'STATUTORY', '2026 공휴일 법 개정으로 관공서 공휴일 지정'),
       ('2026-08-15', '광복절', 'STATUTORY', '한국천문연구원 2026 월력 자료(astro.kasi.re.kr)'),
       ('2026-08-17', '대체공휴일(광복절)', 'SUBSTITUTE', '한국천문연구원 2026 월력 자료(astro.kasi.re.kr)'),
       ('2026-09-24', '추석 연휴', 'STATUTORY', '한국천문연구원 2026 월력 자료(astro.kasi.re.kr)'),
       ('2026-09-25', '추석', 'STATUTORY', '한국천문연구원 2026 월력 자료(astro.kasi.re.kr)'),
       ('2026-09-26', '추석 연휴', 'STATUTORY', '한국천문연구원 2026 월력 자료(astro.kasi.re.kr)'),
       ('2026-10-03', '개천절', 'STATUTORY', '한국천문연구원 2026 월력 자료(astro.kasi.re.kr)'),
       ('2026-10-05', '대체공휴일(개천절)', 'SUBSTITUTE', '한국천문연구원 2026 월력 자료(astro.kasi.re.kr)'),
       ('2026-10-09', '한글날', 'STATUTORY', '한국천문연구원 2026 월력 자료(astro.kasi.re.kr)'),
       ('2026-12-25', '기독탄신일', 'STATUTORY', '한국천문연구원 2026 월력 자료(astro.kasi.re.kr)'),
       ('2027-01-01', '신정', 'STATUTORY', '한국천문연구원 2027 월력요항(astro.kasi.re.kr)'),
       ('2027-02-06', '설날 연휴', 'STATUTORY', '한국천문연구원 2027 월력요항(astro.kasi.re.kr)'),
       ('2027-02-07', '설날', 'STATUTORY', '한국천문연구원 2027 월력요항(astro.kasi.re.kr)'),
       ('2027-02-08', '설날 연휴', 'STATUTORY', '한국천문연구원 2027 월력요항(astro.kasi.re.kr)'),
       ('2027-02-09', '대체공휴일(설날)', 'SUBSTITUTE', '한국천문연구원 2027 월력요항(astro.kasi.re.kr)'),
       ('2027-03-01', '3·1절', 'STATUTORY', '한국천문연구원 2027 월력요항(astro.kasi.re.kr)'),
       ('2027-05-01', '노동절', 'STATUTORY', '한국천문연구원 2027 월력요항(astro.kasi.re.kr)'),
       ('2027-05-03', '대체공휴일(노동절)', 'SUBSTITUTE', '한국천문연구원 2027 월력요항(astro.kasi.re.kr)'),
       ('2027-05-05', '어린이날', 'STATUTORY', '한국천문연구원 2027 월력요항(astro.kasi.re.kr)'),
       ('2027-05-13', '부처님오신날', 'STATUTORY', '한국천문연구원 2027 월력요항(astro.kasi.re.kr)'),
       ('2027-06-06', '현충일', 'STATUTORY', '한국천문연구원 2027 월력요항(astro.kasi.re.kr) (일요일, 대체공휴일 없음)'),
       ('2027-07-17', '제헌절', 'STATUTORY', '한국천문연구원 2027 월력요항(astro.kasi.re.kr)'),
       ('2027-07-19', '대체공휴일(제헌절)', 'SUBSTITUTE', '한국천문연구원 2027 월력요항(astro.kasi.re.kr)'),
       ('2027-08-15', '광복절', 'STATUTORY', '한국천문연구원 2027 월력요항(astro.kasi.re.kr)'),
       ('2027-08-16', '대체공휴일(광복절)', 'SUBSTITUTE', '한국천문연구원 2027 월력요항(astro.kasi.re.kr)'),
       ('2027-09-14', '추석 연휴', 'STATUTORY', '한국천문연구원 2027 월력요항(astro.kasi.re.kr)'),
       ('2027-09-15', '추석', 'STATUTORY', '한국천문연구원 2027 월력요항(astro.kasi.re.kr)'),
       ('2027-09-16', '추석 연휴', 'STATUTORY', '한국천문연구원 2027 월력요항(astro.kasi.re.kr)'),
       ('2027-10-03', '개천절', 'STATUTORY', '한국천문연구원 2027 월력요항(astro.kasi.re.kr)'),
       ('2027-10-04', '대체공휴일(개천절)', 'SUBSTITUTE', '한국천문연구원 2027 월력요항(astro.kasi.re.kr)'),
       ('2027-10-09', '한글날', 'STATUTORY', '한국천문연구원 2027 월력요항(astro.kasi.re.kr)'),
       ('2027-10-11', '대체공휴일(한글날)', 'SUBSTITUTE', '한국천문연구원 2027 월력요항(astro.kasi.re.kr)'),
       ('2027-12-25', '기독탄신일', 'STATUTORY', '한국천문연구원 2027 월력요항(astro.kasi.re.kr)'),
       ('2027-12-27', '대체공휴일(기독탄신일)', 'SUBSTITUTE', '한국천문연구원 2027 월력요항(astro.kasi.re.kr)');

-- 4대보험 근로자 부담 요율 (근사치 계산용). 장기요양은 건강보험료 대비 비율
CREATE TABLE social_insurance_rates
(
    year                      INT          NOT NULL,
    national_pension_rate     DECIMAL(7, 5) NOT NULL,
    health_insurance_rate     DECIMAL(7, 5) NOT NULL,
    long_term_care_ratio      DECIMAL(7, 5) NOT NULL COMMENT 'Ratio of the health insurance premium',
    employment_insurance_rate DECIMAL(7, 5) NOT NULL,
    provisional               BOOLEAN      NOT NULL COMMENT 'Not yet promulgated',
    PRIMARY KEY (year),
    CONSTRAINT ck_social_insurance_rates_range CHECK (
        national_pension_rate BETWEEN 0 AND 1 AND health_insurance_rate BETWEEN 0 AND 1
            AND long_term_care_ratio BETWEEN 0 AND 1 AND employment_insurance_rate BETWEEN 0 AND 1)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

INSERT INTO social_insurance_rates (year, national_pension_rate, health_insurance_rate, long_term_care_ratio,
                                    employment_insurance_rate, provisional)
VALUES (2026, 0.04750, 0.03595, 0.13140, 0.00900, FALSE),
       (2027, 0.05000, 0.03595, 0.13900, 0.01000, TRUE);

-- 매장 급여 설정. 행이 없으면 5인 이상 여부 미선택, 직원 예상 급여 공개
CREATE TABLE store_pay_settings
(
    store_id                     BIGINT      NOT NULL,
    workforce_size               VARCHAR(20) NULL COMMENT 'UNDER_FIVE / FIVE_OR_MORE. NULL = not chosen yet',
    payroll_visible_to_employees BOOLEAN     NOT NULL DEFAULT TRUE,
    created_at                   DATETIME(6) NOT NULL,
    updated_at                   DATETIME(6) NOT NULL,
    PRIMARY KEY (store_id),
    CONSTRAINT fk_store_pay_settings_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT ck_store_pay_settings_workforce CHECK (workforce_size IN ('UNDER_FIVE', 'FIVE_OR_MORE'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- 시급 이력. store_member_id NULL = 매장 기본 시급, 값 = 그 직원 덮어쓰기.
-- 직원 행의 hourly_wage NULL = 이 날부터 매장 기본을 따름 (덮어쓰기 해제). 각 행은 effective_from 0시부터 적용
CREATE TABLE hourly_wages
(
    id              BIGINT         NOT NULL AUTO_INCREMENT,
    store_id        BIGINT         NOT NULL,
    store_member_id BIGINT         NULL,
    hourly_wage     DECIMAL(10, 0) NULL,
    effective_from  DATE           NOT NULL,
    created_by      BIGINT         NOT NULL,
    -- UNIQUE는 NULL 중복을 허용하므로 매장 기본(NULL)을 0으로 바꿔 같은 대상·같은 날 하나를 보장한다
    member_key      BIGINT GENERATED ALWAYS AS (COALESCE(store_member_id, 0)) STORED,
    created_at      DATETIME(6)    NOT NULL,
    updated_at      DATETIME(6)    NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_hourly_wages_target_date UNIQUE (store_id, member_key, effective_from),
    CONSTRAINT fk_hourly_wages_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT fk_hourly_wages_member FOREIGN KEY (store_member_id) REFERENCES store_members (id),
    CONSTRAINT fk_hourly_wages_created_by FOREIGN KEY (created_by) REFERENCES users (id),
    CONSTRAINT ck_hourly_wages_wage CHECK (hourly_wage IS NULL OR hourly_wage BETWEEN 1 AND 1000000),
    CONSTRAINT ck_hourly_wages_store_default CHECK (store_member_id IS NOT NULL OR hourly_wage IS NOT NULL)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- 직원 급여 설정. 행이 없으면 공제 없음·주휴일 미지정
CREATE TABLE store_member_pay_profiles
(
    store_member_id BIGINT      NOT NULL,
    deduction_type  VARCHAR(20) NOT NULL COMMENT 'NONE / BUSINESS_INCOME / SOCIAL_INSURANCE',
    weekly_holiday  VARCHAR(10) NULL COMMENT 'java.time.DayOfWeek name. NULL = not designated',
    created_at      DATETIME(6) NOT NULL,
    updated_at      DATETIME(6) NOT NULL,
    PRIMARY KEY (store_member_id),
    CONSTRAINT fk_store_member_pay_profiles_member FOREIGN KEY (store_member_id) REFERENCES store_members (id),
    CONSTRAINT ck_store_member_pay_profiles_deduction
        CHECK (deduction_type IN ('NONE', 'BUSINESS_INCOME', 'SOCIAL_INSURANCE')),
    CONSTRAINT ck_store_member_pay_profiles_weekly_holiday
        CHECK (weekly_holiday IN ('MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
