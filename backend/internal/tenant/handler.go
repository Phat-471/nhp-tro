package tenant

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

type Tenant struct {
	ID       string `json:"id"`
	FullName string `json:"full_name"`
	Phone    string `json:"phone"`
	IDNumber string `json:"id_number"`
	Notes    string `json:"notes"`
}

type Contract struct {
	ID            string  `json:"id"`
	RoomID        string  `json:"room_id"`
	TenantID      string  `json:"tenant_id"`
	MonthlyRent   int64   `json:"monthly_rent"`
	DepositAmount int64   `json:"deposit_amount"`
	StartDate     string  `json:"start_date"`
	EndDate       *string `json:"end_date,omitempty"`
	Status        string  `json:"status"`
}

type createTenantRequest struct {
	FullName string `json:"full_name"`
	Phone    string `json:"phone"`
	IDNumber string `json:"id_number"`
	Notes    string `json:"notes"`
}

type createContractRequest struct {
	RoomID        string  `json:"room_id"`
	TenantID      string  `json:"tenant_id"`
	MonthlyRent   int64   `json:"monthly_rent"`
	DepositAmount int64   `json:"deposit_amount"`
	StartDate     string  `json:"start_date"`
	EndDate       *string `json:"end_date"`
}

type RoomMemberDto struct {
	ID       string `json:"id"`
	RoomID   string `json:"room_id"`
	FullName string `json:"full_name"`
	Phone    string `json:"phone"`
	IDNumber string `json:"id_number"`
}

type MaintenanceDto struct {
	ID          string `json:"id"`
	RoomID      string `json:"room_id"`
	RoomCode    string `json:"room_code"`
	Title       string `json:"title"`
	Description string `json:"description"`
	PhotoURL    string `json:"photo_url"`
	Status      string `json:"status"`
}

// CalculateCheckoutNetRefund returns positive amount to refund tenant, or negative amount owed by tenant.
func CalculateCheckoutNetRefund(depositHeld, unpaidDebt, extraDamageFee int64) int64 {
	return depositHeld - unpaidDebt - extraDamageFee
}

func (h *Handler) ListTenants(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}

	rows, err := h.db.Query(r.Context(), `
		SELECT id, full_name, phone, id_number, notes
		FROM tenants
		WHERE organization_id = $1
		ORDER BY created_at DESC
	`, claims.OrganizationID)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tải danh sách người thuê")
		return
	}
	defer rows.Close()

	items := make([]Tenant, 0)
	for rows.Next() {
		var t Tenant
		if err := rows.Scan(&t.ID, &t.FullName, &t.Phone, &t.IDNumber, &t.Notes); err != nil {
			httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi đọc dữ liệu người thuê")
			return
		}
		items = append(items, t)
	}

	httpx.WriteJSON(w, http.StatusOK, map[string]any{"items": items})
}

func (h *Handler) CreateTenant(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	if claims.Role != "owner" && claims.Role != "staff" {
		httpx.WriteError(w, http.StatusForbidden, "FORBIDDEN", "Không có quyền tạo người thuê")
		return
	}

	var req createTenantRequest
	if err := httpx.DecodeJSON(r, &req); err != nil {
		httpx.WriteError(w, http.StatusBadRequest, "INVALID_JSON", "Dữ liệu JSON không hợp lệ")
		return
	}

	req.FullName = strings.TrimSpace(req.FullName)
	req.Phone = strings.TrimSpace(req.Phone)
	if req.FullName == "" || req.Phone == "" {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "Họ tên và số điện thoại không được để trống")
		return
	}

	var t Tenant
	err := h.db.QueryRow(r.Context(), `
		INSERT INTO tenants (organization_id, full_name, phone, id_number, notes)
		VALUES ($1, $2, $3, $4, $5)
		RETURNING id, full_name, phone, id_number, notes
	`, claims.OrganizationID, req.FullName, req.Phone, strings.TrimSpace(req.IDNumber), strings.TrimSpace(req.Notes)).
		Scan(&t.ID, &t.FullName, &t.Phone, &t.IDNumber, &t.Notes)
	if err != nil {
		httpx.WriteError(w, http.StatusConflict, "TENANT_EXISTS", "Số điện thoại người thuê đã tồn tại")
		return
	}

	httpx.WriteJSON(w, http.StatusCreated, t)
}

func (h *Handler) CreateContract(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	if claims.Role != "owner" && claims.Role != "staff" {
		httpx.WriteError(w, http.StatusForbidden, "FORBIDDEN", "Không có quyền tạo hợp đồng")
		return
	}

	var req createContractRequest
	if err := httpx.DecodeJSON(r, &req); err != nil {
		httpx.WriteError(w, http.StatusBadRequest, "INVALID_JSON", "Dữ liệu JSON không hợp lệ")
		return
	}

	if req.RoomID == "" || req.TenantID == "" || req.MonthlyRent < 0 || req.DepositAmount < 0 || req.StartDate == "" {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "Thiếu thông tin phòng, người thuê, ngày bắt đầu hoặc giá tiền không hợp lệ")
		return
	}

	tx, err := h.db.Begin(r.Context())
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể khởi tạo giao dịch")
		return
	}
	defer func() { _ = tx.Rollback(r.Context()) }()

	var roomStatus string
	err = tx.QueryRow(r.Context(),
		`SELECT status FROM rooms WHERE id = $1 AND organization_id = $2 FOR UPDATE`,
		req.RoomID, claims.OrganizationID,
	).Scan(&roomStatus)
	if err != nil {
		httpx.WriteError(w, http.StatusNotFound, "ROOM_NOT_FOUND", "Không tìm thấy phòng")
		return
	}
	if roomStatus != "vacant" {
		httpx.WriteError(w, http.StatusConflict, "ROOM_NOT_VACANT", "Phòng hiện không ở trạng thái trống")
		return
	}

	var c Contract
	err = tx.QueryRow(r.Context(), `
		INSERT INTO contracts (organization_id, room_id, tenant_id, monthly_rent, deposit_amount, start_date, end_date, created_by)
		VALUES ($1, $2, $3, $4, $5, $6::date, $7::date, $8)
		RETURNING id, room_id, tenant_id, monthly_rent, deposit_amount, start_date::text, end_date::text, status
	`, claims.OrganizationID, req.RoomID, req.TenantID, req.MonthlyRent, req.DepositAmount, req.StartDate, req.EndDate, claims.UserID).
		Scan(&c.ID, &c.RoomID, &c.TenantID, &c.MonthlyRent, &c.DepositAmount, &c.StartDate, &c.EndDate, &c.Status)
	if err != nil {
		httpx.WriteError(w, http.StatusBadRequest, "CONTRACT_CREATE_FAILED", "Không thể tạo hợp đồng, vui lòng kiểm tra lại dữ liệu")
		return
	}

	_, err = tx.Exec(r.Context(),
		`UPDATE rooms SET status = 'occupied', updated_at = NOW() WHERE id = $1 AND organization_id = $2`,
		req.RoomID, claims.OrganizationID,
	)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể cập nhật trạng thái phòng")
		return
	}

	if err := tx.Commit(r.Context()); err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể lưu hợp đồng")
		return
	}

	httpx.WriteJSON(w, http.StatusCreated, c)
}

func (h *Handler) ListRoomMembers(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	roomID := r.PathValue("id")
	rows, err := h.db.Query(r.Context(), `
		SELECT id, room_id, full_name, phone, id_number
		FROM room_members
		WHERE organization_id = $1 AND room_id = $2
		ORDER BY full_name ASC
	`, claims.OrganizationID, roomID)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tải thành viên phòng")
		return
	}
	defer rows.Close()

	items := make([]RoomMemberDto, 0)
	for rows.Next() {
		var m RoomMemberDto
		if err := rows.Scan(&m.ID, &m.RoomID, &m.FullName, &m.Phone, &m.IDNumber); err != nil {
			httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi đọc thành viên")
			return
		}
		items = append(items, m)
	}
	httpx.WriteJSON(w, http.StatusOK, map[string]any{"items": items})
}

func (h *Handler) AddRoomMember(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	if claims.Role != "owner" && claims.Role != "staff" {
		httpx.WriteError(w, http.StatusForbidden, "FORBIDDEN", "Không có quyền thêm thành viên")
		return
	}

	roomID := r.PathValue("id")
	var req struct {
		FullName string `json:"full_name"`
		Phone    string `json:"phone"`
		IDNumber string `json:"id_number"`
	}
	if err := httpx.DecodeJSON(r, &req); err != nil || strings.TrimSpace(req.FullName) == "" {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "Họ tên thành viên không hợp lệ")
		return
	}

	var m RoomMemberDto
	err := h.db.QueryRow(r.Context(), `
		INSERT INTO room_members (organization_id, room_id, full_name, phone, id_number)
		VALUES ($1, $2, $3, $4, $5)
		RETURNING id, room_id, full_name, phone, id_number
	`, claims.OrganizationID, roomID, strings.TrimSpace(req.FullName), strings.TrimSpace(req.Phone), strings.TrimSpace(req.IDNumber)).
		Scan(&m.ID, &m.RoomID, &m.FullName, &m.Phone, &m.IDNumber)
	if err != nil {
		httpx.WriteError(w, http.StatusBadRequest, "MEMBER_CREATE_FAILED", "Không thể thêm thành viên phòng")
		return
	}
	httpx.WriteJSON(w, http.StatusCreated, m)
}

func (h *Handler) DeleteRoomMember(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	if claims.Role != "owner" && claims.Role != "staff" {
		httpx.WriteError(w, http.StatusForbidden, "FORBIDDEN", "Không có quyền xóa thành viên")
		return
	}
	memberID := r.PathValue("memberId")
	tag, err := h.db.Exec(r.Context(), `DELETE FROM room_members WHERE id = $1 AND organization_id = $2`, memberID, claims.OrganizationID)
	if err != nil || tag.RowsAffected() == 0 {
		httpx.WriteError(w, http.StatusNotFound, "MEMBER_NOT_FOUND", "Không tìm thấy thành viên")
		return
	}
	httpx.WriteJSON(w, http.StatusOK, map[string]string{"deleted": memberID})
}

func (h *Handler) CheckoutRoom(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	if claims.Role != "owner" && claims.Role != "staff" {
		httpx.WriteError(w, http.StatusForbidden, "FORBIDDEN", "Không có quyền trả phòng")
		return
	}

	roomID := r.PathValue("id")
	var req struct {
		ExtraDamageFee int64 `json:"extra_damage_fee"`
	}
	if err := httpx.DecodeJSON(r, &req); err != nil || req.ExtraDamageFee < 0 {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "Phí hư hỏng không hợp lệ")
		return
	}

	tx, err := h.db.Begin(r.Context())
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi khởi tạo giao dịch")
		return
	}
	defer func() { _ = tx.Rollback(r.Context()) }()

	var contractID string
	var depositHeld int64
	err = tx.QueryRow(r.Context(), `
		SELECT id, deposit_amount FROM contracts
		WHERE organization_id = $1 AND room_id = $2 AND status = 'active'
		ORDER BY created_at DESC LIMIT 1 FOR UPDATE
	`, claims.OrganizationID, roomID).Scan(&contractID, &depositHeld)
	if err != nil {
		httpx.WriteError(w, http.StatusNotFound, "CONTRACT_NOT_FOUND", "Không tìm thấy hợp đồng đang hoạt động cho phòng")
		return
	}

	var unpaidDebt int64
	err = tx.QueryRow(r.Context(), `
		SELECT COALESCE(SUM(GREATEST(total_amount - paid_amount, 0)), 0)
		FROM invoices
		WHERE organization_id = $1 AND room_id = $2 AND status <> 'paid' AND status <> 'cancelled'
	`, claims.OrganizationID, roomID).Scan(&unpaidDebt)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi tính công nợ phòng")
		return
	}

	_, err = tx.Exec(r.Context(), `
		UPDATE invoices SET paid_amount = total_amount, status = 'paid', updated_at = NOW()
		WHERE organization_id = $1 AND room_id = $2 AND status <> 'paid' AND status <> 'cancelled'
	`, claims.OrganizationID, roomID)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi tất toán hóa đơn")
		return
	}

	netRefund := CalculateCheckoutNetRefund(depositHeld, unpaidDebt, req.ExtraDamageFee)
	_, err = tx.Exec(r.Context(), `
		UPDATE contracts
		SET status = 'ended',
		    checkout_damage_fee = $2,
		    checkout_unpaid_offset = $3,
		    checkout_refund_amount = $4,
		    updated_at = NOW()
		WHERE id = $1
	`, contractID, req.ExtraDamageFee, unpaidDebt, netRefund)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi đóng hợp đồng")
		return
	}

	_, err = tx.Exec(r.Context(), `UPDATE rooms SET status = 'vacant', updated_at = NOW() WHERE id = $1 AND organization_id = $2`, roomID, claims.OrganizationID)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi cập nhật trạng thái phòng")
		return
	}

	if err := tx.Commit(r.Context()); err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể hoàn tất trả phòng")
		return
	}

	httpx.WriteJSON(w, http.StatusOK, map[string]any{
		"room_id":          roomID,
		"deposit_held":     depositHeld,
		"unpaid_debt":      unpaidDebt,
		"extra_damage_fee": req.ExtraDamageFee,
		"net_refund":       netRefund,
	})
}

func (h *Handler) ListMaintenanceRequests(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}

	rows, err := h.db.Query(r.Context(), `
		SELECT mr.id, mr.room_id, rm.code, mr.title, mr.description, mr.photo_url, mr.status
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
	defer rows.Close()

	items := make([]MaintenanceDto, 0)
	for rows.Next() {
		var m MaintenanceDto
		if err := rows.Scan(&m.ID, &m.RoomID, &m.RoomCode, &m.Title, &m.Description, &m.PhotoURL, &m.Status); err != nil {
			httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi đọc dữ liệu sửa chữa")
			return
		}
		items = append(items, m)
	}
	httpx.WriteJSON(w, http.StatusOK, map[string]any{"items": items})
}

func (h *Handler) CreateMaintenanceRequest(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	var req struct {
		RoomID      string `json:"room_id"`
		Title       string `json:"title"`
		Description string `json:"description"`
		PhotoURL    string `json:"photo_url"`
	}
	if err := httpx.DecodeJSON(r, &req); err != nil || req.RoomID == "" || strings.TrimSpace(req.Title) == "" {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "Thiếu phòng hoặc tiêu đề sự cố")
		return
	}

	var id string
	err := h.db.QueryRow(r.Context(), `
		INSERT INTO maintenance_requests (organization_id, room_id, submitted_by, title, description, photo_url)
		VALUES ($1, $2, $3, $4, $5, $6)
		RETURNING id
	`, claims.OrganizationID, req.RoomID, claims.UserID, strings.TrimSpace(req.Title), strings.TrimSpace(req.Description), strings.TrimSpace(req.PhotoURL)).Scan(&id)
	if err != nil {
		httpx.WriteError(w, http.StatusBadRequest, "MAINTENANCE_CREATE_FAILED", "Không thể tạo yêu cầu sửa chữa")
		return
	}
	httpx.WriteJSON(w, http.StatusCreated, map[string]string{"id": id, "status": "pending"})
}

func (h *Handler) UpdateMaintenanceStatus(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	if claims.Role != "owner" && claims.Role != "staff" {
		httpx.WriteError(w, http.StatusForbidden, "FORBIDDEN", "Không có quyền cập nhật trạng thái sửa chữa")
		return
	}
	reqID := r.PathValue("id")
	var req struct {
		Status string `json:"status"`
	}
	if err := httpx.DecodeJSON(r, &req); err != nil ||
		(req.Status != "pending" && req.Status != "in_progress" && req.Status != "resolved") {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "Trạng thái phải là pending, in_progress hoặc resolved")
		return
	}

	tag, err := h.db.Exec(r.Context(), `
		UPDATE maintenance_requests SET status = $3, updated_at = NOW()
		WHERE id = $1 AND organization_id = $2
	`, reqID, claims.OrganizationID, req.Status)
	if err != nil || tag.RowsAffected() == 0 {
		httpx.WriteError(w, http.StatusNotFound, "MAINTENANCE_NOT_FOUND", "Không tìm thấy yêu cầu sửa chữa")
		return
	}
	httpx.WriteJSON(w, http.StatusOK, map[string]string{"id": reqID, "status": req.Status})
}
