package middleware

import (
	"testing"
	"time"
)

func TestRateLimiter_EnforcesLimitAndRecoversAfterWindow(t *testing.T) {
	rl := NewRateLimiter(3, 5*time.Minute)
	base := time.Date(2026, 12, 11, 12, 0, 0, 0, time.UTC)

	if !rl.Allow("1.2.3.4", base) {
		t.Fatal("1st request should pass")
	}
	if !rl.Allow("1.2.3.4", base.Add(10*time.Second)) {
		t.Fatal("2nd request should pass")
	}
	if !rl.Allow("1.2.3.4", base.Add(20*time.Second)) {
		t.Fatal("3rd request should pass")
	}
	if rl.Allow("1.2.3.4", base.Add(30*time.Second)) {
		t.Fatal("4th request within window should be blocked")
	}
	if !rl.Allow("5.6.7.8", base.Add(30*time.Second)) {
		t.Fatal("different IP should still pass")
	}
	if !rl.Allow("1.2.3.4", base.Add(6*time.Minute)) {
		t.Fatal("request after window expiration should pass")
	}
}
