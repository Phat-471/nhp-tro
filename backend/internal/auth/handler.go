package auth

import (
	"crypto/rand"
	"encoding/hex"
	"encoding/json"
	"errors"
	"log/slog"
	"net/http"
	"strings"
	"time"

	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgxpool"
	"github.com/roomcare/backend/internal/httpx"
)

func newSessionID() string {
	b := make([]byte, 16)
	_, _ = rand.Read(b)
	return hex.EncodeToString(b)
}

const tokenTTL = 24 * time.Hour

type Handler struct {
	db        *pgxpool.Pool
	jwtSecret string
}

func NewHandler(db *pgxpool.Pool, jwtSecret string) *Handler {
	return &Handler{db: db, jwtSecret: jwtSecret}
}

type registerOwnerRequest struct {
	OrganizationName string `json:"organization_name"`
	FullName         string `json:"full_name"`
	Phone            string `json:"phone"`
	Password         string `json:"password"`
	DeviceName       string `json:"device_name"`
}

type loginRequest struct {
	Phone      string `json:"phone"`
	Password   string `json:"password"`
	DeviceName string `json:"device_name"`
}

type AuthResponse struct {
	AccessToken    string   `json:"access_token"`
	UserID         string   `json:"user_id"`
	OrganizationID string   `json:"organization_id"`
	Role           string   `json:"role"`
	FullName       string   `json:"full_name"`
	Phone          string   `json:"phone"`
	Permissions    []string `json:"permissions,omitempty"`
}

// RegisterOwner creates a new organization and its initial owner account in one transaction.
func (h *Handler) RegisterOwner(w http.ResponseWriter, r *http.Request) {
	var req registerOwnerRequest
	if err := httpx.DecodeJSON(r, &req); err != nil {
		httpx.WriteError(w, http.StatusBadRequest, "INVALID_JSON", "Dữ liệu JSON không hợp lệ")
		return
	}

	req.OrganizationName = strings.TrimSpace(req.OrganizationName)
	req.FullName = strings.TrimSpace(req.FullName)
	req.Phone = strings.TrimSpace(req.Phone)

	if req.OrganizationName == "" || req.FullName == "" || req.Phone == "" || len(req.Password) < 6 {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "Vui lòng nhập đủ tên khu trọ, họ tên, SĐT và mật khẩu tối thiểu 6 ký tự")
		return
	}

	passwordHash, err := HashPassword(req.Password)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể xử lý mật khẩu")
		return
	}

	tx, err := h.db.Begin(r.Context())
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi khởi tạo giao dịch")
		return
	}
	defer func() { _ = tx.Rollback(r.Context()) }()

	var orgID, userID string
	err = tx.QueryRow(r.Context(),
		`INSERT INTO organizations (name) VALUES ($1) RETURNING id`,
		req.OrganizationName,
	).Scan(&orgID)
	if err != nil {
		slog.Default().Error("register owner insert organization failed", "error", err)
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tạo tổ chức")
		return
	}

	sessionID := newSessionID()
	err = tx.QueryRow(r.Context(),
		`INSERT INTO users (phone, password_hash, full_name, active_session_id, last_login_at, last_login_device) VALUES ($1, $2, $3, $4, NOW(), $5) RETURNING id`,
		req.Phone, passwordHash, req.FullName, sessionID, strings.TrimSpace(req.DeviceName),
	).Scan(&userID)
	if err != nil {
		httpx.WriteError(w, http.StatusConflict, "PHONE_EXISTS", "Số điện thoại đã tồn tại")
		return
	}

	_, err = tx.Exec(r.Context(),
		`INSERT INTO memberships (organization_id, user_id, role) VALUES ($1, $2, 'owner')`,
		orgID, userID,
	)
	if err != nil {
		slog.Default().Error("register owner insert membership failed", "error", err)
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể gán quyền chủ trọ")
		return
	}

	if err := tx.Commit(r.Context()); err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể hoàn tất đăng ký")
		return
	}

	token, err := SignSessionToken(h.jwtSecret, userID, orgID, "owner", sessionID, tokenTTL)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tạo phiên đăng nhập")
		return
	}

	httpx.WriteJSON(w, http.StatusCreated, AuthResponse{
		AccessToken:    token,
		UserID:         userID,
		OrganizationID: orgID,
		Role:           "owner",
		FullName:       req.FullName,
		Phone:          req.Phone,
	})
}

// Login authenticates a user by phone and password.
func (h *Handler) Login(w http.ResponseWriter, r *http.Request) {
	var req loginRequest
	if err := httpx.DecodeJSON(r, &req); err != nil {
		httpx.WriteError(w, http.StatusBadRequest, "INVALID_JSON", "Dữ liệu JSON không hợp lệ")
		return
	}

	req.Phone = strings.TrimSpace(req.Phone)
	if req.Phone == "" || req.Password == "" {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "Vui lòng nhập số điện thoại và mật khẩu")
		return
	}

	var (
		userID, passwordHash, fullName, orgID, role string
		userActive, memberActive                    bool
		permBytes                                   []byte
	)

	err := h.db.QueryRow(r.Context(), `
		SELECT u.id, u.password_hash, u.full_name, u.is_active,
		       m.organization_id, m.role, m.permissions, m.is_active
		FROM users u
		JOIN memberships m ON m.user_id = u.id
		WHERE u.phone = $1
		ORDER BY m.created_at ASC
		LIMIT 1
	`, req.Phone).Scan(&userID, &passwordHash, &fullName, &userActive, &orgID, &role, &permBytes, &memberActive)

	if errors.Is(err, pgx.ErrNoRows) || !userActive || !memberActive || !CheckPassword(req.Password, passwordHash) {
		httpx.WriteError(w, http.StatusUnauthorized, "INVALID_CREDENTIALS", "Số điện thoại hoặc mật khẩu không đúng")
		return
	}
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi hệ thống khi đăng nhập")
		return
	}

	sessionID := newSessionID()
	_, _ = h.db.Exec(r.Context(), `
		UPDATE users
		SET active_session_id = $2, last_login_at = NOW(), last_login_device = CASE WHEN $3 <> '' THEN $3 ELSE last_login_device END
		WHERE id = $1
	`, userID, sessionID, strings.TrimSpace(req.DeviceName))

	token, err := SignSessionToken(h.jwtSecret, userID, orgID, role, sessionID, tokenTTL)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tạo phiên đăng nhập")
		return
	}

	var permissions []string
	if len(permBytes) > 0 {
		_ = json.Unmarshal(permBytes, &permissions)
	}

	httpx.WriteJSON(w, http.StatusOK, AuthResponse{
		AccessToken:    token,
		UserID:         userID,
		OrganizationID: orgID,
		Role:           role,
		FullName:       fullName,
		Phone:          req.Phone,
		Permissions:    permissions,
	})
}
