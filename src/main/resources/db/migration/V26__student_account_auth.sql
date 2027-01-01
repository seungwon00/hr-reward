-- V26: student accounts (account_type CHILD) - accounts and sign-in only.
-- A student account signs in with login_id and has no email or phone.
-- child_origin: GUARDIAN = made by a guardian (under 14), SELF = made by the student (14+) with a code from the academy.
-- Management tables (child_account_guardians, student_account_link_codes, APP_SELF consent) come in V27.

ALTER TABLE users
    ADD COLUMN account_type VARCHAR(20) NOT NULL DEFAULT 'STANDARD' COMMENT 'STANDARD, CHILD (student account)' AFTER id,
    ADD COLUMN child_origin VARCHAR(20) NULL COMMENT 'CHILD only. GUARDIAN / SELF' AFTER account_type,
    ADD COLUMN login_id     VARCHAR(20) NULL COMMENT 'CHILD only. Lowercase a-z 0-9, 4-20, no @' AFTER email;

ALTER TABLE users
    MODIFY COLUMN email  VARCHAR(255) NULL COMMENT 'STANDARD only',
    MODIFY COLUMN phone  VARCHAR(20)  NULL COMMENT 'STANDARD only. Not unique until SMS verification is introduced',
    MODIFY COLUMN status VARCHAR(20)  NOT NULL COMMENT 'ACTIVE, SUSPENDED, WITHDRAWN',
    ADD CONSTRAINT uk_users_login_id UNIQUE (login_id),
    -- Case-sensitive match ('c'): stored lowercase only, so it can never collide with an email (no @)
    ADD CONSTRAINT ck_users_login_id_format CHECK (login_id IS NULL OR REGEXP_LIKE(login_id, '^[a-z0-9]{4,20}$', 'c')),
    ADD CONSTRAINT ck_users_account_type CHECK (account_type IN ('STANDARD', 'CHILD')),
    ADD CONSTRAINT ck_users_child_origin CHECK ((account_type = 'CHILD') = (child_origin IS NOT NULL)
        AND (child_origin IS NULL OR child_origin IN ('GUARDIAN', 'SELF'))),
    ADD CONSTRAINT ck_users_standard_identity CHECK (account_type <> 'STANDARD'
        OR (email IS NOT NULL AND phone IS NOT NULL AND login_id IS NULL)),
    -- A student account is never email-verified: that would grant ROLE_VERIFIED.
    -- A deleted (WITHDRAWN) student account frees its login_id
    ADD CONSTRAINT ck_users_child_identity CHECK (account_type <> 'CHILD'
        OR (email IS NULL AND phone IS NULL AND email_verified_at IS NULL
            AND (login_id IS NOT NULL OR status = 'WITHDRAWN')));

-- One student account per student
ALTER TABLE students
    ADD COLUMN user_id BIGINT NULL COMMENT 'Student account (users.account_type = CHILD)' AFTER store_id,
    ADD CONSTRAINT uk_students_user UNIQUE (user_id),
    ADD CONSTRAINT fk_students_user FOREIGN KEY (user_id) REFERENCES users (id);
