-- 대타 마감·보상 연동 (docs/design/shift-swap.md, PR 1b)

-- 마감 스냅샷에 대타 건수. 기존 마감 행은 0 (대타 기능 전이라 실제로도 0건)
-- 보냄: 확정(TAKEN)된 대타 중 원래 담당자였던 건수, 받음: 받은 건수, 완료: 받은 대타 근무를 퇴근까지 마친 건수
ALTER TABLE attendance_closing_summaries
    ADD COLUMN swap_sent_count    INT NOT NULL DEFAULT 0 COMMENT 'TAKEN swaps where the member was the original assignee',
    ADD COLUMN swap_taken_count   INT NOT NULL DEFAULT 0 COMMENT 'TAKEN swaps the member took',
    ADD COLUMN swap_covered_count INT NOT NULL DEFAULT 0 COMMENT 'Taken shifts the member completed (clocked out)',
    ADD CONSTRAINT ck_attendance_closing_summaries_swaps CHECK (
        swap_sent_count >= 0 AND swap_taken_count >= 0 AND swap_covered_count BETWEEN 0 AND swap_taken_count);

-- 보상 규칙 "대타 N회" (SHIFT_COVER): 한 달에 받은 대타 근무를 퇴근까지 마친 횟수
ALTER TABLE reward_rules
    ADD COLUMN min_cover_count INT NULL COMMENT 'SHIFT_COVER: at least N covered shifts in the month' AFTER min_work_minutes;

ALTER TABLE reward_rules
    DROP CHECK ck_reward_rules_type,
    DROP CHECK ck_reward_rules_params;

ALTER TABLE reward_rules
    ADD CONSTRAINT ck_reward_rules_type CHECK (type IN ('PERFECT_ATTENDANCE', 'WORK_HOURS', 'SHIFT_COVER')),
    -- CHECK는 NULL이면 통과하므로 IS NOT NULL을 명시한다. 유형마다 자기 조건 하나만 값이 있다
    ADD CONSTRAINT ck_reward_rules_params CHECK (
        (type = 'PERFECT_ATTENDANCE' AND min_schedule_count IS NOT NULL AND min_schedule_count BETWEEN 1 AND 100
            AND min_work_minutes IS NULL AND min_cover_count IS NULL)
            OR (type = 'WORK_HOURS' AND min_work_minutes IS NOT NULL AND min_work_minutes > 0
            AND min_schedule_count IS NULL AND min_cover_count IS NULL)
            OR (type = 'SHIFT_COVER' AND min_cover_count IS NOT NULL AND min_cover_count BETWEEN 1 AND 31
            AND min_schedule_count IS NULL AND min_work_minutes IS NULL));

-- 보상 후보는 계산 시점의 규칙 조건을 복사해 둔다
ALTER TABLE reward_candidates
    ADD COLUMN min_cover_count INT NULL AFTER min_work_minutes;
