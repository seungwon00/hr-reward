-- V3: 날짜별 근무 일정 (반복 패턴이 아니라 한 건씩 저장)
-- start_at / end_at은 Asia/Seoul 로컬 시각. end_at이 다음 날이면 자정을 넘는 야간 근무다.
-- 근무 길이(최대 24시간), 분 단위, 같은 직원의 근무 겹침 금지는 애플리케이션에서 검사한다.

CREATE TABLE work_schedules
(
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    store_id        BIGINT      NOT NULL,
    store_member_id BIGINT      NOT NULL,
    start_at        DATETIME(6) NOT NULL COMMENT 'Asia/Seoul local time',
    end_at          DATETIME(6) NOT NULL COMMENT 'Asia/Seoul local time, may be on the next day',
    created_at      DATETIME(6) NOT NULL,
    updated_at      DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_work_schedules_store_start (store_id, start_at),
    INDEX idx_work_schedules_member_start (store_member_id, start_at),
    CONSTRAINT fk_work_schedules_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT fk_work_schedules_member FOREIGN KEY (store_member_id) REFERENCES store_members (id),
    CONSTRAINT ck_work_schedules_range CHECK (end_at > start_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
