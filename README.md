# RoomCare – Bộ tài liệu nền tảng

Bộ tài liệu này là nguồn tham chiếu ban đầu cho dự án RoomCare: ứng dụng Android quản lý nhà trọ, dành cho chủ trọ, nhân viên và người thuê.

## Mục tiêu
- Xây dựng sản phẩm nhỏ, dễ dùng, dễ bảo trì.
- Ưu tiên nghiệp vụ chính xác hơn hiệu ứng giao diện.
- Phù hợp một người phát triển có AI hỗ trợ.
- Không tự ý mở rộng phạm vi, thêm công nghệ hoặc thiết kế lại giao diện.

## Công nghệ định hướng
- Android: Kotlin, Jetpack Compose, MVVM, Room, WorkManager.
- Backend: Go, REST/JSON, Modular Monolith.
- Database: PostgreSQL, pgx, sqlc, migration SQL.
- Triển khai ban đầu: Ubuntu VPS, Docker Compose, Nginx.
- Thông báo đẩy: Firebase Cloud Messaging khi cần.

Đây là định hướng, không phải lý do để tạo thêm lớp trừu tượng không cần thiết.

## Đọc tài liệu theo thứ tự
1. `AI_RULES.md` – quy tắc bắt buộc cho AI.
2. `PRODUCT_REQUIREMENTS.md` – phạm vi và nghiệp vụ sản phẩm.
3. `ARCHITECTURE.md` – kiến trúc kỹ thuật.
4. `DATABASE.md` – nguyên tắc dữ liệu.
5. `API_CONVENTIONS.md` – quy ước API.
6. `UI_RULES.md` – quy tắc giao diện.
7. `ROADMAP.md` – thứ tự triển khai.
8. `DEFINITION_OF_DONE.md` – điều kiện hoàn thành.

## Quy tắc quan trọng
Nếu yêu cầu mới mâu thuẫn với tài liệu, AI phải dừng và nêu rõ điểm mâu thuẫn, không tự chọn một hướng.
Tài liệu này là bản khởi đầu; chỉ cập nhật khi có quyết định rõ ràng của người phụ trách dự án.
