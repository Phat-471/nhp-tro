package auth

import (
	"errors"
	"testing"
	"time"
)

func TestSignAndVerifyToken(t *testing.T) {
	secret := "test_secret_at_least_16_chars"
	token, err := SignToken(secret, "user-1", "org-1", "owner", time.Hour)
	if err != nil {
		t.Fatalf("SignToken failed: %v", err)
	}

	claims, err := VerifyToken(secret, token)
	if err != nil {
		t.Fatalf("VerifyToken failed: %v", err)
	}
	if claims.UserID != "user-1" || claims.OrganizationID != "org-1" || claims.Role != "owner" {
		t.Fatalf("unexpected claims: %+v", claims)
	}

	sToken, err := SignSessionToken(secret, "user-1", "org-1", "owner", "sess-abc-123", time.Hour)
	if err != nil {
		t.Fatalf("SignSessionToken failed: %v", err)
	}
	sClaims, err := VerifyToken(secret, sToken)
	if err != nil || sClaims.SessionID != "sess-abc-123" {
		t.Fatalf("expected session id sid, got %+v err=%v", sClaims, err)
	}
}

func TestVerifyToken_Expired(t *testing.T) {
	secret := "test_secret_at_least_16_chars"
	token, err := SignToken(secret, "user-1", "org-1", "owner", -time.Minute)
	if err != nil {
		t.Fatalf("SignToken failed: %v", err)
	}

	_, err = VerifyToken(secret, token)
	if !errors.Is(err, ErrExpiredToken) {
		t.Fatalf("expected ErrExpiredToken, got %v", err)
	}
}

func TestVerifyToken_WrongSecret(t *testing.T) {
	token, err := SignToken("secret_one_123456", "user-1", "org-1", "owner", time.Hour)
	if err != nil {
		t.Fatalf("SignToken failed: %v", err)
	}

	_, err = VerifyToken("secret_two_123456", token)
	if !errors.Is(err, ErrInvalidToken) {
		t.Fatalf("expected ErrInvalidToken, got %v", err)
	}
}
