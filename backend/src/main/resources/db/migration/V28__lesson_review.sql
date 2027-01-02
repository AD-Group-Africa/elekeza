-- ============================================================================
-- ELEKEZA - V28 a teacher checks each lesson before it is assigned
-- ----------------------------------------------------------------------------
-- NULL reviewed_at = not checked yet, so the lesson cannot be assigned.
-- Lessons learners already have, and library lessons, count as checked.
-- ============================================================================

ALTER TABLE content ADD COLUMN reviewed_at TIMESTAMP;
ALTER TABLE content ADD COLUMN reviewed_by BIGINT REFERENCES users(id) ON DELETE SET NULL;

UPDATE content SET reviewed_at = CURRENT_TIMESTAMP
WHERE family_library = TRUE OR id IN (SELECT content_id FROM lesson_progress);
