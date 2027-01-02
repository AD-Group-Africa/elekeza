-- ============================================================================
-- ELEKEZA — V25 learner consent and erasure evidence
-- ----------------------------------------------------------------------------
-- recorded_by: the school admin who entered a consent given on paper. NULL when
-- the guardian agreed in the app themselves. user_id stays the guardian.
-- personal_records_removed: how many rows about the person an erasure deleted
-- or blanked. A count only, never content.
-- Forward-only and additive.
-- ============================================================================

ALTER TABLE consent_records ADD COLUMN recorded_by BIGINT;
ALTER TABLE data_erasure_log ADD COLUMN personal_records_removed INT NOT NULL DEFAULT 0;
