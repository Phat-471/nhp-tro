-- 0005_telemetry_device_details.down.sql

ALTER TABLE app_installs
    DROP COLUMN IF EXISTS network_type,
    DROP COLUMN IF EXISTS screen_resolution,
    DROP COLUMN IF EXISTS total_ram_mb,
    DROP COLUMN IF EXISTS free_storage_mb,
    DROP COLUMN IF EXISTS cpu_abi,
    DROP COLUMN IF EXISTS timezone;
