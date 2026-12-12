-- V11: per-user session generation (issue #39).
-- Tokens carry the generation they were issued at. Raising it (password change, future "log out everywhere",
-- withdrawal) invalidates every existing refresh and access token at once.
-- Source of truth is this column; Redis key auth:gen:{userId} is a cache filled from it.
ALTER TABLE users
    ADD COLUMN session_generation BIGINT NOT NULL DEFAULT 0 AFTER email_verified_at;
