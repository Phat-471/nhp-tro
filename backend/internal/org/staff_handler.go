package org

import (
	"encoding/json"
	"net/http"
	"slices"
	"strings"

	"github.com/roomcare/backend/internal/auth"
	"github.com/roomcare/backend/internal/httpx"
	"github.com/roomcare/backend/internal/middleware"
)

var allowedPermissions = []string{"room", "meter", "payment", "maintenance"}

type StaffDto struct {
	UserID      string   `json:"user_id"`
	FullName    string   `json:"full_name"`
	Phone       string   `json:"phone"`
	Permissions []string `json:"permissions"`
	IsActive    bool     `json:"is_active"`
}

type createStaffRequest struct {
	FullName    string   `json:"full_name"`
	Phone       string   `json:"phone"`
	Password    string   `json:"password"`
	Permissions []string `json:"permissions"`
}

type updatePermissionsRequest struct {
	Permissions []string `json:"permissions"`
	IsActive    bool     `json:"is_active"`
}

// ValidatePermissions keeps only recognized MVP permission keys without duplicates.
func ValidatePermissions(input []string) []string {
	out := make([]string, 0, len(input))
	for _, p := range input {
		clean := strings.TrimSpace(p)
		if slices.Contains(allowedPermissions, clean) && !slices.Contains(out, clean) {
			out = append(out, clean)
		}
	}
	return out
}

func (h *Handler) ListStaff(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	if claims.Role != "owner" {
		httpx.WriteError(w, http.StatusForbidden, "FORBIDDEN", "Chỉ chủ trọ mới được xem danh sách nhân viên")
		return
	}

	rows, err := h.db.Query(r.Context(), `
		SELECT u.id, u.full_name, u.phone, m.permissions, m.is_active
		FROM memberships m
		JOIN users u ON u.id = m.user_id
		WHERE m.organization_id = $1 AND m.role = 'staff'
		ORDER BY u.full_name ASC
	`, claims.OrganizationID)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tải danh sách nhân viên")
		return
	}
	defer rows.Close()

	items := make([]StaffDto, 0)
	for rows.Next() {
		var s StaffDto
		var permBytes []byte
		if err := rows.Scan(&s.UserID, &s.FullName, &s.Phone, &permBytes, &s.IsActive); err != nil {
			httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi đọc dữ liệu nhân viên")
			return
		}
		_ = json.Unmarshal(permBytes, &s.Permissions)
		if s.Permissions == nil {
			s.Permissions = []string{}
		}
		items = append(items, s)
	}
	httpx.WriteJSON(w, http.StatusOK, map[string]any{"items": items})
}

func (h *Handler) CreateStaff(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	if claims.Role != "owner" {
		httpx.WriteError(w, http.StatusForbidden, "FORBIDDEN", "Chỉ chủ trọ mới được tạo nhân viên")
		return
	}

	var req createStaffRequest
	if err := httpx.DecodeJSON(r, &req); err != nil {
		httpx.WriteError(w, http.StatusBadRequest, "INVALID_JSON", "Dữ liệu JSON không hợp lệ")
		return
	}

	req.FullName = strings.TrimSpace(req.FullName)
	req.Phone = strings.TrimSpace(req.Phone)
	if req.FullName == "" || req.Phone == "" || len(req.Password) < 6 {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "Cần nhập họ tên, SĐT và mật khẩu tối thiểu 6 ký tự")
		return
	}

	perms := ValidatePermissions(req.Permissions)
	permJSON, _ := json.Marshal(perms)
	hash, err := auth.HashPassword(req.Password)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể xử lý mật khẩu")
		return
	}

	tx, err := h.db.Begin(r.Context())
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể khởi tạo giao dịch")
		return
	}
	defer func() { _ = tx.Rollback(r.Context()) }()

	var userID string
	err = tx.QueryRow(r.Context(), `
		INSERT INTO users (phone, password_hash, full_name)
		VALUES ($1, $2, $3)
		RETURNING id
	`, req.Phone, hash, req.FullName).Scan(&userID)
	if err != nil {
		httpx.WriteError(w, http.StatusConflict, "PHONE_EXISTS", "Số điện thoại đã tồn tại")
		return
	}

	_, err = tx.Exec(r.Context(), `
		INSERT INTO memberships (organization_id, user_id, role, permissions)
		VALUES ($1, $2, 'staff', $3::jsonb)
	`, claims.OrganizationID, userID, string(permJSON))
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể cấp quyền nhân viên")
		return
	}

	if err := tx.Commit(r.Context()); err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể lưu nhân viên")
		return
	}

	httpx.WriteJSON(w, http.StatusCreated, StaffDto{
		UserID:      userID,
		FullName:    req.FullName,
		Phone:       req.Phone,
		Permissions: perms,
		IsActive:    true,
	})
}

func (h *Handler) UpdateStaffPermissions(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	if claims.Role != "owner" {
		httpx.WriteError(w, http.StatusForbidden, "FORBIDDEN", "Chỉ chủ trọ mới được phân quyền nhân viên")
		return
	}

	staffUserID := r.PathValue("id")
	var req updatePermissionsRequest
	if err := httpx.DecodeJSON(r, &req); err != nil {
		httpx.WriteError(w, http.StatusBadRequest, "INVALID_JSON", "Dữ liệu JSON không hợp lệ")
		return
	}

	perms := ValidatePermissions(req.Permissions)
	permJSON, _ := json.Marshal(perms)

	tag, err := h.db.Exec(r.Context(), `
		UPDATE memberships
		SET permissions = $3::jsonb, is_active = $4, updated_at = NOW()
		WHERE organization_id = $1 AND user_id = $2 AND role = 'staff'
	`, claims.OrganizationID, staffUserID, string(permJSON), req.IsActive)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể cập nhật quyền")
		return
	}
	if tag.RowsAffected() == 0 {
		httpx.WriteError(w, http.StatusNotFound, "STAFF_NOT_FOUND", "Không tìm thấy nhân viên")
		return
	}

	httpx.WriteJSON(w, http.StatusOK, map[string]any{
		"user_id":     staffUserID,
		"permissions": perms,
		"is_active":   req.IsActive,
	})
}

func (h *Handler) DeleteStaff(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	if claims.Role != "owner" {
		httpx.WriteError(w, http.StatusForbidden, "FORBIDDEN", "Chỉ chủ trọ mới được xóa nhân viên")
		return
	}

	staffUserID := r.PathValue("id")
	tag, err := h.db.Exec(r.Context(), `
		DELETE FROM memberships
		WHERE organization_id = $1 AND user_id = $2 AND role = 'staff'
	`, claims.OrganizationID, staffUserID)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể xóa nhân viên")
		return
	}
	if tag.RowsAffected() == 0 {
		httpx.WriteError(w, http.StatusNotFound, "STAFF_NOT_FOUND", "Không tìm thấy nhân viên")
		return
	}
	httpx.WriteJSON(w, http.StatusOK, map[string]string{"deleted": staffUserID})
}
