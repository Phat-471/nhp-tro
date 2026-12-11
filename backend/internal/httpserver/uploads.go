package httpserver

import (
	"crypto/rand"
	"encoding/hex"
	"io"
	"net/http"
	"os"
	"path/filepath"
	"strings"

	"github.com/roomcare/backend/internal/httpx"
)

const maxImageUploadBytes = 2 << 20 // 2 MB per compressed image

func resolveWritableMediaDir(apkDir string) string {
	candidates := make([]string, 0, 2)
	if trimmed := strings.TrimSpace(apkDir); trimmed != "" {
		candidates = append(candidates, filepath.Join(filepath.Dir(filepath.Clean(trimmed)), "uploads", "images"))
	}
	candidates = append(candidates, "./uploads/images")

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

func handleImageUpload(baseDir string) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		r.Body = http.MaxBytesReader(w, r.Body, maxImageUploadBytes+(128<<10))
		if err := r.ParseMultipartForm(1 << 20); err != nil {
			httpx.WriteError(w, http.StatusBadRequest, "INVALID_MULTIPART", "Ảnh vượt quá 2MB hoặc dữ liệu không hợp lệ")
			return
		}
		file, _, err := r.FormFile("image")
		if err != nil {
			httpx.WriteError(w, http.StatusBadRequest, "MISSING_FILE", "Vui lòng chọn file ảnh để tải lên")
			return
		}
		defer file.Close()

		data, err := io.ReadAll(io.LimitReader(file, maxImageUploadBytes+1))
		if err != nil || len(data) == 0 || len(data) > maxImageUploadBytes {
			httpx.WriteError(w, http.StatusBadRequest, "INVALID_IMAGE", "Kích thước ảnh phải từ 1 byte đến 2MB")
			return
		}

		detected := http.DetectContentType(data)
		ext := ""
		switch detected {
		case "image/jpeg":
			ext = ".jpg"
		case "image/png":
			ext = ".png"
		case "image/webp":
			ext = ".webp"
		default:
			httpx.WriteError(w, http.StatusBadRequest, "UNSUPPORTED_IMAGE", "Chỉ hỗ trợ ảnh JPG, PNG hoặc WebP")
			return
		}

		tokenBytes := make([]byte, 12)
		if _, err := rand.Read(tokenBytes); err != nil {
			httpx.WriteError(w, http.StatusInternalServerError, "UPLOAD_ERROR", "Không thể tạo tên tệp ảnh")
			return
		}
		filename := hex.EncodeToString(tokenBytes) + ext
		targetPath := filepath.Join(baseDir, filename)
		if err := os.WriteFile(targetPath, data, 0o644); err != nil {
			httpx.WriteError(w, http.StatusInternalServerError, "UPLOAD_ERROR", "Không thể lưu ảnh trên máy chủ")
			return
		}

		scheme := "http"
		if r.TLS != nil || strings.EqualFold(r.Header.Get("X-Forwarded-Proto"), "https") {
			scheme = "https"
		}
		relPath := "/uploads/images/" + filename
		fullURL := relPath
		if r.Host != "" {
			fullURL = scheme + "://" + r.Host + relPath
		}

		httpx.WriteJSON(w, http.StatusCreated, map[string]any{
			"filename":   filename,
			"path":       relPath,
			"url":        fullURL,
			"size_bytes": len(data),
		})
	}
}

func handleImageServe(baseDir string) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		filename := filepath.Base(r.PathValue("filename"))
		if filename == "" || filename == "." || strings.Contains(filename, "..") {
			http.NotFound(w, r)
			return
		}
		clean := unsafeFilenameRe.ReplaceAllString(filename, "")
		if clean != filename {
			http.NotFound(w, r)
			return
		}
		fullPath := filepath.Join(baseDir, clean)
		info, err := os.Stat(fullPath)
		if err != nil || info.IsDir() {
			http.NotFound(w, r)
			return
		}
		w.Header().Set("Cache-Control", "public, max-age=604800")
		http.ServeFile(w, r, fullPath)
	}
}
