# RoomCare – Kiến trúc kỹ thuật

## 1. Định hướng
Small scale, low budget, solo developer. Dùng kiến trúc Modular Monolith, không microservices.

## 2. Thành phần
### Android
- Kotlin + Jetpack Compose.
- MVVM + Repository.
- Room/SQLite cho cache và hàng đợi offline.
- Retrofit/OkHttp cho REST API.
- Coroutines/Flow.
- WorkManager cho tác vụ đồng bộ nền.
- DataStore cho cài đặt cục bộ.

### Backend
- Go.
- Một tiến trình API.
- Router nhẹ (ví dụ Chi).
- pgx để kết nối PostgreSQL.
- sqlc để sinh code truy vấn từ SQL.
- Migration SQL có version.
- OpenAPI để mô tả API.

### Database
- PostgreSQL là nguồn dữ liệu chính thức.
- Transaction cho các nghiệp vụ nhiều bước.
- Foreign key, unique constraint, check constraint phù hợp.
- Tiền lưu bằng số nguyên VND, không dùng float.

### Triển khai
- Ubuntu LTS VPS.
- Docker Compose.
- Nginx reverse proxy và HTTPS.
- PostgreSQL volume bền vững.
- Backup tự động ra vị trí độc lập với VPS.

## 3. Luồng dữ liệu
Android -> HTTPS REST API -> Go application/service -> PostgreSQL.

Android không kết nối trực tiếp PostgreSQL. Client không được tự quyết định giá, quyền hoặc kết quả tài chính.

## 4. Nguyên tắc phân lớp backend
Giữ cấu trúc đơn giản:
- `handler`: nhận HTTP, parse request, trả response.
- `service`: xử lý nghiệp vụ.
- `repository`/`sqlc`: truy vấn dữ liệu.
- `middleware`: xác thực, logging, request ID.

Không tạo interface cho mọi struct. Chỉ dùng interface khi có nhiều implementation hoặc cần tách dependency để test.

## 5. Offline-first
- Room lưu cache cần thiết và các thao tác được phép chờ đồng bộ.
- Mỗi thao tác sync có UUID/idempotency key.
- Backend lưu kết quả xử lý để request gửi lại không tạo bản ghi trùng.
- Dữ liệu tài chính chỉ được xem là hoàn tất sau khi backend xác nhận.
- Xung đột phải có quy tắc rõ ràng; không âm thầm ghi đè.
- Không cho phép thao tác offline với hành động rủi ro cao nếu chưa thiết kế được cơ chế kiểm soát.

## 6. Bảo mật và phân vùng dữ liệu
- Mọi dữ liệu thuộc tổ chức phải có organization scope.
- Backend xác định tổ chức và quyền từ phiên đăng nhập/membership hợp lệ.
- Không tin organization_id hoặc role do client tự gửi.
- Tenant chỉ truy cập hợp đồng, phòng, hóa đơn liên quan đến mình.
- Có audit log cho thay đổi quan trọng.

## 7. Không triển khai sớm
Không thêm Redis, Kafka, Kubernetes, service mesh, microservices, Rust, Python hoặc React vào MVP nếu chưa có yêu cầu được duyệt.

## 8. Quyết định mở rộng
Chỉ tách dịch vụ hoặc thêm công nghệ khi có bằng chứng: tải không đáp ứng, nhu cầu triển khai độc lập, hoặc một tác vụ chuyên biệt không phù hợp stack hiện tại.
