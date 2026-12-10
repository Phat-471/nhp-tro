# Definition of Done – Điều kiện hoàn thành

Một task chỉ được xem là hoàn thành khi đáp ứng các điều kiện phù hợp dưới đây.

## Chức năng
- Đúng yêu cầu và đúng vai trò sử dụng.
- Có xử lý trạng thái rỗng, loading, lỗi và dữ liệu không hợp lệ.
- Không làm hỏng chức năng hiện có liên quan.
- Không có tính năng ngoài phạm vi được thêm tự ý.

## Backend
- Validate input.
- Kiểm tra authentication và authorization.
- Kiểm tra organization/resource scope.
- Dùng transaction khi cần.
- Có test cho logic nghiệp vụ quan trọng.
- Không lộ secret hoặc thông tin nội bộ.

## Android
- UI theo thiết kế đã duyệt.
- Không tự đổi design system.
- Có trạng thái loading/error/empty phù hợp.
- Không để thao tác tài chính báo thành công trước khi server xác nhận.
- Xử lý lỗi mạng và trạng thái sync phù hợp.

## Database
- Migration có thể áp dụng trên database mới.
- Không sửa migration đã áp dụng ở môi trường dùng chung.
- Có constraint/index cần thiết.
- Không mất lịch sử tài chính.
- Có phương án rollback hoặc khôi phục dữ liệu khi thay đổi rủi ro.

## Kiểm thử
- Chạy test liên quan.
- Chạy build/lint phù hợp.
- Ghi rõ lệnh và kết quả.
- Nếu không chạy được, nêu lý do; không tuyên bố pass.

## Báo cáo
- Liệt kê file đã thay đổi.
- Nêu cách kiểm tra thủ công nếu cần.
- Nêu migration/configuration cần chạy.
- Nêu giới hạn hoặc rủi ro còn lại.
