# T05 — Vé của tôi và chi tiết vé, chỉ đọc theo RLS
**Owner đề xuất:** Ticket. **Trạng thái:** chờ T01 + gate Ticket/RLS của T00.
Độc lập T04/T06/T07; không chờ luồng đặt vé mới để code đọc vé đã có.

## Mục tiêu
Đọc vé thuộc tài khoản hiện tại và xem chi tiết bằng dữ liệu server.

## Phạm vi
- Xác minh tickets → booking_items → bookings/showtimes/movies và grants/RLS.
  Không giả định tickets có user_id trực tiếp.
- DTO/API/Repository Ticket; MyTicketsActivity/ViewModel, TicketDetailActivity/
  ViewModel, Adapter; dùng hai XML màn hình và item_ticket_card.xml hiện có.
- Lọc nhãn đúng ISSUED/USED/VOID theo schema; không coi đã qua giờ chiếu là USED.
- Chi tiết nhận ticketId, đọc lại qua API; Intent/filter client không chứng minh quyền.
- Tự nối tab Vé → danh sách → chi tiết, Manifest và Back.
- Hủy/refund chưa có API thì không khả dụng có giải thích; không PATCH trạng thái,
  tạo vé giả hoặc tạo QR để khẳng định vé được xác thực.

## File được sửa
ui/tickets/, DTO/API/Repository Ticket, các XML vé và resource riêng.
HomeActivity/Manifest/menu và resource dùng chung cần lượt ownership.

## Dependency
T01, T00 xác minh join/RLS và fixture vé thật trên Supabase test/dev được duyệt.
Thiếu fixture có thể code empty state, chưa nghiệm thu luồng có vé; không tự
xác nhận payment để tạo fixture.

## Đầu ra
Luồng vé chỉ đọc hoàn chỉnh, evidence tài khoản A thấy vé của A, B không thấy
vé A, handling []/404, output build sau tích hợp.

## Tiêu chí nghiệm thu
Tự build debug qua; đủ loading/empty/error/retry và dữ liệu thực đúng quyền.
Không coi UUID client là bảo mật; không đổi schema/RLS, cancel/refund/payment.
QR Ticket thực tế/check-in nằm backlog.
