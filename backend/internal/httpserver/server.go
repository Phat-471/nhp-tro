package httpserver

import (
	"compress/gzip"
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"io"
	"log/slog"
	"net/http"
	"os"
	"path/filepath"
	"regexp"
	"strings"
	"time"

	"github.com/jackc/pgx/v5/pgxpool"
	"github.com/roomcare/backend/internal/appmeta"
	"github.com/roomcare/backend/internal/auth"
	"github.com/roomcare/backend/internal/billing"
	"github.com/roomcare/backend/internal/httpx"
	"github.com/roomcare/backend/internal/middleware"
	"github.com/roomcare/backend/internal/org"
	"github.com/roomcare/backend/internal/property"
	"github.com/roomcare/backend/internal/tenant"
)

type healthResponse struct {
	Status  string `json:"status"`
	Service string `json:"service"`
	TimeUTC string `json:"time_utc"`
}

// NewRouter builds the root HTTP handler for the RoomCare API.
func NewRouter(logger *slog.Logger, db *pgxpool.Pool, jwtSecret string, adminTokens ...string) http.Handler {
	adminToken := ""
	if len(adminTokens) > 0 {
		adminToken = adminTokens[0]
	}
	return NewRouterWithOptions(logger, db, jwtSecret, adminToken, "")
}

// NewRouterWithOptions builds the HTTP handler with admin dashboard and APK download support.
func NewRouterWithOptions(logger *slog.Logger, db *pgxpool.Pool, jwtSecret, adminToken, apkDir string) http.Handler {
	mux := http.NewServeMux()
	mux.HandleFunc("GET /healthz", handleHealthz)

	appMetaHandler := appmeta.NewHandler(db, adminToken)
	mux.HandleFunc("GET /admin", appMetaHandler.ServeAdminDashboard)
	mux.HandleFunc("GET /admin/logo.png", appMetaHandler.ServeLogo)
	mux.HandleFunc("GET /api/v1/app/version", appMetaHandler.CheckAppVersion)

	resolvedApkDir := resolveWritableAPKDir(apkDir)
	if resolvedApkDir != "" {
		mux.HandleFunc("GET /downloads/{filename}", handleAPKDownload(resolvedApkDir))
		mux.HandleFunc("POST /api/v1/admin/upload-apk", appMetaHandler.RequireAdmin(handleAPKUpload(resolvedApkDir)))
		mux.HandleFunc("GET /api/v1/admin/apk-files", appMetaHandler.RequireAdmin(handleAPKList(resolvedApkDir)))
		mux.HandleFunc("DELETE /api/v1/admin/apk-files/{filename}", appMetaHandler.RequireAdmin(handleAPKDelete(resolvedApkDir)))
	}

	resolvedMediaDir := resolveWritableMediaDir(resolvedApkDir)
	if resolvedMediaDir != "" {
		mux.HandleFunc("GET /uploads/images/{filename}", handleImageServe(resolvedMediaDir))
	}

	if db != nil {
		authHandler := auth.NewHandler(db, jwtSecret)
		orgHandler := org.NewHandler(db)
		propHandler := property.NewHandler(db)
		tenantHandler := tenant.NewHandler(db)
		billingHandler := billing.NewHandler(db)
		authLimiter := middleware.NewRateLimiter(20, 5*time.Minute)

		// Public auth & anonymous telemetry routes (rate-limited for brute-force protection)
		mux.HandleFunc("POST /api/v1/auth/register-owner", authLimiter.Middleware(authHandler.RegisterOwner))
		mux.HandleFunc("POST /api/v1/auth/login", authLimiter.Middleware(authHandler.Login))
		mux.HandleFunc("POST /api/v1/app/telemetry", appMetaHandler.RecordTelemetry)

		// Admin dashboard APIs protected by ADMIN_TOKEN
		mux.HandleFunc("GET /api/v1/admin/overview", appMetaHandler.RequireAdmin(appMetaHandler.AdminOverview))
		mux.HandleFunc("GET /api/v1/admin/devices", appMetaHandler.RequireAdmin(appMetaHandler.ListDevices))
		mux.HandleFunc("GET /api/v1/admin/devices/{installId}/events", appMetaHandler.RequireAdmin(appMetaHandler.ListDeviceEvents))
		mux.HandleFunc("GET /api/v1/admin/organizations", appMetaHandler.RequireAdmin(appMetaHandler.ListOrganizations))
		mux.HandleFunc("GET /api/v1/admin/users", appMetaHandler.RequireAdmin(appMetaHandler.ListUsers))
		mux.HandleFunc("PATCH /api/v1/admin/users/{id}/status", appMetaHandler.RequireAdmin(appMetaHandler.UpdateUserStatus))
		mux.HandleFunc("POST /api/v1/admin/users/{id}/force-logout", appMetaHandler.RequireAdmin(appMetaHandler.ForceLogoutUser))
		mux.HandleFunc("POST /api/v1/admin/users/{id}/reset-password", appMetaHandler.RequireAdmin(appMetaHandler.ResetUserPassword))
		mux.HandleFunc("GET /api/v1/admin/errors", appMetaHandler.RequireAdmin(appMetaHandler.ListErrorEvents))
		mux.HandleFunc("GET /api/v1/admin/releases", appMetaHandler.RequireAdmin(appMetaHandler.ListReleases))
		mux.HandleFunc("POST /api/v1/admin/releases", appMetaHandler.RequireAdmin(appMetaHandler.UpsertRelease))
		mux.HandleFunc("PATCH /api/v1/admin/releases/{versionCode}", appMetaHandler.RequireAdmin(appMetaHandler.UpdateReleaseStatus))

		// Protected routes
		protected := http.NewServeMux()
		protected.HandleFunc("GET /api/v1/me", handleMe)
		protected.HandleFunc("GET /api/v1/sync/bootstrap", appMetaHandler.BootstrapSync)
		protected.HandleFunc("GET /api/v1/organization/settings", orgHandler.GetSettings)
		protected.HandleFunc("PUT /api/v1/organization/settings", orgHandler.UpdateSettings)
		protected.HandleFunc("GET /api/v1/staff", orgHandler.ListStaff)
		protected.HandleFunc("POST /api/v1/staff", orgHandler.CreateStaff)
		protected.HandleFunc("PUT /api/v1/staff/{id}/permissions", orgHandler.UpdateStaffPermissions)
		protected.HandleFunc("DELETE /api/v1/staff/{id}", orgHandler.DeleteStaff)
		protected.HandleFunc("GET /api/v1/properties", propHandler.ListProperties)
		protected.HandleFunc("POST /api/v1/properties", propHandler.CreateProperty)
		protected.HandleFunc("PUT /api/v1/properties/{id}", propHandler.UpdateProperty)
		protected.HandleFunc("DELETE /api/v1/properties/{id}", propHandler.DeleteProperty)
		protected.HandleFunc("GET /api/v1/rooms", propHandler.ListRooms)
		protected.HandleFunc("POST /api/v1/rooms", propHandler.CreateRoom)
		protected.HandleFunc("PUT /api/v1/rooms/{id}", propHandler.UpdateRoom)
		protected.HandleFunc("DELETE /api/v1/rooms/{id}", propHandler.DeleteRoom)
		protected.HandleFunc("GET /api/v1/rooms/{id}/members", tenantHandler.ListRoomMembers)
		protected.HandleFunc("POST /api/v1/rooms/{id}/members", tenantHandler.AddRoomMember)
		protected.HandleFunc("DELETE /api/v1/rooms/{id}/members/{memberId}", tenantHandler.DeleteRoomMember)
		protected.HandleFunc("POST /api/v1/rooms/{id}/checkout", tenantHandler.CheckoutRoom)
		protected.HandleFunc("GET /api/v1/tenants", tenantHandler.ListTenants)
		protected.HandleFunc("POST /api/v1/tenants", tenantHandler.CreateTenant)
		protected.HandleFunc("POST /api/v1/contracts", tenantHandler.CreateContract)
		protected.HandleFunc("GET /api/v1/maintenance-requests", tenantHandler.ListMaintenanceRequests)
		protected.HandleFunc("POST /api/v1/maintenance-requests", tenantHandler.CreateMaintenanceRequest)
		protected.HandleFunc("PATCH /api/v1/maintenance-requests/{id}", tenantHandler.UpdateMaintenanceStatus)
		protected.HandleFunc("GET /api/v1/services", billingHandler.ListServices)
		protected.HandleFunc("POST /api/v1/services", billingHandler.CreateService)
		protected.HandleFunc("POST /api/v1/meter-readings", billingHandler.RecordMeterReading)
		protected.HandleFunc("GET /api/v1/invoices", billingHandler.ListInvoices)
		protected.HandleFunc("POST /api/v1/invoices", billingHandler.CreateInvoice)
		protected.HandleFunc("POST /api/v1/invoices/{id}/adjust", billingHandler.AdjustInvoice)
		protected.HandleFunc("POST /api/v1/payments", billingHandler.CreatePayment)
		protected.HandleFunc("POST /api/v1/payments/{id}/approve", billingHandler.ApprovePayment)
		protected.HandleFunc("POST /api/v1/payments/{id}/reject", billingHandler.RejectPayment)
		protected.HandleFunc("GET /api/v1/expenses", billingHandler.ListExpenses)
		protected.HandleFunc("POST /api/v1/expenses", billingHandler.CreateExpense)
		protected.HandleFunc("DELETE /api/v1/expenses/{id}", billingHandler.DeleteExpense)
		if resolvedMediaDir != "" {
			protected.HandleFunc("POST /api/v1/uploads/image", handleImageUpload(resolvedMediaDir))
		}

		mux.Handle("/api/v1/", middleware.RequireActiveSession(jwtSecret, db, protected))
	}

	return requestLoggingMiddleware(logger, gzipMiddleware(mux))
}

func resolveWritableAPKDir(configured string) string {
	candidates := make([]string, 0, 2)
	if trimmed := strings.TrimSpace(configured); trimmed != "" {
		candidates = append(candidates, trimmed)
	}
	candidates = append(candidates, "./apk_releases")

	for _, dir := range candidates {
		if err := os.MkdirAll(dir, 0o755); err != nil {
			continue
		}
		probe, err := os.CreateTemp(dir, ".probe-*")
		if err == nil {
			name := probe.Name()
			_ = probe.Close()
			_ = os.Remove(name)
			return dir
		}
	}
	return ""
}

var unsafeFilenameRe = regexp.MustCompile(`[^a-zA-Z0-9._-]+`)

func handleAPKUpload(baseDir string) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		r.Body = http.MaxBytesReader(w, r.Body, 80<<20)
		if err := r.ParseMultipartForm(4 << 20); err != nil {
			httpx.WriteError(w, http.StatusBadRequest, "INVALID_MULTIPART", "File APK không hợp lệ hoặc vượt quá 80MB")
			return
		}
		file, header, err := r.FormFile("apk")
		if err != nil {
			httpx.WriteError(w, http.StatusBadRequest, "MISSING_FILE", "Vui lòng chọn file APK để tải lên")
			return
		}
		defer file.Close()

		cleanName := filepath.Base(header.Filename)
		cleanName = unsafeFilenameRe.ReplaceAllString(cleanName, "-")
		if !strings.HasSuffix(strings.ToLower(cleanName), ".apk") {
			httpx.WriteError(w, http.StatusBadRequest, "INVALID_FILE", "Chỉ chấp nhận tệp định dạng .apk")
			return
		}

		tmpFile, err := os.CreateTemp(baseDir, "upload-*.apk.tmp")
		if err != nil {
			httpx.WriteError(w, http.StatusInternalServerError, "UPLOAD_ERROR", "Không thể ghi tệp trên máy chủ")
			return
		}
		tmpPath := tmpFile.Name()
		cleanupTemp := true
		defer func() {
			if cleanupTemp {
				_ = os.Remove(tmpPath)
			}
		}()

		hasher := sha256.New()
		written, copyErr := io.Copy(io.MultiWriter(tmpFile, hasher), file)
		closeErr := tmpFile.Close()
		if copyErr != nil || closeErr != nil || written == 0 {
			httpx.WriteError(w, http.StatusInternalServerError, "UPLOAD_ERROR", "Lỗi khi lưu dữ liệu APK")
			return
		}

		targetPath := filepath.Join(baseDir, cleanName)
		if err := os.Rename(tmpPath, targetPath); err != nil {
			httpx.WriteError(w, http.StatusInternalServerError, "UPLOAD_ERROR", "Không thể hoàn tất lưu tệp APK")
			return
		}
		_ = os.Chmod(targetPath, 0o644)
		cleanupTemp = false

		scheme := "http"
		if r.TLS != nil || strings.EqualFold(r.Header.Get("X-Forwarded-Proto"), "https") {
			scheme = "https"
		}
		downloadURL := "/downloads/" + cleanName
		if r.Host != "" {
			downloadURL = scheme + "://" + r.Host + "/downloads/" + cleanName
		}

		httpx.WriteJSON(w, http.StatusCreated, map[string]any{
			"filename":     cleanName,
			"download_url": downloadURL,
			"sha256":       hex.EncodeToString(hasher.Sum(nil)),
			"size_bytes":   written,
		})
	}
}

func handleAPKList(baseDir string) http.HandlerFunc {
	type apkFileItem struct {
		Filename   string `json:"filename"`
		SizeBytes  int64  `json:"size_bytes"`
		ModifiedAt string `json:"modified_at"`
	}
	return func(w http.ResponseWriter, _ *http.Request) {
		entries, err := os.ReadDir(baseDir)
		if err != nil {
			httpx.WriteError(w, http.StatusInternalServerError, "READ_ERROR", "Không thể đọc thư mục APK")
			return
		}
		items := make([]apkFileItem, 0)
		for _, entry := range entries {
			if entry.IsDir() || !strings.HasSuffix(strings.ToLower(entry.Name()), ".apk") {
				continue
			}
			info, infoErr := entry.Info()
			if infoErr != nil {
				continue
			}
			items = append(items, apkFileItem{
				Filename:   entry.Name(),
				SizeBytes:  info.Size(),
				ModifiedAt: info.ModTime().UTC().Format(time.RFC3339),
			})
		}
		httpx.WriteJSON(w, http.StatusOK, map[string]any{"items": items})
	}
}

func handleAPKDelete(baseDir string) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		rawName := r.PathValue("filename")
		cleanName := filepath.Base(rawName)
		if cleanName == "." || cleanName == "/" || cleanName != rawName || !strings.HasSuffix(strings.ToLower(cleanName), ".apk") {
			httpx.WriteError(w, http.StatusBadRequest, "INVALID_FILE", "Tên file APK không hợp lệ")
			return
		}
		fullPath := filepath.Join(baseDir, cleanName)
		if err := os.Remove(fullPath); err != nil {
			if os.IsNotExist(err) {
				httpx.WriteError(w, http.StatusNotFound, "NOT_FOUND", "Không tìm thấy tệp APK")
				return
			}
			httpx.WriteError(w, http.StatusInternalServerError, "DELETE_ERROR", "Không thể xóa tệp APK")
			return
		}
		httpx.WriteJSON(w, http.StatusOK, map[string]string{"deleted": cleanName})
	}
}

func handleAPKDownload(baseDir string) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		rawName := r.PathValue("filename")
		cleanName := filepath.Base(rawName)
		if cleanName == "." || cleanName == "/" || cleanName != rawName || !strings.HasSuffix(strings.ToLower(cleanName), ".apk") {
			httpx.WriteError(w, http.StatusBadRequest, "INVALID_FILE", "Tên file APK không hợp lệ")
			return
		}
		fullPath := filepath.Join(baseDir, cleanName)
		info, err := os.Stat(fullPath)
		if err != nil || info.IsDir() {
			httpx.WriteError(w, http.StatusNotFound, "NOT_FOUND", "Không tìm thấy gói cài đặt")
			return
		}
		w.Header().Set("Content-Type", "application/vnd.android.package-archive")
		w.Header().Set("Content-Disposition", "attachment; filename=\""+cleanName+"\"")
		http.ServeFile(w, r, fullPath)
	}
}

type gzipResponseWriter struct {
	io.Writer
	http.ResponseWriter
}

func (g *gzipResponseWriter) Write(b []byte) (int, error) {
	return g.Writer.Write(b)
}

func gzipMiddleware(next http.Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		if !strings.Contains(r.Header.Get("Accept-Encoding"), "gzip") ||
			strings.HasPrefix(r.URL.Path, "/downloads/") ||
			strings.HasPrefix(r.URL.Path, "/uploads/") {
			next.ServeHTTP(w, r)
			return
		}
		w.Header().Set("Content-Encoding", "gzip")
		w.Header().Add("Vary", "Accept-Encoding")
		gz := gzip.NewWriter(w)
		defer gz.Close()
		next.ServeHTTP(&gzipResponseWriter{Writer: gz, ResponseWriter: w}, r)
	})
}

func handleHealthz(w http.ResponseWriter, _ *http.Request) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.WriteHeader(http.StatusOK)
	_ = json.NewEncoder(w).Encode(healthResponse{
		Status:  "ok",
		Service: "roomcare-api",
		TimeUTC: time.Now().UTC().Format(time.RFC3339),
	})
}

func handleMe(w http.ResponseWriter, r *http.Request) {
	claims, ok := middleware.ClaimsFromContext(r.Context())
	if !ok {
		httpx.WriteError(w, http.StatusUnauthorized, "UNAUTHORIZED", "Thiếu thông tin xác thực")
		return
	}
	httpx.WriteJSON(w, http.StatusOK, map[string]string{
		"user_id":         claims.UserID,
		"organization_id": claims.OrganizationID,
		"role":            claims.Role,
	})
}

func requestLoggingMiddleware(logger *slog.Logger, next http.Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		start := time.Now()
		next.ServeHTTP(w, r)
		if logger != nil {
			logger.Info("http request",
				"method", r.Method,
				"path", r.URL.Path,
				"duration_ms", time.Since(start).Milliseconds(),
			)
		}
	})
}
