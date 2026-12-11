package middleware

import (
	"context"
	"net/http"
	"strings"

	"github.com/jackc/pgx/v5/pgxpool"
	"github.com/roomcare/backend/internal/auth"
	"github.com/roomcare/backend/internal/httpx"
)

type contextKey string

const claimsContextKey contextKey = "auth_claims"

// RequireAuth validates Bearer JWT tokens and injects authenticated claims into request context.
func RequireAuth(jwtSecret string, next http.Handler) http.Handler {
	return RequireActiveSession(jwtSecret, nil, next)
}

// RequireActiveSession validates JWT tokens and enforces single-device active_session_id when db is provided.
func RequireActiveSession(jwtSecret string, db *pgxpool.Pool, next http.Handler) http.Handler {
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

		if db != nil {
			var activeSessionID string
			var isActive bool
			if err := db.QueryRow(r.Context(), `SELECT active_session_id, is_active FROM users WHERE id = $1`, claims.UserID).Scan(&activeSessionID, &isActive); err != nil {
				httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Tài khoản không còn hợp lệ")
				return
			}
			if !isActive {
				httpx.WriteError(w, http.StatusUnauthorized, "ACCOUNT_DISABLED", "Tài khoản đã bị khóa bởi quản trị viên")
				return
			}
			if activeSessionID == "" || (claims.SessionID != "" && claims.SessionID != activeSessionID) {
				httpx.WriteError(w, http.StatusUnauthorized, "SESSION_REPLACED", "Tài khoản đã đăng nhập trên thiết bị khác hoặc đã bị đăng xuất")
				return
			}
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
