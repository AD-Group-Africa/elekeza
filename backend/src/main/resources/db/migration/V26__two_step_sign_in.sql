-- ============================================================================
-- ELEKEZA — V26 two-step sign-in for platform administrators
-- ----------------------------------------------------------------------------
-- totp_secret is encrypted by the application (MfaSecretCipher), never plain.
-- totp_last_step stops a code from being used twice.
-- Recovery codes are stored as SHA-256 hashes and work once each.
-- Forward-only and additive: nobody has two-step sign-in until they turn it on.
-- ============================================================================

ALTER TABLE users ADD COLUMN totp_secret VARCHAR(255);
ALTER TABLE users ADD COLUMN totp_enabled BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE users ADD COLUMN totp_last_step BIGINT;

CREATE TABLE mfa_recovery_codes (
    id         BIGSERIAL PRIMARY KEY,
    user_id    BIGINT      NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    code_hash  VARCHAR(64) NOT NULL,
    used_at    TIMESTAMPTZ
);
CREATE INDEX idx_mfa_recovery_user ON mfa_recovery_codes(user_id);
