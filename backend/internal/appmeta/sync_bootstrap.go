package appmeta

import (
	"net/http"

	"github.com/roomcare/backend/internal/billing"
	"github.com/roomcare/backend/internal/httpx"
	"github.com/roomcare/backend/internal/middleware"
	"github.com/roomcare/backend/internal/org"
	"github.com/roomcare/backend/internal/property"
	"github.com/roomcare/backend/internal/tenant"
)

type BootstrapSyncResponse struct {
	Settings            org.Settings                 `json:"settings"`
	Properties          []property.Property          `json:"properties"`
	Rooms               []property.Room              `json:"rooms"`
	Services            []billing.ServiceDto         `json:"services"`
	Invoices            []billing.InvoiceDto         `json:"invoices"`
	Expenses            []billing.ExpenseDto         `json:"expenses"`
	MaintenanceRequests []tenant.MaintenanceDto       `json:"maintenance_requests"`
}

// BootstrapSync returns all core organization entities in a single compressed response.
func (h *Handler) BootstrapSync(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}

	resp := BootstrapSyncResponse{
		Properties:          make([]property.Property, 0),
		Rooms:               make([]property.Room, 0),
		Services:            make([]billing.ServiceDto, 0),
		Invoices:            make([]billing.InvoiceDto, 0),
		Expenses:            make([]billing.ExpenseDto, 0),
		MaintenanceRequests: make([]tenant.MaintenanceDto, 0),
	}

	err := h.db.QueryRow(r.Context(), `
		SELECT id, name, billing_day, electricity_unit_price, water_billing_mode, water_unit_price,
		       bank_bin, bank_account_no, bank_account_name
		FROM organizations WHERE id = $1
	`, claims.OrganizationID).Scan(
		&resp.Settings.OrganizationID, &resp.Settings.Name, &resp.Settings.BillingDay,
		&resp.Settings.ElectricityUnitPrice, &resp.Settings.WaterBillingMode, &resp.Settings.WaterUnitPrice,
		&resp.Settings.BankBIN, &resp.Settings.BankAccountNo, &resp.Settings.BankAccountName,
	)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tải cài đặt tổ chức")
		return
	}

	pRows, err := h.db.Query(r.Context(), `SELECT id, name, address FROM properties WHERE organization_id = $1 ORDER BY created_at ASC`, claims.OrganizationID)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tải khu trọ")
		return
	}
	for pRows.Next() {
		var p property.Property
		if pRows.Scan(&p.ID, &p.Name, &p.Address) == nil {
			resp.Properties = append(resp.Properties, p)
		}
	}
	pRows.Close()

	rRows, err := h.db.Query(r.Context(), `SELECT id, property_id, code, base_price, status, notes FROM rooms WHERE organization_id = $1 ORDER BY code ASC`, claims.OrganizationID)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tải phòng")
		return
	}
	for rRows.Next() {
		var rm property.Room
		if rRows.Scan(&rm.ID, &rm.PropertyID, &rm.Code, &rm.BasePrice, &rm.Status, &rm.Notes) == nil {
			resp.Rooms = append(resp.Rooms, rm)
		}
	}
	rRows.Close()

	sRows, err := h.db.Query(r.Context(), `SELECT id, name, pricing_mode, unit_price FROM services WHERE organization_id = $1 AND is_active = TRUE ORDER BY name ASC`, claims.OrganizationID)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tải dịch vụ")
		return
	}
	for sRows.Next() {
		var s billing.ServiceDto
		if sRows.Scan(&s.ID, &s.Name, &s.PricingMode, &s.UnitPrice) == nil {
			resp.Services = append(resp.Services, s)
		}
	}
	sRows.Close()

	iRows, err := h.db.Query(r.Context(), `
		SELECT i.id, i.contract_id, i.room_id, rm.code, i.billing_period,
		       i.total_amount, i.paid_amount, i.status, i.qr_payload
		FROM invoices i
		JOIN rooms rm ON rm.id = i.room_id
		LEFT JOIN tenants t ON t.id = (SELECT tenant_id FROM contracts c WHERE c.id = i.contract_id)
		WHERE i.organization_id = $1
		  AND ($2 <> 'tenant' OR t.user_id = $3)
		ORDER BY i.billing_period DESC, rm.code ASC
	`, claims.OrganizationID, claims.Role, claims.UserID)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tải hóa đơn")
		return
	}
	for iRows.Next() {
		var inv billing.InvoiceDto
		if iRows.Scan(&inv.ID, &inv.ContractID, &inv.RoomID, &inv.RoomCode, &inv.BillingPeriod, &inv.TotalAmount, &inv.PaidAmount, &inv.Status, &inv.QRPayload) == nil {
			resp.Invoices = append(resp.Invoices, inv)
		}
	}
	iRows.Close()

	eRows, err := h.db.Query(r.Context(), `SELECT id, title, category, amount, billing_period, note FROM expenses WHERE organization_id = $1 ORDER BY created_at DESC`, claims.OrganizationID)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tải phiếu chi")
		return
	}
	for eRows.Next() {
		var e billing.ExpenseDto
		if eRows.Scan(&e.ID, &e.Title, &e.Category, &e.Amount, &e.BillingPeriod, &e.Note) == nil {
			resp.Expenses = append(resp.Expenses, e)
		}
	}
	eRows.Close()

	mRows, err := h.db.Query(r.Context(), `
		SELECT mr.id, mr.room_id, rm.code, mr.title, mr.description, mr.status
		FROM maintenance_requests mr
		JOIN rooms rm ON rm.id = mr.room_id
		WHERE mr.organization_id = $1
		  AND ($2 <> 'tenant' OR mr.submitted_by = $3)
		ORDER BY mr.created_at DESC
	`, claims.OrganizationID, claims.Role, claims.UserID)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tải yêu cầu sửa chữa")
		return
	}
	for mRows.Next() {
		var mr tenant.MaintenanceDto
		if mRows.Scan(&mr.ID, &mr.RoomID, &mr.RoomCode, &mr.Title, &mr.Description, &mr.Status) == nil {
			resp.MaintenanceRequests = append(resp.MaintenanceRequests, mr)
		}
	}
	mRows.Close()

	httpx.WriteJSON(w, http.StatusOK, resp)
}
