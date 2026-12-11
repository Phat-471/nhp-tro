package database

import (
	"context"
	"embed"
	"fmt"
	"io/fs"
	"log/slog"
	"sort"
	"strings"

	"github.com/jackc/pgx/v5/pgxpool"
)

//go:embed migrations/*.up.sql
var migrationsFS embed.FS

var signatureTables = map[string]string{
	"0001_init_core.up.sql":                "organizations",
	"0002_billing.up.sql":                  "services",
	"0003_complete_mvp.up.sql":             "room_members",
	"0004_app_releases_telemetry.up.sql":   "app_releases",
}

// Migrate applies any unapplied embedded *.up.sql migrations in order.
func Migrate(ctx context.Context, db *pgxpool.Pool, logger *slog.Logger) error {
	if _, err := db.Exec(ctx, `
		CREATE TABLE IF NOT EXISTS schema_migrations (
			version    TEXT PRIMARY KEY,
			applied_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
		)
	`); err != nil {
		return fmt.Errorf("create schema_migrations: %w", err)
	}

	entries, err := fs.Glob(migrationsFS, "migrations/*.up.sql")
	if err != nil {
		return fmt.Errorf("list embedded migrations: %w", err)
	}
	sort.Strings(entries)

	var genUUIDWorks bool
	if err := db.QueryRow(ctx, `SELECT gen_random_uuid()::text`).Scan(new(string)); err == nil {
		genUUIDWorks = true
	}

	for _, entryPath := range entries {
		name := strings.TrimPrefix(entryPath, "migrations/")

		var exists bool
		if err := db.QueryRow(ctx, `SELECT EXISTS (SELECT 1 FROM schema_migrations WHERE version = $1)`, name).Scan(&exists); err != nil {
			return fmt.Errorf("check migration %s: %w", name, err)
		}
		if exists {
			continue
		}

		if sigTable, ok := signatureTables[name]; ok {
			var reg *string
			if err := db.QueryRow(ctx, `SELECT to_regclass($1)::text`, "public."+sigTable).Scan(&reg); err != nil {
				return fmt.Errorf("check table %s for %s: %w", sigTable, name, err)
			}
			if reg != nil && *reg != "" {
				if _, err := db.Exec(ctx, `INSERT INTO schema_migrations (version) VALUES ($1) ON CONFLICT DO NOTHING`, name); err != nil {
					return fmt.Errorf("record existing migration %s: %w", name, err)
				}
				if logger != nil {
					logger.Info("recorded pre-existing migration", "version", name)
				}
				continue
			}
		}

		rawBytes, err := migrationsFS.ReadFile(entryPath)
		if err != nil {
			return fmt.Errorf("read migration %s: %w", name, err)
		}
		sqlText := prepareMigrationSQL(string(rawBytes), genUUIDWorks)

		tx, err := db.Begin(ctx)
		if err != nil {
			return fmt.Errorf("begin migration %s: %w", name, err)
		}
		if _, err := tx.Exec(ctx, sqlText); err != nil {
			_ = tx.Rollback(ctx)
			return fmt.Errorf("execute migration %s: %w", name, err)
		}
		if _, err := tx.Exec(ctx, `INSERT INTO schema_migrations (version) VALUES ($1) ON CONFLICT DO NOTHING`, name); err != nil {
			_ = tx.Rollback(ctx)
			return fmt.Errorf("mark migration %s applied: %w", name, err)
		}
		if err := tx.Commit(ctx); err != nil {
			return fmt.Errorf("commit migration %s: %w", name, err)
		}
		if logger != nil {
			logger.Info("applied migration", "version", name)
		}
	}

	return nil
}

func prepareMigrationSQL(sqlText string, genUUIDBuiltIn bool) string {
	if !genUUIDBuiltIn {
		return sqlText
	}
	// PostgreSQL 13+ provides gen_random_uuid() in core; skipping pgcrypto allows non-superuser DB roles.
	return strings.ReplaceAll(sqlText, "CREATE EXTENSION IF NOT EXISTS pgcrypto;", "")
}
