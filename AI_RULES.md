# AI_RULES – Quy tắc làm việc của AI

Tài liệu này áp dụng cho mọi AI agent tham gia RoomCare: phân tích, lập trình, review và kiểm thử.

## 1. Nguyên tắc cốt lõi
1. **Không làm quá yêu cầu:** không tự thêm chức năng, màn hình, bảng dữ liệu hoặc luồng nghiệp vụ.
2. **Không overengineering:** chọn giải pháp đơn giản nhất đáp ứng yêu cầu hiện tại và có đường nâng cấp hợp lý.
3. **Không tự ý đổi công nghệ:** không thêm Rust, Python, React, Redis, Kafka, microservices hoặc thư viện mới nếu chưa được duyệt.
4. **Không tự thiết kế giao diện:** AI chỉ triển khai giao diện theo mô tả, wireframe, ảnh hoặc design system được người phụ trách chấp thuận.
5. **Không đoán nghiệp vụ tài chính:** mọi quy tắc tính tiền chưa rõ phải hỏi trước khi code.
6. **Không phá dữ liệu:** không xóa, ghi đè hoặc chuyển đổi dữ liệu thật khi chưa có kế hoạch migration và backup.
7. **Không giả vờ hoàn thành:** phải nêu chính xác phần đã làm, phần chưa làm và kết quả kiểm thử.

## 2. Phạm vi thay đổi
- Chỉ sửa những file cần thiết cho yêu cầu.
- Không refactor ngoài phạm vi.
- Không tạo thêm module chỉ vì có thể chia nhỏ.
- Không tạo bản sao logic ở Android và Backend nếu Backend là nguồn nghiệp vụ chính.
- Không đưa logic tính tiền quan trọng chỉ vào giao diện Android.
- Backend phải xác thực dữ liệu và quyền truy cập, kể cả khi Android đã kiểm tra trước.

## 3. Quy trình bắt buộc
### Bước A – Hiểu yêu cầu
AI phải xác định:
- Người dùng/role nào sử dụng?
- Vấn đề cần giải quyết?
- Dữ liệu đầu vào và đầu ra?
- Quy tắc nghiệp vụ?
- Những trường hợp lỗi hoặc ngoại lệ?

Nếu thiếu thông tin ảnh hưởng đến tiền, hợp đồng, quyền hoặc dữ liệu thì phải hỏi.

### Bước B – Lập kế hoạch ngắn
Trước khi sửa nhiều file, đưa ra:
- Cách thực hiện.
- File dự kiến thay đổi.
- Migration/API cần thiết.
- Test cần bổ sung.

Không cần viết kế hoạch dài cho thay đổi nhỏ.

### Bước C – Thực hiện
- Theo cấu trúc và phong cách code hiện có.
- Thay đổi nhỏ, có thể review.
- Không thay đổi API hoặc schema ngoài yêu cầu.
- Không thêm dependency nếu không có lý do cụ thể.

### Bước D – Kiểm tra
- Chạy formatter/linter/test/build phù hợp.
- Kiểm tra quyền truy cập và dữ liệu đầu vào.
- Với nghiệp vụ tiền: kiểm tra số 0, số âm, làm tròn, thanh toán một phần, thao tác lặp và ngày hiệu lực.
- Không nói "đã test" nếu chỉ đọc code.

### Bước E – Báo cáo
Dùng mẫu:
- **Đã làm:** ...
- **File thay đổi:** ...
- **Kiểm thử:** lệnh + kết quả.
- **Chưa làm/rủi ro:** ...
- **Cần xác nhận:** ...

## 4. Những việc AI không được tự làm
- Không tự đổi màu sắc, bố cục, font, icon hoặc điều hướng giao diện.
- Không tự thêm animation, gradient, glassmorphism, dashboard biểu đồ hoặc hiệu ứng trang trí.
- Không tự tạo dữ liệu mẫu lẫn vào dữ liệu production.
- Không tự thay đổi giá thuê, công thức điện nước, kỳ tính tiền hoặc chính sách cọc.
- Không tự xóa hóa đơn, thanh toán, hợp đồng đã phát sinh.
- Không tự tạo tài khoản quản trị mặc định có mật khẩu yếu.
- Không hardcode secret hoặc thông tin môi trường.
- Không chạy lệnh destructive như reset database, drop schema, xóa thư mục dữ liệu nếu chưa được xác nhận.

## 5. Quy tắc bảo mật
- Mọi truy vấn dữ liệu phải giới hạn theo organization/tenant phù hợp.
- Backend là nơi quyết định quyền cuối cùng.
- Không tin `organization_id`, `user_id`, giá tiền hoặc role do client gửi lên nếu chưa xác thực.
- Mật khẩu phải được hash bằng thuật toán phù hợp; không lưu plaintext.
- Không ghi token, mật khẩu, mã OTP hoặc dữ liệu nhạy cảm vào log.
- Validate input ở backend.
- Dùng transaction cho các thao tác cập nhật nhiều bảng liên quan tài chính.
- Mọi thao tác tài chính quan trọng phải có dấu vết kiểm toán.

## 6. Khi nào phải hỏi người phụ trách
Phải hỏi trước khi:
- Thay đổi cách tính tiền hoặc quy tắc làm tròn.
- Thay đổi cấu trúc hợp đồng, cọc, công nợ, thanh toán.
- Xóa hoặc sửa dữ liệu lịch sử.
- Thêm dịch vụ trả phí hoặc phụ thuộc bên ngoài.
- Đổi framework, database, kiến trúc hoặc authentication.
- Thay đổi giao diện khác với thiết kế đã duyệt.

## 7. Tiêu chí lựa chọn giải pháp
Chấm theo thứ tự ưu tiên:
1. Đúng nghiệp vụ và an toàn dữ liệu.
2. Dễ hiểu, dễ sửa bởi một người.
3. Ít phụ thuộc và ít chi phí vận hành.
4. Hiệu năng đủ dùng.
5. Có thể mở rộng khi nhu cầu thực tế xuất hiện.

Không tối ưu cho hàng triệu người dùng khi sản phẩm mới phục vụ vài khu trọ.
