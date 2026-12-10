# RoomCare – API Conventions

## 1. Quy ước
- REST API, JSON, HTTPS.
- Prefix phiên bản: `/api/v1`.
- Dùng danh từ cho resource; HTTP method thể hiện hành động.
- Request/response có cấu trúc nhất quán.
- Thời gian truyền theo ISO 8601/RFC 3339, ưu tiên UTC.
- Tiền truyền dưới dạng số nguyên VND.
- Phân trang cho danh sách có thể tăng lớn.

## 2. Endpoint dự kiến
Ví dụ định hướng, chưa phải hợp đồng API đã chốt:
- `POST /api/v1/auth/login`
- `POST /api/v1/auth/refresh`
- `GET /api/v1/me`
- `GET /api/v1/properties`
- `GET /api/v1/rooms`
- `POST /api/v1/rooms`
- `GET /api/v1/tenants`
- `GET /api/v1/contracts`
- `POST /api/v1/meter-readings`
- `GET /api/v1/invoices`
- `POST /api/v1/invoices`
- `POST /api/v1/payments`

Không tạo endpoint chỉ vì ví dụ có trong tài liệu; phải có use case thực tế.

## 3. Response lỗi
Dùng format thống nhất, ví dụ:
```json
{
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "Dữ liệu không hợp lệ",
    "details": []
  }
}
```

Không trả stack trace, SQL hoặc thông tin nội bộ cho client.

## 4. Bảo mật
- Xác thực ở backend.
- Kiểm tra quyền theo organization và resource.
- Validate mọi input.
- Không tin giá tiền, trạng thái thanh toán hoặc role do client gửi.
- Không để ID đoán được trở thành cơ chế phân quyền.
- Giới hạn tốc độ cho endpoint nhạy cảm khi cần.

## 5. Idempotency
Các request tạo thanh toán, phát hành hóa đơn hoặc sync có thể được gửi lại cần hỗ trợ idempotency key. Backend phải lưu và trả lại kết quả phù hợp khi nhận cùng key.

## 6. Thay đổi API
- Không âm thầm đổi response đang được app sử dụng.
- Ưu tiên thay đổi tương thích ngược.
- Cập nhật OpenAPI và test khi thay đổi API.
