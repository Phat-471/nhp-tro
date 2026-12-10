-- 0004_app_releases_telemetry.up.sql
-- App release distribution and privacy-preserving anonymous telemetry.

CREATE TABLE IF NOT EXISTS app_releases (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    version_code INTEGER NOT NULL UNIQUE CHECK (version_code > 0),
    version_name TEXT NOT NULL,
    download_url TEXT NOT NULL,
    sha256 TEXT NOT NULL DEFAULT '',
    release_notes TEXT NOT NULL DEFAULT '',
    is_mandatory BOOLEAN NOT NULL DEFAULT FALSE,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS app_installs (
    install_id UUID PRIMARY KEY,
    app_version_code INTEGER NOT NULL CHECK (app_version_code > 0),
    app_version_name TEXT NOT NULL,
    device_model TEXT NOT NULL DEFAULT '',
    os_version TEXT NOT NULL DEFAULT '',
    locale TEXT NOT NULL DEFAULT 'vi-VN',
    first_seen_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    last_seen_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    launch_count INTEGER NOT NULL DEFAULT 1
);

CREATE TABLE IF NOT EXISTS app_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    install_id UUID NOT NULL REFERENCES app_installs(install_id) ON DELETE CASCADE,
    event_type TEXT NOT NULL CHECK (event_type IN ('install', 'app_open', 'download_apk', 'update_started', 'error')),
    app_version_code INTEGER NOT NULL CHECK (app_version_code > 0),
    detail TEXT NOT NULL DEFAULT '',
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_app_releases_active_version ON app_releases(is_active, version_code DESC);
CREATE INDEX IF NOT EXISTS idx_app_installs_last_seen ON app_installs(last_seen_at DESC);
CREATE INDEX IF NOT EXISTS idx_app_installs_version ON app_installs(app_version_code);
CREATE INDEX IF NOT EXISTS idx_app_events_type_created ON app_events(event_type, created_at DESC);
