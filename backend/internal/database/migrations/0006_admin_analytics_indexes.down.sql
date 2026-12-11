-- 0006_admin_analytics_indexes.down.sql

DROP INDEX IF EXISTS idx_organizations_created_at;
DROP INDEX IF EXISTS idx_app_installs_network_version;
DROP INDEX IF NOT EXISTS idx_app_events_install_created;
