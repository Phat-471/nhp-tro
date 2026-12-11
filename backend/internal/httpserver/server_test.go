package httpserver

import (
	"bytes"
	"compress/gzip"
	"crypto/sha256"
	"encoding/hex"
	"encoding/json"
	"io"
	"mime/multipart"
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

	// Upload APK via admin endpoint -> verify SHA-256 and download URL
	var bodyBuf bytes.Buffer
	mw := multipart.NewWriter(&bodyBuf)
	part, err := mw.CreateFormFile("apk", "nhptro-v1.0.7.apk")
	if err != nil {
		t.Fatalf("create form file: %v", err)
	}
	payload := []byte("MOCK-APK-CONTENT-12345")
	_, _ = part.Write(payload)
	_ = mw.Close()

	upReq := httptest.NewRequest(http.MethodPost, "/api/v1/admin/upload-apk", &bodyBuf)
	upReq.Host = "180.93.36.222:18080"
	upReq.Header.Set("Content-Type", mw.FormDataContentType())
	upReq.Header.Set("X-Admin-Token", "secret_admin_token_1234")
	upRec := httptest.NewRecorder()
	router.ServeHTTP(upRec, upReq)
	if upRec.Code != http.StatusCreated {
		t.Fatalf("expected 201 on APK upload, got %d (%s)", upRec.Code, upRec.Body.String())
	}
	var upResp struct {
		Filename    string `json:"filename"`
		DownloadURL string `json:"download_url"`
		SHA256      string `json:"sha256"`
		SizeBytes   int64  `json:"size_bytes"`
	}
	if err := json.Unmarshal(upRec.Body.Bytes(), &upResp); err != nil {
		t.Fatalf("decode upload resp: %v", err)
	}
	sum := sha256.Sum256(payload)
	if upResp.SHA256 != hex.EncodeToString(sum[:]) || upResp.DownloadURL != "http://180.93.36.222:18080/downloads/nhptro-v1.0.7.apk" {
		t.Fatalf("unexpected upload metadata: %+v", upResp)
	}

	// List APK files
	listReq := httptest.NewRequest(http.MethodGet, "/api/v1/admin/apk-files", nil)
	listReq.Header.Set("X-Admin-Token", "secret_admin_token_1234")
	listRec := httptest.NewRecorder()
	router.ServeHTTP(listRec, listReq)
	if listRec.Code != http.StatusOK {
		t.Fatalf("expected 200 listing apks, got %d", listRec.Code)
	}

	// Delete uploaded APK
	delReq := httptest.NewRequest(http.MethodDelete, "/api/v1/admin/apk-files/nhptro-v1.0.7.apk", nil)
	delReq.Header.Set("X-Admin-Token", "secret_admin_token_1234")
	delRec := httptest.NewRecorder()
	router.ServeHTTP(delRec, delReq)
	if delRec.Code != http.StatusOK {
		t.Fatalf("expected 200 deleting apk, got %d (%s)", delRec.Code, delRec.Body.String())
	}
}
