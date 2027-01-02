-- ============================================================================
-- ELEKEZA — V27 subscriptions paid by M-Pesa
-- ----------------------------------------------------------------------------
-- A subscription belongs to one school OR to one child added by a parent.
-- "Active", "grace" and "ended" are worked out from current_period_end, never
-- stored, so they cannot go stale.
-- Prices live in billing_plans and are changed in the platform admin screen.
-- ============================================================================

ALTER TABLE billing_plans ADD COLUMN audience VARCHAR(10) NOT NULL DEFAULT 'SCHOOL';
ALTER TABLE billing_plans ADD COLUMN price_term NUMERIC(12,2) NOT NULL DEFAULT 0;
ALTER TABLE billing_plans ADD COLUMN extra_learner_price NUMERIC(12,2) NOT NULL DEFAULT 0;
ALTER TABLE billing_plans ADD CONSTRAINT ck_plan_audience CHECK (audience IN ('SCHOOL','FAMILY'));

-- The first draft prices were never sold.
UPDATE billing_plans SET active = FALSE WHERE code IN ('STARTER','GROWTH','SCHOOL');

INSERT INTO billing_plans (code, name, audience, max_students, max_teachers, price_monthly, price_term, extra_learner_price)
VALUES ('SCHOOL_SMALL',  'Small school',  'SCHOOL', 60,  0, 0,   18000, 0),
       ('SCHOOL_MEDIUM', 'Medium school', 'SCHOOL', 200, 0, 0,   40000, 0),
       ('SCHOOL_LARGE',  'Large school',  'SCHOOL', 500, 0, 0,   80000, 160),
       ('FAMILY',        'Family',        'FAMILY', 1,   0, 300, 1000,  0);

-- This constraint would refuse a second cancelled subscription for one school.
ALTER TABLE billing_subscriptions DROP CONSTRAINT uq_sub_institution_active;
ALTER TABLE billing_subscriptions ALTER COLUMN institution_id DROP NOT NULL;
ALTER TABLE billing_subscriptions ADD COLUMN learner_id BIGINT REFERENCES users(id) ON DELETE CASCADE;
ALTER TABLE billing_subscriptions ADD COLUMN last_reminder VARCHAR(40);
ALTER TABLE billing_subscriptions ADD CONSTRAINT ck_sub_one_owner
    CHECK ((institution_id IS NULL) <> (learner_id IS NULL));
-- Subscriptions started by the old code were never paid for.
UPDATE billing_subscriptions SET status = 'CANCELLED', cancelled_at = NOW() WHERE status <> 'CANCELLED';
CREATE UNIQUE INDEX ux_sub_school  ON billing_subscriptions(institution_id) WHERE status <> 'CANCELLED';
CREATE UNIQUE INDEX ux_sub_learner ON billing_subscriptions(learner_id)     WHERE status <> 'CANCELLED';

ALTER TABLE billing_invoices ALTER COLUMN institution_id DROP NOT NULL;
ALTER TABLE billing_invoices ADD COLUMN learner_id BIGINT REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE billing_invoices ADD COLUMN payer_id BIGINT REFERENCES users(id) ON DELETE SET NULL;
ALTER TABLE billing_invoices ADD COLUMN plan_id BIGINT REFERENCES billing_plans(id) ON DELETE RESTRICT;
ALTER TABLE billing_invoices ADD COLUMN months INT NOT NULL DEFAULT 0;
ALTER TABLE billing_invoices ADD COLUMN learner_count INT NOT NULL DEFAULT 0;
ALTER TABLE billing_invoices ADD COLUMN checkout_request_id VARCHAR(100);
ALTER TABLE billing_invoices ADD COLUMN mpesa_receipt VARCHAR(100);
CREATE UNIQUE INDEX ux_billing_invoice_checkout ON billing_invoices(checkout_request_id) WHERE checkout_request_id IS NOT NULL;
CREATE INDEX idx_billing_invoices_learner ON billing_invoices(learner_id, status);

-- Lessons a teacher has checked, offered to children who have no school here.
ALTER TABLE content ADD COLUMN family_library BOOLEAN NOT NULL DEFAULT FALSE;
