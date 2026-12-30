-- ============================================================================
-- V23 — SMS delivery ledger, AI usage observability, platform admin controls
-- ----------------------------------------------------------------------------
-- Additive only: every new table is new and every new column is nullable or
-- defaulted, so existing rows and queries are unchanged.
--   * sms_deliveries       structured SMS records (masked recipient, retry,
--                          idempotency, delivery-report callback state)
--   * email_deliveries     structured email send records for admin visibility
--   * ai_usage_records     per-call AI usage/latency/error accounting
--   * ai_usage_quotas      per-school (or global, institution_id NULL) quotas
--   * payment_reconciliation_events  operator queue for unknown/mismatched callbacks
--   * institutions.status  PENDING_APPROVAL / APPROVED / SUSPENDED workflow
--   * content content_type / file_size  stored-file metadata
-- ============================================================================

ALTER TABLE institutions ADD COLUMN status VARCHAR(30) NOT NULL DEFAULT 'APPROVED';
ALTER TABLE institutions ADD COLUMN suspended_reason VARCHAR(255);
ALTER TABLE institutions ADD COLUMN approved_at TIMESTAMPTZ;
ALTER TABLE institutions ADD COLUMN approved_by BIGINT;

ALTER TABLE content ADD COLUMN content_type VARCHAR(150);
ALTER TABLE content ADD COLUMN file_size BIGINT;

CREATE TABLE sms_deliveries (
    id                  BIGSERIAL PRIMARY KEY,
    institution_id      BIGINT,
    user_id             BIGINT,
    idempotency_key     VARCHAR(255) UNIQUE,
    recipient           VARCHAR(32)  NOT NULL,
    recipient_masked    VARCHAR(40)  NOT NULL,
    recipient_hash      VARCHAR(64)  NOT NULL,
    message             TEXT         NOT NULL,
    provider            VARCHAR(40)  NOT NULL,
    provider_message_id VARCHAR(255),
    status              VARCHAR(20)  NOT NULL DEFAULT 'QUEUED',
    error_category      VARCHAR(40),
    last_error          VARCHAR(500),
    attempts            INT          NOT NULL DEFAULT 0,
    max_attempts        INT          NOT NULL DEFAULT 4,
    next_attempt_at     TIMESTAMPTZ,
    delivered_at        TIMESTAMPTZ,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_sms_deliveries_institution ON sms_deliveries(institution_id, created_at);
CREATE INDEX idx_sms_deliveries_status ON sms_deliveries(status, next_attempt_at);
CREATE INDEX idx_sms_deliveries_provider_msg ON sms_deliveries(provider_message_id);
CREATE INDEX idx_sms_deliveries_recipient_hash ON sms_deliveries(recipient_hash, created_at);

CREATE TABLE email_deliveries (
    id              BIGSERIAL PRIMARY KEY,
    institution_id  BIGINT,
    user_id         BIGINT,
    recipient_masked VARCHAR(120) NOT NULL,
    subject         VARCHAR(255) NOT NULL,
    provider        VARCHAR(40)  NOT NULL,
    status          VARCHAR(20)  NOT NULL,
    error_message   VARCHAR(500),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_email_deliveries_created ON email_deliveries(created_at);

CREATE TABLE ai_usage_records (
    id                 BIGSERIAL PRIMARY KEY,
    institution_id     BIGINT,
    user_id            BIGINT,
    module             VARCHAR(60)  NOT NULL DEFAULT 'AI',
    provider           VARCHAR(40)  NOT NULL,
    model              VARCHAR(120),
    endpoint           VARCHAR(120),
    success            BOOLEAN      NOT NULL DEFAULT TRUE,
    error_category     VARCHAR(40)  NOT NULL DEFAULT 'NONE',
    http_status        INT,
    latency_ms         BIGINT       NOT NULL DEFAULT 0,
    input_tokens       BIGINT,
    output_tokens      BIGINT,
    usage_reported     BOOLEAN      NOT NULL DEFAULT FALSE,
    estimated_cost_usd DOUBLE PRECISION,
    fallback           BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at         TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_ai_usage_created ON ai_usage_records(created_at);
CREATE INDEX idx_ai_usage_institution ON ai_usage_records(institution_id, created_at);
CREATE INDEX idx_ai_usage_user ON ai_usage_records(user_id, created_at);
CREATE INDEX idx_ai_usage_provider_model ON ai_usage_records(provider, model);
CREATE INDEX idx_ai_usage_module ON ai_usage_records(module);

CREATE TABLE ai_usage_quotas (
    id                  BIGSERIAL PRIMARY KEY,
    institution_id      BIGINT UNIQUE,
    daily_request_limit INT,
    monthly_token_limit BIGINT,
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_by          BIGINT
);

CREATE TABLE payment_reconciliation_events (
    id                  BIGSERIAL PRIMARY KEY,
    reference_key       VARCHAR(255) NOT NULL UNIQUE,
    checkout_request_id VARCHAR(255),
    merchant_request_id VARCHAR(255),
    phone_masked        VARCHAR(40),
    amount              DOUBLE PRECISION,
    account_reference   VARCHAR(255),
    reason              VARCHAR(60)  NOT NULL,
    detail              TEXT,
    status              VARCHAR(20)  NOT NULL DEFAULT 'OPEN',
    resolution_note     VARCHAR(500),
    resolved_by         BIGINT,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    resolved_at         TIMESTAMPTZ
);
CREATE INDEX idx_recon_events_status ON payment_reconciliation_events(status, created_at);
CREATE INDEX idx_recon_events_checkout ON payment_reconciliation_events(checkout_request_id);
