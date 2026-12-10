package httpserver

import (
	"compress/gzip"
	"encoding/json"
	"io"
	"log/slog"
	"net/http"
	"os"
	"path/filepath"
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
	mux.HandleFunc("GET /api/v1/app/version", appMetaHandler.CheckAppVersion)

	if strings.TrimSpace(apkDir) != "" {
		mux.HandleFunc("GET /downloads/{filename}", handleAPKDownload(apkDir))
	}

	if db != nil {
		authHandler := auth.NewHandler(db, jwtSecret)
		orgHandler := org.NewHandler(db)
		propHandler := property.NewHandler(db)
		tenantHandler := tenant.NewHandler(db)
		billingHandler := billing.NewHandler(db)

		// Public auth & anonymous telemetry routes
		mux.HandleFunc("POST /api/v1/auth/register-owner", authHandler.RegisterOwner)
		mux.HandleFunc("POST /api/v1/auth/login", authHandler.Login)
		mux.HandleFunc("POST /api/v1/app/telemetry", appMetaHandler.RecordTelemetry)

		// Admin dashboard APIs protected by ADMIN_TOKEN
		mux.HandleFunc("GET /api/v1/admin/overview", appMetaHandler.RequireAdmin(appMetaHandler.AdminOverview))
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
		protected.HandleFunc("POST /api/v1/payments", billingHandler.CreatePayment)
		protected.HandleFunc("POST /api/v1/payments/{id}/approve", billingHandler.ApprovePayment)
		protected.HandleFunc("POST /api/v1/payments/{id}/reject", billingHandler.RejectPayment)
		protected.HandleFunc("GET /api/v1/expenses", billingHandler.ListExpenses)
		protected.HandleFunc("POST /api/v1/expenses", billingHandler.CreateExpense)
		protected.HandleFunc("DELETE /api/v1/expenses/{id}", billingHandler.DeleteExpense)

		mux.Handle("/api/v1/", middleware.RequireAuth(jwtSecret, protected))
	}

	return requestLoggingMiddleware(logger, gzipMiddleware(mux))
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
		if !strings.Contains(r.Header.Get("Accept-Encoding"), "gzip") || strings.HasPrefix(r.URL.Path, "/downloads/") {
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
