package billing

import (
	"errors"
	"fmt"
	"net/http"
	"strings"

	"github.com/jackc/pgx/v5"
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

type ServiceDto struct {
	ID          string `json:"id"`
	Name        string `json:"name"`
	PricingMode string `json:"pricing_mode"`
	UnitPrice   int64  `json:"unit_price"`
}

type createServiceRequest struct {
	Name        string `json:"name"`
	PricingMode string `json:"pricing_mode"`
	UnitPrice   int64  `json:"unit_price"`
}

type recordMeterReadingRequest struct {
	RoomID         string `json:"room_id"`
	BillingPeriod  string `json:"billing_period"`
	ElectricityOld int    `json:"electricity_old"`
	ElectricityNew int    `json:"electricity_new"`
	WaterOld       int    `json:"water_old"`
	WaterNew       int    `json:"water_new"`
	MeterPhotoURL  string `json:"meter_photo_url"`
}

type createInvoiceRequest struct {
	ContractID     string `json:"contract_id"`
	BillingPeriod  string `json:"billing_period"`
	IdempotencyKey string `json:"idempotency_key"`
}

type InvoiceDto struct {
	ID            string `json:"id"`
	ContractID    string `json:"contract_id"`
	RoomID        string `json:"room_id"`
	RoomCode      string `json:"room_code"`
	BillingPeriod string `json:"billing_period"`
	TotalAmount   int64  `json:"total_amount"`
	PaidAmount    int64  `json:"paid_amount"`
	Status        string `json:"status"`
	QRPayload     string `json:"qr_payload"`
}

type createPaymentRequest struct {
	InvoiceID      string `json:"invoice_id"`
	Amount         int64  `json:"amount"`
	Method         string `json:"method"` // cash | bank_transfer
	ProofImageURL  string `json:"proof_image_url"`
	Note           string `json:"note"`
	IdempotencyKey string `json:"idempotency_key"`
}

func (h *Handler) ListServices(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}

	rows, err := h.db.Query(r.Context(), `
		SELECT id, name, pricing_mode, unit_price
		FROM services
		WHERE organization_id = $1 AND is_active = TRUE
		ORDER BY name ASC
	`, claims.OrganizationID)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tải danh sách dịch vụ")
		return
	}
	defer rows.Close()

	items := make([]ServiceDto, 0)
	for rows.Next() {
		var s ServiceDto
		if err := rows.Scan(&s.ID, &s.Name, &s.PricingMode, &s.UnitPrice); err != nil {
			httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi đọc dịch vụ")
			return
		}
		items = append(items, s)
	}
	httpx.WriteJSON(w, http.StatusOK, map[string]any{"items": items})
}

func (h *Handler) CreateService(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	if claims.Role != "owner" {
		httpx.WriteError(w, http.StatusForbidden, "FORBIDDEN", "Chỉ chủ trọ mới được tạo dịch vụ")
		return
	}

	var req createServiceRequest
	if err := httpx.DecodeJSON(r, &req); err != nil {
		httpx.WriteError(w, http.StatusBadRequest, "INVALID_JSON", "Dữ liệu JSON không hợp lệ")
		return
	}
	req.Name = strings.TrimSpace(req.Name)
	if req.Name == "" || req.UnitPrice < 0 ||
		(req.PricingMode != "per_room" && req.PricingMode != "per_person" && req.PricingMode != "per_quantity") {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "Tên dịch vụ, đơn giá hoặc cách tính không hợp lệ")
		return
	}

	var s ServiceDto
	err := h.db.QueryRow(r.Context(), `
		INSERT INTO services (organization_id, name, pricing_mode, unit_price)
		VALUES ($1, $2, $3, $4)
		RETURNING id, name, pricing_mode, unit_price
	`, claims.OrganizationID, req.Name, req.PricingMode, req.UnitPrice).
		Scan(&s.ID, &s.Name, &s.PricingMode, &s.UnitPrice)
	if err != nil {
		httpx.WriteError(w, http.StatusConflict, "SERVICE_EXISTS", "Dịch vụ đã tồn tại")
		return
	}

	httpx.WriteJSON(w, http.StatusCreated, s)
}

func (h *Handler) RecordMeterReading(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	if claims.Role != "owner" && claims.Role != "staff" {
		httpx.WriteError(w, http.StatusForbidden, "FORBIDDEN", "Không có quyền ghi chỉ số điện nước")
		return
	}

	var req recordMeterReadingRequest
	if err := httpx.DecodeJSON(r, &req); err != nil {
		httpx.WriteError(w, http.StatusBadRequest, "INVALID_JSON", "Dữ liệu JSON không hợp lệ")
		return
	}
	if req.RoomID == "" || len(req.BillingPeriod) != 7 ||
		req.ElectricityOld < 0 || req.ElectricityNew < req.ElectricityOld ||
		req.WaterOld < 0 || req.WaterNew < req.WaterOld {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "Chỉ số điện nước hoặc kỳ hóa đơn (YYYY-MM) không hợp lệ")
		return
	}

	var readingID string
	err := h.db.QueryRow(r.Context(), `
		INSERT INTO meter_readings (organization_id, room_id, billing_period, electricity_old, electricity_new, water_old, water_new, meter_photo_url, recorded_by)
		VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9)
		ON CONFLICT (room_id, billing_period)
		DO UPDATE SET electricity_old = EXCLUDED.electricity_old,
		              electricity_new = EXCLUDED.electricity_new,
		              water_old = EXCLUDED.water_old,
		              water_new = EXCLUDED.water_new,
		              meter_photo_url = CASE WHEN EXCLUDED.meter_photo_url <> '' THEN EXCLUDED.meter_photo_url ELSE meter_readings.meter_photo_url END,
		              recorded_by = EXCLUDED.recorded_by,
		              recorded_at = NOW()
		WHERE meter_readings.organization_id = $1
		RETURNING id
	`, claims.OrganizationID, req.RoomID, req.BillingPeriod,
		req.ElectricityOld, req.ElectricityNew, req.WaterOld, req.WaterNew, strings.TrimSpace(req.MeterPhotoURL), claims.UserID).
		Scan(&readingID)
	if err != nil {
		httpx.WriteError(w, http.StatusBadRequest, "METER_SAVE_FAILED", "Không thể lưu chỉ số điện nước")
		return
	}

	httpx.WriteJSON(w, http.StatusOK, map[string]string{
		"id":             readingID,
		"room_id":        req.RoomID,
		"billing_period": req.BillingPeriod,
	})
}

func (h *Handler) ListInvoices(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}

	period := strings.TrimSpace(r.URL.Query().Get("billing_period"))
	status := strings.TrimSpace(r.URL.Query().Get("status"))

	rows, err := h.db.Query(r.Context(), `
		SELECT i.id, i.contract_id, i.room_id, rm.code, i.billing_period,
		       i.total_amount, i.paid_amount, i.status, i.qr_payload
		FROM invoices i
		JOIN rooms rm ON rm.id = i.room_id
		LEFT JOIN tenants t ON t.id = (SELECT tenant_id FROM contracts c WHERE c.id = i.contract_id)
		WHERE i.organization_id = $1
		  AND ($2 = '' OR i.billing_period = $2)
		  AND ($3 = '' OR i.status = $3)
		  AND ($4 <> 'tenant' OR t.user_id = $5)
		ORDER BY i.billing_period DESC, rm.code ASC
	`, claims.OrganizationID, period, status, claims.Role, claims.UserID)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tải danh sách hóa đơn")
		return
	}
	defer rows.Close()

	items := make([]InvoiceDto, 0)
	for rows.Next() {
		var inv InvoiceDto
		if err := rows.Scan(&inv.ID, &inv.ContractID, &inv.RoomID, &inv.RoomCode, &inv.BillingPeriod,
			&inv.TotalAmount, &inv.PaidAmount, &inv.Status, &inv.QRPayload); err != nil {
			httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi đọc hóa đơn")
			return
		}
		items = append(items, inv)
	}
	httpx.WriteJSON(w, http.StatusOK, map[string]any{"items": items})
}

func (h *Handler) CreateInvoice(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	if claims.Role != "owner" && claims.Role != "staff" {
		httpx.WriteError(w, http.StatusForbidden, "FORBIDDEN", "Không có quyền lập hóa đơn")
		return
	}

	var req createInvoiceRequest
	if err := httpx.DecodeJSON(r, &req); err != nil {
		httpx.WriteError(w, http.StatusBadRequest, "INVALID_JSON", "Dữ liệu JSON không hợp lệ")
		return
	}
	if req.ContractID == "" || len(req.BillingPeriod) != 7 || strings.TrimSpace(req.IdempotencyKey) == "" {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "Thiếu hợp đồng, kỳ hóa đơn (YYYY-MM) hoặc idempotency_key")
		return
	}

	tx, err := h.db.Begin(r.Context())
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể khởi tạo giao dịch")
		return
	}
	defer func() { _ = tx.Rollback(r.Context()) }()

	// Idempotency check
	var existing InvoiceDto
	err = tx.QueryRow(r.Context(), `
		SELECT i.id, i.contract_id, i.room_id, rm.code, i.billing_period,
		       i.total_amount, i.paid_amount, i.status, i.qr_payload
		FROM invoices i
		JOIN rooms rm ON rm.id = i.room_id
		WHERE i.organization_id = $1 AND i.idempotency_key = $2
	`, claims.OrganizationID, req.IdempotencyKey).Scan(
		&existing.ID, &existing.ContractID, &existing.RoomID, &existing.RoomCode,
		&existing.BillingPeriod, &existing.TotalAmount, &existing.PaidAmount, &existing.Status, &existing.QRPayload,
	)
	if err == nil {
		httpx.WriteJSON(w, http.StatusOK, existing)
		return
	}

	var (
		roomID, roomCode, waterMode, bankBIN, bankAccNo string
		monthlyRent, elecPrice, waterPrice              int64
	)
	err = tx.QueryRow(r.Context(), `
		SELECT c.room_id, rm.code, c.monthly_rent,
		       o.electricity_unit_price, o.water_billing_mode, o.water_unit_price,
		       o.bank_bin, o.bank_account_no
		FROM contracts c
		JOIN rooms rm ON rm.id = c.room_id
		JOIN organizations o ON o.id = c.organization_id
		WHERE c.id = $1 AND c.organization_id = $2 AND c.status = 'active'
	`, req.ContractID, claims.OrganizationID).Scan(
		&roomID, &roomCode, &monthlyRent,
		&elecPrice, &waterMode, &waterPrice,
		&bankBIN, &bankAccNo,
	)
	if errors.Is(err, pgx.ErrNoRows) {
		httpx.WriteError(w, http.StatusNotFound, "CONTRACT_NOT_FOUND", "Không tìm thấy hợp đồng đang hoạt động")
		return
	}
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi tải thông tin hợp đồng")
		return
	}

	var elecOld, elecNew, waterOld, waterNew int
	err = tx.QueryRow(r.Context(), `
		SELECT electricity_old, electricity_new, water_old, water_new
		FROM meter_readings
		WHERE room_id = $1 AND organization_id = $2 AND billing_period = $3
	`, roomID, claims.OrganizationID, req.BillingPeriod).Scan(&elecOld, &elecNew, &waterOld, &waterNew)
	if err != nil && !errors.Is(err, pgx.ErrNoRows) {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi đọc chỉ số điện nước")
		return
	}

	svcRows, err := tx.Query(r.Context(), `
		SELECT s.name, s.pricing_mode, cs.quantity, COALESCE(cs.unit_price_override, s.unit_price)
		FROM contract_services cs
		JOIN services s ON s.id = cs.service_id
		WHERE cs.contract_id = $1 AND cs.organization_id = $2
	`, req.ContractID, claims.OrganizationID)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi tải dịch vụ hợp đồng")
		return
	}
	services := make([]ServiceChargeInput, 0)
	for svcRows.Next() {
		var s ServiceChargeInput
		if err := svcRows.Scan(&s.Name, &s.PricingMode, &s.Quantity, &s.UnitPrice); err != nil {
			svcRows.Close()
			httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi đọc dịch vụ hợp đồng")
			return
		}
		services = append(services, s)
	}
	svcRows.Close()

	calc, err := CalculateInvoice(InvoiceCalculationInput{
		MonthlyRent:          monthlyRent,
		ElectricityOld:       elecOld,
		ElectricityNew:       elecNew,
		ElectricityUnitPrice: elecPrice,
		WaterBillingMode:     waterMode,
		WaterOld:             waterOld,
		WaterNew:             waterNew,
		WaterUnitPrice:       waterPrice,
		Services:             services,
	})
	if err != nil {
		httpx.WriteError(w, http.StatusBadRequest, "CALCULATION_ERROR", err.Error())
		return
	}

	qrPayload := BuildVietQRPayload(bankBIN, bankAccNo, calc.TotalAmount, fmt.Sprintf("P%s %s", roomCode, req.BillingPeriod))

	var inv InvoiceDto
	err = tx.QueryRow(r.Context(), `
		INSERT INTO invoices (organization_id, contract_id, room_id, billing_period, total_amount, qr_payload, idempotency_key, issued_by)
		VALUES ($1, $2, $3, $4, $5, $6, $7, $8)
		RETURNING id, contract_id, room_id, billing_period, total_amount, paid_amount, status, qr_payload
	`, claims.OrganizationID, req.ContractID, roomID, req.BillingPeriod, calc.TotalAmount, qrPayload, req.IdempotencyKey, claims.UserID).
		Scan(&inv.ID, &inv.ContractID, &inv.RoomID, &inv.BillingPeriod, &inv.TotalAmount, &inv.PaidAmount, &inv.Status, &inv.QRPayload)
	if err != nil {
		httpx.WriteError(w, http.StatusConflict, "INVOICE_EXISTS", "Hóa đơn kỳ này cho hợp đồng đã tồn tại")
		return
	}
	inv.RoomCode = roomCode

	for _, item := range calc.Items {
		_, err = tx.Exec(r.Context(), `
			INSERT INTO invoice_items (invoice_id, item_type, name, quantity, unit_price, amount)
			VALUES ($1, $2, $3, $4, $5, $6)
		`, inv.ID, item.ItemType, item.Name, item.Quantity, item.UnitPrice, item.Amount)
		if err != nil {
			httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể lưu chi tiết hóa đơn")
			return
		}
	}

	if err := tx.Commit(r.Context()); err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể chốt hóa đơn")
		return
	}

	httpx.WriteJSON(w, http.StatusCreated, inv)
}

func (h *Handler) CreatePayment(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}

	var req createPaymentRequest
	if err := httpx.DecodeJSON(r, &req); err != nil {
		httpx.WriteError(w, http.StatusBadRequest, "INVALID_JSON", "Dữ liệu JSON không hợp lệ")
		return
	}
	if req.InvoiceID == "" || req.Amount <= 0 || strings.TrimSpace(req.IdempotencyKey) == "" ||
		(req.Method != "cash" && req.Method != "bank_transfer") {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "Thông tin thanh toán không hợp lệ")
		return
	}

	tx, err := h.db.Begin(r.Context())
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi khởi tạo giao dịch")
		return
	}
	defer func() { _ = tx.Rollback(r.Context()) }()

	var existingID, existingStatus string
	err = tx.QueryRow(r.Context(),
		`SELECT id, status FROM payments WHERE organization_id = $1 AND idempotency_key = $2`,
		claims.OrganizationID, req.IdempotencyKey,
	).Scan(&existingID, &existingStatus)
	if err == nil {
		httpx.WriteJSON(w, http.StatusOK, map[string]string{"id": existingID, "status": existingStatus})
		return
	}

	var totalAmount, paidAmount int64
	var invStatus string
	err = tx.QueryRow(r.Context(),
		`SELECT total_amount, paid_amount, status FROM invoices WHERE id = $1 AND organization_id = $2 FOR UPDATE`,
		req.InvoiceID, claims.OrganizationID,
	).Scan(&totalAmount, &paidAmount, &invStatus)
	if err != nil {
		httpx.WriteError(w, http.StatusNotFound, "INVOICE_NOT_FOUND", "Không tìm thấy hóa đơn")
		return
	}
	if invStatus == "paid" || invStatus == "cancelled" {
		httpx.WriteError(w, http.StatusConflict, "INVOICE_CLOSED", "Hóa đơn đã hoàn tất hoặc đã hủy")
		return
	}
	if paidAmount+req.Amount > totalAmount {
		httpx.WriteError(w, http.StatusBadRequest, "OVERPAYMENT", "Số tiền thanh toán vượt quá công nợ còn lại")
		return
	}

	// Owner/staff recording payment is approved immediately; tenant reporting transfer enters pending_review.
	payStatus := "approved"
	if claims.Role == "tenant" {
		payStatus = "pending_review"
	}

	var payID string
	err = tx.QueryRow(r.Context(), `
		INSERT INTO payments (organization_id, invoice_id, amount, method, status, proof_image_url, note, idempotency_key, submitted_by, approved_by, approved_at)
		VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9,
		        CASE WHEN $5 = 'approved' THEN $9 ELSE NULL END,
		        CASE WHEN $5 = 'approved' THEN NOW() ELSE NULL END)
		RETURNING id
	`, claims.OrganizationID, req.InvoiceID, req.Amount, req.Method, payStatus,
		strings.TrimSpace(req.ProofImageURL), strings.TrimSpace(req.Note), req.IdempotencyKey, claims.UserID).
		Scan(&payID)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể ghi nhận thanh toán")
		return
	}

	if payStatus == "approved" {
		newPaid := paidAmount + req.Amount
		newInvStatus := "partial"
		if newPaid >= totalAmount {
			newInvStatus = "paid"
		}
		_, err = tx.Exec(r.Context(),
			`UPDATE invoices SET paid_amount = $2, status = $3, updated_at = NOW() WHERE id = $1`,
			req.InvoiceID, newPaid, newInvStatus,
		)
	} else {
		_, err = tx.Exec(r.Context(),
			`UPDATE invoices SET status = 'pending_review', updated_at = NOW() WHERE id = $1`,
			req.InvoiceID,
		)
	}
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể cập nhật trạng thái hóa đơn")
		return
	}

	if err := tx.Commit(r.Context()); err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể lưu thanh toán")
		return
	}

	httpx.WriteJSON(w, http.StatusCreated, map[string]string{"id": payID, "status": payStatus})
}

func (h *Handler) ApprovePayment(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	if claims.Role != "owner" && claims.Role != "staff" {
		httpx.WriteError(w, http.StatusForbidden, "FORBIDDEN", "Không có quyền duyệt thanh toán")
		return
	}

	paymentID := r.PathValue("id")
	tx, err := h.db.Begin(r.Context())
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi khởi tạo giao dịch")
		return
	}
	defer func() { _ = tx.Rollback(r.Context()) }()

	var invoiceID, payStatus string
	var amount int64
	err = tx.QueryRow(r.Context(), `
		SELECT invoice_id, amount, status FROM payments
		WHERE id = $1 AND organization_id = $2 FOR UPDATE
	`, paymentID, claims.OrganizationID).Scan(&invoiceID, &amount, &payStatus)
	if err != nil {
		httpx.WriteError(w, http.StatusNotFound, "PAYMENT_NOT_FOUND", "Không tìm thấy phiếu thanh toán")
		return
	}
	if payStatus != "pending_review" {
		httpx.WriteError(w, http.StatusConflict, "PAYMENT_ALREADY_PROCESSED", "Phiếu thanh toán đã được xử lý")
		return
	}

	var totalAmount, paidAmount int64
	err = tx.QueryRow(r.Context(), `
		SELECT total_amount, paid_amount FROM invoices WHERE id = $1 AND organization_id = $2 FOR UPDATE
	`, invoiceID, claims.OrganizationID).Scan(&totalAmount, &paidAmount)
	if err != nil {
		httpx.WriteError(w, http.StatusNotFound, "INVOICE_NOT_FOUND", "Không tìm thấy hóa đơn")
		return
	}

	_, err = tx.Exec(r.Context(), `
		UPDATE payments SET status = 'approved', approved_by = $2, approved_at = NOW() WHERE id = $1
	`, paymentID, claims.UserID)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể duyệt thanh toán")
		return
	}

	newPaid := paidAmount + amount
	newInvStatus := "partial"
	if newPaid >= totalAmount {
		newInvStatus = "paid"
	}
	_, err = tx.Exec(r.Context(), `
		UPDATE invoices SET paid_amount = $2, status = $3, updated_at = NOW() WHERE id = $1
	`, invoiceID, newPaid, newInvStatus)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể cập nhật hóa đơn")
		return
	}

	if err := tx.Commit(r.Context()); err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể hoàn tất duyệt")
		return
	}
	httpx.WriteJSON(w, http.StatusOK, map[string]string{"id": paymentID, "status": "approved", "invoice_status": newInvStatus})
}

func (h *Handler) RejectPayment(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	if claims.Role != "owner" && claims.Role != "staff" {
		httpx.WriteError(w, http.StatusForbidden, "FORBIDDEN", "Không có quyền từ chối thanh toán")
		return
	}

	paymentID := r.PathValue("id")
	tx, err := h.db.Begin(r.Context())
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi khởi tạo giao dịch")
		return
	}
	defer func() { _ = tx.Rollback(r.Context()) }()

	var invoiceID, payStatus string
	err = tx.QueryRow(r.Context(), `
		SELECT invoice_id, status FROM payments WHERE id = $1 AND organization_id = $2 FOR UPDATE
	`, paymentID, claims.OrganizationID).Scan(&invoiceID, &payStatus)
	if err != nil || payStatus != "pending_review" {
		httpx.WriteError(w, http.StatusConflict, "INVALID_PAYMENT_STATE", "Không thể từ chối phiếu thanh toán này")
		return
	}

	_, err = tx.Exec(r.Context(), `UPDATE payments SET status = 'rejected', approved_by = $2, approved_at = NOW() WHERE id = $1`, paymentID, claims.UserID)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi cập nhật thanh toán")
		return
	}

	_, err = tx.Exec(r.Context(), `
		UPDATE invoices
		SET status = CASE WHEN paid_amount > 0 THEN 'partial' ELSE 'issued' END, updated_at = NOW()
		WHERE id = $1
	`, invoiceID)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi khôi phục trạng thái hóa đơn")
		return
	}

	if err := tx.Commit(r.Context()); err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể lưu từ chối")
		return
	}
	httpx.WriteJSON(w, http.StatusOK, map[string]string{"id": paymentID, "status": "rejected"})
}

type ExpenseDto struct {
	ID            string `json:"id"`
	Title         string `json:"title"`
	Category      string `json:"category"`
	Amount        int64  `json:"amount"`
	BillingPeriod string `json:"billing_period"`
	Note          string `json:"note"`
}

func (h *Handler) ListExpenses(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	period := strings.TrimSpace(r.URL.Query().Get("billing_period"))
	rows, err := h.db.Query(r.Context(), `
		SELECT id, title, category, amount, billing_period, note
		FROM expenses
		WHERE organization_id = $1 AND ($2 = '' OR billing_period = $2)
		ORDER BY created_at DESC
	`, claims.OrganizationID, period)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tải danh sách chi phí")
		return
	}
	defer rows.Close()

	items := make([]ExpenseDto, 0)
	for rows.Next() {
		var e ExpenseDto
		if err := rows.Scan(&e.ID, &e.Title, &e.Category, &e.Amount, &e.BillingPeriod, &e.Note); err != nil {
			httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi đọc dữ liệu chi phí")
			return
		}
		items = append(items, e)
	}
	httpx.WriteJSON(w, http.StatusOK, map[string]any{"items": items})
}

func (h *Handler) CreateExpense(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	if claims.Role != "owner" && claims.Role != "staff" {
		httpx.WriteError(w, http.StatusForbidden, "FORBIDDEN", "Không có quyền ghi chi phí")
		return
	}
	var req struct {
		Title         string `json:"title"`
		Category      string `json:"category"`
		Amount        int64  `json:"amount"`
		BillingPeriod string `json:"billing_period"`
		Note          string `json:"note"`
	}
	if err := httpx.DecodeJSON(r, &req); err != nil || strings.TrimSpace(req.Title) == "" || req.Amount <= 0 || len(req.BillingPeriod) != 7 ||
		(req.Category != "repair" && req.Category != "utility" && req.Category != "other") {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "Thông tin phiếu chi không hợp lệ")
		return
	}
	var e ExpenseDto
	err := h.db.QueryRow(r.Context(), `
		INSERT INTO expenses (organization_id, title, category, amount, billing_period, note, created_by)
		VALUES ($1, $2, $3, $4, $5, $6, $7)
		RETURNING id, title, category, amount, billing_period, note
	`, claims.OrganizationID, strings.TrimSpace(req.Title), req.Category, req.Amount, req.BillingPeriod, strings.TrimSpace(req.Note), claims.UserID).
		Scan(&e.ID, &e.Title, &e.Category, &e.Amount, &e.BillingPeriod, &e.Note)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể lưu phiếu chi")
		return
	}
	httpx.WriteJSON(w, http.StatusCreated, e)
}

func (h *Handler) DeleteExpense(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	if claims.Role != "owner" {
		httpx.WriteError(w, http.StatusForbidden, "FORBIDDEN", "Chỉ chủ trọ mới được xóa phiếu chi")
		return
	}
	expID := r.PathValue("id")
	tag, err := h.db.Exec(r.Context(), `DELETE FROM expenses WHERE id = $1 AND organization_id = $2`, expID, claims.OrganizationID)
	if err != nil || tag.RowsAffected() == 0 {
		httpx.WriteError(w, http.StatusNotFound, "EXPENSE_NOT_FOUND", "Không tìm thấy phiếu chi")
		return
	}
	httpx.WriteJSON(w, http.StatusOK, map[string]string{"deleted": expID})
}

// AdjustInvoice records an audit-logged +/- adjustment to an issued invoice and updates its status.
func (h *Handler) AdjustInvoice(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	if claims.Role != "owner" && claims.Role != "staff" {
		httpx.WriteError(w, http.StatusForbidden, "FORBIDDEN", "Không có quyền điều chỉnh hóa đơn")
		return
	}

	invoiceID := r.PathValue("id")
	var req struct {
		DeltaAmount int64  `json:"delta_amount"`
		Reason      string `json:"reason"`
	}
	if err := httpx.DecodeJSON(r, &req); err != nil || req.DeltaAmount == 0 || strings.TrimSpace(req.Reason) == "" {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "Vui lòng nhập số tiền điều chỉnh khác 0 và lý do")
		return
	}

	tx, err := h.db.Begin(r.Context())
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể khởi tạo giao dịch")
		return
	}
	defer func() { _ = tx.Rollback(r.Context()) }()

	var currentTotal, paidAmount int64
	var currentStatus string
	err = tx.QueryRow(r.Context(), `
		SELECT total_amount, paid_amount, status
		FROM invoices
		WHERE id = $1 AND organization_id = $2
		FOR UPDATE
	`, invoiceID, claims.OrganizationID).Scan(&currentTotal, &paidAmount, &currentStatus)
	if errors.Is(err, pgx.ErrNoRows) {
		httpx.WriteError(w, http.StatusNotFound, "INVOICE_NOT_FOUND", "Không tìm thấy hóa đơn")
		return
	}
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi tải hóa đơn")
		return
	}
	if currentStatus == "cancelled" {
		httpx.WriteError(w, http.StatusConflict, "INVOICE_CANCELLED", "Không thể điều chỉnh hóa đơn đã hủy")
		return
	}

	newTotal := currentTotal + req.DeltaAmount
	if newTotal < 0 {
		newTotal = 0
	}
	newStatus := "issued"
	if paidAmount >= newTotal {
		newStatus = "paid"
	} else if paidAmount > 0 {
		newStatus = "partial"
	}

	_, err = tx.Exec(r.Context(), `
		INSERT INTO invoice_adjustments (organization_id, invoice_id, delta_amount, reason, created_by)
		VALUES ($1, $2, $3, $4, $5)
	`, claims.OrganizationID, invoiceID, req.DeltaAmount, strings.TrimSpace(req.Reason), claims.UserID)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể lưu lịch sử điều chỉnh")
		return
	}

	_, err = tx.Exec(r.Context(), `
		UPDATE invoices SET total_amount = $3, status = $4, updated_at = NOW()
		WHERE id = $1 AND organization_id = $2
	`, invoiceID, claims.OrganizationID, newTotal, newStatus)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể cập nhật hóa đơn")
		return
	}

	if err := tx.Commit(r.Context()); err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể hoàn tất điều chỉnh hóa đơn")
		return
	}

	httpx.WriteJSON(w, http.StatusOK, map[string]any{
		"invoice_id":   invoiceID,
		"total_amount": newTotal,
		"paid_amount":  paidAmount,
		"status":       newStatus,
	})
}
