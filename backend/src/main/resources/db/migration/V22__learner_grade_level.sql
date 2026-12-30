-- ============================================================================
-- ELEKEZA — V22 learner grade level
-- ----------------------------------------------------------------------------
-- The CSV learner import has always accepted a `grade` column but discarded it,
-- so every imported learner had a null grade and the roster could not group or
-- report by grade. This migration adds the missing storage.
--
-- Forward-only and additive: the column is nullable, so existing rows and
-- existing clients keep working. No backfill is attempted because the value is
-- not recoverable from historical imports.
-- ============================================================================

ALTER TABLE learner_profiles ADD COLUMN grade_level VARCHAR(20);
