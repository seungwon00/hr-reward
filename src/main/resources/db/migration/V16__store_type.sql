-- V16: 조직 종류 (매장 / 학원). 만들 때 정하고 바꾸지 않는다
-- 기존 행은 모두 STORE. 테이블·코드 이름의 store는 "조직(매장·학원)"을 뜻한다
ALTER TABLE stores
    ADD COLUMN type VARCHAR(20) NOT NULL DEFAULT 'STORE'
        COMMENT 'Organization type, fixed at creation: STORE or ACADEMY' AFTER name,
    ADD CONSTRAINT ck_stores_type CHECK (type IN ('STORE', 'ACADEMY'));
