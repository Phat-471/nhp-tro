DROP TABLE IF EXISTS invoice_adjustments;

ALTER TABLE contracts
    DROP COLUMN IF EXISTS checkout_refund_amount,
    DROP COLUMN IF EXISTS checkout_unpaid_offset,
    DROP COLUMN IF EXISTS checkout_damage_fee;

ALTER TABLE maintenance_requests
    DROP COLUMN IF EXISTS photo_url;

ALTER TABLE meter_readings
    DROP COLUMN IF EXISTS meter_photo_url;

ALTER TABLE organizations
    DROP COLUMN IF EXISTS prorate_mode;
