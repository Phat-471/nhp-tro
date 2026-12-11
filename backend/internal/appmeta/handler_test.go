package appmeta

import (
	"net/http"
	"net/http/httptest"
	"testing"
)

func TestValidateTelemetryRequest(t *testing.T) {
	valid := TelemetryRequest{
		InstallID:        "11111111-1111-1111-1111-111111111111",
		EventType:        "app_open",
		AppVersionCode:   1,
		AppVersionName:   "1.0.0",
		DeviceModel:      "Samsung SM-S926B",
		OSVersion:        "Android 15",
		NetworkType:      " WIFI ",
		ScreenResolution: "1080x2340",
		TotalRamMB:       -100,
		FreeStorageMB:    25600,
		CPUABI:           "arm64-v8a",
		Timezone:         "Asia/Ho_Chi_Minh",
	}
	if msg := ValidateTelemetryRequest(&valid); msg != "" {
		t.Fatalf("expected valid telemetry, got error: %s", msg)
	}
	if valid.NetworkType != "wifi" || valid.TotalRamMB != 0 || valid.CPUABI != "arm64-v8a" {
		t.Fatalf("expected sanitized device fields, got %+v", valid)
	}

	invalidEvent := valid
	invalidEvent.EventType = "steal_pii"
	if msg := ValidateTelemetryRequest(&invalidEvent); msg == "" {
		t.Fatal("expected invalid event_type to fail validation")
	}

	invalidUUID := valid
	invalidUUID.InstallID = "short"
	if msg := ValidateTelemetryRequest(&invalidUUID); msg == "" {
		t.Fatal("expected invalid install_id to fail validation")
	}
}

func TestValidateReleaseRequestAndVersionComparison(t *testing.T) {
	req := UpsertReleaseRequest{
		VersionCode: 2,
		VersionName: "1.1.0",
		DownloadURL: "https://api.nhptro.vn/downloads/app-1.1.0.apk",
		IsMandatory: true,
		IsActive:    true,
	}
	if msg := ValidateReleaseRequest(&req); msg != "" {
		t.Fatalf("expected valid release, got: %s", msg)
	}
	if !IsUpdateAvailable(2, 1) {
		t.Fatal("expected update available when latest > current")
	}
	if IsUpdateAvailable(2, 2) {
		t.Fatal("expected no update when latest == current")
	}

	badURL := req
	badURL.DownloadURL = "ftp://bad.example.com/app.apk"
	if msg := ValidateReleaseRequest(&badURL); msg == "" {
		t.Fatal("expected unsupported URL scheme to fail validation")
	}
}

func TestRequireAdminAuthAndDashboard(t *testing.T) {
	unconfigured := NewHandler(nil, "")
	rec := httptest.NewRecorder()
	req := httptest.NewRequest(http.MethodGet, "/api/v1/admin/overview", nil)
	unconfigured.RequireAdmin(func(w http.ResponseWriter, _ *http.Request) {
		w.WriteHeader(http.StatusOK)
	})(rec, req)
	if rec.Code != http.StatusServiceUnavailable {
		t.Fatalf("expected 503 when admin token unconfigured, got %d", rec.Code)
	}

	h := NewHandler(nil, "super_secret_admin_token_123")
	called := false
	protected := h.RequireAdmin(func(w http.ResponseWriter, _ *http.Request) {
		called = true
		w.WriteHeader(http.StatusOK)
	})

	recWrong := httptest.NewRecorder()
	reqWrong := httptest.NewRequest(http.MethodGet, "/api/v1/admin/overview", nil)
	reqWrong.Header.Set("X-Admin-Token", "wrong_token")
	protected(recWrong, reqWrong)
	if recWrong.Code != http.StatusUnauthorized || called {
		t.Fatalf("expected 401 on wrong token, got %d", recWrong.Code)
	}

	recOK := httptest.NewRecorder()
	reqOK := httptest.NewRequest(http.MethodGet, "/api/v1/admin/overview", nil)
	reqOK.Header.Set("X-Admin-Token", "super_secret_admin_token_123")
	protected(recOK, reqOK)
	if recOK.Code != http.StatusOK || !called {
		t.Fatalf("expected 200 on valid admin token, got %d", recOK.Code)
	}

	recUI := httptest.NewRecorder()
	h.ServeAdminDashboard(recUI, httptest.NewRequest(http.MethodGet, "/admin", nil))
	if recUI.Code != http.StatusOK {
		t.Fatalf("expected 200 for /admin HTML, got %d", recUI.Code)
	}
}
