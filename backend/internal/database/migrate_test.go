package database

import (
	"io/fs"
	"sort"
	"strings"
	"testing"
)

func TestEmbeddedMigrationsAreOrderedAndPresent(t *testing.T) {
	entries, err := fs.Glob(migrationsFS, "migrations/*.up.sql")
	if err != nil {
		t.Fatalf("glob migrations: %v", err)
	}
	sort.Strings(entries)
	if len(entries) < 4 {
		t.Fatalf("expected at least 4 up migrations, got %d (%v)", len(entries), entries)
	}
	if !strings.HasSuffix(entries[0], "0001_init_core.up.sql") {
		t.Fatalf("unexpected first migration: %s", entries[0])
	}

	cleaned := prepareMigrationSQL("CREATE EXTENSION IF NOT EXISTS pgcrypto;\nCREATE TABLE organizations ();", true)
	if strings.Contains(cleaned, "pgcrypto") {
		t.Fatalf("expected pgcrypto extension statement stripped when gen_random_uuid is built-in")
	}
}
