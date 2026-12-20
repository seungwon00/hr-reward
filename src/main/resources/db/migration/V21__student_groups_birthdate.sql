-- V21: 학년 확장(유치부 5·6·7세), 학생 생년월일(선택), 소속 반 (docs/design/academy.md 15장)

-- 소속 반: 수업 반(classes)과 별개인 학원 안의 묶음(초등부·중등부 등). 지우지 않고 닫는다
-- 열린 반끼리 이름이 겹치지 않는다 (닫은 반 이름은 다시 쓸 수 있다)
CREATE TABLE student_groups
(
    id         BIGINT      NOT NULL AUTO_INCREMENT,
    store_id   BIGINT      NOT NULL,
    name       VARCHAR(50) NOT NULL,
    sort_order INT         NOT NULL COMMENT 'Display order (ascending)',
    closed_at  DATETIME(6) NULL,
    open_name  VARCHAR(50) GENERATED ALWAYS AS (CASE WHEN closed_at IS NULL THEN name END) STORED,
    created_at DATETIME(6) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_student_groups_store_open_name UNIQUE (store_id, open_name),
    CONSTRAINT fk_student_groups_store FOREIGN KEY (store_id) REFERENCES stores (id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- 생년월일은 선택 (원장·실장만 입력·조회). 기존 학생은 NULL
ALTER TABLE students
    ADD COLUMN birth_date DATE NULL COMMENT 'Optional. Visible to owners and managers only' AFTER grade,
    ADD COLUMN group_id BIGINT NULL COMMENT 'Student group (not a timetable class)' AFTER birth_date,
    ADD INDEX idx_students_store_group (store_id, group_id),
    ADD CONSTRAINT fk_students_group FOREIGN KEY (group_id) REFERENCES student_groups (id);

-- 학년: 유치부(한국식 나이 5·6·7세) 추가
ALTER TABLE students
    DROP CHECK ck_students_grade;
ALTER TABLE students
    ADD CONSTRAINT ck_students_grade CHECK (grade IN ('KINDER_5', 'KINDER_6', 'KINDER_7',
                                                      'E1', 'E2', 'E3', 'E4', 'E5', 'E6', 'M1', 'M2', 'M3',
                                                      'H1', 'H2', 'H3', 'ETC'));
