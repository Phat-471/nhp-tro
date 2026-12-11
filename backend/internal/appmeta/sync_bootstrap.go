package appmeta

import (
	"encoding/json"
	"net/http"

	"github.com/roomcare/backend/internal/billing"
	"github.com/roomcare/backend/internal/httpx"
	"github.com/roomcare/backend/internal/middleware"
	"github.com/roomcare/backend/internal/org"
	"github.com/roomcare/backend/internal/property"
	"github.com/roomcare/backend/internal/tenant"
)

type BootstrapContractDto struct {
	ID             string `json:"id"`
	RoomID         string `json:"room_id"`
	TenantID       string `json:"tenant_id"`
	TenantName     string `json:"tenant_name"`
	TenantPhone    string `json:"tenant_phone"`
	TenantIDNumber string `json:"tenant_id_number"`
	MonthlyRent    int64  `json:"monthly_rent"`
	DepositAmount  int64  `json:"deposit_amount"`
	StartDate      string `json:"start_date"`
	EndDate        string `json:"end_date"`
	Status         string `json:"status"`
}

type BootstrapMeterReadingDto struct {
	ID             string `json:"id"`
	RoomID         string `json:"room_id"`
	BillingPeriod  string `json:"billing_period"`
	ElectricityOld int    `json:"electricity_old"`
	ElectricityNew int    `json:"electricity_new"`
	WaterOld       int    `json:"water_old"`
	WaterNew       int    `json:"water_new"`
}

type BootstrapSyncResponse struct {
	Settings            org.Settings                 `json:"settings"`
	Properties          []property.Property          `json:"properties"`
	Rooms               []property.Room              `json:"rooms"`
	Contracts           []BootstrapContractDto       `json:"contracts"`
	RoomMembers         []tenant.RoomMemberDto       `json:"room_members"`
	Staff               []org.StaffDto               `json:"staff"`
	Services            []billing.ServiceDto         `json:"services"`
	MeterReadings       []BootstrapMeterReadingDto   `json:"meter_readings"`
	Invoices            []billing.InvoiceDto         `json:"invoices"`
	Expenses            []billing.ExpenseDto         `json:"expenses"`
	MaintenanceRequests []tenant.MaintenanceDto      `json:"maintenance_requests"`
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
		Contracts:           make([]BootstrapContractDto, 0),
		RoomMembers:         make([]tenant.RoomMemberDto, 0),
		Staff:               make([]org.StaffDto, 0),
		Services:            make([]billing.ServiceDto, 0),
		MeterReadings:       make([]BootstrapMeterReadingDto, 0),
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

	cRows, err := h.db.Query(r.Context(), `
		SELECT c.id, c.room_id, c.tenant_id, t.full_name, t.phone, t.id_number,
		       c.monthly_rent, c.deposit_amount,
		       TO_CHAR(c.start_date, 'YYYY-MM-DD'),
		       COALESCE(TO_CHAR(c.end_date, 'YYYY-MM-DD'), ''),
		       c.status
		FROM contracts c
		JOIN tenants t ON t.id = c.tenant_id
		WHERE c.organization_id = $1
		  AND c.status = 'active'
		  AND ($2 <> 'tenant' OR t.user_id = $3)
		ORDER BY c.created_at DESC
	`, claims.OrganizationID, claims.Role, claims.UserID)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tải hợp đồng")
		return
	}
	for cRows.Next() {
		var c BootstrapContractDto
		if cRows.Scan(&c.ID, &c.RoomID, &c.TenantID, &c.TenantName, &c.TenantPhone, &c.TenantIDNumber, &c.MonthlyRent, &c.DepositAmount, &c.StartDate, &c.EndDate, &c.Status) == nil {
			resp.Contracts = append(resp.Contracts, c)
		}
	}
	cRows.Close()

	rmRows, err := h.db.Query(r.Context(), `
		SELECT DISTINCT rmem.id, rmem.room_id, rmem.full_name, rmem.phone, rmem.id_number
		FROM room_members rmem
		LEFT JOIN contracts c ON c.room_id = rmem.room_id AND c.status = 'active'
		LEFT JOIN tenants t ON t.id = c.tenant_id
		WHERE rmem.organization_id = $1
		  AND ($2 <> 'tenant' OR t.user_id = $3)
		ORDER BY rmem.full_name ASC
	`, claims.OrganizationID, claims.Role, claims.UserID)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tải thành viên phòng")
		return
	}
	for rmRows.Next() {
		var m tenant.RoomMemberDto
		if rmRows.Scan(&m.ID, &m.RoomID, &m.FullName, &m.Phone, &m.IDNumber) == nil {
			resp.RoomMembers = append(resp.RoomMembers, m)
		}
	}
	rmRows.Close()

	mrRows, err := h.db.Query(r.Context(), `
		SELECT mr.id, mr.room_id, mr.billing_period, mr.electricity_old, mr.electricity_new, mr.water_old, mr.water_new
		FROM meter_readings mr
		LEFT JOIN contracts c ON c.room_id = mr.room_id AND c.status = 'active'
		LEFT JOIN tenants t ON t.id = c.tenant_id
		WHERE mr.organization_id = $1
		  AND ($2 <> 'tenant' OR t.user_id = $3)
		ORDER BY mr.billing_period DESC
	`, claims.OrganizationID, claims.Role, claims.UserID)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tải chỉ số điện nước")
		return
	}
	for mrRows.Next() {
		var mr BootstrapMeterReadingDto
		if mrRows.Scan(&mr.ID, &mr.RoomID, &mr.BillingPeriod, &mr.ElectricityOld, &mr.ElectricityNew, &mr.WaterOld, &mr.WaterNew) == nil {
			resp.MeterReadings = append(resp.MeterReadings, mr)
		}
	}
	mrRows.Close()

	if claims.Role == "owner" {
		stRows, err := h.db.Query(r.Context(), `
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
		for stRows.Next() {
			var s org.StaffDto
			var permBytes []byte
			if stRows.Scan(&s.UserID, &s.FullName, &s.Phone, &permBytes, &s.IsActive) == nil {
				_ = json.Unmarshal(permBytes, &s.Permissions)
				if s.Permissions == nil {
					s.Permissions = []string{}
				}
				resp.Staff = append(resp.Staff, s)
			}
		}
		stRows.Close()
	}

	httpx.WriteJSON(w, http.StatusOK, resp)
}
