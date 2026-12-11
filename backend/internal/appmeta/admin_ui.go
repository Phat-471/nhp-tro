package appmeta

import "net/http"

const adminDashboardHTML = `<!doctype html>
<html lang="vi">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width,initial-scale=1" />
  <title>NHP Trọ — Quản trị ứng dụng</title>
  <style>
    :root { --navy:#0B1F3A; --blue:#1976D2; --bg:#F5F7FA; --card:#FFFFFF; --border:#E2E8F0; --text:#0F172A; --muted:#64748B; --ok:#166534; --okbg:#DCFCE7; --err:#B91C1C; }
    * { box-sizing:border-box; font-family:-apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,sans-serif; }
    body { margin:0; background:var(--bg); color:var(--text); }
    header { background:var(--navy); color:#fff; padding:16px 24px; display:flex; justify-content:space-between; align-items:center; }
    main { max-width:1080px; margin:20px auto; padding:0 16px 40px; }
    .card { background:var(--card); border:1px solid var(--border); border-radius:12px; padding:16px; margin-bottom:16px; }
    .grid { display:grid; grid-template-columns:repeat(auto-fit,minmax(170px,1fr)); gap:12px; margin-bottom:16px; }
    .kpi-val { font-size:26px; font-weight:700; color:var(--navy); margin-top:6px; }
    .muted { color:var(--muted); font-size:13px; }
    input, textarea, button { font-size:14px; border-radius:8px; border:1px solid var(--border); padding:10px 12px; }
    input, textarea { width:100%; margin-top:4px; margin-bottom:10px; }
    button { background:var(--blue); color:#fff; border:none; cursor:pointer; font-weight:600; }
    button.sec { background:#fff; color:var(--text); border:1px solid var(--border); }
    table { width:100%; border-collapse:collapse; font-size:13px; }
    th, td { text-align:left; padding:8px; border-bottom:1px solid var(--border); }
    .badge { display:inline-block; padding:2px 8px; border-radius:6px; font-size:12px; font-weight:600; background:var(--okbg); color:var(--ok); }
    .row2 { display:grid; grid-template-columns:1fr 1fr; gap:16px; }
    @media (max-width:760px) { .row2 { grid-template-columns:1fr; } }
    .hidden { display:none; }
  </style>
</head>
<body>
  <header>
    <div><strong>NHP Trọ Admin</strong> <span style="opacity:.8;font-size:13px;">· Telemetry & Phát hành App</span></div>
    <button id="logoutBtn" class="sec hidden" onclick="logout()">Đăng xuất</button>
  </header>
  <main>
    <div id="authBox" class="card" style="max-width:440px;margin:40px auto;">
      <h3 style="margin-top:0;">Đăng nhập Quản trị</h3>
      <p class="muted">Nhập <code>ADMIN_TOKEN</code> đã cấu hình trên VPS.</p>
      <input id="tokenInput" type="password" placeholder="ADMIN_TOKEN" />
      <button onclick="login()">Truy cập bảng điều khiển</button>
      <p id="authErr" style="color:var(--err);font-size:13px;"></p>
    </div>

    <div id="dash" class="hidden">
      <div class="grid">
        <div class="card"><div class="muted">Tổng lượt cài</div><div id="kTotal" class="kpi-val">0</div></div>
        <div class="card"><div class="muted">Hoạt động 24h (DAU)</div><div id="kDau" class="kpi-val">0</div></div>
        <div class="card"><div class="muted">Hoạt động 30 ngày (MAU)</div><div id="kMau" class="kpi-val">0</div></div>
        <div class="card"><div class="muted">Lượt tải APK / Update</div><div id="kDl" class="kpi-val">0</div></div>
        <div class="card"><div class="muted">Lỗi ghi nhận 7 ngày</div><div id="kErr" class="kpi-val">0</div></div>
      </div>

      <div class="row2">
        <div class="card">
          <h4 style="margin-top:0;">Phát hành phiên bản mới</h4>
          <label class="muted">Upload file APK lên VPS (tự tạo link tải &amp; SHA-256)</label>
          <div style="display:flex;gap:8px;align-items:center;margin-bottom:10px;">
            <input id="apkFile" type="file" accept=".apk" style="margin:0;flex:1;" />
            <button type="button" class="sec" onclick="uploadApk()" style="white-space:nowrap;">Upload APK</button>
          </div>
          <label class="muted">Version Code (số nguyên tăng dần)</label>
          <input id="vCode" type="number" placeholder="2" />
          <label class="muted">Version Name</label>
          <input id="vName" placeholder="1.1.0" />
          <label class="muted">Link tải APK / Google Play (HTTPS)</label>
          <input id="vUrl" placeholder="https://api.nhptro.vn/downloads/nhptro-1.1.0.apk" />
          <label class="muted">SHA-256 APK (tùy chọn, 64 hex)</label>
          <input id="vSha" placeholder="" />
          <label class="muted">Ghi chú cập nhật</label>
          <textarea id="vNotes" rows="2" placeholder="Sửa lỗi và tối ưu đồng bộ..."></textarea>
          <label style="display:flex;align-items:center;gap:8px;margin-bottom:12px;font-size:13px;">
            <input id="vMand" type="checkbox" style="width:auto;margin:0;" /> Bắt buộc cập nhật
          </label>
          <button onclick="publishRelease()">Lưu bản phát hành</button>
          <p id="pubMsg" class="muted"></p>
        </div>

        <div class="card">
          <h4 style="margin-top:0;">Danh sách bản phát hành</h4>
          <table><thead><tr><th>Mã</th><th>Tên</th><th>Bắt buộc</th><th>Trạng thái</th><th></th></tr></thead><tbody id="relBody"></tbody></table>
        </div>
      </div>

      <div class="row2">
        <div class="card">
          <h4 style="margin-top:0;">Phiên bản đang dùng</h4>
          <table><thead><tr><th>Phiên bản</th><th>Số thiết bị</th></tr></thead><tbody id="verBody"></tbody></table>
        </div>
        <div class="card">
          <h4 style="margin-top:0;">Thiết bị & Android OS</h4>
          <table><thead><tr><th>Thiết bị</th><th>OS</th><th>SL</th></tr></thead><tbody id="devBody"></tbody></table>
        </div>
      </div>

      <div class="card">
        <h4 style="margin-top:0;">Thiết bị hoạt động gần đây &amp; thông số kỹ thuật (ẩn danh)</h4>
        <div style="overflow-x:auto;">
          <table>
            <thead><tr><th>Thiết bị / OS</th><th>App</th><th>Mạng</th><th>Màn hình</th><th>RAM / Trống</th><th>CPU / Múi giờ</th><th>Mở app</th><th>Hoạt động cuối (UTC)</th></tr></thead>
            <tbody id="instBody"></tbody>
          </table>
        </div>
      </div>

      <div class="card">
        <h4 style="margin-top:0;">Sự cố gần đây (ẩn danh)</h4>
        <table><thead><tr><th>Version</th><th>Chi tiết</th><th>Thời gian (UTC)</th></tr></thead><tbody id="errBody"></tbody></table>
      </div>
    </div>
  </main>

  <script>
    const SKEY = "nhp_admin_tok";
    function tok() { return sessionStorage.getItem(SKEY) || ""; }
    function esc(s) { return String(s || "").replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c])); }
    async function api(path, opt = {}) {
      const res = await fetch(path, { ...opt, headers: { "Content-Type":"application/json", "X-Admin-Token": tok(), ...(opt.headers||{}) } });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) throw new Error(data?.error?.message || ("HTTP " + res.status));
      return data;
    }
    async function login() {
      const t = document.getElementById("tokenInput").value.trim();
      sessionStorage.setItem(SKEY, t);
      document.getElementById("authErr").textContent = "";
      try { await loadAll(); } catch (e) { sessionStorage.removeItem(SKEY); document.getElementById("authErr").textContent = e.message; }
    }
    function logout() { sessionStorage.removeItem(SKEY); location.reload(); }
    async function loadAll() {
      const [ov, rels] = await Promise.all([api("/api/v1/admin/overview"), api("/api/v1/admin/releases")]);
      document.getElementById("authBox").classList.add("hidden");
      document.getElementById("dash").classList.remove("hidden");
      document.getElementById("logoutBtn").classList.remove("hidden");
      document.getElementById("kTotal").textContent = ov.total_installs;
      document.getElementById("kDau").textContent = ov.dau_24h;
      document.getElementById("kMau").textContent = ov.mau_30d;
      document.getElementById("kDl").textContent = ov.apk_downloads;
      document.getElementById("kErr").textContent = ov.errors_7d;
      document.getElementById("verBody").innerHTML = (ov.version_breakdown||[]).map(v => "<tr><td>" + esc(v.version_name) + " (" + v.version_code + ")</td><td>" + v.count + "</td></tr>").join("") || "<tr><td colspan='2' class='muted'>Chưa có dữ liệu</td></tr>";
      document.getElementById("devBody").innerHTML = (ov.device_breakdown||[]).map(d => "<tr><td>" + esc(d.device_model) + "</td><td>" + esc(d.os_version) + "</td><td>" + d.count + "</td></tr>").join("") || "<tr><td colspan='3' class='muted'>Chưa có dữ liệu</td></tr>";
      document.getElementById("instBody").innerHTML = (ov.recent_installs||[]).map(i => {
        const ram = i.total_ram_mb > 0 ? Math.round(i.total_ram_mb / 1024 * 10) / 10 + "GB" : "-";
        const freeGb = i.free_storage_mb > 0 ? Math.round(i.free_storage_mb / 1024 * 10) / 10 + "GB" : "-";
        return "<tr><td><strong>" + esc(i.device_model || "-") + "</strong><div class='muted'>" + esc(i.os_version) + "</div></td><td>" + esc(i.app_version_name) + "</td><td>" + esc(i.network_type || "-") + "</td><td>" + esc(i.screen_resolution || "-") + "</td><td>" + ram + " / " + freeGb + "</td><td>" + esc(i.cpu_abi || "-") + "<div class='muted'>" + esc(i.timezone || i.locale) + "</div></td><td>" + i.launch_count + "</td><td>" + esc(i.last_seen_at) + "</td></tr>";
      }).join("") || "<tr><td colspan='8' class='muted'>Chưa có dữ liệu thiết bị</td></tr>";
      document.getElementById("errBody").innerHTML = (ov.recent_errors||[]).map(e => "<tr><td>" + e.version_code + "</td><td>" + esc(e.detail) + "</td><td>" + esc(e.created_at) + "</td></tr>").join("") || "<tr><td colspan='3' class='muted'>Không có lỗi</td></tr>";
      document.getElementById("relBody").innerHTML = (rels.items||[]).map(r => "<tr><td>" + r.version_code + "</td><td>" + esc(r.version_name) + "</td><td>" + (r.is_mandatory ? "Có" : "Không") + "</td><td><span class='badge'>" + (r.is_active ? "Đang bật" : "Tắt") + "</span></td><td><button class='sec' onclick='toggleRel(" + r.version_code + "," + !r.is_active + "," + r.is_mandatory + ")'>" + (r.is_active ? "Tắt" : "Bật") + "</button></td></tr>").join("") || "<tr><td colspan='5' class='muted'>Chưa phát hành bản nào</td></tr>";
    }
    async function uploadApk() {
      const msg = document.getElementById("pubMsg");
      const fileInput = document.getElementById("apkFile");
      if (!fileInput.files || !fileInput.files[0]) {
        msg.textContent = "Vui lòng chọn file .apk trước";
        return;
      }
      msg.textContent = "Đang tải APK lên VPS...";
      try {
        const fd = new FormData();
        fd.append("apk", fileInput.files[0]);
        const res = await fetch("/api/v1/admin/upload-apk", {
          method: "POST",
          headers: { "X-Admin-Token": tok() },
          body: fd
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(data?.error?.message || ("HTTP " + res.status));
        document.getElementById("vUrl").value = data.download_url;
        document.getElementById("vSha").value = data.sha256;
        msg.textContent = "Đã upload " + data.filename + " (" + Math.round(data.size_bytes / 1048576 * 10) / 10 + " MB). Hãy nhập Version Code & Name rồi bấm Lưu.";
      } catch (e) { msg.textContent = e.message; }
    }
    async function publishRelease() {
      const msg = document.getElementById("pubMsg");
      try {
        await api("/api/v1/admin/releases", { method:"POST", body: JSON.stringify({
          version_code: parseInt(document.getElementById("vCode").value || "0", 10),
          version_name: document.getElementById("vName").value,
          download_url: document.getElementById("vUrl").value,
          sha256: document.getElementById("vSha").value,
          release_notes: document.getElementById("vNotes").value,
          is_mandatory: document.getElementById("vMand").checked,
          is_active: true
        })});
        msg.textContent = "Đã lưu phiên bản!";
        await loadAll();
      } catch (e) { msg.textContent = e.message; }
    }
    async function toggleRel(code, active, mandatory) {
      await api("/api/v1/admin/releases/" + code, { method:"PATCH", body: JSON.stringify({ is_active: active, is_mandatory: mandatory }) });
      await loadAll();
    }
    if (tok()) loadAll().catch(() => {});
  </script>
</body>
</html>`

func (h *Handler) ServeAdminDashboard(w http.ResponseWriter, _ *http.Request) {
	w.Header().Set("Content-Type", "text/html; charset=utf-8")
	w.Header().Set("Cache-Control", "no-store")
	w.WriteHeader(http.StatusOK)
	_, _ = w.Write([]byte(adminDashboardHTML))
}
