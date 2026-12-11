package appmeta

import (
	_ "embed"
	"net/http"
)

//go:embed admin_dashboard.html
var adminDashboardHTML []byte

//go:embed nhp_logo.png
var nhpLogoPNG []byte

func (h *Handler) ServeAdminDashboard(w http.ResponseWriter, _ *http.Request) {
	w.Header().Set("Content-Type", "text/html; charset=utf-8")
	w.Header().Set("Cache-Control", "no-store")
	w.WriteHeader(http.StatusOK)
	_, _ = w.Write(adminDashboardHTML)
}

func (h *Handler) ServeLogo(w http.ResponseWriter, _ *http.Request) {
	w.Header().Set("Content-Type", "image/png")
	w.Header().Set("Cache-Control", "public, max-age=86400")
	w.WriteHeader(http.StatusOK)
	_, _ = w.Write(nhpLogoPNG)
}
