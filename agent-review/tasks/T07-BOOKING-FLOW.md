# T07 — Android chọn ghế và xác nhận đơn qua Backend
**Owner đề xuất:** Booking Android. **Trạng thái:** bị chặn.
**Dependency bắt buộc:** T03 + T06B deployed và đã qua kiểm chứng; T06A riêng chưa đủ.

## Mục tiêu
Người dùng chọn/giữ ghế và tạo/xem đơn chờ thanh toán theo API thật an toàn.

## Phạm vi
- DTO/API/Repository và ui/booking/ theo contract thực tế từ T06B.
- Tái sử dụng XML ghế/xác nhận; chỉ tạo item ghế khi chưa có. Render sơ đồ chuẩn
  từ room_seats/server, không tạo ghế hoặc giá hardcode.
- Chỉ gọi RPC/API nghiệp vụ được phép; **không tự INSERT/UPDATE booking, payment
  hoặc seat state từ Android**, kể cả để làm demo.
- Chọn client là tạm; báo giữ ghế sau response server, xử lý xung đột bằng reload.
- Đơn lấy giá/tổng tiền/expiry từ server; giữ idempotency key qua retry, chống
  double-submit và phục hồi sau thay cấu hình/mất response.
- Hiển thị trạng thái thực, không tự CONFIRMED, “đã thanh toán”, phát hành vé/QR.
- Tự nối Showtimes → SeatSelection → BookingConfirmation, Manifest/Back và hành
  vi release/expiry đúng contract. Không dùng giả lập payment để đi đến màn thành công.

## File được sửa
ui/booking/, DTO/API/Repository Booking/Seat, XML chọn ghế/xác nhận/item chuẩn và
resources riêng. ShowtimesActivity/Manifest/resources chung qua lượt ownership.
Không thay RPC/schema/RLS khi client gặp lỗi; trả về T06B để xử lý server.

## Dependency
T00 fixture ghế/giá thực; T03 showtimeId; T06B endpoint/version đã triển khai,
kiểm chứng transaction, quyền và các case an toàn. Không chỉ một file contract.

## Đầu ra
Luồng đã tích hợp, output Android build và evidence từ server thật được phép,
gồm các case xung đột, expired và retry.

## Tiêu chí nghiệm thu
Tự build debug qua; giữ/đơn theo dữ liệu server, không ghi bảng trực tiếp hoặc
tin tổng tiền client. Chưa có payment thì dừng ở pending thực tế.
Sơ đồ ghế tùy chỉnh phức tạp thuộc backlog. Chưa có T06B thì không nghiệm thu
bằng mock production hoặc chỉ dựa vào tài liệu.
