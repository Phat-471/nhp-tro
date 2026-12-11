package appmeta

import (
	"encoding/json"
	"net"
	"net/http"
	"strings"
	"sync"
	"time"
)

type geoCacheEntry struct {
	location  string
	isp       string
	expiresAt time.Time
}

var (
	geoMu    sync.Mutex
	geoCache = make(map[string]geoCacheEntry)
	geoHTTP  = &http.Client{Timeout: 1500 * time.Millisecond}
)

func isPublicIP(raw string) bool {
	ip := net.ParseIP(strings.TrimSpace(raw))
	if ip == nil {
		return false
	}
	return !ip.IsLoopback() && !ip.IsPrivate() && !ip.IsLinkLocalUnicast() && !ip.IsUnspecified()
}

// LookupIPLocation resolves coarse city/country & ISP from a public client IP with a 24h cache.
func LookupIPLocation(rawIP string) (string, string) {
	ip := strings.TrimSpace(rawIP)
	if !isPublicIP(ip) {
		return "", ""
	}

	now := time.Now()
	geoMu.Lock()
	if entry, ok := geoCache[ip]; ok && entry.expiresAt.After(now) {
		geoMu.Unlock()
		return entry.location, entry.isp
	}
	if len(geoCache) > 2000 {
		geoCache = make(map[string]geoCacheEntry)
	}
	geoMu.Unlock()

	resp, err := geoHTTP.Get("http://ip-api.com/json/" + ip + "?fields=status,countryCode,regionName,city,isp")
	if err != nil {
		return "", ""
	}
	defer resp.Body.Close()

	var payload struct {
		Status      string `json:"status"`
		CountryCode string `json:"countryCode"`
		RegionName  string `json:"regionName"`
		City        string `json:"city"`
		ISP         string `json:"isp"`
	}
	if err := json.NewDecoder(resp.Body).Decode(&payload); err != nil || payload.Status != "success" {
		return "", ""
	}

	place := strings.TrimSpace(payload.City)
	if place == "" {
		place = strings.TrimSpace(payload.RegionName)
	}
	loc := strings.TrimSpace(strings.Trim(place+", "+payload.CountryCode, ", "))
	isp := truncateRunes(strings.TrimSpace(payload.ISP), 64)

	geoMu.Lock()
	geoCache[ip] = geoCacheEntry{
		location:  loc,
		isp:       isp,
		expiresAt: now.Add(24 * time.Hour),
	}
	geoMu.Unlock()

	return loc, isp
}
