package config

import (
	"errors"
	"os"
)

// Config holds runtime settings loaded from environment variables.
type Config struct {
	AppEnv        string
	APIPort       string
	DatabaseURL   string
	JWTSecret     string
	AdminToken    string
	APKStorageDir string
}

// Load reads configuration from environment variables and validates required secrets.
func Load() (Config, error) {
	cfg := Config{
		AppEnv:        getEnvOrDefault("APP_ENV", "development"),
		APIPort:       getEnvOrDefault("API_PORT", "8080"),
		DatabaseURL:   os.Getenv("DATABASE_URL"),
		JWTSecret:     os.Getenv("JWT_SECRET"),
		AdminToken:    os.Getenv("ADMIN_TOKEN"),
		APKStorageDir: getEnvOrDefault("APK_STORAGE_DIR", "/var/lib/roomcare/apk"),
	}

	if cfg.DatabaseURL == "" {
		return Config{}, errors.New("DATABASE_URL is required")
	}
	if len(cfg.JWTSecret) < 16 {
		return Config{}, errors.New("JWT_SECRET must be at least 16 characters")
	}

	return cfg, nil
}

func getEnvOrDefault(key, fallback string) string {
	if val := os.Getenv(key); val != "" {
		return val
	}
	return fallback
}
