package appmeta

import (
	"crypto/subtle"
	"errors"
	"net"
	"net/http"
	"strconv"
	"strings"
	"sync"
	"time"

	"github.com/jackc/pgx/v5"
	"github.com/jackc/pgx/v5/pgxpool"
	"github.com/roomcare/backend/internal/httpx"
)

type authAttemptBucket struct {
	failures int
	until    time.Time
}

type Handler struct {
	db         *pgxpool.Pool
	adminToken string
	authMu     sync.Mutex
	authFail   map[string]authAttemptBucket
}

func NewHandler(db *pgxpool.Pool, adminToken string) *Handler {
	return &Handler{
		db:         db,
		adminToken: strings.TrimSpace(adminToken),
		authFail:   make(map[string]authAttemptBucket),
	}
}

type AppVersionResponse struct {
	UpdateAvailable   bool   `json:"update_available"`
	LatestVersionCode int    `json:"latest_version_code"`
	LatestVersionName string `json:"latest_version_name"`
	DownloadURL       string `json:"download_url"`
	SHA256            string `json:"sha256"`
	ReleaseNotes      string `json:"release_notes"`
	IsMandatory       bool   `json:"is_mandatory"`
}

type ReleaseDto struct {
	ID           string `json:"id"`
	VersionCode  int    `json:"version_code"`
	VersionName  string `json:"version_name"`
	DownloadURL  string `json:"download_url"`
	SHA256       string `json:"sha256"`
	ReleaseNotes string `json:"release_notes"`
	IsMandatory  bool   `json:"is_mandatory"`
	IsActive     bool   `json:"is_active"`
	CreatedAt    string `json:"created_at"`
}

type TelemetryRequest struct {
	InstallID        string `json:"install_id"`
	DeviceID         string `json:"device_id"`
	EventType        string `json:"event_type"`
	AppVersionCode   int    `json:"app_version_code"`
	AppVersionName   string `json:"app_version_name"`
	DeviceModel      string `json:"device_model"`
	OSVersion        string `json:"os_version"`
	Locale           string `json:"locale"`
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
	Timezone         string `json:"timezone"`
	Detail           string `json:"detail"`
}

type UpsertReleaseRequest struct {
	VersionCode  int    `json:"version_code"`
	VersionName  string `json:"version_name"`
	DownloadURL  string `json:"download_url"`
	SHA256       string `json:"sha256"`
	ReleaseNotes string `json:"release_notes"`
	IsMandatory  bool   `json:"is_mandatory"`
	IsActive     bool   `json:"is_active"`
}

type VersionCount struct {
	VersionCode int    `json:"version_code"`
	VersionName string `json:"version_name"`
	Count       int    `json:"count"`
}

type DeviceCount struct {
	DeviceModel string `json:"device_model"`
	OSVersion   string `json:"os_version"`
	Count       int    `json:"count"`
}

type ErrorEventItem struct {
	VersionCode int    `json:"version_code"`
	Detail      string `json:"detail"`
	CreatedAt   string `json:"created_at"`
}

type DeviceDetailItem struct {
	DeviceModel      string `json:"device_model"`
	OSVersion        string `json:"os_version"`
	AppVersionName   string `json:"app_version_name"`
	NetworkType      string `json:"network_type"`
	ScreenResolution string `json:"screen_resolution"`
	TotalRamMB       int    `json:"total_ram_mb"`
	AvailableRamMB   int    `json:"available_ram_mb"`
	FreeStorageMB    int    `json:"free_storage_mb"`
	CPUABI           string `json:"cpu_abi"`
	Hardware         string `json:"hardware"`
	AndroidSDK       int    `json:"android_sdk"`
	BatteryLevel     int    `json:"battery_level"`
	IsCharging       bool   `json:"is_charging"`
	LocationLabel    string `json:"location_label"`
	ISP              string `json:"isp"`
	Timezone         string `json:"timezone"`
	Locale           string `json:"locale"`
	LaunchCount      int    `json:"launch_count"`
	LastSeenAt       string `json:"last_seen_at"`
}

type DailyActivityPoint struct {
	Date          string `json:"date"`
	ActiveDevices int    `json:"active_devices"`
	AppOpens      int    `json:"app_opens"`
	APKDownloads  int    `json:"apk_downloads"`
}

type NetworkCount struct {
	NetworkType string `json:"network_type"`
	Count       int    `json:"count"`
}

type OverviewStats struct {
	TotalInstalls    int                    `json:"total_installs"`
	DAU24h           int                    `json:"dau_24h"`
	MAU30d           int                    `json:"mau_30d"`
	APKDownloads     int                    `json:"apk_downloads"`
	Errors7d         int                    `json:"errors_7d"`
	TotalOrgs        int                    `json:"total_orgs"`
	TotalRooms       int                    `json:"total_rooms"`
	OccupiedRooms    int                    `json:"occupied_rooms"`
	TotalInvoices    int                    `json:"total_invoices"`
	DailyActivity    []DailyActivityPoint   `json:"daily_activity"`
	NetworkBreakdown []NetworkCount         `json:"network_breakdown"`
	VersionBreakdown []VersionCount         `json:"version_breakdown"`
	DeviceBreakdown  []DeviceCount          `json:"device_breakdown"`
	RecentInstalls   []DeviceDetailItem     `json:"recent_installs"`
	RecentErrors     []ErrorEventItem       `json:"recent_errors"`
}

func IsValidEventType(eventType string) bool {
	switch eventType {
	case "install", "app_open", "download_apk", "update_started", "error":
		return true
	default:
		return false
	}
}

func ValidateTelemetryRequest(req *TelemetryRequest) string {
	req.InstallID = strings.TrimSpace(req.InstallID)
	req.EventType = strings.TrimSpace(req.EventType)
	req.AppVersionName = strings.TrimSpace(req.AppVersionName)
	req.DeviceModel = truncateRunes(strings.TrimSpace(req.DeviceModel), 80)
	req.OSVersion = truncateRunes(strings.TrimSpace(req.OSVersion), 40)
	req.Locale = truncateRunes(strings.TrimSpace(req.Locale), 20)
	if req.Locale == "" {
		req.Locale = "vi-VN"
	}
	req.NetworkType = truncateRunes(strings.ToLower(strings.TrimSpace(req.NetworkType)), 20)
	req.ScreenResolution = truncateRunes(strings.TrimSpace(req.ScreenResolution), 24)
	if req.TotalRamMB < 0 {
		req.TotalRamMB = 0
	}
	if req.FreeStorageMB < 0 {
		req.FreeStorageMB = 0
	}
	req.DeviceID = truncateRunes(strings.TrimSpace(req.DeviceID), 64)
	req.CPUABI = truncateRunes(strings.TrimSpace(req.CPUABI), 32)
	req.Hardware = truncateRunes(strings.TrimSpace(req.Hardware), 64)
	req.SecurityPatch = truncateRunes(strings.TrimSpace(req.SecurityPatch), 24)
	req.AppBuildType = truncateRunes(strings.ToLower(strings.TrimSpace(req.AppBuildType)), 16)
	if req.AvailableRamMB < 0 {
		req.AvailableRamMB = 0
	}
	if req.AndroidSDK < 0 {
		req.AndroidSDK = 0
	}
	if req.BatteryLevel < -1 || req.BatteryLevel > 100 {
		req.BatteryLevel = -1
	}
	req.Timezone = truncateRunes(strings.TrimSpace(req.Timezone), 48)
	req.Detail = truncateRunes(strings.TrimSpace(req.Detail), 240)

	if len(req.InstallID) != 36 {
		return "install_id phải là UUID hợp lệ"
	}
	if !IsValidEventType(req.EventType) {
		return "event_type không hợp lệ"
	}
	if req.AppVersionCode <= 0 || req.AppVersionName == "" {
		return "Thiếu thông tin phiên bản ứng dụng"
	}
	return ""
}

func ValidateReleaseRequest(req *UpsertReleaseRequest) string {
	req.VersionName = strings.TrimSpace(req.VersionName)
	req.DownloadURL = strings.TrimSpace(req.DownloadURL)
	req.SHA256 = strings.ToLower(strings.TrimSpace(req.SHA256))
	req.ReleaseNotes = strings.TrimSpace(req.ReleaseNotes)

	if req.VersionCode <= 0 || req.VersionName == "" {
		return "version_code phải > 0 và version_name không được trống"
	}
	lowerURL := strings.ToLower(req.DownloadURL)
	if !strings.HasPrefix(lowerURL, "https://") && !strings.HasPrefix(lowerURL, "http://") {
		return "download_url phải bắt đầu bằng https:// hoặc http://"
	}
	if req.SHA256 != "" && len(req.SHA256) != 64 {
		return "sha256 phải đủ 64 ký tự hex hoặc để trống"
	}
	return ""
}

func IsUpdateAvailable(latestCode, currentCode int) bool {
	return latestCode > currentCode
}

func clientIPKey(r *http.Request) string {
	if fwd := strings.TrimSpace(r.Header.Get("X-Forwarded-For")); fwd != "" {
		if idx := strings.IndexByte(fwd, ','); idx > 0 {
			fwd = strings.TrimSpace(fwd[:idx])
		}
		if fwd != "" {
			return fwd
		}
	}
	host, _, err := net.SplitHostPort(strings.TrimSpace(r.RemoteAddr))
	if err == nil && host != "" {
		return host
	}
	return strings.TrimSpace(r.RemoteAddr)
}

func (h *Handler) RequireAdmin(next http.HandlerFunc) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		if len(h.adminToken) < 16 {
			httpx.WriteError(w, http.StatusServiceUnavailable, "ADMIN_NOT_CONFIGURED", "Máy chủ chưa cấu hình ADMIN_TOKEN (>= 16 ký tự)")
			return
		}
		ipKey := clientIPKey(r)
		now := time.Now()
		h.authMu.Lock()
		if len(h.authFail) > 1000 {
			h.authFail = make(map[string]authAttemptBucket)
		}
		if bucket, exists := h.authFail[ipKey]; exists && bucket.until.After(now) {
			h.authMu.Unlock()
			httpx.WriteError(w, http.StatusTooManyRequests, "TOO_MANY_ATTEMPTS", "Nhập sai quá nhiều lần. Vui lòng thử lại sau 5 phút.")
			return
		}
		h.authMu.Unlock()

		candidate := strings.TrimSpace(r.Header.Get("X-Admin-Token"))
		if candidate == "" {
			authHeader := strings.TrimSpace(r.Header.Get("Authorization"))
			if strings.HasPrefix(authHeader, "Bearer ") {
				candidate = strings.TrimSpace(strings.TrimPrefix(authHeader, "Bearer "))
			}
		}
		if subtle.ConstantTimeCompare([]byte(candidate), []byte(h.adminToken)) != 1 {
			h.authMu.Lock()
			b := h.authFail[ipKey]
			b.failures++
			if b.failures >= 10 {
				b.until = now.Add(5 * time.Minute)
				b.failures = 0
			}
			h.authFail[ipKey] = b
			h.authMu.Unlock()
			httpx.WriteError(w, http.StatusUnauthorized, "ADMIN_UNAUTHORIZED", "Mã quản trị không hợp lệ")
			return
		}
		h.authMu.Lock()
		delete(h.authFail, ipKey)
		h.authMu.Unlock()
		next(w, r)
	}
}

func (h *Handler) CheckAppVersion(w http.ResponseWriter, r *http.Request) {
	currentCode, _ := strconv.Atoi(strings.TrimSpace(r.URL.Query().Get("current_code")))

	if h.db == nil {
		httpx.WriteJSON(w, http.StatusOK, AppVersionResponse{
			UpdateAvailable:   false,
			LatestVersionCode: currentCode,
		})
		return
	}

	var resp AppVersionResponse
	err := h.db.QueryRow(r.Context(), `
		SELECT version_code, version_name, download_url, sha256, release_notes, is_mandatory
		FROM app_releases
		WHERE is_active = TRUE
		ORDER BY version_code DESC
		LIMIT 1
	`).Scan(&resp.LatestVersionCode, &resp.LatestVersionName, &resp.DownloadURL, &resp.SHA256, &resp.ReleaseNotes, &resp.IsMandatory)

	if errors.Is(err, pgx.ErrNoRows) {
		httpx.WriteJSON(w, http.StatusOK, AppVersionResponse{
			UpdateAvailable:   false,
			LatestVersionCode: currentCode,
		})
		return
	}
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể kiểm tra phiên bản ứng dụng")
		return
	}

	resp.UpdateAvailable = IsUpdateAvailable(resp.LatestVersionCode, currentCode)
	httpx.WriteJSON(w, http.StatusOK, resp)
}

func (h *Handler) RecordTelemetry(w http.ResponseWriter, r *http.Request) {
	var req TelemetryRequest
	if err := httpx.DecodeJSON(r, &req); err != nil {
		httpx.WriteError(w, http.StatusBadRequest, "INVALID_JSON", "Dữ liệu JSON không hợp lệ")
		return
	}
	if msg := ValidateTelemetryRequest(&req); msg != "" {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", msg)
		return
	}

	clientIP := clientIPKey(r)
	locationLabel, isp := LookupIPLocation(clientIP)

	tx, err := h.db.Begin(r.Context())
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi khởi tạo giao dịch")
		return
	}
	defer func() { _ = tx.Rollback(r.Context()) }()

	// Deduplicate by hardware device_id if the same device generated a different install_id earlier.
	effectiveInstallID := req.InstallID
	if req.DeviceID != "" {
		var existingID string
		if err := tx.QueryRow(r.Context(), `
			SELECT install_id::text FROM app_installs WHERE device_id = $1 ORDER BY last_seen_at DESC LIMIT 1
		`, req.DeviceID).Scan(&existingID); err == nil && existingID != "" {
			effectiveInstallID = existingID
		}
	}

	_, err = tx.Exec(r.Context(), `
		INSERT INTO app_installs (
			install_id, device_id, app_version_code, app_version_name, device_model, os_version, locale,
			network_type, screen_resolution, total_ram_mb, available_ram_mb, free_storage_mb,
			cpu_abi, hardware, android_sdk, security_patch, battery_level, is_charging,
			app_build_type, location_label, client_ip, isp, timezone
		)
		VALUES ($1, $2, $3, $4, $5, $6, $7, $8, $9, $10, $11, $12, $13, $14, $15, $16, $17, $18, $19, $20, $21, $22, $23)
		ON CONFLICT (install_id) DO UPDATE SET
			device_id = CASE WHEN EXCLUDED.device_id <> '' THEN EXCLUDED.device_id ELSE app_installs.device_id END,
			app_version_code = EXCLUDED.app_version_code,
			app_version_name = EXCLUDED.app_version_name,
			device_model = CASE WHEN EXCLUDED.device_model <> '' THEN EXCLUDED.device_model ELSE app_installs.device_model END,
			os_version = CASE WHEN EXCLUDED.os_version <> '' THEN EXCLUDED.os_version ELSE app_installs.os_version END,
			locale = CASE WHEN EXCLUDED.locale <> '' THEN EXCLUDED.locale ELSE app_installs.locale END,
			network_type = CASE WHEN EXCLUDED.network_type <> '' THEN EXCLUDED.network_type ELSE app_installs.network_type END,
			screen_resolution = CASE WHEN EXCLUDED.screen_resolution <> '' THEN EXCLUDED.screen_resolution ELSE app_installs.screen_resolution END,
			total_ram_mb = CASE WHEN EXCLUDED.total_ram_mb > 0 THEN EXCLUDED.total_ram_mb ELSE app_installs.total_ram_mb END,
			available_ram_mb = CASE WHEN EXCLUDED.available_ram_mb > 0 THEN EXCLUDED.available_ram_mb ELSE app_installs.available_ram_mb END,
			free_storage_mb = CASE WHEN EXCLUDED.free_storage_mb > 0 THEN EXCLUDED.free_storage_mb ELSE app_installs.free_storage_mb END,
			cpu_abi = CASE WHEN EXCLUDED.cpu_abi <> '' THEN EXCLUDED.cpu_abi ELSE app_installs.cpu_abi END,
			hardware = CASE WHEN EXCLUDED.hardware <> '' THEN EXCLUDED.hardware ELSE app_installs.hardware END,
			android_sdk = CASE WHEN EXCLUDED.android_sdk > 0 THEN EXCLUDED.android_sdk ELSE app_installs.android_sdk END,
			security_patch = CASE WHEN EXCLUDED.security_patch <> '' THEN EXCLUDED.security_patch ELSE app_installs.security_patch END,
			battery_level = CASE WHEN EXCLUDED.battery_level >= 0 THEN EXCLUDED.battery_level ELSE app_installs.battery_level END,
			is_charging = EXCLUDED.is_charging,
			app_build_type = CASE WHEN EXCLUDED.app_build_type <> '' THEN EXCLUDED.app_build_type ELSE app_installs.app_build_type END,
			location_label = CASE WHEN EXCLUDED.location_label <> '' THEN EXCLUDED.location_label ELSE app_installs.location_label END,
			client_ip = CASE WHEN EXCLUDED.client_ip <> '' THEN EXCLUDED.client_ip ELSE app_installs.client_ip END,
			isp = CASE WHEN EXCLUDED.isp <> '' THEN EXCLUDED.isp ELSE app_installs.isp END,
			timezone = CASE WHEN EXCLUDED.timezone <> '' THEN EXCLUDED.timezone ELSE app_installs.timezone END,
			last_seen_at = NOW(),
			launch_count = app_installs.launch_count + CASE WHEN $24 = 'app_open' THEN 1 ELSE 0 END
	`, effectiveInstallID, req.DeviceID, req.AppVersionCode, req.AppVersionName, req.DeviceModel, req.OSVersion, req.Locale,
		req.NetworkType, req.ScreenResolution, req.TotalRamMB, req.AvailableRamMB, req.FreeStorageMB,
		req.CPUABI, req.Hardware, req.AndroidSDK, req.SecurityPatch, req.BatteryLevel, req.IsCharging,
		req.AppBuildType, locationLabel, clientIP, isp, req.Timezone, req.EventType)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể ghi nhận thiết bị")
		return
	}

	_, err = tx.Exec(r.Context(), `
		INSERT INTO app_events (install_id, event_type, app_version_code, detail)
		VALUES ($1, $2, $3, $4)
	`, effectiveInstallID, req.EventType, req.AppVersionCode, req.Detail)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể ghi nhận sự kiện")
		return
	}

	if err := tx.Commit(r.Context()); err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể lưu telemetry")
		return
	}

	httpx.WriteJSON(w, http.StatusCreated, map[string]string{"status": "recorded"})
}

func parseDaysParam(raw string) int {
	days, err := strconv.Atoi(strings.TrimSpace(raw))
	if err != nil || (days != 7 && days != 14 && days != 30) {
		return 14
	}
	return days
}

func (h *Handler) AdminOverview(w http.ResponseWriter, r *http.Request) {
	days := parseDaysParam(r.URL.Query().Get("days"))
	stats := OverviewStats{
		DailyActivity:    make([]DailyActivityPoint, 0),
		NetworkBreakdown: make([]NetworkCount, 0),
		VersionBreakdown: make([]VersionCount, 0),
		DeviceBreakdown:  make([]DeviceCount, 0),
		RecentInstalls:   make([]DeviceDetailItem, 0),
		RecentErrors:     make([]ErrorEventItem, 0),
	}

	err := h.db.QueryRow(r.Context(), `
		SELECT
			COUNT(*),
			COUNT(*) FILTER (WHERE last_seen_at >= NOW() - INTERVAL '24 hours'),
			COUNT(*) FILTER (WHERE last_seen_at >= NOW() - INTERVAL '30 days')
		FROM app_installs
	`).Scan(&stats.TotalInstalls, &stats.DAU24h, &stats.MAU30d)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể đọc thống kê cài đặt")
		return
	}

	err = h.db.QueryRow(r.Context(), `
		SELECT
			COUNT(*) FILTER (WHERE event_type = 'download_apk'),
			COUNT(*) FILTER (WHERE event_type = 'error' AND created_at >= NOW() - INTERVAL '7 days')
		FROM app_events
	`).Scan(&stats.APKDownloads, &stats.Errors7d)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể đọc thống kê sự kiện")
		return
	}

	vRows, err := h.db.Query(r.Context(), `
		SELECT app_version_code, app_version_name, COUNT(*)
		FROM app_installs
		GROUP BY app_version_code, app_version_name
		ORDER BY app_version_code DESC
		LIMIT 10
	`)
	if err == nil {
		defer vRows.Close()
		for vRows.Next() {
			var v VersionCount
			if vRows.Scan(&v.VersionCode, &v.VersionName, &v.Count) == nil {
				stats.VersionBreakdown = append(stats.VersionBreakdown, v)
			}
		}
	}

	dRows, err := h.db.Query(r.Context(), `
		SELECT device_model, os_version, COUNT(*)
		FROM app_installs
		WHERE device_model <> ''
		GROUP BY device_model, os_version
		ORDER BY COUNT(*) DESC
		LIMIT 10
	`)
	if err == nil {
		defer dRows.Close()
		for dRows.Next() {
			var d DeviceCount
			if dRows.Scan(&d.DeviceModel, &d.OSVersion, &d.Count) == nil {
				stats.DeviceBreakdown = append(stats.DeviceBreakdown, d)
			}
		}
	}

	eRows, err := h.db.Query(r.Context(), `
		SELECT app_version_code, detail, to_char(created_at AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
		FROM app_events
		WHERE event_type = 'error'
		ORDER BY created_at DESC
		LIMIT 15
	`)
	if err == nil {
		defer eRows.Close()
		for eRows.Next() {
			var item ErrorEventItem
			if eRows.Scan(&item.VersionCode, &item.Detail, &item.CreatedAt) == nil {
				stats.RecentErrors = append(stats.RecentErrors, item)
			}
		}
	}

	riRows, err := h.db.Query(r.Context(), `
		SELECT device_model, os_version, app_version_name, network_type, screen_resolution,
		       total_ram_mb, available_ram_mb, free_storage_mb, cpu_abi, hardware, android_sdk,
		       battery_level, is_charging, location_label, isp, timezone, locale, launch_count,
		       to_char(last_seen_at AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
		FROM app_installs
		ORDER BY last_seen_at DESC
		LIMIT 25
	`)
	if err == nil {
		defer riRows.Close()
		for riRows.Next() {
			var item DeviceDetailItem
			if riRows.Scan(
				&item.DeviceModel, &item.OSVersion, &item.AppVersionName,
				&item.NetworkType, &item.ScreenResolution, &item.TotalRamMB, &item.AvailableRamMB,
				&item.FreeStorageMB, &item.CPUABI, &item.Hardware, &item.AndroidSDK,
				&item.BatteryLevel, &item.IsCharging, &item.LocationLabel, &item.ISP,
				&item.Timezone, &item.Locale, &item.LaunchCount, &item.LastSeenAt,
			) == nil {
				stats.RecentInstalls = append(stats.RecentInstalls, item)
			}
		}
	}

	_ = h.db.QueryRow(r.Context(), `SELECT COUNT(*) FROM organizations`).Scan(&stats.TotalOrgs)
	_ = h.db.QueryRow(r.Context(), `
		SELECT COUNT(*), COUNT(*) FILTER (WHERE status = 'occupied') FROM rooms
	`).Scan(&stats.TotalRooms, &stats.OccupiedRooms)
	_ = h.db.QueryRow(r.Context(), `SELECT COUNT(*) FROM invoices`).Scan(&stats.TotalInvoices)

	nRows, err := h.db.Query(r.Context(), `
		SELECT CASE WHEN network_type = '' THEN 'unknown' ELSE network_type END, COUNT(*)
		FROM app_installs
		GROUP BY 1
		ORDER BY COUNT(*) DESC
	`)
	if err == nil {
		defer nRows.Close()
		for nRows.Next() {
			var nc NetworkCount
			if nRows.Scan(&nc.NetworkType, &nc.Count) == nil {
				stats.NetworkBreakdown = append(stats.NetworkBreakdown, nc)
			}
		}
	}

	daRows, err := h.db.Query(r.Context(), `
		WITH series AS (
			SELECT generate_series(
				(CURRENT_DATE - ($1::int - 1) * INTERVAL '1 day')::date,
				CURRENT_DATE,
				INTERVAL '1 day'
			)::date AS day
		)
		SELECT
			to_char(s.day, 'MM/DD'),
			COUNT(DISTINCT e.install_id),
			COUNT(*) FILTER (WHERE e.event_type = 'app_open'),
			COUNT(*) FILTER (WHERE e.event_type = 'download_apk')
		FROM series s
		LEFT JOIN app_events e ON (e.created_at AT TIME ZONE 'UTC')::date = s.day
		GROUP BY s.day
		ORDER BY s.day ASC
	`, days)
	if err == nil {
		defer daRows.Close()
		for daRows.Next() {
			var pt DailyActivityPoint
			if daRows.Scan(&pt.Date, &pt.ActiveDevices, &pt.AppOpens, &pt.APKDownloads) == nil {
				stats.DailyActivity = append(stats.DailyActivity, pt)
			}
		}
	}

	httpx.WriteJSON(w, http.StatusOK, stats)
}

func (h *Handler) ListReleases(w http.ResponseWriter, r *http.Request) {
	rows, err := h.db.Query(r.Context(), `
		SELECT id, version_code, version_name, download_url, sha256, release_notes, is_mandatory, is_active,
		       to_char(created_at AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
		FROM app_releases
		ORDER BY version_code DESC
	`)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể tải danh sách phiên bản")
		return
	}
	defer rows.Close()

	items := make([]ReleaseDto, 0)
	for rows.Next() {
		var rel ReleaseDto
		if err := rows.Scan(&rel.ID, &rel.VersionCode, &rel.VersionName, &rel.DownloadURL, &rel.SHA256, &rel.ReleaseNotes, &rel.IsMandatory, &rel.IsActive, &rel.CreatedAt); err != nil {
			httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Lỗi đọc dữ liệu phiên bản")
			return
		}
		items = append(items, rel)
	}
	httpx.WriteJSON(w, http.StatusOK, map[string]any{"items": items})
}

func (h *Handler) UpsertRelease(w http.ResponseWriter, r *http.Request) {
	var req UpsertReleaseRequest
	if err := httpx.DecodeJSON(r, &req); err != nil {
		httpx.WriteError(w, http.StatusBadRequest, "INVALID_JSON", "Dữ liệu JSON không hợp lệ")
		return
	}
	if msg := ValidateReleaseRequest(&req); msg != "" {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", msg)
		return
	}

	var rel ReleaseDto
	err := h.db.QueryRow(r.Context(), `
		INSERT INTO app_releases (version_code, version_name, download_url, sha256, release_notes, is_mandatory, is_active)
		VALUES ($1, $2, $3, $4, $5, $6, $7)
		ON CONFLICT (version_code) DO UPDATE SET
			version_name = EXCLUDED.version_name,
			download_url = EXCLUDED.download_url,
			sha256 = EXCLUDED.sha256,
			release_notes = EXCLUDED.release_notes,
			is_mandatory = EXCLUDED.is_mandatory,
			is_active = EXCLUDED.is_active
		RETURNING id, version_code, version_name, download_url, sha256, release_notes, is_mandatory, is_active,
		          to_char(created_at AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
	`, req.VersionCode, req.VersionName, req.DownloadURL, req.SHA256, req.ReleaseNotes, req.IsMandatory, req.IsActive).
		Scan(&rel.ID, &rel.VersionCode, &rel.VersionName, &rel.DownloadURL, &rel.SHA256, &rel.ReleaseNotes, &rel.IsMandatory, &rel.IsActive, &rel.CreatedAt)
	if err != nil {
		httpx.WriteError(w, http.StatusInternalServerError, "INTERNAL_ERROR", "Không thể lưu phiên bản phát hành")
		return
	}

	httpx.WriteJSON(w, http.StatusCreated, rel)
}

func (h *Handler) UpdateReleaseStatus(w http.ResponseWriter, r *http.Request) {
	versionCode, err := strconv.Atoi(r.PathValue("versionCode"))
	if err != nil || versionCode <= 0 {
		httpx.WriteError(w, http.StatusBadRequest, "VALIDATION_ERROR", "versionCode không hợp lệ")
		return
	}
	var req struct {
		IsActive    bool `json:"is_active"`
		IsMandatory bool `json:"is_mandatory"`
	}
	if err := httpx.DecodeJSON(r, &req); err != nil {
		httpx.WriteError(w, http.StatusBadRequest, "INVALID_JSON", "Dữ liệu JSON không hợp lệ")
		return
	}
	tag, err := h.db.Exec(r.Context(), `
		UPDATE app_releases SET is_active = $2, is_mandatory = $3 WHERE version_code = $1
	`, versionCode, req.IsActive, req.IsMandatory)
	if err != nil || tag.RowsAffected() == 0 {
		httpx.WriteError(w, http.StatusNotFound, "NOT_FOUND", "Không tìm thấy phiên bản")
		return
	}
	httpx.WriteJSON(w, http.StatusOK, map[string]any{"version_code": versionCode, "is_active": req.IsActive, "is_mandatory": req.IsMandatory})
}

func truncateRunes(s string, max int) string {
	r := []rune(s)
	if len(r) <= max {
		return s
	}
	return string(r[:max])
}
