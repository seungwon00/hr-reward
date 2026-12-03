-- V7: 쿠폰 지급 사유와 지급 취소 사유를 선택 입력으로 바꾼다.
-- 취소자(cancelled_by)가 있고 사유가 없으면 관리자가 사유 없이 취소한 것, 취소자가 없으면 시스템 취소(퇴사, 사유 "퇴사")다.

ALTER TABLE coupons
    DROP CHECK ck_coupons_manual_reason,
    DROP CHECK ck_coupons_cancelled,
    -- 취소 정보는 CANCELLED일 때만 있다. 사유와 취소자는 없어도 된다
    ADD CONSTRAINT ck_coupons_cancelled CHECK ((status = 'CANCELLED') = (cancelled_at IS NOT NULL)
        AND (cancel_reason IS NULL OR cancelled_at IS NOT NULL)
        AND (cancelled_by IS NULL OR cancelled_at IS NOT NULL));
