package middleware

import (
	"context"
	"net/http"
	"strings"

	"github.com/roomcare/backend/internal/auth"
	"github.com/roomcare/backend/internal/httpx"
)

type contextKey string

const claimsContextKey contextKey = "auth_claims"

// RequireAuth validates Bearer JWT tokens and injects authenticated claims into request context.
func RequireAuth(jwtSecret string, next http.Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		header := r.Header.Get("Authorization")
		if !strings.HasPrefix(header, "Bearer ") {
			httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu token xác thực")
			return
		}

		token := strings.TrimSpace(strings.TrimPrefix(header, "Bearer "))
		claims, err := auth.VerifyToken(jwtSecret, token)
		if err != nil {
			httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Phiên đăng nhập không hợp lệ hoặc đã hết hạn")
			return
		}

		ctx := context.WithValue(r.Context(), claimsContextKey, claims)
		next.ServeHTTP(w, r.WithContext(ctx))
	})
}

// ClaimsFromContext retrieves verified auth claims from request context.
func ClaimsFromContext(ctx context.Context) (auth.Claims, bool) {
	claims, ok := ctx.Value(claimsContextKey).(auth.Claims)
	return claims, ok
}
