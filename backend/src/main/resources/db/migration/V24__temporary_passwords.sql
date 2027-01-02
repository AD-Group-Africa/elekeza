-- ============================================================================
-- ELEKEZA — V24 temporary passwords
-- ----------------------------------------------------------------------------
-- Accounts created or reset by a school receive a temporary password that
-- another person has seen. These columns let the server require a personal
-- password before anything else can be used, and stop an unused temporary
-- password from working forever.
--
-- Forward-only and additive. Existing accounts keep working unchanged:
-- must_change_password defaults to FALSE and the expiry is NULL.
-- ============================================================================

ALTER TABLE users ADD COLUMN must_change_password BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE users ADD COLUMN temp_password_expires_at TIMESTAMPTZ;
