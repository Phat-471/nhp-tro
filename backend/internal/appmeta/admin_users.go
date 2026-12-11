package appmeta

import (
	"net/http"
	"strings"

	"github.com/roomcare/backend/internal/auth"
	"github.com/roomcare/backend/internal/httpx"
)

type AdminUserRow struct {
	ID               string `json:"id"`
	FullName         string `json:"full_name"`
	Phone            string `json:"phone"`
	Role             string `json:"role"`
	OrgName          string `json:"org_name"`
	IsActive         bool   `json:"is_active"`
	HasActiveSession bool   `json:"has_active_session"`
	LastLoginDevice  string `json:"last_login_device"`
	LastLoginAt      string `json:"last_login_at"`
	CreatedAt        string `json:"created_at"`
}

// ListUsers returns paginated user accounts with org, role, status, and single-device session info.
func (h *Handler) ListUsers(w http.ResponseWriter, r *http.Request) {
	page, limit, offset := parsePageLimit(r)
	q := strings.TrimSpace(r.URL.Query().Get("q"))
	role := strings.TrimSpace(r.URL.Query().Get("role"))

	var total int
	if err := h.db.QueryRow(r.Context(), `
		SELECT COUNT(*)
		FROM users u
		LEFT JOIN memberships m ON m.user_id = u.id
		WHERE ($1 = '' OR u.full_name ILIKE '%' || $1 || '%' OR u.phone ILIKE '%' || $1 || '%')
		  AND ($2 = '' OR m.role = $2)
	`, q, role).Scan(&total); err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể đếm danh sách người dùng")
		return
	}

	rows, err := h.db.Query(r.Context(), `
		SELECT
			u.id::text,
			u.full_name,
			u.phone,
			COALESCE(m.role, ''),
			COALESCE(o.name, ''),
			u.is_active,
			(u.active_session_id <> ''),
			u.last_login_device,
			COALESCE(to_char(u.last_login_at AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"'), ''),
			to_char(u.created_at AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
		FROM users u
		LEFT JOIN memberships m ON m.user_id = u.id
		LEFT JOIN organizations o ON o.id = m.organization_id
		WHERE ($1 = '' OR u.full_name ILIKE '%' || $1 || '%' OR u.phone ILIKE '%' || $1 || '%')
		  AND ($2 = '' OR m.role = $2)
		ORDER BY COALESCE(u.last_login_at, u.created_at) DESC
		LIMIT $3 OFFSET $4
	`, q, role, limit, offset)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tải danh sách người dùng")
		return
	}
	defer rows.Close()

	items := make([]AdminUserRow, 0)
	for rows.Next() {
		var u AdminUserRow
		if rows.Scan(
			&u.ID, &u.FullName, &u.Phone, &u.Role, &u.OrgName,
			&u.IsActive, &u.HasActiveSession, &u.LastLoginDevice, &u.LastLoginAt, &u.CreatedAt,
		) == nil {
			items = append(items, u)
		}
	}
	httpx.WriteJSON(w, http.StatusOK, map[string]any{
		"items": items,
		"total": total,
		"page":  page,
		"limit": limit,
	})
}

// UpdateUserStatus locks or unlocks a user account and clears its active session when locking.
func (h *Handler) UpdateUserStatus(w http.ResponseWriter, r *http.Request) {
	userID := strings.TrimSpace(r.PathValue("id"))
	if len(userID) != 36 {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "ID người dùng không hợp lệ")
		return
	}
	var req struct {
		IsActive bool `json:"is_active"`
	}
	if err := httpx.DecodeJSON(r, &req); err != nil {
		httpx.WriteError(w, http.StatusBadRequest, "INVALID_JSON", "Dữ liệu JSON không hợp lệ")
		return
	}

	tag, err := h.db.Exec(r.Context(), `
		UPDATE users
		SET is_active = $2,
		    active_session_id = CASE WHEN $2 = FALSE THEN '' ELSE active_session_id END,
		    updated_at = NOW()
		WHERE id = $1::uuid
	`, userID, req.IsActive)
	if err != nil || tag.RowsAffected() == 0 {
		httpx.WriteError(w, http.StatusNotFound, "NOT_FOUND", "Không tìm thấy người dùng")
		return
	}
	httpx.WriteJSON(w, http.StatusOK, map[string]any{"id": userID, "is_active": req.IsActive})
}

// ForceLogoutUser invalidates the user's current active device session immediately.
func (h *Handler) ForceLogoutUser(w http.ResponseWriter, r *http.Request) {
	userID := strings.TrimSpace(r.PathValue("id"))
	if len(userID) != 36 {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "ID người dùng không hợp lệ")
		return
	}
	tag, err := h.db.Exec(r.Context(), `
		UPDATE users SET active_session_id = '', updated_at = NOW() WHERE id = $1::uuid
	`, userID)
	if err != nil || tag.RowsAffected() == 0 {
		httpx.WriteError(w, http.StatusNotFound, "NOT_FOUND", "Không tìm thấy người dùng")
		return
	}
	httpx.WriteJSON(w, http.StatusOK, map[string]string{"id": userID, "status": "logged_out"})
}

// ResetUserPassword sets a temporary password for a user and logs out their active device.
func (h *Handler) ResetUserPassword(w http.ResponseWriter, r *http.Request) {
	userID := strings.TrimSpace(r.PathValue("id"))
	if len(userID) != 36 {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "ID người dùng không hợp lệ")
		return
	}
	var req struct {
		NewPassword string `json:"new_password"`
	}
	if err := httpx.DecodeJSON(r, &req); err != nil {
		httpx.WriteError(w, http.StatusBadRequest, "INVALID_JSON", "Dữ liệu JSON không hợp lệ")
		return
	}
	if len(req.NewPassword) < 6 {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "Mật khẩu mới phải từ 6 ký tự trở lên")
		return
	}
	hash, err := auth.HashPassword(req.NewPassword)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể mã hóa mật khẩu")
		return
	}
	tag, err := h.db.Exec(r.Context(), `
		UPDATE users SET password_hash = $2, active_session_id = '', updated_at = NOW() WHERE id = $1::uuid
	`, userID, hash)
	if err != nil || tag.RowsAffected() == 0 {
		httpx.WriteError(w, http.StatusNotFound, "NOT_FOUND", "Không tìm thấy người dùng")
		return
	}
	httpx.WriteJSON(w, http.StatusOK, map[string]string{"id": userID, "status": "password_reset"})
}
