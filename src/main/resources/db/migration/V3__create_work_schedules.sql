-- V3: 날짜별 근무 일정 (반복 패턴이 아니라 한 건씩 저장)
-- start_at / end_at은 Asia/Seoul 로컬 시각. end_at이 다음 날이면 자정을 넘는 야간 근무다.
-- break_minutes는 근무 중 휴게시간(분). 실근무 시간 = 종료 - 시작 - 휴게. 법정 최소 미만이어도 저장은 허용한다(웹에서 경고).
-- 근무 길이(최대 24시간), 분 단위, 같은 직원의 근무 겹침 금지는 애플리케이션에서 검사한다.

CREATE TABLE work_schedules
(
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    store_id        BIGINT      NOT NULL,
    store_member_id BIGINT      NOT NULL,
    start_at        DATETIME(6) NOT NULL COMMENT 'Asia/Seoul local time',
    end_at          DATETIME(6) NOT NULL COMMENT 'Asia/Seoul local time, may be on the next day',
    break_minutes   INT         NOT NULL COMMENT 'Unpaid break within the shift; work time = end - start - break',
    created_at      DATETIME(6) NOT NULL,
    updated_at      DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    INDEX idx_work_schedules_store_start (store_id, start_at),
    INDEX idx_work_schedules_member_start (store_member_id, start_at),
    CONSTRAINT fk_work_schedules_store FOREIGN KEY (store_id) REFERENCES stores (id),
    CONSTRAINT fk_work_schedules_member FOREIGN KEY (store_member_id) REFERENCES store_members (id),
    CONSTRAINT ck_work_schedules_range CHECK (end_at > start_at),
    -- 휴게시간은 0 이상이고 근무 길이보다 짧아야 한다 (실근무 시간이 0보다 커야 함)
    CONSTRAINT ck_work_schedules_break CHECK (
        break_minutes >= 0 AND break_minutes < TIMESTAMPDIFF(MINUTE, start_at, end_at))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
