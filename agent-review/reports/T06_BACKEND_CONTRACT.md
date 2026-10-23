# T06 — Seat Hold & Booking API Contract Specification

**Dự án:** CineApp  
**Mô-đun:** Task T06 — API Contract cho Giữ ghế tạm thời & Đặt vé (Seat Hold & Booking API Contract)  
**Phụ trách:** Backend & Data Architecture  
**Ngày lập tài liệu:** 23/10/2026 (Asia/Bangkok)  
**Tài liệu liên quan đối chiếu:**
- `agent-review/PLAN.md`
- `agent-review/tasks/T06A-API-CONTRACT.md` & `T06B-BACKEND-IMPLEMENTATION.md`
- `agent-review/reports/T06_ANDROID_INTEGRATION.md`
- Schema cơ sở dữ liệu tham chiếu: `C:\Class\App Mobile\cineapp_supabase_schema.sql`
- Các module đã triển khai: T03 (Showtime/ShowtimePrice) và T05 (Ticket/BookingItem/Booking)

> [!IMPORTANT]
> **Tuyên bố phạm vi và trạng thái kiểm chứng:**
> - Tài liệu này là **đặc tả hợp đồng kỹ thuật (API Contract & Architecture Proposal)** cho Task T06, làm tiền đề chuẩn hóa trước khi bước vào triển khai Backend (T06B) và tích hợp Android (T07).
> - **Chưa thực hiện triển khai production hoặc migration live:** Không chỉnh sửa schema database, không deploy function lên cloud, không cấp quyền hay tạo dữ liệu giả.
> - **RUNTIME_NOT_TESTED:** Thiết kế chưa được kiểm chứng runtime trên môi trường Supabase live.

---

## 1. Phân tích các bảng hiện có trong Schema Supabase

Đối chiếu trực tiếp với schema `C:\Class\App Mobile\cineapp_supabase_schema.sql`:

```
┌─────────────────┐       ┌──────────────────────┐       ┌─────────────────┐
│     cinemas     │◄──────│   screening_rooms    │◄──────│   room_seats    │
│  (time_zone)    │       │     (screen_type)    │       │(seat_code, cat) │
└─────────────────┘       └──────────────────────┘       └────────┬────────┘
                                     ▲                            │
                                     │ room_id                    │
                          ┌──────────┴───────────┐                │
                          │      showtimes       │                │
                          │(starts_at, status...)│                │
                          └──────────┬───────────┘                │
                                     │                            │
                                     ▼                            ▼
                          ┌────────────────────────────────────────────────┐
                          │                showtime_seats                  │
                          │(state: AVAILABLE, HELD, BOOKED, BLOCKED)       │
                          │(allocation_booking_id, hold_expires_at)        │
                          └──────────────────────┬─────────────────────────┘
                                                 │
                   ┌─────────────────────────────┴─────────────────────────┐
                   ▼                                                       ▼
      ┌─────────────────────────┐                             ┌─────────────────────────┐
      │        bookings         │◄────────────────────────────│      booking_items      │
      │(status: PENDING_PAYMENT,│  booking_id, showtime_id    │(seat_code_snapshot,     │
      │ CONFIRMED, EXPIRED...)  │                             │ unit_price_vnd)         │
      │(client_request_id)      │                             └────────────┬────────────┘
      └────────────┬────────────┘                                          │
                   │                                                       │
                   ▼                                                       ▼
      ┌─────────────────────────┐                             ┌─────────────────────────┐
      │        payments         │                             │         tickets         │
      │ (status: INITIATED,     │                             │(ticket_code, status:    │
      │  SUCCEEDED, FAILED...)  │                             │ ISSUED, USED, VOID)     │
      └─────────────────────────┘                             └─────────────────────────┘
```

### 1.1. Bảng phòng và ghế vật lý (`screening_rooms`, `room_seats`)
- `screening_rooms`: Quản lý phòng chiếu thuộc rạp (`cinema_id`), định dạng màn hình `screen_type` (`STANDARD`, `IMAX`, `THREE_D`, `VIP`).
- `room_seats`: Quản lý danh sách ghế vật lý cố định trong phòng chiếu:
  - `seat_code` (VARCHAR(12), ví dụ: "A1", "F12"): Tên hiển thị của ghế.
  - `row_label` (VARCHAR(6), ví dụ: "A", "B"): Ký tự hàng.
  - `seat_number` (INTEGER): Vị trí ghế trong hàng.
  - `seat_category` (`STANDARD`, `VIP`): Hạng ghế.
  - `is_active` (BOOLEAN): Ghế đang hoạt động hay hỏng hóc.
  - Ràng buộc: `UNIQUE (room_id, seat_code)` và `UNIQUE (room_id, row_label, seat_number)`.

### 1.2. Bảng suất chiếu và giá vé (`showtimes`, `showtime_prices`)
- `showtimes`: Định nghĩa khung giờ chiếu của phim tại phòng chiếu cụ thể:
  - `starts_at`, `ends_at` (TIMESTAMPTZ): Khung giờ bắt đầu và kết thúc.
  - `status` (`SCHEDULED`, `COMPLETED`, `CANCELLED`).
  - `sales_open_at`, `sales_close_at` (TIMESTAMPTZ, nullable): Cửa sổ thời gian mở/đóng bán vé.
  - Ràng buộc loại trừ: `showtimes_room_time_no_overlap` ngăn 2 suất chiếu trùng phòng cùng thời điểm.
  - Trigger `cineapp_on_showtime_created`: Tự động nạp toàn bộ ghế `is_active` từ `room_seats` vào `showtime_seats` với trạng thái `AVAILABLE`.
- `showtime_prices`: Bảng giá vé chuẩn hóa do server quản lý:
  - Khóa chính: `(showtime_id, seat_category)`.
  - `unit_price_vnd` (BIGINT > 0): Đơn giá vé cho từng hạng ghế trong suất chiếu.

### 1.3. Bảng kho ghế suất chiếu (`showtime_seats`)
- Bảng cốt lõi kiểm soát xung đột đặt ghế theo thời gian thực (Per-screening inventory):
  - `showtime_id`, `seat_id`: Khóa chính `(showtime_id, seat_id)`.
  - `state` (`AVAILABLE`, `HELD`, `BOOKED`, `BLOCKED`).
  - `allocation_booking_id` (UUID, nullable): Khóa ngoại tham chiếu `bookings(id, showtime_id)`.
  - `hold_expires_at` (TIMESTAMPTZ, nullable): Thời điểm hết hạn giữ ghế.
  - **Ràng buộc toàn vẹn trạng thái (`showtime_seats_valid_state`):**
    ```sql
    CONSTRAINT showtime_seats_valid_state CHECK (
      (state IN ('AVAILABLE','BLOCKED') AND allocation_booking_id IS NULL AND hold_expires_at IS NULL)
      OR (state = 'HELD' AND allocation_booking_id IS NOT NULL AND hold_expires_at IS NOT NULL)
      OR (state = 'BOOKED' AND allocation_booking_id IS NOT NULL AND hold_expires_at IS NULL)
    )
    ```

### 1.4. Bảng đơn đặt vé và chi tiết (`bookings`, `booking_items`)
- `bookings`:
  - `id`: UUID khóa chính.
  - `booking_code`: Mã đơn hàng công khai duy nhất dạng `CIN-A1B2C3D4...`.
  - `user_id`: UUID khách hàng (`auth.users(id)`).
  - `showtime_id`: Suất chiếu tương ứng.
  - `status` (`PENDING_PAYMENT`, `CONFIRMED`, `EXPIRED`, `CANCELLED`, `REFUND_PENDING`, `PARTIALLY_REFUNDED`, `REFUNDED`, `PAYMENT_REVIEW`).
  - `subtotal_vnd`, `discount_vnd`, `total_vnd`: Giá trị tài chính tính toán từ server (`total_vnd = subtotal_vnd - discount_vnd`).
  - `client_request_id` (UUID): Khóa Idempotency client truyền lên.
  - `expires_at` (TIMESTAMPTZ): Thời hạn hoàn tất thanh toán (mặc định server: `now() + interval '10 minutes'`).
  - Ràng buộc Idempotency: `UNIQUE (user_id, client_request_id)`.
- `booking_items`:
  - Snapshot dữ liệu tại thời điểm đặt: `seat_code_snapshot`, `seat_category_snapshot`, `unit_price_vnd`.
  - Khóa ngoại: `(booking_id, showtime_id)` tham chiếu `bookings` và `(showtime_id, seat_id)` tham chiếu `showtime_seats`.
  - Ràng buộc duy nhất: `UNIQUE (booking_id, seat_id)`.

### 1.5. View đọc công khai `seat_availability`
- View sẵn có:
  ```sql
  CREATE VIEW public.seat_availability WITH (security_invoker = true) AS
  SELECT ss.showtime_id, ss.seat_id, rs.seat_code, rs.row_label,
         rs.seat_number, rs.seat_category,
         CASE WHEN ss.state = 'HELD' AND ss.hold_expires_at <= now()
              THEN 'AVAILABLE' ELSE ss.state END AS display_state,
         ss.hold_expires_at
  FROM public.showtime_seats AS ss
  JOIN public.room_seats AS rs ON rs.id = ss.seat_id
  JOIN public.showtimes AS sh ON sh.id = ss.showtime_id
  WHERE sh.status = 'SCHEDULED';
  ```
- **Ưu điểm:** Tự động tính toán ghế `HELD` đã hết hạn thành `AVAILABLE` khi đọc. Mặt nạ hóa trường `allocation_booking_id` để bảo vệ quyền riêng tư.

---

## 2. Đánh giá tính sẵn sàng của Schema cho Giữ ghế tạm thời

### 2.1. Điểm schema ĐÃ HỖ TRỢ sẵn
1. Đã có cấu trúc lưu trữ trạng thái giữ ghế `state = 'HELD'`, thời hạn `hold_expires_at`, và liên kết đơn `allocation_booking_id` trên `showtime_seats`.
2. Đã có trạng thái đơn chờ thanh toán `status = 'PENDING_PAYMENT'` và thời hạn đơn `expires_at` trên `bookings`.
3. Đã có cơ chế snapshot giá và ghế tại `booking_items`.
4. Đã có ràng buộc duy nhất chống lặp yêu cầu đặt vé: `UNIQUE (user_id, client_request_id)`.
5. Đã có View `seat_availability` hỗ trợ client đọc ma trận ghế.

### 2.2. Điểm schema CÒN THIẾU cần bổ sung (Gaps & Architectural Constraints)
1. **Thiếu hoàn toàn các Routine xử lý giao dịch (RPC Functions):**
   - Chú thích cuối file DDL (dòng 530–532) nêu rõ: Các thủ tục transactional như `reserve_seats`, `expire_pending_bookings`, `cancel_and_refund` thuộc mục *POST-MIGRATION* và **chưa được cài đặt trong DDL hiện tại**.
2. **Quyền truy cập bảng (Permissions / Grants):**
   - Khách vãng lai (`anon`) và người dùng đã đăng nhập (`authenticated`) bị **REVOKE ALL** và chỉ được cấp quyền `SELECT` trên `showtime_seats`, `bookings`, `booking_items`.
   - Client **không thể** tự thực hiện lệnh `UPDATE showtime_seats` hoặc `INSERT INTO bookings` qua PostgREST REST API.
   - $\rightarrow$ Bắt buộc phải có các **PostgreSQL Database Functions (RPC)** chạy dưới quyền `SECURITY DEFINER` để thực hiện nghiệp vụ giữ ghế và tạo đơn.
3. **Mối quan hệ bắt buộc giữa Hold và Booking (Ràng buộc CHECK):**
   - Ràng buộc `showtime_seats_valid_state` quy định: Khi `state = 'HELD'`, bắt buộc `allocation_booking_id IS NOT NULL` và `hold_expires_at IS NOT NULL`.
   - Đồng thời `allocation_booking_id` là khóa ngoại trỏ tới `bookings(id, showtime_id)`.
   - $\rightarrow$ **Kết luận kiến trúc:** Trong schema hiện tại, **Giữ ghế (Seat Hold) và Tạo đơn đặt vé tạm thời (Pending Booking) là một thao tác nguyên tử duy nhất (Atomic Unified Operation)**. Không thể giữ ghế ở trạng thái `HELD` mà không có bản ghi `bookings` tương ứng.
4. **Hạn chế của View `seat_availability` đối với người giữ ghế:**
   - View `seat_availability` chỉ trả về `display_state` chung (`AVAILABLE`, `HELD`, `BOOKED`, `BLOCKED`).
   - Android client khi đọc view này không thể phân biệt ghế đang giữ là **do chính mình giữ (`HELD_BY_ME`)** hay **do người khác giữ (`HELD_BY_OTHER`)**.
   - Cần bổ sung RPC hoặc View có ngữ cảnh Auth (`auth.uid()`) để trả về cờ `is_my_hold` hoặc danh sách ghế đang giữ của tài khoản hiện tại.

---

## 3. Luồng Chuyển đổi Trạng thái (State Transitions)

```mermaid
stateDiagram-v2
    [*] --> AVAILABLE: Kích hoạt suất chiếu (Trigger)
    
    AVAILABLE --> HELD: RPC hold_seats_and_create_booking()\n(State=HELD, Booking=PENDING_PAYMENT)
    
    HELD --> AVAILABLE: Người dùng hủy / Back (RPC release_seat_hold)\n(Booking=CANCELLED)
    HELD --> AVAILABLE: Hết hạn 10 phút (hold_expires_at <= now())\n(Lazy re-claim / Cron expire_pending_bookings)
    
    HELD --> BOOKED: Xác nhận thanh toán thành công (T07/T08)\n(State=BOOKED, Booking=CONFIRMED)
    
    BOOKED --> [*]: Phát hành vé điện tử (Tickets=ISSUED)
    AVAILABLE --> BLOCKED: Quản trị viên bảo trì ghế
    BLOCKED --> AVAILABLE: Quản trị viên mở lại ghế
```

### Bảng ma trận trạng thái thực tế giữa các bảng

| Giai đoạn | Trạng thái `showtime_seats` | Trạng thái `bookings` | Trạng thái `payments` | Trạng thái `tickets` | Ghi chú |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **1. Trống** | `AVAILABLE` (`allocation_booking_id = NULL`, `hold_expires_at = NULL`) | *Chưa tồn tại* | *Chưa tồn tại* | *Chưa tồn tại* | Bất kỳ ai cũng có thể chọn. |
| **2. Đang giữ tạm** | `HELD` (`allocation_booking_id = booking.id`, `hold_expires_at = now() + 10m`) | `PENDING_PAYMENT` (`expires_at = now() + 10m`) | *Chưa có hoặc INITIATED* | *Chưa tồn tại* | Ghế bị khóa tạm thời. Đếm ngược trên UI Android. |
| **3. Giải phóng / Hết hạn** | `AVAILABLE` (reset về NULL) | `CANCELLED` hoặc `EXPIRED` | `CANCELLED` hoặc `EXPIRED` | *Chưa tồn tại* | Ghế mở lại cho người khác đặt. |
| **4. Đã thanh toán** | `BOOKED` (`allocation_booking_id = booking.id`, `hold_expires_at = NULL`) | `CONFIRMED` (`confirmed_at = now()`) | `SUCCEEDED` (`paid_at = now()`) | `ISSUED` (`issued_at = now()`) | Hoàn tất giao dịch. Vé điện tử được phát hành. |

---

## 4. Chiến lược Xử lý Đồng thời & Giao dịch Nguyên tử (Concurrency Strategy)

Để đảm bảo tuyệt đối không bao giờ xảy ra tình trạng **Double-booking (Đặt trùng ghế)** khi hàng trăm người dùng tranh chấp các ghế VIP cùng một giây:

### 4.1. Khóa bi quan có thứ tự (Ordered Pessimistic Locking)
Trong thủ tục lưu trữ PostgreSQL:
```sql
SELECT ss.seat_id, ss.state, ss.hold_expires_at, ss.allocation_booking_id
FROM public.showtime_seats AS ss
WHERE ss.showtime_id = p_showtime_id
  AND ss.seat_id = ANY(p_seat_ids)
ORDER BY ss.seat_id -- BẮT BUỘC: Sắp xếp theo UUID để ngăn chặn Deadlock hoàn toàn
FOR UPDATE;          -- Khóa độc quyền các hàng ghế đang xét
```

- **Nguyên lý chống Deadlock:** Nếu Client A chọn ghế `[Seat_1, Seat_2]` và Client B chọn ghế `[Seat_2, Seat_1]`, mệnh đề `ORDER BY ss.seat_id` ép cả hai giao dịch khóa tài nguyên theo thứ tự tăng dần cố định. Một bên sẽ chờ bên kia, không thể phát sinh vòng lặp kẹt khóa (Deadlock).
- **Nguyên lý kiểm tra khả dụng (Check under lock):**
  Ghế chỉ được coi là hợp lệ để chiếm giữ khi:
  ```sql
  ss.state = 'AVAILABLE' 
  OR (ss.state = 'HELD' AND ss.hold_expires_at <= now())
  ```
  Nếu có bất kỳ ghế nào có `ss.state = 'BOOKED'`, `ss.state = 'BLOCKED'`, hoặc `ss.state = 'HELD' AND ss.hold_expires_at > now()`, thủ tục lập tức ném biệt lệ `409 Conflict` (`SEATS_UNAVAILABLE`).
- **Tính nguyên tử toàn vẹn (All-or-Nothing Atomicity):** Giao dịch bao trọn toàn bộ danh sách `p_seat_ids`. Nếu yêu cầu 4 ghế mà 1 ghế bị người khác giữ trước, toàn bộ giao dịch ROLLBACK, không giữ dở dang 3 ghế còn lại.

---

## 5. Cơ chế Chống lặp Yêu cầu (Idempotency)

Khi ứng dụng Android gặp sự cố mạng (Timeout, rớt sóng, hoặc người dùng ấn nút nhiều lần):

1. **Khóa yêu cầu từ Client (`client_request_id`):**
   - Mỗi lần người dùng nhấn "Tiếp tục đặt vé" trên màn hình Chọn ghế, Android sinh một UUID ngẫu nhiên duy nhất đại diện cho ý định đặt vé đó (`client_request_id = UUID.randomUUID().toString()`).
   - Nếu xảy ra lỗi mạng Timeout và người dùng ấn nút "Thử lại", Android gửi lại **chính xác UUID này**.
2. **Xử lý tại Server Database:**
   - Bảng `bookings` có ràng buộc: `UNIQUE (user_id, client_request_id)`.
   - Trước khi tạo đơn, server truy vấn xem đã có bản ghi nào với cặp `(auth.uid(), p_client_request_id)` hay chưa:
     - **Nếu đã tồn tại và đơn còn hiệu lực (`status = 'PENDING_PAYMENT' AND expires_at > now()`):** Server không tạo đơn mới, không trừ ghế lần hai; server trả về thông tin đơn hàng đã tạo trước đó kèm cờ `idempotent_replayed = true` (HTTP 200 OK).
     - **Nếu đã tồn tại nhưng đơn đã hết hạn hoặc bị hủy:** Trả về lỗi `410 Gone` hoặc `409 Conflict` (`REQUEST_EXPIRED`).
     - **Nếu chưa tồn tại:** Tiến hành quy trình khóa ghế và tạo đơn mới (HTTP 201 Created).

---

## 6. Yêu cầu Xác thực & Bảo mật (Server Verification)

> [!CAUTION]
> **Quy tắc vàng: Never Trust the Client.**  
> Server tuyệt đối không tin cậy bất kỳ thông tin nhạy cảm nào do ứng dụng Android gửi lên.

1. **Định danh người dùng (`user_id`):**
   - Trích xuất tự động và bắt buộc từ JWT claim: `auth.uid()`.
   - Request Body từ Android **không chứa tham số `user_id`**.
2. **Xác minh Suất chiếu & Cửa sổ mở bán:**
   - Suất chiếu phải có `status = 'SCHEDULED'`.
   - Thời gian mở bán vé: `(sales_open_at IS NULL OR sales_open_at <= now())`.
   - Thời gian đóng bán vé: `(sales_close_at IS NULL OR sales_close_at > now())`.
   - Thời gian phim bắt đầu: `starts_at > now()` (không cho phép đặt vé phim đã chiếu).
3. **Xác minh Phòng chiếu & Ghế:**
   - Tất cả các `seat_id` gửi lên phải thuộc về phòng chiếu của suất chiếu đó (`room_seats.room_id = showtimes.room_id`).
   - Tất cả các ghế phải có `room_seats.is_active = true`.
   - Giới hạn số lượng ghế trong 1 lần giữ: Tối thiểu 1 ghế, tối đa 8 ghế (`1 <= array_length(p_seat_ids, 1) <= 8`).
4. **Xác minh Giá tiền phía Server (Authoritative Pricing):**
   - Android **không gửi giá tiền hoặc tổng tiền**.
   - Server lấy hạng ghế `seat_category` của từng ghế từ `room_seats`, truy vấn trực tiếp bảng `showtime_prices(showtime_id, seat_category)` để lấy `unit_price_vnd`.
   - Server tự tính toán:
     $$\text{subtotal\_vnd} = \sum (\text{unit\_price\_vnd} \times \text{quantity})$$
     $$\text{total\_vnd} = \text{subtotal\_vnd} - \text{discount\_vnd}$$
   - Khuyến mãi/Discount (nếu có) phải được xác minh và áp dụng trên server, không chấp nhận số tiền giảm giá từ client.

---

## 7. Đặc tả Chi tiết API Contract (Endpoints & Interfaces)

### Endpoint 1: Lấy sơ đồ ghế và tình trạng ghế theo suất chiếu

- **Mục đích:** Android gọi để vẽ sơ đồ ma trận ghế và trạng thái tương ứng.
- **Phương thức:** `GET`
- **Đường dẫn:** `/rest/v1/seat_availability?showtime_id=eq.<SHOWTIME_UUID>&order=row_label.asc,seat_number.asc`
- **Headers:**
  - `apikey: <SUPABASE_PUBLISHABLE_KEY>`
  - `Authorization: Bearer <ACCESS_TOKEN>` (hoặc ẩn danh cho xem trước)
- **Cơ chế:** Sử dụng trực tiếp View `public.seat_availability` có sẵn trong schema.

#### Response Thành công (`200 OK`)
```json
[
  {
    "showtime_id": "8f3b2a11-1234-4567-89ab-cdef01234567",
    "seat_id": "12a3b4c5-67d8-90ef-ab12-34cd56ef7890",
    "seat_code": "A1",
    "row_label": "A",
    "seat_number": 1,
    "seat_category": "STANDARD",
    "display_state": "AVAILABLE",
    "hold_expires_at": null
  },
  {
    "showtime_id": "8f3b2a11-1234-4567-89ab-cdef01234567",
    "seat_id": "12a3b4c5-67d8-90ef-ab12-34cd56ef7891",
    "seat_code": "A2",
    "row_label": "A",
    "seat_number": 2,
    "seat_category": "STANDARD",
    "display_state": "HELD",
    "hold_expires_at": "2026-10-23T09:35:00Z"
  },
  {
    "showtime_id": "8f3b2a11-1234-4567-89ab-cdef01234567",
    "seat_id": "12a3b4c5-67d8-90ef-ab12-34cd56ef7892",
    "seat_code": "A3",
    "row_label": "A",
    "seat_number": 3,
    "seat_category": "VIP",
    "display_state": "BOOKED",
    "hold_expires_at": null
  }
]
```

---

### Endpoint 2: Giữ ghế tạm thời & Khởi tạo đơn đặt vé (Hold & Create Pending Booking)

- **Mục đích:** Khóa tạm thời 1 hoặc nhiều ghế cho tài khoản đang đăng nhập và tạo bản ghi đơn hàng `PENDING_PAYMENT`.
- **Phương thức:** `POST`
- **Đường dẫn:** `/rest/v1/rpc/hold_seats_and_create_booking`
- **Headers:**
  - `apikey: <SUPABASE_PUBLISHABLE_KEY>`
  - `Authorization: Bearer <ACCESS_TOKEN>` (Bắt buộc)
  - `Content-Type: application/json`

#### Request Body
```json
{
  "p_showtime_id": "8f3b2a11-1234-4567-89ab-cdef01234567",
  "p_seat_ids": [
    "12a3b4c5-67d8-90ef-ab12-34cd56ef7890",
    "12a3b4c5-67d8-90ef-ab12-34cd56ef7891"
  ],
  "p_client_request_id": "99e8d7c6-b5a4-3210-fedc-ba9876543210"
}
```

#### Response Thành công (`200 OK` / `201 Created`)
```json
{
  "booking_id": "e4f5a6b7-c8d9-0123-4567-89abcdef0123",
  "booking_code": "CIN-8F3B2A1101234567",
  "showtime_id": "8f3b2a11-1234-4567-89ab-cdef01234567",
  "status": "PENDING_PAYMENT",
  "currency": "VND",
  "subtotal_vnd": 180000,
  "discount_vnd": 0,
  "total_vnd": 180000,
  "expires_at": "2026-10-23T09:40:00Z",
  "server_time": "2026-10-23T09:30:00Z",
  "hold_duration_seconds": 600,
  "seats": [
    {
      "seat_id": "12a3b4c5-67d8-90ef-ab12-34cd56ef7890",
      "seat_code": "A1",
      "seat_category": "STANDARD",
      "unit_price_vnd": 90000
    },
    {
      "seat_id": "12a3b4c5-67d8-90ef-ab12-34cd56ef7891",
      "seat_code": "A2",
      "seat_category": "STANDARD",
      "unit_price_vnd": 90000
    }
  ],
  "idempotent_replayed": false
}
```

#### Mã lỗi chi tiết

| HTTP Status | Error Code (`code`) | Message Tiếng Việt (`message`) | Nguyên nhân & Hành động UI |
| :--- | :--- | :--- | :--- |
| `401 Unauthorized` | `AUTH_REQUIRED` | Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại. | Chuyển hướng sang LoginActivity. |
| `400 Bad Request` | `INVALID_SEAT_COUNT` | Số lượng ghế giữ phải từ 1 đến 8 ghế. | Báo lỗi trên màn hình chọn ghế. |
| `400 Bad Request` | `SHOWTIME_SALES_CLOSED` | Suất chiếu đã đóng bán vé hoặc đã bắt đầu chiếu. | Không cho phép đặt tiếp; làm mới lịch chiếu. |
| `404 Not Found` | `SHOWTIME_NOT_FOUND` | Không tìm thấy suất chiếu yêu cầu. | Báo lỗi dữ liệu không tồn tại. |
| `409 Conflict` | `SEATS_UNAVAILABLE` | Một hoặc nhiều ghế bạn chọn vừa được người khác giữ hoặc đã bán. | **Quan trọng:** Server trả về danh sách `conflict_seat_ids`. UI Android hiển thị Toast và tự động làm mới lại sơ đồ ghế. |
| `409 Conflict` | `ACTIVE_BOOKING_EXISTS` | Bạn đang có đơn giữ chỗ khác chưa hoàn tất. | Điều hướng người dùng tới đơn hiện tại hoặc yêu cầu giải phóng đơn cũ. |

Ví dụ Response lỗi `409 Conflict`:
```json
{
  "code": "SEATS_UNAVAILABLE",
  "message": "Ghế A2 vừa được người khác giữ. Vui lòng chọn ghế khác.",
  "conflict_seat_ids": [
    "12a3b4c5-67d8-90ef-ab12-34cd56ef7891"
  ]
}
```

---

### Endpoint 3: Kiểm tra trạng thái đơn giữ ghế (Get Hold / Booking Status)

- **Mục đích:** Cho phép màn hình Xác nhận đặt vé (`activity_booking_confirmation.xml`) đồng bộ thời gian đếm ngược và kiểm tra xem đơn hàng còn hợp lệ hay đã bị hủy/hết hạn.
- **Phương thức:** `GET`
- **Đường dẫn:** `/rest/v1/rpc/get_booking_hold_status?p_booking_id=<BOOKING_UUID>`
- **Headers:**
  - `apikey: <SUPABASE_PUBLISHABLE_KEY>`
  - `Authorization: Bearer <ACCESS_TOKEN>`

#### Response Thành công (`200 OK`)
```json
{
  "booking_id": "e4f5a6b7-c8d9-0123-4567-89abcdef0123",
  "status": "PENDING_PAYMENT",
  "is_expired": false,
  "server_time": "2026-10-23T09:35:00Z",
  "expires_at": "2026-10-23T09:40:00Z",
  "remaining_seconds": 300,
  "total_vnd": 180000
}
```

#### Xử lý khi hết hạn (`is_expired = true`):
```json
{
  "booking_id": "e4f5a6b7-c8d9-0123-4567-89abcdef0123",
  "status": "EXPIRED",
  "is_expired": true,
  "server_time": "2026-10-23T09:41:00Z",
  "expires_at": "2026-10-23T09:40:00Z",
  "remaining_seconds": 0,
  "total_vnd": 180000
}
```

---

### Endpoint 4: Chủ động giải phóng ghế đã giữ (Release Seat Hold)

- **Mục đích:** Kích hoạt khi người dùng nhấn "Quay lại", bấm nút Back, hoặc từ bỏ đơn đặt vé để trả lại ghế trống ngay lập tức cho người khác.
- **Phương thức:** `POST`
- **Đường dẫn:** `/rest/v1/rpc/release_seat_hold`
- **Headers:**
  - `apikey: <SUPABASE_PUBLISHABLE_KEY>`
  - `Authorization: Bearer <ACCESS_TOKEN>`

#### Request Body
```json
{
  "p_booking_id": "e4f5a6b7-c8d9-0123-4567-89abcdef0123"
}
```

#### Response Thành công (`200 OK`)
```json
{
  "success": true,
  "booking_id": "e4f5a6b7-c8d9-0123-4567-89abcdef0123",
  "released_seat_count": 2,
  "message": "Đã giải phóng ghế giữ thành công."
}
```

- **Hành vi phía Server:**
  - Xác minh `bookings.user_id = auth.uid()`.
  - Kiểm tra `bookings.status == 'PENDING_PAYMENT'`.
  - Cập nhật `showtime_seats`: đặt `state = 'AVAILABLE'`, `allocation_booking_id = NULL`, `hold_expires_at = NULL`.
  - Cập nhật `bookings`: đặt `status = 'CANCELLED'`, `cancelled_at = now()`, `cancellation_reason = 'USER_RELEASED'`.

---

### Endpoint 5: Xử lý dọn dẹp giữ ghế quá hạn (Expire Pending Bookings & Holds)

- **Mục đích:** Tự động giải phóng các ghế đã giữ mà người dùng không thanh toán sau 10 phút.
- **Cơ chế 2 lớp:**
  1. **Lớp 1: Lazy Evaluation (Thời gian thực):** View `seat_availability` và câu lệnh `SELECT FOR UPDATE` trong RPC giữ ghế tự động coi ghế `HELD` có `hold_expires_at <= now()` là hợp lệ để người mới chiếm giữ.
  2. **Lớp 2: Scheduled Cleanup (Dọn dẹp hệ thống):** Hàm `rpc/expire_pending_bookings` được gọi định kỳ qua Supabase Cron / Pg_cron mỗi 1 phút hoặc gọi nội bộ từ server.
- **Phương thức:** `POST`
- **Đường dẫn:** `/rest/v1/rpc/expire_pending_bookings` (Chỉ cấp quyền cho `service_role` hoặc background scheduler, không mở cho client).

---

## 8. Đề xuất Kịch bản DDL / Database Functions (Proposed for T06B)

> [!NOTE]
> Đoạn mã DDL dưới đây là **đề xuất kỹ thuật chính thức** để triển khai trong Task **T06B**. Không tự ý chạy trên cơ sở dữ liệu ở bước này.

```sql
-- =============================================================================
-- PROPOSAL: RPC hold_seats_and_create_booking
-- =============================================================================
CREATE OR REPLACE FUNCTION public.hold_seats_and_create_booking(
  p_showtime_id UUID,
  p_seat_ids UUID[],
  p_client_request_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_user_id UUID;
  v_showtime RECORD;
  v_room_id UUID;
  v_seat_count INT;
  v_existing_booking RECORD;
  v_new_booking_id UUID;
  v_booking_code TEXT;
  v_expires_at TIMESTAMPTZ;
  v_now TIMESTAMPTZ := clock_timestamp();
  v_total_vnd BIGINT := 0;
  v_seat RECORD;
  v_seat_array JSONB := '[]'::JSONB;
  v_conflict_seats UUID[];
BEGIN
  -- 1. Xác thực người dùng qua JWT
  v_user_id := (SELECT auth.uid());
  IF v_user_id IS NULL THEN
    RAISE EXCEPTION 'AUTH_REQUIRED' USING HINT = 'Chưa đăng nhập hoặc phiên hết hạn.', ERRCODE = '28000';
  END IF;

  -- 2. Kiểm tra danh sách ghế đầu vào
  v_seat_count := coalesce(array_length(p_seat_ids, 1), 0);
  IF v_seat_count < 1 OR v_seat_count > 8 THEN
    RAISE EXCEPTION 'INVALID_SEAT_COUNT' USING HINT = 'Chỉ được phép chọn từ 1 đến 8 ghế.', ERRCODE = '22023';
  END IF;

  -- 3. Xử lý Idempotency (Client Retry)
  SELECT b.id, b.booking_code, b.status, b.total_vnd, b.expires_at
  INTO v_existing_booking
  FROM public.bookings AS b
  WHERE b.user_id = v_user_id AND b.client_request_id = p_client_request_id;

  IF FOUND THEN
    IF v_existing_booking.status = 'PENDING_PAYMENT' AND v_existing_booking.expires_at > v_now THEN
      -- Tái hiện lại kết quả đơn hàng đã tạo an toàn
      RETURN jsonb_build_object(
        'booking_id', v_existing_booking.id,
        'booking_code', v_existing_booking.booking_code,
        'showtime_id', p_showtime_id,
        'status', v_existing_booking.status,
        'total_vnd', v_existing_booking.total_vnd,
        'expires_at', v_existing_booking.expires_at,
        'server_time', v_now,
        'idempotent_replayed', true
      );
    ELSE
      RAISE EXCEPTION 'REQUEST_EXPIRED' USING HINT = 'Yêu cầu giữ chỗ này đã hết hạn.', ERRCODE = '22000';
    END IF;
  END IF;

  -- 4. Kiểm tra Suất chiếu và Cửa sổ bán vé
  SELECT s.id, s.room_id, s.status, s.starts_at, s.sales_open_at, s.sales_close_at
  INTO v_showtime
  FROM public.showtimes AS s
  WHERE s.id = p_showtime_id;

  IF NOT FOUND THEN
    RAISE EXCEPTION 'SHOWTIME_NOT_FOUND' USING HINT = 'Suất chiếu không tồn tại.', ERRCODE = 'P0002';
  END IF;

  IF v_showtime.status <> 'SCHEDULED' OR v_showtime.starts_at <= v_now
     OR (v_showtime.sales_open_at IS NOT NULL AND v_showtime.sales_open_at > v_now)
     OR (v_showtime.sales_close_at IS NOT NULL AND v_showtime.sales_close_at <= v_now) THEN
    RAISE EXCEPTION 'SHOWTIME_SALES_CLOSED' USING HINT = 'Suất chiếu không trong thời gian mở bán vé.', ERRCODE = '22000';
  END IF;

  v_room_id := v_showtime.room_id;

  -- 5. Khóa bi quan có thứ tự (Pessimistic Locking với ORDER BY để chống Deadlock)
  SELECT array_agg(ss.seat_id)
  INTO v_conflict_seats
  FROM (
    SELECT ss.seat_id, ss.state, ss.hold_expires_at
    FROM public.showtime_seats AS ss
    WHERE ss.showtime_id = p_showtime_id
      AND ss.seat_id = ANY(p_seat_ids)
    ORDER BY ss.seat_id
    FOR UPDATE
  ) AS ss
  WHERE NOT (
    ss.state = 'AVAILABLE' 
    OR (ss.state = 'HELD' AND ss.hold_expires_at <= v_now)
  );

  -- Nếu có ghế đang bị giữ hoặc đã bán -> Báo lỗi Conflict
  IF v_conflict_seats IS NOT NULL AND array_length(v_conflict_seats, 1) > 0 THEN
    RETURN jsonb_build_object(
      'code', 'SEATS_UNAVAILABLE',
      'message', 'Một hoặc nhiều ghế vừa được người khác giữ hoặc đã bán.',
      'conflict_seat_ids', to_jsonb(v_conflict_seats)
    );
  END IF;

  -- 6. Tính toán giá tiền từ bảng chuẩn showtime_prices & Xác thực ghế vật lý
  FOR v_seat IN
    SELECT rs.id AS seat_id, rs.seat_code, rs.seat_category, sp.unit_price_vnd
    FROM public.room_seats AS rs
    JOIN public.showtime_prices AS sp 
      ON sp.showtime_id = p_showtime_id AND sp.seat_category = rs.seat_category
    WHERE rs.room_id = v_room_id
      AND rs.id = ANY(p_seat_ids)
      AND rs.is_active = true
    ORDER BY rs.seat_code
  LOOP
    v_total_vnd := v_total_vnd + v_seat.unit_price_vnd;
    v_seat_array := v_seat_array || jsonb_build_object(
      'seat_id', v_seat.seat_id,
      'seat_code', v_seat.seat_code,
      'seat_category', v_seat.seat_category,
      'unit_price_vnd', v_seat.unit_price_vnd
    );
  END LOOP;

  -- Kiểm tra đảm bảo tìm đủ toàn bộ ghế gửi lên
  IF jsonb_array_length(v_seat_array) <> v_seat_count THEN
    RAISE EXCEPTION 'INVALID_SEATS' USING HINT = 'Một số ghế không hợp lệ trong phòng chiếu này.', ERRCODE = '22023';
  END IF;

  -- 7. Thiết lập thời hạn giữ ghế: 10 phút
  v_expires_at := v_now + interval '10 minutes';
  v_new_booking_id := gen_random_uuid();
  v_booking_code := 'CIN-' || upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 16));

  -- 8. Tạo đơn đặt vé PENDING_PAYMENT
  INSERT INTO public.bookings (
    id, booking_code, user_id, showtime_id, status, currency,
    subtotal_vnd, discount_vnd, total_vnd, client_request_id,
    expires_at, created_at, updated_at
  ) VALUES (
    v_new_booking_id, v_booking_code, v_user_id, p_showtime_id, 'PENDING_PAYMENT', 'VND',
    v_total_vnd, 0, v_total_vnd, p_client_request_id,
    v_expires_at, v_now, v_now
  );

  -- 9. Tạo chi tiết đơn đặt vé booking_items
  INSERT INTO public.booking_items (
    id, booking_id, showtime_id, seat_id, seat_code_snapshot,
    seat_category_snapshot, unit_price_vnd, created_at
  )
  SELECT 
    gen_random_uuid(),
    v_new_booking_id,
    p_showtime_id,
    (s->>'seat_id')::UUID,
    s->>'seat_code',
    s->>'seat_category',
    (s->>'unit_price_vnd')::BIGINT,
    v_now
  FROM jsonb_array_elements(v_seat_array) AS s;

  -- 10. Chuyển đổi trạng thái kho ghế sang HELD
  UPDATE public.showtime_seats
  SET state = 'HELD',
      allocation_booking_id = v_new_booking_id,
      hold_expires_at = v_expires_at,
      updated_at = v_now
  WHERE showtime_id = p_showtime_id
    AND seat_id = ANY(p_seat_ids);

  -- 11. Trả về kết quả
  RETURN jsonb_build_object(
    'booking_id', v_new_booking_id,
    'booking_code', v_booking_code,
    'showtime_id', p_showtime_id,
    'status', 'PENDING_PAYMENT',
    'currency', 'VND',
    'subtotal_vnd', v_total_vnd,
    'discount_vnd', 0,
    'total_vnd', v_total_vnd,
    'expires_at', v_expires_at,
    'server_time', v_now,
    'hold_duration_seconds', 600,
    'seats', v_seat_array,
    'idempotent_replayed', false
  );
END;
$$;

-- Cấp quyền thực thi an toàn cho người dùng authenticated
GRANT EXECUTE ON FUNCTION public.hold_seats_and_create_booking(UUID, UUID[], UUID) TO authenticated;
```

---

## 9. Phân định Phần Khả dụng và Phần Cần Phê duyệt

| Thành phần | Trạng thái hiện tại | Hướng xử lý đề xuất |
| :--- | :--- | :--- |
| **Bảng dữ liệu & Ràng buộc (`showtime_seats`, `bookings`, `room_seats`...)** | **Có sẵn 100% trong schema** | Tái sử dụng nguyên vẹn. Không cần ALTER TABLE hay đổi schema. |
| **Đọc sơ đồ ghế (`seat_availability`)** | **Có sẵn và đã cấp quyền SELECT** | Android gọi trực tiếp qua PostgREST `GET /rest/v1/seat_availability`. |
| **RPC `hold_seats_and_create_booking`** | **Chưa có trong DDL** | **Cần phê duyệt & triển khai tại T06B:** Đưa vào file migration Backend để tạo function PostgreSQL. |
| **RPC `release_seat_hold`** | **Chưa có trong DDL** | **Cần phê duyệt & triển khai tại T06B:** Tạo function hủy giữ ghế theo yêu cầu user. |
| **RPC `get_booking_hold_status`** | **Chưa có trong DDL** | **Cần phê duyệt & triển khai tại T06B:** Tạo function kiểm tra đếm ngược đồng bộ server. |
| **Dọn dẹp ghế quá hạn (`expire_pending_bookings`)** | **Chưa có trong DDL** | **Cần phê duyệt tại T06B:** Cài đặt function giải phóng ghế giữ hết hạn. |

---

## 10. Các Vấn đề Cần Quyết định (Open Questions & Decisions)

1. **Thời lượng giữ ghế mặc định:**
   - Đề xuất: **10 phút** (600 giây). Mốc này khớp với ràng buộc mặc định trong schema `expires_at TIMESTAMPTZ DEFAULT (now() + interval '10 minutes')`. Cần thống nhất với Product Owner xem có muốn rút ngắn xuống 5 hoặc 7 phút để quay vòng ghế nhanh hơn không.
2. **Số lượng ghế giữ tối đa trong một đơn:**
   - Đề xuất: **Tối đa 8 ghế/đơn**. Quy tắc chuẩn ngành rạp chiếu để hạn chế hiện tượng đầu cơ/giữ chỗ ảo số lượng lớn.
3. **Cơ chế kích hoạt Cron giải phóng ghế:**
   - Trong môi trường Supabase miễn phí (Free tier), tiện ích `pg_cron` có thể cần được kích hoạt thủ công trong Extensions. Nếu không có cron, hệ thống sẽ hoàn toàn dựa vào **Lazy Evaluation** (tự động đè ghế khi có yêu cầu mới) và client polling.
4. **Xử lý tài khoản có nhiều đơn giữ ghế dở dang:**
   - Đề xuất: Mỗi tài khoản tại một thời điểm chỉ được phép có **tối đa 01 đơn `PENDING_PAYMENT` còn hiệu lực**. Nếu cố tình giữ thêm ở suất chiếu khác khi đơn cũ chưa hết hạn hoặc chưa hủy, server sẽ yêu cầu hủy đơn cũ hoặc thanh toán tiếp.

---

**KẾT LUẬN:** Bản đặc tả Task T06 đã giải quyết toàn diện bài toán giữ ghế tạm thời, ngăn chặn xung đột đồng thời bằng khóa bi quan `FOR UPDATE` có thứ tự, xác thực giá và người dùng nghiêm ngặt tại server, và duy trì tính nguyên tử toàn vẹn theo schema Supabase hiện có. Tài liệu này sẵn sàng để Backend Agent triển khai mã nguồn tại Task T06B và Android Agent đối chiếu tích hợp tại Task T07.
