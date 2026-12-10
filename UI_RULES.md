# RoomCare – Quy tắc giao diện và trải nghiệm

Đây là tài liệu bắt buộc để tránh AI tự ý thiết kế giao diện quá mức hoặc tạo UI không đúng nhu cầu vận hành nhà trọ.

## 1. Nguyên tắc thiết kế
- Ưu tiên rõ ràng, dễ đọc, thao tác nhanh.
- Giao diện thực dụng, gọn, nhất quán; không chạy theo xu hướng.
- Người dùng chính có thể thao tác nhanh khi đang quản lý nhà trọ.
- Nội dung và trạng thái quan trọng phải dễ nhìn.
- Hạn chế thao tác chạm và nhập liệu không cần thiết.
- Ưu tiên khả năng sử dụng trên điện thoại Android phổ thông.

## 2. AI không được tự ý
- Tự sáng tạo lại toàn bộ màn hình.
- Tự đổi màu chủ đạo, font, icon, spacing hoặc navigation đã được duyệt.
- Thêm gradient, glassmorphism, hiệu ứng 3D, animation trang trí.
- Thêm biểu đồ, thẻ thống kê hoặc dashboard chỉ để giao diện trông hiện đại.
- Dùng quá nhiều màu, badge, card, shadow hoặc bo góc.
- Thêm bottom sheet/dialog cho thao tác có thể thực hiện đơn giản hơn.
- Thay đổi thứ tự trường nhập liệu hoặc quy trình nghiệp vụ.
- Tạo màn hình mới ngoài phạm vi yêu cầu.

## 3. Khi được giao làm UI
AI phải:
1. Tìm design system, màn hình hoặc component hiện có.
2. Tái sử dụng component hiện tại.
3. Nếu chưa có thiết kế, chỉ đề xuất wireframe đơn giản bằng văn bản trước.
4. Chờ người phụ trách duyệt bố cục nếu thay đổi ảnh hưởng lớn.
5. Sau khi được duyệt mới triển khai.
6. Không tự thêm tính năng ngoài wireframe.

## 4. Tiêu chuẩn màn hình
- Một màn hình tập trung vào một nhiệm vụ chính.
- Tiêu đề và hành động chính rõ ràng.
- Form có label cụ thể; đơn vị tiền, điện, nước phải hiển thị rõ.
- Có trạng thái loading, empty, error và success phù hợp.
- Lỗi nhập liệu hiển thị cạnh trường liên quan.
- Nút thao tác nguy hiểm phải có xác nhận.
- Không chỉ dùng màu để biểu thị trạng thái.
- Bảo đảm tương phản và kích thước vùng chạm hợp lý.
- Nội dung dài phải cuộn được; không ép chữ hoặc cắt mất dữ liệu quan trọng.

## 5. Mức độ thẩm mỹ
Mặc định: Material 3 tối giản, dùng theme và component nhất quán.
Không cần tạo hiệu ứng đặc biệt. Chỉ bổ sung khi người phụ trách yêu cầu rõ ràng.

## 6. Ưu tiên nghiệp vụ
Nếu đẹp và dễ dùng mâu thuẫn nhau, chọn phương án dễ dùng, dễ hiểu và ít lỗi hơn.
