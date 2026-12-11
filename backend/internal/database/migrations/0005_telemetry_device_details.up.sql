-- 0005_telemetry_device_details.up.sql
-- Adds non-identifying device & runtime diagnostic columns to app_installs.

ALTER TABLE app_installs
    ADD COLUMN IF NOT EXISTS network_type TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS screen_resolution TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS total_ram_mb INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS free_storage_mb INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS cpu_abi TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS timezone TEXT NOT NULL DEFAULT '';
