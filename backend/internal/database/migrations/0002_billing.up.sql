-- RoomCare Billing Schema (Phase 2)
-- All monetary values are stored as integer VND (BIGINT).

CREATE TABLE services (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    name            TEXT NOT NULL,
    pricing_mode    TEXT NOT NULL CHECK (pricing_mode IN ('per_room', 'per_person', 'per_quantity')),
    unit_price      BIGINT NOT NULL CHECK (unit_price >= 0),
    is_active       BOOLEAN NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (organization_id, name)
);

CREATE TABLE contract_services (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id     UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    contract_id         UUID NOT NULL REFERENCES contracts(id) ON DELETE CASCADE,
    service_id          UUID NOT NULL REFERENCES services(id) ON DELETE RESTRICT,
    quantity            INT NOT NULL DEFAULT 1 CHECK (quantity >= 0),
    unit_price_override BIGINT CHECK (unit_price_override IS NULL OR unit_price_override >= 0),
    UNIQUE (contract_id, service_id)
);

CREATE TABLE meter_readings (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    room_id         UUID NOT NULL REFERENCES rooms(id) ON DELETE RESTRICT,
    billing_period  TEXT NOT NULL, -- format: YYYY-MM
    electricity_old INT NOT NULL DEFAULT 0 CHECK (electricity_old >= 0),
    electricity_new INT NOT NULL DEFAULT 0 CHECK (electricity_new >= electricity_old),
    water_old       INT NOT NULL DEFAULT 0 CHECK (water_old >= 0),
    water_new       INT NOT NULL DEFAULT 0 CHECK (water_new >= water_old),
    recorded_by     UUID REFERENCES users(id) ON DELETE SET NULL,
    recorded_at     TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (room_id, billing_period)
);

CREATE INDEX idx_meter_readings_org_period ON meter_readings(organization_id, billing_period);

CREATE TABLE invoices (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    contract_id     UUID NOT NULL REFERENCES contracts(id) ON DELETE RESTRICT,
    room_id         UUID NOT NULL REFERENCES rooms(id) ON DELETE RESTRICT,
    billing_period  TEXT NOT NULL, -- format: YYYY-MM
    total_amount    BIGINT NOT NULL CHECK (total_amount >= 0),
    paid_amount     BIGINT NOT NULL DEFAULT 0 CHECK (paid_amount >= 0),
    status          TEXT NOT NULL DEFAULT 'issued' CHECK (status IN ('issued', 'pending_review', 'partial', 'paid', 'cancelled')),
    qr_payload      TEXT NOT NULL DEFAULT '',
    idempotency_key TEXT NOT NULL,
    issued_by       UUID REFERENCES users(id) ON DELETE SET NULL,
    issued_at       TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (contract_id, billing_period),
    UNIQUE (organization_id, idempotency_key)
);

CREATE INDEX idx_invoices_org_period_status ON invoices(organization_id, billing_period, status);

CREATE TABLE invoice_items (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    invoice_id  UUID NOT NULL REFERENCES invoices(id) ON DELETE CASCADE,
    item_type   TEXT NOT NULL CHECK (item_type IN ('rent', 'electricity', 'water', 'service')),
    name        TEXT NOT NULL,
    quantity    INT NOT NULL CHECK (quantity >= 0),
    unit_price  BIGINT NOT NULL CHECK (unit_price >= 0),
    amount      BIGINT NOT NULL CHECK (amount >= 0)
);

CREATE INDEX idx_invoice_items_invoice_id ON invoice_items(invoice_id);

CREATE TABLE payments (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organization_id UUID NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    invoice_id      UUID NOT NULL REFERENCES invoices(id) ON DELETE RESTRICT,
    amount          BIGINT NOT NULL CHECK (amount > 0),
    method          TEXT NOT NULL CHECK (method IN ('cash', 'bank_transfer')),
    status          TEXT NOT NULL DEFAULT 'pending_review' CHECK (status IN ('pending_review', 'approved', 'rejected')),
    proof_image_url TEXT NOT NULL DEFAULT '',
    note            TEXT NOT NULL DEFAULT '',
    idempotency_key TEXT NOT NULL,
    submitted_by    UUID REFERENCES users(id) ON DELETE SET NULL,
    approved_by     UUID REFERENCES users(id) ON DELETE SET NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    approved_at     TIMESTAMPTZ,
    UNIQUE (organization_id, idempotency_key)
);

CREATE INDEX idx_payments_org_invoice ON payments(organization_id, invoice_id);
