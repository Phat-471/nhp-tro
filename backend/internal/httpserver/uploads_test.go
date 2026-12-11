package httpserver

import (
	"bytes"
	"encoding/json"
	"mime/multipart"
	"net/http"
	"net/http/httptest"
	"path/filepath"
	"testing"
)

func TestImageUploadAndServe_ValidatesAndServes(t *testing.T) {
	tmpDir := t.TempDir()
	mediaDir := filepath.Join(tmpDir, "uploads", "images")
	apkDir := filepath.Join(tmpDir, "apk_releases")
	resolvedMedia := resolveWritableMediaDir(apkDir)
	if resolvedMedia == "" {
		t.Fatal("expected writable media dir")
	}

	mux := http.NewServeMux()
	mux.HandleFunc("POST /api/v1/uploads/image", handleImageUpload(resolvedMedia))
	mux.HandleFunc("GET /uploads/images/{filename}", handleImageServe(resolvedMedia))

	// Valid minimal PNG header + bytes
	pngBytes := []byte{0x89, 'P', 'N', 'G', '\r', '\n', 0x1a, '\n', 0, 0, 0, 0x0d, 'I', 'H', 'D', 'R'}
	var buf bytes.Buffer
	mw := multipart.NewWriter(&buf)
	part, err := mw.CreateFormFile("image", "proof.png")
	if err != nil {
		t.Fatalf("create form file: %v", err)
	}
	_, _ = part.Write(pngBytes)
	_ = mw.Close()

	req := httptest.NewRequest(http.MethodPost, "/api/v1/uploads/image", &buf)
	req.Host = "180.93.36.222:18080"
	req.Header.Set("Content-Type", mw.FormDataContentType())
	rec := httptest.NewRecorder()
	mux.ServeHTTP(rec, req)
	if rec.Code != http.StatusCreated {
		t.Fatalf("expected 201, got %d (%s)", rec.Code, rec.Body.String())
	}

	var resp struct {
		Filename string `json:"filename"`
		Path     string `json:"path"`
		URL      string `json:"url"`
	}
	if err := json.Unmarshal(rec.Body.Bytes(), &resp); err != nil {
		t.Fatalf("decode json: %v", err)
	}
	if resp.URL != "http://180.93.36.222:18080"+resp.Path {
		t.Fatalf("unexpected image URL: %+v", resp)
	}
	_ = mediaDir

	// Serve uploaded image
	getReq := httptest.NewRequest(http.MethodGet, resp.Path, nil)
	getRec := httptest.NewRecorder()
	mux.ServeHTTP(getRec, getReq)
	if getRec.Code != http.StatusOK || !bytes.Equal(getRec.Body.Bytes(), pngBytes) {
		t.Fatalf("expected served image bytes, got %d", getRec.Code)
	}

	// Reject non-image payload
	var badBuf bytes.Buffer
	badMw := multipart.NewWriter(&badBuf)
	badPart, _ := badMw.CreateFormFile("image", "fake.jpg")
	_, _ = badPart.Write([]byte("not an image at all"))
	_ = badMw.Close()
	badReq := httptest.NewRequest(http.MethodPost, "/api/v1/uploads/image", &badBuf)
	badReq.Header.Set("Content-Type", badMw.FormDataContentType())
	badRec := httptest.NewRecorder()
	mux.ServeHTTP(badRec, badReq)
	if badRec.Code != http.StatusBadRequest {
		t.Fatalf("expected 400 on invalid image bytes, got %d", badRec.Code)
	}
}
