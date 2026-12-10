# RoomCare – Nguyên tắc thiết kế Database

## 1. Nguyên tắc chung
- PostgreSQL là nguồn dữ liệu chính thức.
- Dùng migration có version; không sửa migration đã áp dụng ở môi trường dùng chung.
- Dùng foreign key và constraint để bảo vệ tính toàn vẹn.
- Lưu thời điểm theo UTC; hiển thị theo múi giờ Asia/Ho_Chi_Minh.
- Tiền VND dùng BIGINT hoặc kiểu số nguyên phù hợp; không dùng FLOAT/REAL.
- Không xóa cứng dữ liệu tài chính đã phát sinh; dùng trạng thái hủy/điều chỉnh và audit log.

## 2. Nhóm bảng dự kiến
### Tổ chức và tài khoản
- organizations
- users
- memberships
- roles/permissions (có thể bắt đầu bằng role và permission đơn giản)

### Cấu trúc nhà trọ
- properties
- buildings
- floors
- room_types
- rooms

### Người thuê và hợp đồng
- tenants
- contracts
- contract_members
- contract_rooms (chỉ cần nếu một hợp đồng có thể gắn nhiều phòng)

### Dịch vụ và chỉ số
- services
- pricing_rules
- meter_readings

### Tài chính
- invoices
- invoice_items
- payments
- payment_allocations
- deposits hoặc trường/ledger cọc theo thiết kế được duyệt

### Vận hành
- maintenance_requests
- notifications
- audit_logs
- sync_operations

Danh sách này là định hướng; không tạo tất cả bảng nếu MVP chưa cần.

## 3. Quy tắc quan trọng
- Bảng thuộc tổ chức phải có organization_id hoặc liên kết rõ ràng đến tổ chức.
- Có index cho khóa ngoại và truy vấn thường dùng.
- Ràng buộc unique phải xét phạm vi tổ chức; ví dụ mã phòng có thể chỉ duy nhất trong một khu trọ.
- Hợp đồng lưu bản chụp giá/điều khoản có hiệu lực để lịch sử không bị thay đổi theo cấu hình hiện tại.
- Hóa đơn lưu snapshot tên dịch vụ, đơn giá, số lượng, thành tiền tại thời điểm phát hành.
- Payment và invoice allocation phải hỗ trợ thanh toán một phần và một khoản thanh toán phân bổ cho nhiều hóa đơn nếu nghiệp vụ được duyệt.
- Mọi cập nhật nhiều bảng liên quan hóa đơn/thanh toán phải nằm trong transaction.
- Dùng `created_at`, `updated_at`; thêm `created_by`, `updated_by` cho dữ liệu cần truy vết.
- Có trạng thái và thời điểm hủy thay vì xóa bản ghi tài chính.

## 4. Chống trùng
- Dùng UUID cho định danh phù hợp.
- Các thao tác tạo hóa đơn/thanh toán có idempotency key.
- Có unique constraint cho mã thao tác hoặc khóa nghiệp vụ cần duy nhất.
- Không chỉ dựa vào việc disable nút trên app để chống gửi trùng.

## 5. Cấm tự suy đoán
AI không được tự quyết định:
- Quy tắc tính tiền giữa tháng.
- Cách tính cọc.
- Cách chia điện nước.
- Kỳ hóa đơn.
- Quy tắc làm tròn.
- Cách điều chỉnh hóa đơn đã chốt.

Phải hỏi người phụ trách và cập nhật tài liệu nghiệp vụ trước khi triển khai.
