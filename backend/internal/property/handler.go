package property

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

type Property struct {
	ID      string `json:"id"`
	Name    string `json:"name"`
	Address string `json:"address"`
}

type Room struct {
	ID         string `json:"id"`
	PropertyID string `json:"property_id"`
	Code       string `json:"code"`
	BasePrice  int64  `json:"base_price"`
	Status     string `json:"status"`
	Notes      string `json:"notes"`
}

type createPropertyRequest struct {
	Name    string `json:"name"`
	Address string `json:"address"`
}

type createRoomRequest struct {
	PropertyID string `json:"property_id"`
	Code       string `json:"code"`
	BasePrice  int64  `json:"base_price"`
	Notes      string `json:"notes"`
}

type updateRoomRequest struct {
	Code      string `json:"code"`
	BasePrice int64  `json:"base_price"`
	Status    string `json:"status"`
	Notes     string `json:"notes"`
}

func (h *Handler) ListProperties(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}

	rows, err := h.db.Query(r.Context(), `
		SELECT id, name, address
		FROM properties
		WHERE organization_id = $1
		ORDER BY created_at ASC
	`, claims.OrganizationID)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tải danh sách khu trọ")
		return
	}
	defer rows.Close()

	items := make([]Property, 0)
	for rows.Next() {
		var p Property
		if err := rows.Scan(&p.ID, &p.Name, &p.Address); err != nil {
			httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi đọc dữ liệu khu trọ")
			return
		}
		items = append(items, p)
	}

	httpx.WriteJSON(w, http.StatusOK, map[string]any{"items": items})
}

func (h *Handler) CreateProperty(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	if claims.Role != "owner" {
		httpx.WriteError(w, http.StatusForbidden, "FORBIDDEN", "Chỉ chủ trọ mới được tạo khu trọ")
		return
	}

	var req createPropertyRequest
	if err := httpx.DecodeJSON(r, &req); err != nil {
		httpx.WriteError(w, http.StatusBadRequest, "INVALID_JSON", "Dữ liệu JSON không hợp lệ")
		return
	}

	req.Name = strings.TrimSpace(req.Name)
	req.Address = strings.TrimSpace(req.Address)
	if req.Name == "" {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "Tên khu trọ không được để trống")
		return
	}

	var p Property
	err := h.db.QueryRow(r.Context(), `
		INSERT INTO properties (organization_id, name, address)
		VALUES ($1, $2, $3)
		RETURNING id, name, address
	`, claims.OrganizationID, req.Name, req.Address).Scan(&p.ID, &p.Name, &p.Address)
	if err != nil {
		httpx.WriteError(w, http.StatusConflict, "PROPERTY_EXISTS", "Khu trọ đã tồn tại hoặc dữ liệu không hợp lệ")
		return
	}

	httpx.WriteJSON(w, http.StatusCreated, p)
}

func (h *Handler) ListRooms(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}

	statusFilter := strings.TrimSpace(r.URL.Query().Get("status"))
	propertyFilter := strings.TrimSpace(r.URL.Query().Get("property_id"))

	rows, err := h.db.Query(r.Context(), `
		SELECT id, property_id, code, base_price, status, notes
		FROM rooms
		WHERE organization_id = $1
		  AND ($2 = '' OR status = $2)
		  AND ($3 = '' OR property_id::text = $3)
		ORDER BY code ASC
	`, claims.OrganizationID, statusFilter, propertyFilter)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tải danh sách phòng")
		return
	}
	defer rows.Close()

	items := make([]Room, 0)
	for rows.Next() {
		var room Room
		if err := rows.Scan(&room.ID, &room.PropertyID, &room.Code, &room.BasePrice, &room.Status, &room.Notes); err != nil {
			httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi đọc dữ liệu phòng")
			return
		}
		items = append(items, room)
	}

	httpx.WriteJSON(w, http.StatusOK, map[string]any{"items": items})
}

func (h *Handler) CreateRoom(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	if claims.Role != "owner" && claims.Role != "staff" {
		httpx.WriteError(w, http.StatusForbidden, "FORBIDDEN", "Không có quyền tạo phòng")
		return
	}

	var req createRoomRequest
	if err := httpx.DecodeJSON(r, &req); err != nil {
		httpx.WriteError(w, http.StatusBadRequest, "INVALID_JSON", "Dữ liệu JSON không hợp lệ")
		return
	}

	req.PropertyID = strings.TrimSpace(req.PropertyID)
	req.Code = strings.TrimSpace(req.Code)
	if req.PropertyID == "" || req.Code == "" || req.BasePrice < 0 {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "Thiếu khu trọ, mã phòng hoặc giá phòng không hợp lệ")
		return
	}

	var exists bool
	err := h.db.QueryRow(r.Context(),
		`SELECT EXISTS(SELECT 1 FROM properties WHERE id = $1 AND organization_id = $2)`,
		req.PropertyID, claims.OrganizationID,
	).Scan(&exists)
	if err != nil || !exists {
		httpx.WriteError(w, http.StatusNotFound, "PROPERTY_NOT_FOUND", "Không tìm thấy khu trọ")
		return
	}

	var room Room
	err = h.db.QueryRow(r.Context(), `
		INSERT INTO rooms (organization_id, property_id, code, base_price, notes)
		VALUES ($1, $2, $3, $4, $5)
		RETURNING id, property_id, code, base_price, status, notes
	`, claims.OrganizationID, req.PropertyID, req.Code, req.BasePrice, strings.TrimSpace(req.Notes)).
		Scan(&room.ID, &room.PropertyID, &room.Code, &room.BasePrice, &room.Status, &room.Notes)
	if err != nil {
		httpx.WriteError(w, http.StatusConflict, "ROOM_EXISTS", "Mã phòng đã tồn tại trong khu trọ")
		return
	}

	httpx.WriteJSON(w, http.StatusCreated, room)
}

func (h *Handler) UpdateProperty(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	if claims.Role != "owner" {
		httpx.WriteError(w, http.StatusForbidden, "FORBIDDEN", "Chỉ chủ trọ mới được sửa khu trọ")
		return
	}

	propID := r.PathValue("id")
	var req createPropertyRequest
	if err := httpx.DecodeJSON(r, &req); err != nil {
		httpx.WriteError(w, http.StatusBadRequest, "INVALID_JSON", "Dữ liệu JSON không hợp lệ")
		return
	}
	req.Name = strings.TrimSpace(req.Name)
	if req.Name == "" {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "Tên khu trọ không được để trống")
		return
	}

	tag, err := h.db.Exec(r.Context(), `
		UPDATE properties
		SET name = $3, address = $4, updated_at = NOW()
		WHERE id = $1 AND organization_id = $2
	`, propID, claims.OrganizationID, req.Name, strings.TrimSpace(req.Address))
	if err != nil {
		httpx.WriteError(w, http.StatusConflict, "PROPERTY_EXISTS", "Tên khu trọ bị trùng hoặc không hợp lệ")
		return
	}
	if tag.RowsAffected() == 0 {
		httpx.WriteError(w, http.StatusNotFound, "PROPERTY_NOT_FOUND", "Không tìm thấy khu trọ")
		return
	}
	httpx.WriteJSON(w, http.StatusOK, Property{ID: propID, Name: req.Name, Address: strings.TrimSpace(req.Address)})
}

func (h *Handler) DeleteProperty(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	if claims.Role != "owner" {
		httpx.WriteError(w, http.StatusForbidden, "FORBIDDEN", "Chỉ chủ trọ mới được xóa khu trọ")
		return
	}

	propID := r.PathValue("id")
	tag, err := h.db.Exec(r.Context(), `
		DELETE FROM properties WHERE id = $1 AND organization_id = $2
	`, propID, claims.OrganizationID)
	if err != nil {
		httpx.WriteError(w, http.StatusConflict, "PROPERTY_IN_USE", "Khu trọ vẫn còn phòng, không thể xóa")
		return
	}
	if tag.RowsAffected() == 0 {
		httpx.WriteError(w, http.StatusNotFound, "PROPERTY_NOT_FOUND", "Không tìm thấy khu trọ")
		return
	}
	httpx.WriteJSON(w, http.StatusOK, map[string]string{"deleted": propID})
}

func (h *Handler) UpdateRoom(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	if claims.Role != "owner" && claims.Role != "staff" {
		httpx.WriteError(w, http.StatusForbidden, "FORBIDDEN", "Không có quyền sửa phòng")
		return
	}

	roomID := r.PathValue("id")
	var req updateRoomRequest
	if err := httpx.DecodeJSON(r, &req); err != nil {
		httpx.WriteError(w, http.StatusBadRequest, "INVALID_JSON", "Dữ liệu JSON không hợp lệ")
		return
	}
	req.Code = strings.TrimSpace(req.Code)
	if req.Code == "" || req.BasePrice < 0 ||
		(req.Status != "vacant" && req.Status != "occupied" && req.Status != "maintenance" && req.Status != "inactive") {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "Thông tin phòng không hợp lệ")
		return
	}

	var room Room
	err := h.db.QueryRow(r.Context(), `
		UPDATE rooms
		SET code = $3, base_price = $4, status = $5, notes = $6, updated_at = NOW()
		WHERE id = $1 AND organization_id = $2
		RETURNING id, property_id, code, base_price, status, notes
	`, roomID, claims.OrganizationID, req.Code, req.BasePrice, req.Status, strings.TrimSpace(req.Notes)).
		Scan(&room.ID, &room.PropertyID, &room.Code, &room.BasePrice, &room.Status, &room.Notes)
	if err != nil {
		httpx.WriteError(w, http.StatusNotFound, "ROOM_NOT_FOUND", "Không tìm thấy phòng hoặc mã phòng bị trùng")
		return
	}
	httpx.WriteJSON(w, http.StatusOK, room)
}

func (h *Handler) DeleteRoom(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	if claims.Role != "owner" {
		httpx.WriteError(w, http.StatusForbidden, "FORBIDDEN", "Chỉ chủ trọ mới được xóa phòng")
		return
	}

	roomID := r.PathValue("id")
	tag, err := h.db.Exec(r.Context(), `
		DELETE FROM rooms WHERE id = $1 AND organization_id = $2
	`, roomID, claims.OrganizationID)
	if err != nil {
		httpx.WriteError(w, http.StatusConflict, "ROOM_IN_USE", "Phòng đã phát sinh hợp đồng/hóa đơn, hãy chuyển trạng thái ngừng sử dụng")
		return
	}
	if tag.RowsAffected() == 0 {
		httpx.WriteError(w, http.StatusNotFound, "ROOM_NOT_FOUND", "Không tìm thấy phòng")
		return
	}
	httpx.WriteJSON(w, http.StatusOK, map[string]string{"deleted": roomID})
}
