# Báo cáo thực hiện Task T05 — Backend & Data Layer (My Tickets & Ticket Detail) — Cập nhật lần 2

**Dự án:** CineApp  
**Mô-đun:** T05 — Vé của tôi và chi tiết vé (Chỉ đọc)  
**Phụ trách:** Backend & Data Layer (Model, API, Repository)  
**Thời gian hoàn thành:** 23/10/2026 (Asia/Bangkok)  
**Căn cứ xử lý:** Báo cáo phản biện `agent-review/reports/T05_REVIEW.md` (khắc phục **V01** và phần Backend của **V05**).

---

## 1. Tóm tắt kết quả xử lý theo `T05_REVIEW.md`

| Finding | Mức độ | Trách nhiệm | Kết quả xử lý |
| :--- | :--- | :--- | :--- |
| **V01** | P1 | Backend / Antigravity | **Đã loại bỏ `experience_format` khỏi embedded `showtimes`:** Trong `network/TicketApi.java`, câu query `TICKET_COLUMNS` đã loại bỏ trường `experience_format` do bảng `public.showtimes` trong schema tham chiếu (`cineapp_supabase_schema.sql` dòng 104–120) không có cột này (`screen_type` thuộc `screening_rooms` đã được query riêng). Giữ nguyên toàn bộ các trường hiện có và các quan hệ Foreign Key hợp lệ (`tickets -> booking_items -> bookings -> showtimes -> movies, screening_rooms -> cinemas`). |
| **V05** | P2 | Backend (phần Model) | **Không mặc định `status` thành `ISSUED`:** Trong `model/Ticket.java`, sửa `getStatus()` trả về chuỗi rỗng `""` nếu `status == null` (thay vì tự gán `"ISSUED"`). Cập nhật `getStatusDisplay()`: nếu `status` null hoặc rỗng sẽ trả về `"Chưa xác định"`; nếu giá trị không hợp lệ trả về `"Không xác định"`. Tuyệt đối không suy đoán vé đã phát hành từ dữ liệu thiếu/sai. |
| **Contract** | - | Backend & Frontend | **Bảo toàn 100% API contract:** Các phương thức `TicketRepository.getMyTickets()` và `getTicketById()` giữ nguyên chữ ký, kiểu trả về `Call<List<Ticket>>`, callback `ApiResult<List<Ticket>>` và `ApiResult<Ticket>`, hoàn toàn tương thích với `MyTicketsViewModel` và `TicketDetailViewModel`. |

---

## 2. Danh sách file đã chỉnh sửa

| File | Hành động | Mục đích |
| :--- | :--- | :--- |
| `network/TicketApi.java` | **Chỉnh sửa** | Xóa `experience_format` khỏi embedded `showtimes(...)` trong chuỗi `TICKET_COLUMNS` (V01). |
| `model/Ticket.java` | **Chỉnh sửa** | Không fallback `status` về `"ISSUED"` khi null; `getStatusDisplay()` trả về `"Chưa xác định"` khi dữ liệu thiếu (V05). |
| `model/Booking.java` | **Đã tạo** | Model ánh xạ chuẩn xác bảng `public.bookings` (`id`, `booking_code`, `user_id`, `showtime_id`, `status`, `total_vnd`, `created_at`, `confirmed_at`) và nhúng `Showtime`. |
| `model/BookingItem.java` | **Đã tạo** | Model ánh xạ chuẩn xác bảng `public.booking_items` (`id`, `booking_id`, `showtime_id`, `seat_id`, `seat_code_snapshot`, `seat_category_snapshot`, `unit_price_vnd`), liên kết `Booking`. |
| `repository/TicketRepository.java` | **Bảo toàn** | Giữ nguyên contract với Frontend; hỗ trợ đầy đủ `getMyTickets` và `getTicketById`, phân loại HTTP 401/403/404, xử lý danh sách rỗng, bao phủ cancellation và đóng error bodies. |
| `agent-review/reports/T05_BACKEND_REPORT.md` | **Cập nhật** | Báo cáo chi tiết xử lý V01, V05 và contract hoàn chỉnh. |
| `agent-review/CHANGELOG.md` | **Cập nhật** | Ghi nhật ký thực hiện chỉnh sửa V01 và V05. |

---

## 3. Contract cuối cùng bàn giao cho Android Agent

### 3.1. Model `Ticket.java`

- **Trạng thái vé:**
  - `getStatus()`: Trả về chuỗi trạng thái (`"ISSUED"`, `"USED"`, `"VOID"`, hoặc `""` nếu null).
  - `getStatusDisplay()`:
    - `"ISSUED"` → `"Đã đặt thành công"`
    - `"USED"` → `"Đã sử dụng"`
    - `"VOID"` → `"Đã hủy"`
    - `null` hoặc rỗng → `"Chưa xác định"` (an toàn, không khẳng định vé đã phát hành)
    - Giá trị khác → `"Không xác định"`
- **Thông tin liên quan:**
  - `getTicketCode()`: Mã UUID vé điện tử.
  - `getMovieTitle()`: Tên phim từ `showtime.movie` (fallback `"Chưa có tên phim"`).
  - `getMoviePosterPath()`: Đường dẫn poster phim.
  - `getMovieDurationText()`: Thời lượng phim dạng `"X phút"`.
  - `getCinemaAndRoomName()`: Ghép tên phòng và rạp chiếu (ví dụ: `"Phòng 1 (CineStar Quốc Thanh)"`).
  - `getShowtimeFormattedDateTime()`: Định dạng ngày giờ chiếu **theo timezone thực tế của rạp** (`cinemas.time_zone`), ví dụ `"19:30 - 24/10/2026"`.
  - `getSeatName()`: Lấy từ snapshot `seat_code_snapshot` trên `booking_items` (ví dụ: `"A1"`).
  - `getPriceVnd()` / `getFormattedPrice()`: Giá vé đơn vị VNĐ từ `unit_price_vnd`.
  - `getQrCode()`: Trả về `null` vì schema không có cột `qr_code`. UI tự động ẩn container QR, không tạo QR giả.

---

### 3.2. Chữ ký phương thức `TicketRepository`

```java
// Khởi tạo (khuyến nghị qua ViewModel Factory)
TicketRepository repo = new TicketRepository(ApiClient.createService(TicketApi.class), sessionManager);

// 1. Lấy danh sách vé của tài khoản hiện tại
Call<List<Ticket>> call = repo.getMyTickets(new RepositoryCallback<List<Ticket>>() {
    @Override
    public void onResult(ApiResult<List<Ticket>> result) {
        if (result.isSuccess()) {
            List<Ticket> tickets = result.getData(); // Danh sách vé (hoặc empty list)
        } else {
            int status = result.getHttpStatus(); // 401: hết phiên, 403: chặn RLS, lỗi mạng...
        }
    }
});

// 2. Lấy chi tiết một vé
Call<List<Ticket>> call = repo.getTicketById(ticketId, new RepositoryCallback<Ticket>() {
    @Override
    public void onResult(ApiResult<Ticket> result) {
        if (result.isSuccess()) {
            Ticket ticket = result.getData(); // Chi tiết vé
        } else {
            int status = result.getHttpStatus(); // 401: hết phiên, 404: không tìm thấy vé...
        }
    }
});
```

---

### 3.3. Câu query PostgREST trong `TicketApi.java` (Sau khi sửa V01)

```java
String TICKET_COLUMNS = "id,ticket_code,status,issued_at,checked_in_at,voided_at,"
        + "booking_items("
        + "id,booking_id,seat_id,seat_code_snapshot,seat_category_snapshot,unit_price_vnd,created_at,"
        + "bookings("
        + "id,booking_code,status,total_vnd,created_at,"
        + "showtimes("
        + "id,movie_id,room_id,starts_at,ends_at,status,"
        + "screening_rooms(id,cinema_id,name,screen_type,cinemas(id,name,address_line,city,time_zone)),"
        + "movies(id,title,original_title,synopsis,duration_minutes,release_date,age_rating,poster_path)"
        + ")"
        + ")"
        + ")";
```

- Không chứa `experience_format` trong `showtimes(...)`.
- Không chứa `qr_code` hay `created_at` trong `tickets`.
- Không chứa bảng `seats` giả định.

---

## 4. Điều kiện bảo vệ dữ liệu theo User (Security & RLS)

1. **Ranh giới phân quyền RLS Supabase:**
   - Policy `tickets_read_self` trên Supabase:
     ```sql
     CREATE POLICY tickets_read_self ON public.tickets FOR SELECT TO authenticated
       USING (EXISTS (
         SELECT 1 FROM public.booking_items bi JOIN public.bookings b ON b.id=bi.booking_id
         WHERE bi.id=booking_item_id AND b.user_id=(select auth.uid())));
     ```
   - Client authenticated chỉ có quyền `SELECT` vé thuộc đơn đặt chỗ của chính mình.
2. **Kiểm soát phiên phía Client (Fail-fast):**
   - Trước khi gửi request, `TicketRepository` kiểm tra token JWT và `user_id` trong `SessionManager`. Nếu chưa đăng nhập hoặc token hết hạn, lập tức trả về lỗi HTTP 401 mà không gửi network request.
   - Kiểm tra định dạng `ticketId` bằng regex UUID trước khi gọi API.
3. **Nguyên tắc Read-Only nghiêm ngặt:**
   - Không chứa bất kỳ câu lệnh hay endpoint `INSERT`/`UPDATE` nào đối với `bookings`, `tickets`, `payments`, hay `ticket_checkins`.
   - Nút "Hủy vé" trên UI được thông báo chưa khả dụng (Read-only), không PATCH trạng thái vé hay trạng thái hoàn tiền giả định.
   - Không sử dụng `service_role` key hay bất kỳ secret key nào trong ứng dụng Android.

---

## 5. Các phần chưa thể xác minh (Runtime & Data Limitations)

Tuân thủ nghiêm ngặt chỉ thị không tự chạy môi trường thử nghiệm:
1. **Gradle Build / APK Compilation:** Chưa thực hiện lệnh `gradlew build` hay `assembleDebug`. Code đã được kiểm tra cú pháp tĩnh độc lập bằng javac.
2. **Thiết bị thật / Emulator:** Chưa kiểm thử hiển thị UI thực tế trên thiết bị.
3. **Dữ liệu mẫu trên Supabase Live (Fixture Limitation):**
   - Nếu tài khoản test trên Supabase chưa có vé thật do chưa chạy luồng đặt vé (Task T07), `getMyTickets()` sẽ trả về danh sách rỗng `[]` (kích hoạt Empty State trên UI). Đây là hành vi đúng nghiệp vụ.
   - Dữ liệu chi tiết vé sẽ được nghiệm thu khi cơ sở dữ liệu có vé thật hoặc sau khi tích hợp luồng đặt vé (Task T07).

---

**KẾT LUẬN:** Backend & Data Layer của Task T05 đã hoàn thành sửa đổi V01 và V05. Contract được bảo toàn 100% với Frontend. Không phát sinh thay đổi ngoài phạm vi và không triển khai T06/T07.
