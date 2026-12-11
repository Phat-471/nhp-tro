package middleware

import (
	"net"
	"net/http"
	"strings"
	"sync"
	"time"

	"github.com/roomcare/backend/internal/httpx"
)

// RateLimiter implements a lightweight sliding-window IP rate limiter suitable for low-RAM VPS.
type RateLimiter struct {
	mu          sync.Mutex
	maxRequests int
	window      time.Duration
	hits        map[string][]time.Time
	lastCleanup time.Time
}

func NewRateLimiter(maxRequests int, window time.Duration) *RateLimiter {
	return &RateLimiter{
		maxRequests: maxRequests,
		window:      window,
		hits:        make(map[string][]time.Time),
		lastCleanup: time.Now(),
	}
}

func (rl *RateLimiter) Allow(ip string, now time.Time) bool {
	if rl.maxRequests <= 0 || rl.window <= 0 {
		return true
	}
	rl.mu.Lock()
	defer rl.mu.Unlock()

	cutoff := now.Add(-rl.window)
	if now.Sub(rl.lastCleanup) > rl.window {
		for k, times := range rl.hits {
			kept := filterRecent(times, cutoff)
			if len(kept) == 0 {
				delete(rl.hits, k)
			} else {
				rl.hits[k] = kept
			}
		}
		rl.lastCleanup = now
	}

	recent := filterRecent(rl.hits[ip], cutoff)
	if len(recent) >= rl.maxRequests {
		rl.hits[ip] = recent
		return false
	}
	rl.hits[ip] = append(recent, now)
	return true
}

func (rl *RateLimiter) Middleware(next http.HandlerFunc) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		ip := extractClientIP(r)
		if !rl.Allow(ip, time.Now()) {
			httpx.WriteError(w, http.StatusTooManyRequests, "RATE_LIMITED", "Thao tác quá nhanh. Vui lòng thử lại sau vài phút.")
			return
		}
		next(w, r)
	}
}

func filterRecent(times []time.Time, cutoff time.Time) []time.Time {
	if len(times) == 0 {
		return nil
	}
	idx := 0
	for idx < len(times) && times[idx].Before(cutoff) {
		idx++
	}
	if idx >= len(times) {
		return nil
	}
	return times[idx:]
}

func extractClientIP(r *http.Request) string {
	if xff := strings.TrimSpace(r.Header.Get("X-Forwarded-For")); xff != "" {
		first := strings.TrimSpace(strings.Split(xff, ",")[0])
		if first != "" {
			return first
		}
	}
	if xri := strings.TrimSpace(r.Header.Get("X-Real-IP")); xri != "" {
		return xri
	}
	host, _, err := net.SplitHostPort(strings.TrimSpace(r.RemoteAddr))
	if err == nil && host != "" {
		return host
	}
	return strings.TrimSpace(r.RemoteAddr)
}
