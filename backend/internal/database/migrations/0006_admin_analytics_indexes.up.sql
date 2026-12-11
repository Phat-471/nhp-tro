-- 0006_admin_analytics_indexes.up.sql
-- Indexes to keep Admin Console queries fast on 0.5 vCPU / 1 GB RAM VPS.

CREATE INDEX IF NOT EXISTS idx_app_events_install_created ON app_events(install_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_app_installs_network_version ON app_installs(network_type, app_version_code);
CREATE INDEX IF NOT EXISTS idx_organizations_created_at ON organizations(created_at DESC);
