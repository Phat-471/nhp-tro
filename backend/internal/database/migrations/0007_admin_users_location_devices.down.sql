-- 0007_admin_users_location_devices.down.sql

ALTER TABLE users
    DROP COLUMN IF EXISTS last_login_device,
    DROP COLUMN IF EXISTS last_login_at,
    DROP COLUMN IF EXISTS active_session_id;

DROP INDEX IF EXISTS idx_app_installs_device_id;

ALTER TABLE app_installs
    DROP COLUMN IF EXISTS isp,
    DROP COLUMN IF EXISTS client_ip,
    DROP COLUMN IF EXISTS location_label,
    DROP COLUMN IF EXISTS app_build_type,
    DROP COLUMN IF EXISTS available_ram_mb,
    DROP COLUMN IF EXISTS is_charging,
    DROP COLUMN IF EXISTS battery_level,
    DROP COLUMN IF EXISTS security_patch,
    DROP COLUMN IF EXISTS android_sdk,
    DROP COLUMN IF EXISTS hardware,
    DROP COLUMN IF EXISTS device_id;
