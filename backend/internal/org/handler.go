package org

import (
	"net/http"
	"strings"

	"github.com/jackc/pgx/v5/pgxpool"
	"github.com/roomcare/backend/internal/httpx"
	"github.com/roomcare/backend/internal/middleware"
)

type Handler struct {
	db *pgxpool.Pool
}

func NewHandler(db *pgxpool.Pool) *Handler {
	return &Handler{db: db}
}

type Settings struct {
	OrganizationID        string `json:"organization_id"`
	Name                  string `json:"name"`
	BillingDay            int16  `json:"billing_day"`
	ElectricityUnitPrice  int64  `json:"electricity_unit_price"`
	WaterBillingMode      string `json:"water_billing_mode"`
	WaterUnitPrice        int64  `json:"water_unit_price"`
	BankBIN               string `json:"bank_bin"`
	BankAccountNo         string `json:"bank_account_no"`
	BankAccountName       string `json:"bank_account_name"`
	ProrateMode           string `json:"prorate_mode"`
}

type updateSettingsRequest struct {
	OrganizationID       string `json:"organization_id"`
	Name                 string `json:"name"`
	BillingDay           int16  `json:"billing_day"`
	ElectricityUnitPrice int64  `json:"electricity_unit_price"`
	WaterBillingMode     string `json:"water_billing_mode"`
	WaterUnitPrice       int64  `json:"water_unit_price"`
	BankBIN              string `json:"bank_bin"`
	BankAccountNo        string `json:"bank_account_no"`
	BankAccountName      string `json:"bank_account_name"`
	ProrateMode          string `json:"prorate_mode"`
}

// GetSettings returns the authenticated organization's billing and QR configuration.
func (h *Handler) GetSettings(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}

	var s Settings
	err := h.db.QueryRow(r.Context(), `
		SELECT id, name, billing_day, electricity_unit_price, water_billing_mode, water_unit_price,
		       bank_bin, bank_account_no, bank_account_name, prorate_mode
		FROM organizations
		WHERE id = $1
	`, claims.OrganizationID).Scan(
		&s.OrganizationID, &s.Name, &s.BillingDay, &s.ElectricityUnitPrice,
		&s.WaterBillingMode, &s.WaterUnitPrice, &s.BankBIN, &s.BankAccountNo, &s.BankAccountName,
		&s.ProrateMode,
	)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tải cài đặt tổ chức")
		return
	}

	httpx.WriteJSON(w, http.StatusOK, s)
}

// UpdateSettings updates billing day, utility prices, and bank QR settings (owner only).
func (h *Handler) UpdateSettings(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	if claims.Role != "owner" {
		httpx.WriteError(w, http.StatusForbidden, "FORBIDDEN", "Chỉ chủ trọ mới được thay đổi cài đặt")
		return
	}

	var req updateSettingsRequest
	if err := httpx.DecodeJSON(r, &req); err != nil {
		httpx.WriteError(w, http.StatusBadRequest, "INVALID_JSON", "Dữ liệu JSON không hợp lệ")
		return
	}

	req.Name = strings.TrimSpace(req.Name)
	if req.Name == "" || req.BillingDay < 1 || req.BillingDay > 28 {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "Tên tổ chức không được trống và ngày chốt phải từ 1 đến 28")
		return
	}
	if req.ElectricityUnitPrice < 0 || req.WaterUnitPrice < 0 {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "Đơn giá điện/nước không được âm")
		return
	}
	if req.WaterBillingMode != "fixed_per_room" && req.WaterBillingMode != "per_cubic_meter" {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "Chế độ tính nước phải là fixed_per_room hoặc per_cubic_meter")
		return
	}
	prorateMode := strings.TrimSpace(req.ProrateMode)
	if prorateMode == "" {
		prorateMode = "full_month"
	}
	if prorateMode != "full_month" && prorateMode != "actual_days" && prorateMode != "fixed_30" {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "Chế độ tính lẻ ngày phải là full_month, actual_days hoặc fixed_30")
		return
	}

	_, err := h.db.Exec(r.Context(), `
		UPDATE organizations
		SET name = $2,
		    billing_day = $3,
		    electricity_unit_price = $4,
		    water_billing_mode = $5,
		    water_unit_price = $6,
		    bank_bin = $7,
		    bank_account_no = $8,
		    bank_account_name = $9,
		    prorate_mode = $10,
		    updated_at = NOW()
		WHERE id = $1
	`, claims.OrganizationID, req.Name, req.BillingDay, req.ElectricityUnitPrice,
		req.WaterBillingMode, req.WaterUnitPrice,
		strings.TrimSpace(req.BankBIN), strings.TrimSpace(req.BankAccountNo), strings.TrimSpace(req.BankAccountName),
		prorateMode,
	)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể cập nhật cài đặt")
		return
	}

	h.GetSettings(w, r)
}
