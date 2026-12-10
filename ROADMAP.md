# RoomCare – Roadmap

## Giai đoạn 0: Chuẩn bị
- Xác nhận quy tắc tính tiền và kỳ hóa đơn.
- Chốt wireframe các màn hình MVP.
- Khởi tạo repository, quy tắc AI, môi trường dev.
- Thiết lập migration và test cơ bản.

## Giai đoạn 1: Nền tảng
- Đăng nhập và phiên làm việc.
- Organization và membership.
- Khu trọ, tòa nhà, tầng, loại phòng, phòng.
- Người thuê và hợp đồng.
- Phân quyền cơ bản.

## Giai đoạn 2: Thu tiền
- Dịch vụ và đơn giá.
- Chỉ số điện nước.
- Tính tiền và lập hóa đơn.
- Thanh toán một phần/toàn phần.
- Công nợ và tiền cọc theo nghiệp vụ đã duyệt.

## Giai đoạn 3: Người thuê
- Tài khoản người thuê.
- Xem hợp đồng, phòng và hóa đơn.
- Lịch sử thanh toán.
- Thông báo.
- Yêu cầu sửa chữa.

## Giai đoạn 4: Ổn định
- Đồng bộ offline theo phạm vi an toàn.
- Audit log.
- Backup và diễn tập restore.
- Xuất PDF/Excel nếu có nhu cầu.
- Kiểm thử bảo mật và phân quyền.
- Đo hiệu năng trên thiết bị Android thực.

## Giai đoạn 5: Chỉ mở rộng khi cần
- Web admin React/TypeScript.
- Tích hợp QR/thanh toán.
- iOS.
- OCR/AI.
- Rust cho tác vụ native nặng đã được đo benchmark.

## Quy tắc ưu tiên
Mỗi giai đoạn phải có bản chạy được và kiểm thử được. Không khởi động nhiều module lớn cùng lúc. Không chuyển sang giai đoạn sau nếu luồng tài chính hoặc phân quyền của giai đoạn trước chưa đáng tin cậy.
