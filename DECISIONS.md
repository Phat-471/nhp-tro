# RoomCare – Architecture Decision Log

Ghi lại các quyết định đã thống nhất. Không tự thay đổi quyết định; đề xuất thay đổi phải nêu lý do, tác động và phương án thay thế.

## ADR-001: Android native
- Trạng thái: Định hướng đã chọn.
- Quyết định: Kotlin + Jetpack Compose.
- Lý do: tập trung Android, tích hợp nền tảng tốt, tránh thêm framework đa nền tảng khi chưa cần.

## ADR-002: Backend Modular Monolith
- Trạng thái: Định hướng đã chọn.
- Quyết định: Một backend Go, chia module nghiệp vụ.
- Lý do: ít chi phí vận hành và phù hợp solo developer.

## ADR-003: PostgreSQL
- Trạng thái: Định hướng đã chọn.
- Quyết định: PostgreSQL là database trung tâm.
- Lý do: transaction, quan hệ dữ liệu và tính toàn vẹn phù hợp nghiệp vụ hợp đồng/hóa đơn/thanh toán.

## ADR-004: Không dùng Rust trong MVP
- Trạng thái: Đã chọn cho MVP.
- Quyết định: Chưa thêm Rust.
- Lý do: chưa có tác vụ CPU-intensive chứng minh cần native library; tránh tăng độ phức tạp build và debug.

## ADR-005: Chưa làm web admin
- Trạng thái: Đã chọn cho MVP.
- Quyết định: Android trước; React/TypeScript chỉ xem xét sau.
- Lý do: tập trung nguồn lực cho luồng nghiệp vụ cốt lõi.

## ADR-006: Monorepo cho Backend, Android và Deploy
- Trạng thái: Đã duyệt.
- Quyết định: Dùng Monorepo tại `c:\Users\IT\Desktop\tro` với `backend/`, `android/`, `deploy/`, giữ bộ tài liệu `.md` ở root.
- Lý do: Phù hợp solo developer + AI, dễ đồng bộ API contract, migration và app Android trong cùng lịch sử Git.

## ADR-007: Đăng nhập bằng Số điện thoại + Mật khẩu
- Trạng thái: Đã duyệt.
- Quyết định: MVP dùng Số điện thoại + Mật khẩu; chủ trọ tạo tài khoản nhân viên và người thuê.
- Lý do: Phù hợp bối cảnh vận hành nhà trọ tại Việt Nam; giữ kiến trúc sẵn sàng mở rộng sinh trắc học (vân tay/khuôn mặt) ở giai đoạn sau.

## ADR-008: Hiển thị mã QR VietQR trên hóa đơn chuyển khoản
- Trạng thái: Đã duyệt.
- Quyết định: Hóa đơn kèm mã QR VietQR điền sẵn số tiền và nội dung chuyển khoản theo cấu hình ngân hàng của chủ trọ; xác nhận thanh toán vẫn thực hiện thủ công (2 bước).
- Lý do: Giảm sai sót nhập tay cho người thuê mà không cần tích hợp API ngân hàng hay tự động đối chiếu ở MVP.

## Mẫu quyết định mới
### ADR-XXX: Tên quyết định
- Trạng thái: Đề xuất / Đã duyệt / Bị thay thế.
- Bối cảnh:
- Các phương án:
- Quyết định:
- Lý do:
- Hệ quả/tác động:
- Người duyệt:
- Ngày:
