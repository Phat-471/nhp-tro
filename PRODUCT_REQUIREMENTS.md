# RoomCare – Product Requirements (bản cơ bản)

## 1. Sản phẩm
RoomCare là ứng dụng Android hỗ trợ quản lý nhà trọ. Một ứng dụng phục vụ ba vai trò: chủ trọ, nhân viên được phân quyền và người thuê.

## 2. Mục tiêu phiên bản đầu
- Quản lý khu trọ, tòa nhà/tầng và phòng.
- Quản lý người thuê và hợp đồng.
- Ghi chỉ số điện nước.
- Quản lý dịch vụ và đơn giá.
- Tạo hóa đơn, ghi nhận thanh toán và công nợ.
- Người thuê xem thông tin phòng và hóa đơn.

Không đưa AI, kế toán tổng hợp, marketplace hoặc tự động đối chiếu ngân hàng vào MVP.

## 3. Vai trò
### Chủ trọ
- Quản lý tổ chức và các khu trọ thuộc tổ chức.
- Quản lý tài khoản nhân viên và quyền.
- Quản lý phòng, người thuê, hợp đồng, dịch vụ, hóa đơn, thanh toán.
- Xem báo cáo.

### Nhân viên
- Chỉ được thao tác trong phạm vi được cấp quyền.
- Có thể được phân quyền nhập điện nước, quản lý phòng hoặc thu tiền.
- Không mặc định có quyền thay đổi cấu hình, phân quyền hoặc xóa dữ liệu.

### Người thuê
- Chỉ xem dữ liệu gắn với hợp đồng/phòng của mình.
- Xem hóa đơn, chi tiết tiền, lịch sử thanh toán và thông báo.
- Gửi yêu cầu sửa chữa.

## 4. Phạm vi MVP
1. Đăng nhập/đăng xuất.
2. Tổ chức và phân quyền cơ bản.
3. Khu trọ, tòa nhà, tầng, loại phòng, phòng.
4. Người thuê và thành viên ở cùng.
5. Hợp đồng, ngày bắt đầu/kết thúc, tiền cọc, giá thuê.
6. Dịch vụ: điện, nước và các khoản phí cấu hình được.
7. Ghi chỉ số điện nước.
8. Tạo hóa đơn và chi tiết hóa đơn.
9. Ghi nhận thanh toán, thanh toán một phần và công nợ.
10. Người thuê xem hóa đơn.

## 5. Nghiệp vụ phải hỗ trợ
- Một tổ chức có nhiều khu trọ.
- Một khu trọ có nhiều tòa nhà/tầng/phòng.
- Một phòng có thể có nhiều người ở.
- Một người có thể có nhiều hợp đồng theo các thời kỳ khác nhau.
- Phòng có loại phòng và giá cấu hình được.
- Dịch vụ có phương thức tính khác nhau; chỉ triển khai phương thức đã được xác nhận.
- Có thể thay đổi giá cho kỳ tương lai nhưng không làm thay đổi hóa đơn đã chốt.
- Hỗ trợ thanh toán một phần.
- Hỗ trợ phòng trống, đang thuê, bảo trì và ngừng kinh doanh.
- Có lịch sử thay đổi quan trọng.

## 6. Các nghiệp vụ đã xác nhận cho MVP
- **Đăng nhập:** Số điện thoại + Mật khẩu (chủ trọ tạo tài khoản nhân viên và người thuê; tương lai mở rộng đăng nhập sinh trắc học).
- **Kỳ chốt hóa đơn:** Cấu hình ngày chốt hóa đơn hàng tháng trong phần Cài đặt của chủ trọ.
- **Tính tiền vào/ra giữa tháng:** Chưa triển khai trong MVP (để dành phát triển tương lai).
- **Điện & Nước:**
  - Giá điện: Chủ trọ cấu hình đơn giá trong Cài đặt, tính theo đồng hồ (`chỉ_số_mới - chỉ_số_cũ`).
  - Nước: Hỗ trợ 2 phương thức cấu hình được — cố định theo phòng hoặc tính theo giá khối (đồng hồ).
- **Phí dịch vụ khác:** Hỗ trợ nhiều tùy chọn tính phí (cố định theo phòng, theo đầu người, theo số lượng như số xe).
- **Tiền cọc:** Ghi nhận số tiền cọc trên hợp đồng; chưa triển khai nghiệp vụ khấu trừ/hoàn cọc phức tạp trong MVP.
- **Thanh toán & Chuyển khoản:** Hỗ trợ Tiền mặt và Chuyển khoản; quy trình 2 bước (người thuê báo chuyển khoản kèm ảnh biên lai → chủ trọ/nhân viên duyệt). Hóa đơn chuyển khoản hiển thị mã QR (VietQR) điền sẵn đúng số tiền và nội dung để quét nhanh, vẫn xác nhận thủ công.
- **Sửa hóa đơn đã phát hành:** Chưa triển khai nghiệp vụ điều chỉnh phức tạp trong MVP; chỉ hỗ trợ chốt từ nháp sang phát hành.

## 7. Ngoài phạm vi MVP
- Web admin.
- iOS.
- Tích hợp ngân hàng tự động.
- OCR hóa đơn/giấy tờ.
- AI chatbot.
- Microservices.
- Phân tích dữ liệu nâng cao.

## 8. Tiêu chí thành công ban đầu
- Chủ trọ tạo được khu trọ, phòng và hợp đồng.
- Nhân viên nhập được chỉ số theo quyền.
- Hệ thống tạo được hóa đơn đúng theo quy tắc đã xác nhận.
- Ghi nhận được thanh toán đủ/một phần.
- Người thuê chỉ xem được dữ liệu của mình.
- Có thể backup và khôi phục dữ liệu.
