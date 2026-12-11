-- Phase 2: media attachments, prorate mode, invoice adjustments, and detailed checkout deposit audit

ALTER TABLE organizations
    ADD COLUMN IF NOT EXISTS prorate_mode TEXT NOT NULL DEFAULT 'full_month';

ALTER TABLE meter_readings
    ADD COLUMN IF NOT EXISTS meter_photo_url TEXT NOT NULL DEFAULT '';

ALTER TABLE maintenance_requests
    ADD COLUMN IF NOT EXISTS photo_url TEXT NOT NULL DEFAULT '';

ALTER TABLE contracts
    ADD COLUMN IF NOT EXISTS checkout_damage_fee BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS checkout_unpaid_offset BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS checkout_refund_amount BIGINT NOT NULL DEFAULT 0;

CREATE TABLE IF NOT EXISTS invoice_adjustments (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    invoice_id      UUID NOT NULL REFERENCES invoices(id) ON DELETE CASCADE,
    delta_amount    BIGINT NOT NULL CHECK (delta_amount <> 0),
    reason          TEXT NOT NULL DEFAULT '',
    created_by      UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_invoice_adjustments_invoice_id
    ON invoice_adjustments(invoice_id, created_at DESC);
