# Hướng dẫn cho AI coding agents

Đọc `AI_RULES.md`, `PRODUCT_REQUIREMENTS.md`, `ARCHITECTURE.md` và tài liệu liên quan trước khi sửa code.

## Quy tắc bắt buộc
- Chỉ làm đúng yêu cầu được giao; không tự thêm tính năng.
- Không tự ý đổi kiến trúc, thư viện, framework, database schema hoặc cấu trúc thư mục.
- Không tự thiết kế lại giao diện. Tuân thủ `UI_RULES.md`.
- Ưu tiên thay đổi nhỏ, dễ review; không viết lại file/module không liên quan.
- Không tạo abstraction, design pattern, microservice hoặc layer chỉ để "cho chuyên nghiệp".
- Không bỏ qua lỗi, không dùng dữ liệu giả trong luồng production.
- Không đưa secret, token, mật khẩu hoặc thông tin cá nhân vào source code/log.
- Không sửa migration đã chạy ở môi trường dùng chung; tạo migration mới.
- Không tự thay đổi quy tắc tính tiền. Nghiệp vụ chưa rõ phải hỏi.
- Không tuyên bố đã kiểm thử nếu chưa thực sự chạy lệnh kiểm thử.

## Trước khi code
1. Tóm tắt yêu cầu và phạm vi file/module dự kiến sửa.
2. Nêu giả định hoặc điểm chưa rõ có thể ảnh hưởng dữ liệu, tiền hoặc quyền truy cập.
3. Kiểm tra code hiện có và cách dự án đang làm; ưu tiên nhất quán với codebase.
4. Nếu thiếu thông tin quan trọng, hỏi một câu làm rõ thay vì đoán.

## Trong khi code
- Làm theo từng bước nhỏ.
- Giữ tương thích với phần còn lại của hệ thống.
- Thêm hoặc cập nhật test cho logic thay đổi.
- Không thêm dependency nếu thư viện chuẩn hoặc dependency hiện có đáp ứng được.
- Không đổi tên hàng loạt hoặc format toàn dự án nếu không được yêu cầu.

## Sau khi code
Báo cáo:
- Những gì đã thay đổi.
- File đã tạo/sửa.
- Lệnh test/build đã chạy và kết quả thật.
- Việc chưa làm hoặc rủi ro còn lại.
- Migration hoặc cấu hình cần người dùng thực hiện.

## Khi gặp xung đột
Ưu tiên theo thứ tự:
1. Yêu cầu cụ thể mới nhất đã được người phụ trách xác nhận.
2. Tài liệu quyết định kiến trúc/nghiệp vụ đã được xác nhận.
3. Quy ước trong codebase hiện tại.
4. Đề xuất mặc định an toàn, đơn giản.

Nếu vẫn mâu thuẫn, dừng và hỏi. Không tự suy diễn.
