package httpserver

import (
	"compress/gzip"
	"encoding/json"
	"io"
	"net/http"
	"net/http/httptest"
	"os"
	"path/filepath"
	"testing"
)

func TestHealthz(t *testing.T) {
	router := NewRouter(nil, nil, "")
	req := httptest.NewRequest(http.MethodGet, "/healthz", nil)
	rec := httptest.NewRecorder()

	router.ServeHTTP(rec, req)

	if rec.Code != http.StatusOK {
		t.Fatalf("expected status 200, got %d", rec.Code)
	}

	var body healthResponse
	if err := json.Unmarshal(rec.Body.Bytes(), &body); err != nil {
		t.Fatalf("failed to decode JSON response: %v", err)
	}
	if body.Status != "ok" || body.Service != "roomcare-api" {
		t.Fatalf("unexpected health response: %+v", body)
	}
}

func TestGzipAndAPKDownloadHandler(t *testing.T) {
	tmpDir := t.TempDir()
	apkPath := filepath.Join(tmpDir, "nhptro-v2.apk")
	if err := os.WriteFile(apkPath, []byte("PK-TEST-APK"), 0o600); err != nil {
		t.Fatalf("failed writing temp apk: %v", err)
	}

	router := NewRouterWithOptions(nil, nil, "", "secret_admin_token_1234", tmpDir)

	// Gzipped healthz check
	gzReq := httptest.NewRequest(http.MethodGet, "/healthz", nil)
	gzReq.Header.Set("Accept-Encoding", "gzip")
	gzRec := httptest.NewRecorder()
	router.ServeHTTP(gzRec, gzReq)
	if gzRec.Code != http.StatusOK || gzRec.Header().Get("Content-Encoding") != "gzip" {
		t.Fatalf("expected gzipped 200, got %d encoding=%q", gzRec.Code, gzRec.Header().Get("Content-Encoding"))
	}
	r, err := gzip.NewReader(gzRec.Body)
	if err != nil {
		t.Fatalf("failed opening gzip reader: %v", err)
	}
	defer r.Close()
	decompressed, _ := io.ReadAll(r)
	var hb healthResponse
	if err := json.Unmarshal(decompressed, &hb); err != nil || hb.Status != "ok" {
		t.Fatalf("unexpected gzipped body: %s", string(decompressed))
	}

	// Non-APK file rejected
	badReq := httptest.NewRequest(http.MethodGet, "/downloads/secret.txt", nil)
	badRec := httptest.NewRecorder()
	router.ServeHTTP(badRec, badReq)
	if badRec.Code != http.StatusBadRequest {
		t.Fatalf("expected 400 for non-apk file, got %d", badRec.Code)
	}

	// Valid APK served cleanly without gzip
	apkReq := httptest.NewRequest(http.MethodGet, "/downloads/nhptro-v2.apk", nil)
	apkReq.Header.Set("Accept-Encoding", "gzip")
	apkRec := httptest.NewRecorder()
	router.ServeHTTP(apkRec, apkReq)
	if apkRec.Code != http.StatusOK || apkRec.Body.String() != "PK-TEST-APK" {
		t.Fatalf("expected APK bytes, got %d (%q)", apkRec.Code, apkRec.Body.String())
	}
}
