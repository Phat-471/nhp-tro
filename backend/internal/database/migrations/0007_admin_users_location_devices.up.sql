-- 0007_admin_users_location_devices.up.sql
-- Adds accurate device hardware/location telemetry, deduplicates devices, and supports single-device sessions.

ALTER TABLE app_installs
    ADD COLUMN IF NOT EXISTS device_id TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS hardware TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS android_sdk INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS security_patch TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS battery_level INTEGER NOT NULL DEFAULT -1,
    ADD COLUMN IF NOT EXISTS is_charging BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS available_ram_mb INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN IF NOT EXISTS app_build_type TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS location_label TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS client_ip TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS isp TEXT NOT NULL DEFAULT '';

CREATE INDEX IF NOT EXISTS idx_app_installs_device_id ON app_installs(device_id) WHERE device_id <> '';

-- Deduplicate historical rows from the same physical device (keep the most recently active row).
DELETE FROM app_installs a
USING app_installs b
WHERE a.install_id <> b.install_id
  AND a.device_model <> ''
  AND a.device_model = b.device_model
  AND a.os_version = b.os_version
  AND a.screen_resolution = b.screen_resolution
  AND a.last_seen_at < b.last_seen_at;

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS active_session_id TEXT NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS last_login_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS last_login_device TEXT NOT NULL DEFAULT '';
