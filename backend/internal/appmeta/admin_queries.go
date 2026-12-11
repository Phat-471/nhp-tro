package appmeta

import (
	"net/http"
	"strconv"
	"strings"

	"github.com/roomcare/backend/internal/httpx"
)

type AdminDeviceRow struct {
	InstallID        string `json:"install_id"`
	DeviceID         string `json:"device_id"`
	DeviceModel      string `json:"device_model"`
	OSVersion        string `json:"os_version"`
	AppVersionCode   int    `json:"app_version_code"`
	AppVersionName   string `json:"app_version_name"`
	NetworkType      string `json:"network_type"`
	ScreenResolution string `json:"screen_resolution"`
	TotalRamMB       int    `json:"total_ram_mb"`
	AvailableRamMB   int    `json:"available_ram_mb"`
	FreeStorageMB    int    `json:"free_storage_mb"`
	CPUABI           string `json:"cpu_abi"`
	Hardware         string `json:"hardware"`
	AndroidSDK       int    `json:"android_sdk"`
	SecurityPatch    string `json:"security_patch"`
	BatteryLevel     int    `json:"battery_level"`
	IsCharging       bool   `json:"is_charging"`
	AppBuildType     string `json:"app_build_type"`
	LocationLabel    string `json:"location_label"`
	ClientIP         string `json:"client_ip"`
	ISP              string `json:"isp"`
	Timezone         string `json:"timezone"`
	Locale           string `json:"locale"`
	LaunchCount      int    `json:"launch_count"`
	FirstSeenAt      string `json:"first_seen_at"`
	LastSeenAt       string `json:"last_seen_at"`
}

type DeviceEventItem struct {
	ID             string `json:"id"`
	EventType      string `json:"event_type"`
	AppVersionCode int    `json:"app_version_code"`
	Detail         string `json:"detail"`
	CreatedAt      string `json:"created_at"`
}

type AdminOrganizationRow struct {
	ID            string `json:"id"`
	Name          string `json:"name"`
	RoomCount     int    `json:"room_count"`
	OccupiedCount int    `json:"occupied_count"`
	StaffCount    int    `json:"staff_count"`
	InvoiceCount  int    `json:"invoice_count"`
	CreatedAt     string `json:"created_at"`
	LastActiveAt  string `json:"last_active_at"`
}

type AdminErrorGroupRow struct {
	AppVersionCode int    `json:"app_version_code"`
	Detail         string `json:"detail"`
	Occurrences    int    `json:"occurrences"`
	LatestAt       string `json:"latest_at"`
}

func parsePageLimit(r *http.Request) (int, int, int) {
	page, _ := strconv.Atoi(strings.TrimSpace(r.URL.Query().Get("page")))
	limit, _ := strconv.Atoi(strings.TrimSpace(r.URL.Query().Get("limit")))
	if page < 1 {
		page = 1
	}
	if limit < 1 || limit > 100 {
		limit = 20
	}
	return page, limit, (page - 1) * limit
}

// ListDevices returns paginated, filterable device diagnostics without PII.
func (h *Handler) ListDevices(w http.ResponseWriter, r *http.Request) {
	page, limit, offset := parsePageLimit(r)
	q := strings.TrimSpace(r.URL.Query().Get("q"))
	network := strings.ToLower(strings.TrimSpace(r.URL.Query().Get("network_type")))
	verCode, _ := strconv.Atoi(strings.TrimSpace(r.URL.Query().Get("version_code")))

	var total int
	err := h.db.QueryRow(r.Context(), `
		SELECT COUNT(*)
		FROM app_installs
		WHERE ($1 = '' OR device_model ILIKE '%' || $1 || '%' OR os_version ILIKE '%' || $1 || '%' OR timezone ILIKE '%' || $1 || '%')
		  AND ($2 = '' OR network_type = $2)
		  AND ($3 = 0 OR app_version_code = $3)
	`, q, network, verCode).Scan(&total)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể đếm danh sách thiết bị")
		return
	}

	rows, err := h.db.Query(r.Context(), `
		SELECT install_id::text, device_id, device_model, os_version, app_version_code, app_version_name,
		       network_type, screen_resolution, total_ram_mb, available_ram_mb, free_storage_mb,
		       cpu_abi, hardware, android_sdk, security_patch, battery_level, is_charging,
		       app_build_type, location_label, client_ip, isp,
		       timezone, locale, launch_count,
		       to_char(first_seen_at AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
		       to_char(last_seen_at AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
		FROM app_installs
		WHERE ($1 = '' OR device_model ILIKE '%' || $1 || '%' OR os_version ILIKE '%' || $1 || '%' OR timezone ILIKE '%' || $1 || '%' OR location_label ILIKE '%' || $1 || '%')
		  AND ($2 = '' OR network_type = $2)
		  AND ($3 = 0 OR app_version_code = $3)
		ORDER BY last_seen_at DESC
		LIMIT $4 OFFSET $5
	`, q, network, verCode, limit, offset)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tải danh sách thiết bị")
		return
	}
	defer rows.Close()

	items := make([]AdminDeviceRow, 0)
	for rows.Next() {
		var d AdminDeviceRow
		if rows.Scan(
			&d.InstallID, &d.DeviceID, &d.DeviceModel, &d.OSVersion, &d.AppVersionCode, &d.AppVersionName,
			&d.NetworkType, &d.ScreenResolution, &d.TotalRamMB, &d.AvailableRamMB, &d.FreeStorageMB,
			&d.CPUABI, &d.Hardware, &d.AndroidSDK, &d.SecurityPatch, &d.BatteryLevel, &d.IsCharging,
			&d.AppBuildType, &d.LocationLabel, &d.ClientIP, &d.ISP,
			&d.Timezone, &d.Locale, &d.LaunchCount, &d.FirstSeenAt, &d.LastSeenAt,
		) == nil {
			items = append(items, d)
		}
	}
	httpx.WriteJSON(w, http.StatusOK, map[string]any{
		"items": items,
		"total": total,
		"page":  page,
		"limit": limit,
	})
}

// ListDeviceEvents returns the latest 30 telemetry events for one install_id.
func (h *Handler) ListDeviceEvents(w http.ResponseWriter, r *http.Request) {
	installID := strings.TrimSpace(r.PathValue("installId"))
	if len(installID) != 36 {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "installId không hợp lệ")
		return
	}

	rows, err := h.db.Query(r.Context(), `
		SELECT id::text, event_type, app_version_code, detail,
		       to_char(created_at AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
		FROM app_events
		WHERE install_id = $1::uuid
		ORDER BY created_at DESC
		LIMIT 30
	`, installID)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tải lịch sử thiết bị")
		return
	}
	defer rows.Close()

	items := make([]DeviceEventItem, 0)
	for rows.Next() {
		var ev DeviceEventItem
		if rows.Scan(&ev.ID, &ev.EventType, &ev.AppVersionCode, &ev.Detail, &ev.CreatedAt) == nil {
			items = append(items, ev)
		}
	}
	httpx.WriteJSON(w, http.StatusOK, map[string]any{"items": items})
}

// ListOrganizations returns non-financial operational counts per organization.
func (h *Handler) ListOrganizations(w http.ResponseWriter, r *http.Request) {
	page, limit, offset := parsePageLimit(r)
	q := strings.TrimSpace(r.URL.Query().Get("q"))

	var total int
	if err := h.db.QueryRow(r.Context(), `
		SELECT COUNT(*) FROM organizations WHERE ($1 = '' OR name ILIKE '%' || $1 || '%')
	`, q).Scan(&total); err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể đếm danh sách tổ chức")
		return
	}

	rows, err := h.db.Query(r.Context(), `
		SELECT
			o.id::text,
			o.name,
			(SELECT COUNT(*) FROM rooms rm WHERE rm.organization_id = o.id),
			(SELECT COUNT(*) FROM rooms rm WHERE rm.organization_id = o.id AND rm.status = 'occupied'),
			(SELECT COUNT(*) FROM memberships m WHERE m.organization_id = o.id AND m.role = 'staff' AND m.is_active = TRUE),
			(SELECT COUNT(*) FROM invoices i WHERE i.organization_id = o.id),
			to_char(o.created_at AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
			to_char(GREATEST(o.updated_at, COALESCE((SELECT MAX(i.updated_at) FROM invoices i WHERE i.organization_id = o.id), o.updated_at)) AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
		FROM organizations o
		WHERE ($1 = '' OR o.name ILIKE '%' || $1 || '%')
		ORDER BY o.created_at DESC
		LIMIT $2 OFFSET $3
	`, q, limit, offset)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tải danh sách tổ chức")
		return
	}
	defer rows.Close()

	items := make([]AdminOrganizationRow, 0)
	for rows.Next() {
		var org AdminOrganizationRow
		if rows.Scan(&org.ID, &org.Name, &org.RoomCount, &org.OccupiedCount, &org.StaffCount, &org.InvoiceCount, &org.CreatedAt, &org.LastActiveAt) == nil {
			items = append(items, org)
		}
	}
	httpx.WriteJSON(w, http.StatusOK, map[string]any{
		"items": items,
		"total": total,
		"page":  page,
		"limit": limit,
	})
}

// ListErrorEvents returns grouped error events filterable by version and search query.
func (h *Handler) ListErrorEvents(w http.ResponseWriter, r *http.Request) {
	page, limit, offset := parsePageLimit(r)
	q := strings.TrimSpace(r.URL.Query().Get("q"))
	verCode, _ := strconv.Atoi(strings.TrimSpace(r.URL.Query().Get("version_code")))

	rows, err := h.db.Query(r.Context(), `
		SELECT app_version_code, detail, COUNT(*) AS cnt,
		       to_char(MAX(created_at) AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
		FROM app_events
		WHERE event_type = 'error'
		  AND ($1 = '' OR detail ILIKE '%' || $1 || '%')
		  AND ($2 = 0 OR app_version_code = $2)
		GROUP BY app_version_code, detail
		ORDER BY MAX(created_at) DESC
		LIMIT $3 OFFSET $4
	`, q, verCode, limit, offset)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tải nhật ký lỗi")
		return
	}
	defer rows.Close()

	items := make([]AdminErrorGroupRow, 0)
	for rows.Next() {
		var item AdminErrorGroupRow
		if rows.Scan(&item.AppVersionCode, &item.Detail, &item.Occurrences, &item.LatestAt) == nil {
			items = append(items, item)
		}
	}
	httpx.WriteJSON(w, http.StatusOK, map[string]any{
		"items": items,
		"page":  page,
		"limit": limit,
	})
}
