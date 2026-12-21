-- V22: 쿠폰 종류·학생 보상 규칙 아이콘 (docs/design/ui-refresh.md 6장)
-- 허용 목록은 서버 enum(CouponIcon)이 검증한다. 목록이 늘 때마다 마이그레이션하지 않도록 CHECK는 두지 않는다
-- 기존 행은 NULL = 기본 아이콘. 교환 상품과 지급된 쿠폰은 쿠폰 종류의 현재 아이콘을 따른다

ALTER TABLE coupon_templates
    ADD COLUMN icon_key VARCHAR(30) NULL COMMENT 'CouponIcon key. NULL = default icon' AFTER description;

ALTER TABLE student_reward_rules
    ADD COLUMN icon_key VARCHAR(30) NULL COMMENT 'CouponIcon key. NULL = default icon' AFTER name;
