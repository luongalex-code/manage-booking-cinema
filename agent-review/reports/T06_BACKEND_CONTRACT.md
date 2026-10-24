# T06 — Seat Hold & Booking API Contract Specification (Backend Contract v1.0.0 Revision 4)

**Dự án:** CineApp  
**Mô-đun:** Task T06 — API Contract cho Giữ ghế tạm thời & Đặt vé (Seat Hold & Booking API Contract)  
**Phiên bản Contract:** **v1.0.0 (Revision 4 — RC03 Closure & Batch Locking)**  
**Phụ trách:** Backend & Data Architecture  
**Ngày cập nhật:** 23/10/2026 (Asia/Bangkok)  
**Tài liệu liên quan đối chiếu:**
- `agent-review/PLAN.md`
- `agent-review/reports/T06_REVIEW.md` (Review kết quả T06 mới nhất ngày 23/10/2026)
- `agent-review/reports/T06_ANDROID_INTEGRATION.md`
- `agent-review/tasks/T06A-API-CONTRACT.md` & `T06B-BACKEND-IMPLEMENTATION.md`
- Schema cơ sở dữ liệu tham chiếu: `C:\Class\App Mobile\cineapp_supabase_schema.sql`
- Các module đã triển khai: T03 (`Showtime`, `ShowtimePrice`) và T05 (`Ticket`, `BookingItem`, `Booking`)

> [!IMPORTANT]
> **Tuyên bố Phạm vi và Giới hạn Kiểm chứng (Scope & Verification Guardrails):**
> - Tài liệu này là **Đặc tả Hợp đồng Kỹ thuật Backend Contract v1.0.0 Revision 4**, sửa RC03 theo R3-03, giữ các mục đã đóng:
>   - **R2-03 / RC03 (Locking Protocol & Resource Set Expansion):** Thiết lập thứ tự khóa toàn cục thống nhất không chu trình khóa giữa `hold`, `reclaim`, `release` và `cleanup`. Loại bỏ `FOR UPDATE` trong bước discovery của cron. Recheck closure trước Tier 2, rollback/restart `55P03` khi tập thay đổi; cleanup khóa toàn batch theo `(showtime_id, seat_id)` rồi bookings UUID.
>   - **R2-05 / RC05 (Error Transport & Retry Contract):** Phân định rành mạch giữa lỗi domain `PTxyz` và raw database exception `40P01` / `55P03` (PostgREST HTTP 500). Quy định chính xác điều kiện nhận diện `isRetryable` trên Android Repository và nguyên tắc bảo tồn `client_request_id` khi retry.
> - **Các mục đã CLOSED ở mức thiết kế:** **RC01 (Endpoint Baseline)**, **RC02 (Idempotency Null-Safety)**, **RC04 (Inventory Counts & Pricing)**, **RC07 (Payment Boundary & T05/T08 Scope)** và **C06 (Permission & Security Matrix)** được bảo toàn nguyên vẹn 100%.
> - **Chưa thực hiện triển khai production hoặc migration live:** Không chỉnh sửa schema database, không deploy function lên cloud Supabase, không cấp quyền hay tạo dữ liệu giả.
> - **RUNTIME_NOT_TESTED:** Thiết kế chưa được kiểm chứng runtime trên môi trường live.
> - **Ranh giới công việc:** Không triển khai code Java cho Android (T07), không sửa đổi model của T05, không triển khai task thanh toán/phát hành vé thật.

---

## 1. Phân tích Hiện trạng Schema Tham chiếu & Căn cứ Kiến trúc

Đối chiếu trực tiếp với schema tham chiếu `C:\Class\App Mobile\cineapp_supabase_schema.sql`:

```
┌─────────────────┐       ┌──────────────────────┐       ┌─────────────────┐
│     cinemas     │◄──────│   screening_rooms    │◄──────│   room_seats    │
│  (is_active)    │       │(screen_type,is_act.) │       │(seat_code, cat) │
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
- `screening_rooms`: Quản lý phòng chiếu thuộc rạp (`cinema_id`), định dạng màn hình `screen_type` (`STANDARD`, `IMAX`, `THREE_D`, `VIP`), trạng thái hoạt động `is_active`.
- `room_seats`: Danh sách ghế vật lý cố định:
  - `seat_code` (VARCHAR(12), ví dụ: "A1", "F12"): Nhãn hiển thị của ghế.
  - `row_label` (VARCHAR(6)), `seat_number` (INTEGER).
  - `seat_category` (`STANDARD`, `VIP`): Hạng ghế vật lý.
  - `is_active` (BOOLEAN): Trạng thái khả dụng vật lý.

### 1.2. Bảng suất chiếu và giá vé (`showtimes`, `showtime_prices`)
- `showtimes`: Suất chiếu gắn với phòng và phim:
  - `starts_at`, `ends_at` (TIMESTAMPTZ): Khung giờ bắt đầu và kết thúc.
  - `status` (`SCHEDULED`, `COMPLETED`, `CANCELLED`).
  - `sales_open_at`, `sales_close_at` (TIMESTAMPTZ, nullable): Cửa sổ thời gian mở/đóng bán vé.
  - Ràng buộc loại trừ: `showtimes_room_time_no_overlap` ngăn 2 suất chiếu trùng phòng cùng thời điểm.
- `showtime_prices`: Bảng giá vé chuẩn hóa do server quản lý:
  - Khóa chính: `(showtime_id, seat_category)`.
  - `unit_price_vnd` (BIGINT > 0): Đơn giá vé cho từng hạng ghế trong suất chiếu.

### 1.3. Bảng kho ghế suất chiếu (`showtime_seats`) & Ràng buộc Bắt buộc
- Bảng kiểm soát trạng thái giữ/bán ghế theo suất chiếu (`showtime_id`, `seat_id`):
  - `state` (`AVAILABLE`, `HELD`, `BOOKED`, `BLOCKED`).
  - `allocation_booking_id` (UUID, nullable): Khóa ngoại tham chiếu `bookings(id, showtime_id)`.
  - `hold_expires_at` (TIMESTAMPTZ, nullable): Thời điểm hết hạn giữ ghế.
  - **Ràng buộc toàn vẹn trạng thái (`showtime_seats_valid_state` dòng 177–181 trong SQL schema):**
    ```sql
    CONSTRAINT showtime_seats_valid_state CHECK (
      (state IN ('AVAILABLE','BLOCKED') AND allocation_booking_id IS NULL AND hold_expires_at IS NULL)
      OR (state = 'HELD' AND allocation_booking_id IS NOT NULL AND hold_expires_at IS NOT NULL)
      OR (state = 'BOOKED' AND allocation_booking_id IS NOT NULL AND hold_expires_at IS NULL)
    )
    ```
  - **Ý nghĩa sống còn:** Một ghế **không thể** chuyển sang trạng thái `HELD` nếu không có `allocation_booking_id` và `hold_expires_at`. Do đó, thao tác giữ ghế **bắt buộc phải gắn liền với việc tạo một bản ghi `bookings`** trong cùng một transaction.

### 1.4. Bảng đơn đặt vé và chi tiết (`bookings`, `booking_items`)
- `bookings`:
  - `id`: UUID khóa chính.
  - `booking_code`: Mã đơn công khai duy nhất `CIN-...`.
  - `user_id`: UUID khách hàng (`auth.users(id)`).
  - `status` (`PENDING_PAYMENT`, `CONFIRMED`, `EXPIRED`, `CANCELLED`, `REFUND_PENDING`, `PARTIALLY_REFUNDED`, `REFUNDED`, `PAYMENT_REVIEW`).
  - `subtotal_vnd`, `discount_vnd`, `total_vnd`: Giá trị tài chính do server tính toán.
  - `client_request_id` (UUID): Khóa Idempotency từ client. Ràng buộc: `UNIQUE (user_id, client_request_id)`.
  - `expires_at` (TIMESTAMPTZ): Thời hạn hoàn tất đơn.
- `booking_items`:
  - Snapshot dữ liệu tại thời điểm đặt: `seat_code_snapshot`, `seat_category_snapshot`, `unit_price_vnd`.
  - Ràng buộc: `UNIQUE (booking_id, seat_id)`.

### 1.5. View đọc công khai `seat_availability`
- View có sẵn trong schema:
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
- **Nguyên tắc bảo mật:** View hoàn toàn không để lộ `allocation_booking_id` hay `user_id` của người khác.

---

## 2. Thiết kế Chuẩn hóa C01 / RC01 — Unified API Contract Baseline (CLOSED)

### 2.1. Quyết định Kiến trúc: Atomic Hold & Booking (Không tạo đơn hai lần)
1. **Một Thao tác Nguyên tử Duy nhất (`hold_seats_and_create_booking`):**
   - Thay vì tách `hold_seats` rồi sau đó gọi `create_booking`, RPC `hold_seats_and_create_booking` thực hiện:
     - Khóa ghế bằng khóa bi quan `FOR UPDATE` có thứ tự tăng dần.
     - Tạo bản ghi `bookings` với trạng thái `PENDING_PAYMENT`.
     - Tạo danh sách `booking_items` snapshot giá và ghế.
     - Cập nhật `showtime_seats` sang `state = 'HELD'`, gán `allocation_booking_id = booking.id` và `hold_expires_at = booking.expires_at`.
   - Toàn bộ diễn ra trong một giao dịch cơ sở dữ liệu duy nhất (`ACID`). Nếu bất kỳ ghế nào không khả dụng, giao dịch rollback 100%.
2. **Luồng UI Android sau khi Hold Thành công:**
   - Khi nhận kết quả thành công (`status = 'PENDING_PAYMENT'`, `booking_id = ...`), Android chuyển ngay từ `SeatSelectionActivity` sang `BookingConfirmationActivity` bằng Intent extras: `EXTRA_BOOKING_ID` và `EXTRA_SHOWTIME_ID`.
   - Tại màn hình Xác nhận, Android chỉ hiển thị thông tin đơn, chạy bộ đếm ngược thời gian và chuẩn bị cho bước thanh toán (tương lai). **Client tuyệt đối không gọi endpoint `create_booking` lần thứ hai.**

### 2.2. Danh mục Endpoints & Baseline Chuẩn hóa

| Chức năng | Endpoint PostgREST Chuẩn | HTTP Method Chuẩn (Baseline) | Quyền thực thi | Request Params / Payload | Response Object |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **1. Đọc sơ đồ ma trận ghế** | `/rest/v1/seat_availability` | **`GET`** | `anon`, `authenticated` | `showtime_id=eq.<UUID>&order=row_label.asc,seat_number.asc` | `List<SeatAvailabilityDTO>` |
| **2. Lấy danh sách ghế mình đang giữ** | `/rest/v1/rpc/get_my_active_hold_seats` | **`POST`** | `authenticated` (Owner) | Body: `{"p_showtime_id": "<UUID>"}` | `List<String>` (Mảng UUID ghế) |
| **3. Giữ ghế & Tạo đơn PENDING** | `/rest/v1/rpc/hold_seats_and_create_booking` | **`POST`** | `authenticated` | Body: `{"p_showtime_id": UUID, "p_seat_ids": UUID[], "p_client_request_id": UUID}` | `HoldBookingResponseDTO` |
| **4. Kiểm tra trạng thái đơn giữ** | `/rest/v1/rpc/get_booking_hold_status` | **`GET`** | `authenticated` (Owner) | Query: `p_booking_id=<UUID>` | `BookingHoldStatusDTO` |
| **5. Chủ động giải phóng ghế** | `/rest/v1/rpc/release_seat_hold` | **`POST`** | `authenticated` (Owner) | Body: `{"p_booking_id": UUID}` | `ReleaseHoldResponseDTO` |
| **6. Dọn dẹp đơn/ghế quá hạn** | `/rest/v1/rpc/expire_pending_bookings` | **`POST`** | `service_role` (Scheduler) | *Không tham số* | `ExpireResultDTO` |

---

### 2.3. Chi tiết Từng Endpoint Contract

#### Endpoint 1: Đọc sơ đồ ghế công khai (`seat_availability`)
- **Method / Path:** `GET /rest/v1/seat_availability?showtime_id=eq.<UUID>&order=row_label.asc,seat_number.asc`
- **Headers:** `apikey: <ANON_KEY>`, `Authorization: Bearer <TOKEN>` (tùy chọn).
- **Response `200 OK`:** Danh sách `SeatAvailabilityDTO`
- **Enum chuẩn hóa:**
  - `seat_category`: `STANDARD`, `VIP` (Schema tham chiếu không có `SWEETBOX`, cấm sử dụng enum ngoài schema).
  - `display_state`: `AVAILABLE`, `HELD`, `BOOKED`, `BLOCKED`.

#### Endpoint 2: Lấy danh sách ghế đang giữ của tài khoản hiện tại (`get_my_active_hold_seats`)
- **Method / Path Chuẩn:** **`POST /rest/v1/rpc/get_my_active_hold_seats`**
- **Headers:** `apikey: <ANON_KEY>`, `Authorization: Bearer <USER_JWT>` (Bắt buộc)
- **Request Body:**
  ```json
  {
    "p_showtime_id": "8f3b2a11-1234-4567-89ab-cdef01234567"
  }
  ```
- **Response `200 OK`:** Mảng các UUID ghế đang thuộc về đơn `PENDING_PAYMENT` còn hiệu lực của `auth.uid()`:
  ```json
  [
    "12a3b4c5-67d8-90ef-ab12-34cd56ef7891"
  ]
  ```
- **Quy tắc render phía Android:**
  - Khi nhận danh sách này từ API, Android so khớp: Nếu ô ghế có `display_state == "HELD"` và `seat_id` nằm trong mảng trả về thì render trạng thái UI là **`HELD_BY_ME`** (màu xanh lá/có thể tiếp tục thanh toán).
  - Nếu `display_state == "HELD"` nhưng `seat_id` không nằm trong mảng thì render là **`HELD_BY_OTHER`** (màu xám khóa/không cho chọn).

#### Endpoint 3: Giữ ghế tạm thời & Khởi tạo đơn hàng (`hold_seats_and_create_booking`)
- **Method / Path Chuẩn:** **`POST /rest/v1/rpc/hold_seats_and_create_booking`**
- **Headers:** `apikey: <ANON_KEY>`, `Authorization: Bearer <USER_JWT>` (Bắt buộc)
- **Request Body:**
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
- **Response Thành công (`200 OK` / `201 Created`):**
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
    "expires_at": "2026-10-23T10:10:00Z",
    "server_time": "2026-10-23T10:00:00Z",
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

#### Endpoint 4: Kiểm tra trạng thái đơn giữ ghế (`get_booking_hold_status`)
- **Method / Path Chuẩn:** **`GET /rest/v1/rpc/get_booking_hold_status?p_booking_id=<BOOKING_UUID>`**
- **Đặc tính:** **Read-only Projection (`STABLE`)**, không gây ra mutation database trong quá trình polling.
- **Headers:** `apikey: <ANON_KEY>`, `Authorization: Bearer <USER_JWT>` (Bắt buộc)
- **Response `200 OK`:** Đầy đủ thông tin `booking_id`, `status`, `is_expired`, `remaining_seconds`, `server_time`, `expires_at`, `total_vnd` và mảng chi tiết `seats`.

#### Endpoint 5: Chủ động giải phóng ghế đã giữ (`release_seat_hold`)
- **Method / Path Chuẩn:** **`POST /rest/v1/rpc/release_seat_hold`**
- **Headers:** `apikey: <ANON_KEY>`, `Authorization: Bearer <USER_JWT>` (Bắt buộc)
- **Request Body:**
  ```json
  {
    "p_booking_id": "e4f5a6b7-c8d9-0123-4567-89abcdef0123"
  }
  ```
- **Response `200 OK`:** `{"success": true, "booking_id": "...", "released_seat_count": 2, "message": "Đã giải phóng ghế giữ thành công."}`

#### Endpoint 6: Dọn dẹp đơn/ghế quá hạn (`expire_pending_bookings`)
- **Method / Path Chuẩn:** **`POST /rest/v1/rpc/expire_pending_bookings`**
- **Headers:** `apikey: <SERVICE_ROLE_KEY>`, `Authorization: Bearer <SERVICE_ROLE_JWT>` (Chỉ cấp quyền cho scheduler/cron nội bộ)

---

### 2.4. Bảng Ánh xạ DTO (DTO Mapping) & Bảo toàn Model T05

> [!WARNING]
> **Quy tắc bảo toàn Model hiện có (T03 & T05):**
> Không sửa đổi thuộc tính hoặc annotations của các lớp Model hiện tại như `Booking.java` (`@SerializedName("id")`) và `Seat.java` (`seat_type`).  
> Android Studio Agent **bắt buộc tạo các DTO riêng biệt** dưới package `com.example.project_final_cinema.data.dto` (hoặc `model.dto`) để phục vụ các RPC của T06/T07.

| Database Field (Schema) | RPC Response Key | Java DTO Field (T06/T07 DTO Mới) | Kiểu dữ liệu | Model T05 Hiện tại (Giữ nguyên) |
| :--- | :--- | :--- | :--- | :--- |
| `bookings.id` | `booking_id` | `bookingId` (`@SerializedName("booking_id")`) | `String` (UUID) | `Booking.java`: `@SerializedName("id") private String id;` |
| `bookings.booking_code` | `booking_code` | `bookingCode` | `String` | `Booking.java`: `bookingCode` |
| `bookings.showtime_id` | `showtime_id` | `showtimeId` | `String` (UUID) | `Booking.java`: `showtimeId` |
| `bookings.status` | `status` | `status` | `String` | `Booking.java`: `status` |
| `bookings.expires_at` | `expires_at` | `expiresAt` | `String` (ISO-8601) | *Chưa có trong `Booking.java`* |
| `clock_timestamp()` | `server_time` | `serverTime` | `String` (ISO-8601) | *Chưa có trong `Booking.java`* |
| `room_seats.id` | `seat_id` | `seatId` (`@SerializedName("seat_id")`) | `String` (UUID) | `Seat.java`: `@SerializedName("id") private String id;` |
| `room_seats.seat_code` | `seat_code` | `seatCode` | `String` | `Seat.java`: *tính toán từ row+number* |
| `room_seats.seat_category`| `seat_category`| `seatCategory` | `String` | `Seat.java`: `@SerializedName("seat_type")` |
| `booking_items.unit_price_vnd`| `unit_price_vnd` | `unitPriceVnd` | `Long` | *N/A* |

---

## 3. Thiết kế Idempotency C02 / RC02 — Chống Lặp Yêu Cầu & Null-Safety Guard (CLOSED)

### 3.1. Null-Safety Guards Trước Khi Lookup / Replay
1. **Kiểm tra đầu vào nghiêm ngặt ngay tại đầu hàm:**
   - `p_showtime_id IS NULL` $\rightarrow$ Ném `PT400` (`INVALID_SHOWTIME`).
   - `p_client_request_id IS NULL` $\rightarrow$ Ném `PT400` (`INVALID_IDEMPOTENCY_KEY`).
2. **Khóa Transaction Advisory Lock bảo vệ:**
   `PERFORM pg_advisory_xact_lock(hashtext(v_user_id::text || ':' || p_client_request_id::text));`
   Serialize hoàn toàn các request đồng thời từ cùng user + cùng key mà không cần bảng phụ.

### 3.2. So Sánh Payload An Toàn (Null-Safe Comparison) & Phát Hiện Mismatch
- Sử dụng toán tử chuẩn **`IS DISTINCT FROM`** cho cả `showtime_id` và mảng ghế đã sắp xếp:
  - `IF (v_existing_booking.showtime_id IS DISTINCT FROM p_showtime_id)`
  - `IF (v_existing_seats IS DISTINCT FROM v_sorted_seat_ids)`
- Nếu khác biệt: Ném lỗi `PT409` (`IDEMPOTENCY_PAYLOAD_MISMATCH`) kèm metadata `{"existing_booking_id": "..."}`.
- Replay dựng từ DB thật (`bookings`, `booking_items`), cùng cấu trúc response, gắn `idempotent_replayed = true`, không gia hạn `expires_at`.
- Replay đơn đã kết thúc: `CONFIRMED` $\rightarrow$ `PT409 BOOKING_ALREADY_CONFIRMED`; `CANCELLED/EXPIRED` $\rightarrow$ `PT410 REQUEST_EXPIRED`.

---

## 4. Giao thức Khóa Thống nhất, Xử lý Deadlock & Dọn Dẹp Ghế C03 / R2-03

### 4.1. Invariant và transaction (RC03 / R3-03)

Mỗi RPC mutation chạy trong **một transaction riêng, READ COMMITTED**. Thứ tự
cho toàn transaction: advisory user/key (nếu có) → **toàn bộ inventory theo
(showtime_id ASC, seat_id ASC)** → **toàn bộ booking theo id ASC** → mutation.
Với một showtime, thứ tự inventory tương đương seat_id ASC.

- Discovery chỉ đọc, không FOR UPDATE booking. Tập ghế khóa phải chứa mọi row
  có thể UPDATE, kể cả ghế còn lại của booking bị reclaim.
- Sau chờ seat locks, recheck candidate allocation và closure resource set
  **trước Tier 2**. Nếu tập thay đổi, raise raw `55P03`, message
  `RESOURCE_SET_CHANGED`. Exception thoát RPC để rollback toàn transaction và
  giải phóng mọi khóa; retry bằng **transaction mới**, discovery lại từ đầu.
  Không vòng lặp retry giữ khóa cũ; không lấy thêm seat lock sau booking lock.
- Transport giữ baseline RC05: HTTP 500/code 55P03, retryable theo code, không
  thêm domain code hay callback. Hold giữ cùng key/showtime/seat_ids, tối đa ba
  retry sau 50/150/300ms. Scheduler retry toàn invocation tối đa ba lần rồi hoãn
  tick sau; release giữ cùng booking_id và revalidate khi retry.
- Membership booking_items, booking.showtime_id và tập allocation của booking
  cố định sau atomic creation: không thêm ghế, đổi showtime hoặc gia hạn booking
  cũ. Các mutation sau chỉ giảm allocation hoặc đổi trạng thái. Mọi writer và
  finalizer tương lai phải tuân thủ protocol này; thay membership cần thiết kế
  serialize/closure mới trước triển khai. Client không có direct table write.
- Sau Tier 2 lấy decision time mới rồi recheck status/expiry/owner. Mọi UPDATE
  inventory giới hạn bởi **tập đã khóa** và đúng showtime; release/reclaim/cleanup
  còn kiểm allocation ID và HELD;
  không reset allocation mới của B, không release BOOKED.
- Không ghép nhiều RPC mutation vào cùng outer transaction. Cleanup dùng một
  batch khóa toàn bộ seats rồi toàn bộ bookings, giữ khóa đến commit/rollback;
  không loop lấy seats → booking cho từng đơn.

### 4.2. Thuật toán thống nhất

#### A. Hold và reclaim

1. Sau validation/advisory idempotency lock và replay, discovery mọi allocation
   HELD trên S_req, **không lọc TTL**, kể cả chưa hết hạn. Nhờ đó booking A vừa
   hết hạn trong lúc chờ đã có trong candidate set.
2. Discovery S_all = S_req ∪ mọi inventory HELD của candidate bookings, sort UUID.
   Khóa toàn S_all, kiểm count inventory yêu cầu như RC04.
3. Trước Tier 2, đọc lại candidate IDs trên S_req và tính lại S_all từ allocation
   hiện tại. So sánh null-safe cả hai tập với discovery; khác thì `55P03`
   rollback/restart, không lấy thêm seat lock. Membership bất biến và seat locks
   giữ closure ổn định trong lúc chờ Tier 2.
4. Khóa **tất cả candidate bookings** theo UUID, kể cả chưa hết hạn.
5. Lấy v_decision_time sau đủ khóa. Recheck conflict: chỉ AVAILABLE hoặc HELD có
   cả inventory expiry và booking expiry đã qua, booking PENDING_PAYMENT/EXPIRED,
   mới được reclaim. Trạng thái khác trả SEATS_UNAVAILABLE theo matrix hiện hữu.
   Recheck catalog/sales/pricing; replay không gia hạn expiry.
6. Terminalize đúng booking đủ điều kiện; release ghế còn lại với predicate
   allocation + HELD + showtime + membership trong S_all đã khóa. Tạo booking/
   items mới và update S_req nguyên tử.

#### B. Release

1. Discovery showtime và mọi inventory HELD thuộc booking, không khóa booking.
2. Khóa seats theo UUID; recheck tập allocation hiện tại bằng discovery trước
   Tier 2. Khác thì rollback/restart `55P03`, không khóa bổ sung.
3. Khóa booking, kiểm owner/status như baseline, lấy thời gian mới sau chờ khóa.
4. Chỉ UPDATE seats đã khóa còn thuộc booking và HELD, đổi booking CANCELLED.
   Release lặp/terminal giữ matrix hiện hữu; không reset allocation mới của B.

#### C. Cleanup batch expire_pending_bookings()

1. Discovery cố định candidate UUIDs: PENDING_PAYMENT hết hạn tại mốc scan hoặc
   EXPIRED còn HELD, không khóa booking. Candidate mới hết hạn ngoài batch để
   invocation sau; không thêm candidate vào batch sau khi bắt đầu khóa.
2. Discovery mọi inventory HELD của toàn batch, kể cả nhiều showtime; khóa một
   lần theo (showtime_id, seat_id) tăng dần.
3. Trước Tier 2 recheck toàn bộ cặp inventory hiện thuộc batch bằng tập discovery.
   Khác thì `55P03`, rollback toàn batch và retry transaction mới.
4. Khóa tất cả candidate bookings theo id ASC một lần. Sau đủ khóa lấy decision
   time; mới duyệt các booking đã khóa để recheck status/expiry.
5. Release chỉ seats trong tập đã khóa, đúng allocation và HELD; chuyển pending
   quá hạn sang EXPIRED, cleanup cả EXPIRED còn HELD, bỏ qua terminal khác.
   Loop mutation không lấy thêm seat/booking locks. Commit ở cuối invocation,
   không có COMMIT giả bên trong PostgreSQL function.

---

### 4.3. Xử Lý Deadlock Thực Tế & Cơ Chế Phục Hồi Idempotent Retry
- **Tuyên bố Thực tế về Concurrency:** Thứ tự khóa thống nhất loại bỏ chu trình khóa ở cấp độ ứng dụng. Tuy nhiên, trong PostgreSQL, các chỉ mục (indexes) và foreign key triggers vẫn có thể gây ra deadlock ở mức hệ thống cơ sở dữ liệu (`SQLSTATE 40P01`). Hợp đồng **không cam kết loại bỏ 100% deadlock**, mà cung cấp cơ chế xử lý lỗi và retry tự động an toàn.
- **Quy tắc Rollback & Retry:**
  - Khi gặp mã lỗi `40P01` (`deadlock_detected`) hoặc `55P03` (`lock_not_available`), PostgreSQL tự động rollback transaction.
  - Android Repository tự động retry với **chính xác `client_request_id` cũ và cùng payload** sau 50ms, 150ms, 300ms (xem chi tiết tại Mục 6).

---

## 5. Xác minh Inventory Count & Tách Biệt Lỗi Giá C04 / RC04 (CLOSED)

- **Kiểm Tra Inventory Rows Khóa Được:** So khớp `v_locked_inventory_count <> v_seat_count`. Nếu thiếu dòng inventory trong `showtime_seats`, ném `PT422 INVALID_SEATS`.
- **Tách Biệt Lỗi Hạng Ghế vs Lỗi Giá Vé:**
  - Kiểm tra ghế vật lý trong phòng và active: nếu thiếu ném `PT422 INVALID_SEATS`.
  - Kiểm tra đơn giá từ `showtime_prices`: nếu thiếu đơn giá ném riêng **`PT422 PRICING_NOT_CONFIGURED`** (`DETAIL = {"seat_category": "..."}`).
- **Kiểm Tra Affected-Rows Count Sau UPDATE:**
  Sử dụng `GET DIAGNOSTICS v_updated_count = ROW_COUNT;`. Nếu `v_updated_count <> v_seat_count`, ném lỗi `PT500 INVENTORY_UPDATE_MISMATCH`.

---

## 6. Ma Trận Lỗi Chuẩn Hóa C05 / R2-05 & Error Transport Cho Android

### 6.1. Phân Định Giữa Lỗi Domain (`PTxyz`) và Lỗi Database Exception (`Raw SQLSTATE`)

| Loại Lỗi | Mã Lỗi (Code) | HTTP Status | Cấu trúc Body / Message | Cờ `isRetryable` | Hành vi Xử lý Trên Client |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Domain Error** | `PT400`..`PT422` | `400`, `401`, `403`, `404`, `409`, `410`, `422` | `code: "PTxyz"`, `message: "<DOMAIN_CODE>"`, `hint: "<Tiếng Việt>"`, `details: "<JSON>"` | **`false`** | Parse lỗi domain, hiển thị Toast/Dialog, reload ma trận hoặc điều hướng đăng nhập. |
| **Deadlock Database** | `40P01` | **`500`** | `code: "40P01"`, `message: "deadlock detected"` (PostgREST default mapping) | **`true`** | **Tự động Retry** (tối đa 3 lần với cùng `client_request_id` và cùng payload). |
| **Lock Timeout** | `55P03` | **`500`** | `code: "55P03"`, `message: "canceling statement due to lock timeout"` hoặc `"RESOURCE_SET_CHANGED"` | **`true`** | **Tự động Retry** (tối đa 3 lần với cùng `client_request_id` và cùng payload). |
| **Network Timeout** | N/A | `408` / `504` / Exception | `SocketTimeoutException` / `TimeoutException` | **`true`** | **Tự động Retry** (tối đa 3 lần với cùng `client_request_id` và cùng payload). |
| **System Error Khác** | `PT500` / `XX000` | `500` | `INVENTORY_UPDATE_MISMATCH` hoặc lỗi crash SQL khác | **`false`** | Hiển thị thông báo "Máy chủ gặp sự cố", không tự động retry liên tục. |

> [!CAUTION]
> **Quy Tắc Nhận Diện Lỗi Retryable Phía Android (R2-05):**
> 1. PostgREST mặc định ánh xạ các lỗi PostgreSQL nội bộ (như `40P01`, `55P03`) thành **HTTP 500**, không phải HTTP 409.
> 2. Android Repository **tuyệt đối không đánh đồng mọi lỗi HTTP 500 là Deadlock**.
> 3. Repository chỉ đánh dấu `isRetryable = true` khi:
>    - Bắt được ngoại lệ timeout mạng (`SocketTimeoutException`, `TimeoutException`, HTTP 408, HTTP 504), HOẶC
>    - Khi nhận HTTP 500 và parse được trường `code == "40P01"` hoặc `code == "55P03"` trong JSON body.
> 4. Tất cả các mã HTTP 500 khác đều có `isRetryable = false`.

---

### 6.2. Ma Trận Lỗi Đầy Đủ & Đồng Bộ Toàn Diện

| HTTP Status | PostgREST `code` | Domain Code (`message`) | Message Tiếng Việt (`hint`) | Metadata (`details`) | Kịch bản & Nguyên nhân |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `401 Unauthorized` | `PT401` | `AUTH_REQUIRED` | Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại. | `null` | JWT thiếu hoặc hết hạn. |
| `403 Forbidden` | `PT403` | `NOT_BOOKING_OWNER` | Bạn không có quyền truy cập hoặc thao tác trên đơn hàng này. | `{"booking_id":"..."}` | Người dùng B cố ý xem/hủy đơn của người dùng A. |
| `400 Bad Request` | `PT400` | `INVALID_SHOWTIME` | Mã suất chiếu (showtime_id) không được để trống. | `null` | `p_showtime_id` null hoặc sai định dạng UUID. |
| `400 Bad Request` | `PT400` | `INVALID_IDEMPOTENCY_KEY` | Khóa yêu cầu không hợp lệ. | `null` | `p_client_request_id` null hoặc sai định dạng UUID. |
| `400 Bad Request` | `PT400` | `INVALID_SEAT_COUNT` | Số lượng ghế giữ phải từ 1 đến 8 ghế. | `{"provided_count": 0}` | Client gửi mảng ghế rỗng hoặc vượt quá 8 ghế. |
| `400 Bad Request` | `PT400` | `DUPLICATE_SEATS_REQUESTED` | Danh sách ghế yêu cầu chứa ghế trùng lặp. | `null` | Mảng `p_seat_ids` gửi lên chứa các UUID trùng nhau. |
| `404 Not Found` | `PT404` | `SHOWTIME_NOT_FOUND` | Không tìm thấy suất chiếu yêu cầu hoặc đã ngừng chiếu. | `{"showtime_id":"..."}` | Suất chiếu không tồn tại trong hệ thống. |
| `404 Not Found` | `PT404` | `BOOKING_NOT_FOUND` | Không tìm thấy thông tin đơn đặt vé. | `{"booking_id":"..."}` | Đơn đặt vé không tồn tại khi tra cứu hoặc hủy. |
| `409 Conflict` | `PT409` | `SEATS_UNAVAILABLE` | Một hoặc nhiều ghế bạn chọn vừa được người khác giữ hoặc đã bán. | `{"conflict_seat_ids":["..."]}` | Ghế bị tranh chấp. UI highlight ghế trùng và reload ma trận. |
| `409 Conflict` | `PT409` | `IDEMPOTENCY_PAYLOAD_MISMATCH` | Khóa yêu cầu đã được sử dụng cho một suất chiếu hoặc tập ghế khác. | `{"existing_booking_id":"..."}` | Cùng `client_request_id` nhưng đổi showtime hoặc tập ghế. |
| `409 Conflict` | `PT409` | `ACTIVE_BOOKING_EXISTS` | Bạn đang có một đơn giữ chỗ khác chưa hoàn tất. | `{"active_booking_id":"..."}` | Vi phạm chính sách 1 đơn pending (nếu bật). |
| `409 Conflict` | `PT409` | `BOOKING_ALREADY_CONFIRMED` | Đơn đặt vé này đã được thanh toán hoàn tất thành công. | `{"booking_id":"..."}` | Replay đơn hàng đã ở trạng thái `CONFIRMED`. |
| `409 Conflict` | `PT409` | `BOOKING_ALREADY_TERMINAL` | Đơn hàng không ở trạng thái chờ thanh toán, không thể thao tác. | `{"status":"CANCELLED"}` | Cố giải phóng đơn đã hủy hoặc đã thanh toán. |
| `410 Gone` | `PT410` | `REQUEST_EXPIRED` | Yêu cầu giữ chỗ này đã hết hạn hoặc bị hủy. Vui lòng tạo yêu cầu mới. | `{"booking_id":"..."}` | Replay đơn PENDING_PAYMENT đã quá hạn. |
| `422 Unprocessable` | `PT422` | `SHOWTIME_SALES_CLOSED` | Suất chiếu đã đóng bán vé hoặc đã bắt đầu chiếu. | `{"starts_at":"..."}` | Ngoài khung giờ bán vé hoặc quá giờ cutoff 15 phút. |
| `422 Unprocessable` | `PT422` | `INVALID_SEATS` | Một hoặc nhiều ghế không hợp lệ trong phòng chiếu hoặc không hoạt động. | `{"valid_physical_count": 0}` | Ghế sai phòng, ghế hỏng hoặc thiếu inventory. |
| `422 Unprocessable` | `PT422` | `PRICING_NOT_CONFIGURED` | Hệ thống chưa cấu hình giá vé cho hạng ghế này. | `{"seat_category":"..."}` | Thiếu dòng giá trong `showtime_prices`. |
| `500 Server Error` | `PT500` | `INVENTORY_UPDATE_MISMATCH` | Lỗi hệ thống: Số lượng ghế được cập nhật không khớp với yêu cầu. | `{"expected": 2, "actual": 1}` | Affected row count mismatch sau UPDATE. |
| `500 Server Error` | `40P01` | *deadlock detected* | Hệ thống đang bận do tranh chấp tài nguyên. Đang thử lại... | `null` | Raw PostgreSQL deadlock (Transient / Retryable). |

---

### 6.3. Giao Thức Chuyển Tiếp Cho Android ViewModel

```java
package com.example.project_final_cinema.repository;

import com.example.project_final_cinema.data.dto.HoldBookingResponseDTO;
import java.util.List;

public interface HoldBookingCallback {
    void onSuccess(HoldBookingResponseDTO data);
    void onError(HoldBookingError error);
}

public class HoldBookingError {
    private final int httpStatus;
    private final String domainCode;          // Ví dụ: "SEATS_UNAVAILABLE", "40P01", "TIMEOUT"
    private final String userMessage;         // Hiển thị tiếng Việt lấy từ "hint" hoặc fallback
    private final List<String> conflictSeatIds;// Danh sách UUID trích xuất từ "details"
    private final boolean isRetryable;        // true nếu là timeout hoặc 40P01/55P03

    public HoldBookingError(int httpStatus, String domainCode, String userMessage, 
                            List<String> conflictSeatIds, boolean isRetryable) {
        this.httpStatus = httpStatus;
        this.domainCode = domainCode;
        this.userMessage = userMessage;
        this.conflictSeatIds = conflictSeatIds;
        this.isRetryable = isRetryable;
    }

    public int getHttpStatus() { return httpStatus; }
    public String getDomainCode() { return domainCode; }
    public String getUserMessage() { return userMessage; }
    public List<String> getConflictSeatIds() { return conflictSeatIds; }
    public boolean isRetryable() { return isRetryable; }
}
```

#### Quy Trình Retry Trong Android Repository:
1. Khi nhận lỗi từ Retrofit:
   - Nếu `error.isRetryable() == true` và `attempt < 3`:
     - Tạm dừng luồng nền theo bước lùi: `Thread.sleep(attempt == 1 ? 50 : (attempt == 2 ? 150 : 300));`
     - Thực hiện gọi lại API với **chính xác `client_request_id` cũ** và cùng `p_showtime_id`, `p_seat_ids`.
   - Nếu sau 3 lần vẫn thất bại hoặc `error.isRetryable() == false`:
     - Chuyển tiếp lỗi về luồng chính: `callback.onError(error);`.

---

## 7. Phân Quyền & Bảo Mật C06 — Security & Permission Matrix (CLOSED)

- `anon`: Chỉ `SELECT` view `seat_availability`. Bị từ chối `401` trên tất cả các RPC.
- `authenticated`: Gọi `get_my_active_hold_seats`, `hold_seats_and_create_booking`, `get_booking_hold_status`, `release_seat_hold`. Kiểm tra `auth.uid() = user_id` bên trong function; không phải chủ trả về `403 NOT_BOOKING_OWNER`.
- `service_role`: Độc quyền gọi `expire_pending_bookings`. Thu hồi quyền routine này khỏi `PUBLIC`, `anon` và `authenticated`.
- Mọi hàm đều có `SET search_path = ''`, tiền tố schema đầy đủ và `REVOKE ALL ... FROM PUBLIC, anon`.

---

## 8. Ranh Giới Thanh Toán & Đồng Bộ Phạm Vi C07 / RC07 — Payment Boundary (CLOSED)

- **T06B & T07:** Chỉ dừng lại ở trạng thái `PENDING_PAYMENT` và `HELD`. Không tạo payment `SUCCEEDED`, không tạo vé `ISSUED`, không cập nhật `CONFIRMED`/`BOOKED`.
- **Phạm vi T08:** `T08` trong [`PLAN.md`](file:///C:/Users/luongtrieudi/AndroidStudioProjects/project_final_cinema/agent-review/PLAN.md) là task dành cho **"Integration, Regression & Demo Preparation"**, không phải là task xây dựng cổng thanh toán. Cổng thanh toán trực tuyến (VNPAY, MoMo) và phát hành vé thuộc Backlog riêng biệt sau tích hợp.
- **Bảo Toàn T05:** T05 đọc vé server hiện có. Do T06/T07 không chèn bản ghi vào bảng `tickets`, các đơn giữ chỗ tạm không xuất hiện trong [`MyTicketsActivity`](file:///C:/Users/luongtrieudi/AndroidStudioProjects/project_final_cinema/app/src/main/java/com/example/project_final_cinema/ui/tickets/MyTicketsActivity.java).

---

## 9. Cơ chế Phục hồi Sau Gián đoạn C08 — Backend Recovery Support

- Khôi phục qua `get_booking_hold_status(p_booking_id)` trả về đầy đủ metadata và danh sách ghế.
- Khôi phục qua Idempotent Replay của `hold_seats_and_create_booking` khi giữ cùng `client_request_id` và cùng payload.
- Khôi phục trạng thái ghế của mình qua `get_my_active_hold_seats(showtime_id)`.

---

## 10. Đề xuất Kịch bản DDL / Database Migration Hoàn Chỉnh (T06B Proposal)

> [!NOTE]
> Đoạn mã DDL dưới đây là **đề xuất kỹ thuật chính thức** đã đồng bộ 100% với Global Lock Order (Tầng 1 Seats $\rightarrow$ Tầng 2 Bookings) và Error Matrix để triển khai trong Task **T06B**. Không tự ý chạy trên cơ sở dữ liệu ở bước này.

```sql
-- =============================================================================
-- PROPOSAL: RPC hold_seats_and_create_booking (v1.0.0 Revision 4)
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
  v_seat_count INT;
  v_existing_booking RECORD;
  v_existing_seats UUID[];
  v_new_booking_id UUID;
  v_booking_code TEXT;
  v_expires_at TIMESTAMPTZ;
  v_decision_time TIMESTAMPTZ;
  v_total_vnd BIGINT := 0;
  v_seat RECORD;
  v_seat_array JSONB := '[]'::JSONB;
  v_conflict_seats UUID[];
  v_sorted_seat_ids UUID[];
  v_candidate_booking_ids UUID[];
  v_related_seat_ids UUID[];
  v_recheck_booking_ids UUID[];
  v_recheck_seat_ids UUID[];
  v_all_lock_seat_ids UUID[];
  v_all_sorted_seat_ids UUID[];
  v_expired_booking_ids UUID[];
  v_locked_inventory_count INT;
  v_physical_seat_count INT;
  v_updated_count INT;
BEGIN
  -- 1. Xác thực người dùng bắt buộc từ JWT
  v_user_id := (SELECT auth.uid());
  IF v_user_id IS NULL THEN
    RAISE EXCEPTION 'AUTH_REQUIRED'
      USING ERRCODE = 'PT401', HINT = 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.';
  END IF;

  -- 2. Null-Safety Guards cho tham số đầu vào (RC02)
  IF p_showtime_id IS NULL THEN
    RAISE EXCEPTION 'INVALID_SHOWTIME'
      USING ERRCODE = 'PT400', HINT = 'Mã suất chiếu (showtime_id) không được để trống.';
  END IF;

  IF p_client_request_id IS NULL THEN
    RAISE EXCEPTION 'INVALID_IDEMPOTENCY_KEY'
      USING ERRCODE = 'PT400', HINT = 'Khóa yêu cầu (client_request_id) không được để trống.';
  END IF;

  v_seat_count := coalesce(array_length(p_seat_ids, 1), 0);
  IF v_seat_count < 1 OR v_seat_count > 8 THEN
    RAISE EXCEPTION 'INVALID_SEAT_COUNT'
      USING ERRCODE = 'PT400', HINT = 'Số lượng ghế giữ phải từ 1 đến 8 ghế.',
            DETAIL = jsonb_build_object('provided_count', v_seat_count)::text;
  END IF;

  -- Sắp xếp và loại trừ trùng lặp ghế yêu cầu
  SELECT array_agg(DISTINCT s ORDER BY s ASC) INTO v_sorted_seat_ids FROM unnest(p_seat_ids) AS s;
  IF array_length(v_sorted_seat_ids, 1) <> v_seat_count THEN
    RAISE EXCEPTION 'DUPLICATE_SEATS_REQUESTED'
      USING ERRCODE = 'PT400', HINT = 'Danh sách ghế gửi lên chứa ghế bị trùng lặp.';
  END IF;

  -- 3. Serialize Idempotency bằng Advisory Lock
  PERFORM pg_advisory_xact_lock(hashtext(v_user_id::text || ':' || p_client_request_id::text));

  -- 4. Kiểm tra Idempotency Replay & Null-Safe Comparison (RC02)
  SELECT b.id, b.booking_code, b.showtime_id, b.status, b.total_vnd, b.expires_at
  INTO v_existing_booking
  FROM public.bookings AS b
  WHERE b.user_id = v_user_id AND b.client_request_id = p_client_request_id;

  IF FOUND THEN
    -- So sánh showtime_id an toàn
    IF (v_existing_booking.showtime_id IS DISTINCT FROM p_showtime_id) THEN
      RAISE EXCEPTION 'IDEMPOTENCY_PAYLOAD_MISMATCH'
        USING ERRCODE = 'PT409', HINT = 'Khóa yêu cầu đã được sử dụng cho một suất chiếu khác.',
              DETAIL = jsonb_build_object('existing_booking_id', v_existing_booking.id)::text;
    END IF;

    -- So sánh tập ghế đã sắp xếp an toàn
    SELECT array_agg(bi.seat_id ORDER BY bi.seat_id ASC)
    INTO v_existing_seats
    FROM public.booking_items bi
    WHERE bi.booking_id = v_existing_booking.id;

    IF (v_existing_seats IS DISTINCT FROM v_sorted_seat_ids) THEN
      RAISE EXCEPTION 'IDEMPOTENCY_PAYLOAD_MISMATCH'
        USING ERRCODE = 'PT409', HINT = 'Khóa yêu cầu đã được sử dụng cho một tập ghế khác.',
              DETAIL = jsonb_build_object('existing_booking_id', v_existing_booking.id)::text;
    END IF;

    -- Kiểm tra trạng thái đơn cũ
    IF v_existing_booking.status = 'PENDING_PAYMENT' AND v_existing_booking.expires_at > clock_timestamp() THEN
      SELECT jsonb_agg(jsonb_build_object(
        'seat_id', bi.seat_id,
        'seat_code', bi.seat_code_snapshot,
        'seat_category', bi.seat_category_snapshot,
        'unit_price_vnd', bi.unit_price_vnd
      ))
      INTO v_seat_array
      FROM public.booking_items bi
      WHERE bi.booking_id = v_existing_booking.id;

      RETURN jsonb_build_object(
        'booking_id', v_existing_booking.id,
        'booking_code', v_existing_booking.booking_code,
        'showtime_id', v_existing_booking.showtime_id,
        'status', v_existing_booking.status,
        'currency', 'VND',
        'subtotal_vnd', v_existing_booking.total_vnd,
        'discount_vnd', 0,
        'total_vnd', v_existing_booking.total_vnd,
        'expires_at', v_existing_booking.expires_at,
        'server_time', clock_timestamp(),
        'hold_duration_seconds', GREATEST(0, EXTRACT(EPOCH FROM (v_existing_booking.expires_at - clock_timestamp()))::int),
        'seats', coalesce(v_seat_array, '[]'::JSONB),
        'idempotent_replayed', true
      );
    ELSIF v_existing_booking.status = 'CONFIRMED' THEN
      RAISE EXCEPTION 'BOOKING_ALREADY_CONFIRMED'
        USING ERRCODE = 'PT409', HINT = 'Đơn đặt vé này đã được thanh toán hoàn tất thành công.',
              DETAIL = jsonb_build_object('booking_id', v_existing_booking.id)::text;
    ELSE
      RAISE EXCEPTION 'REQUEST_EXPIRED'
        USING ERRCODE = 'PT410', HINT = 'Yêu cầu giữ chỗ này đã hết hạn hoặc bị hủy. Vui lòng tạo yêu cầu mới.',
              DETAIL = jsonb_build_object('booking_id', v_existing_booking.id)::text;
    END IF;
  END IF;

  -- 5. Pre-lock Discovery: Xác định toàn bộ Resource Set trước khi khóa Tầng 1 (R2-03)
  SELECT array_agg(DISTINCT ss.allocation_booking_id ORDER BY ss.allocation_booking_id)
  INTO v_candidate_booking_ids
  FROM public.showtime_seats ss
  WHERE ss.showtime_id = p_showtime_id
    AND ss.seat_id = ANY(v_sorted_seat_ids)
    AND ss.state = 'HELD'
    AND ss.allocation_booking_id IS NOT NULL;

  IF v_candidate_booking_ids IS NOT NULL AND array_length(v_candidate_booking_ids, 1) > 0 THEN
    SELECT array_agg(ss.seat_id)
    INTO v_related_seat_ids
    FROM public.showtime_seats ss
    WHERE ss.showtime_id = p_showtime_id
      AND ss.allocation_booking_id = ANY(v_candidate_booking_ids)
      AND ss.state = 'HELD'
      AND ss.seat_id <> ALL(v_sorted_seat_ids);
  END IF;

  v_all_lock_seat_ids := v_sorted_seat_ids || coalesce(v_related_seat_ids, ARRAY[]::UUID[]);
  SELECT array_agg(DISTINCT s ORDER BY s ASC) INTO v_all_sorted_seat_ids FROM unnest(v_all_lock_seat_ids) AS s;

  -- 6. Khóa toàn bộ Tier 1; conflict sẽ được tính tại decision time sau Tier 2.
  SELECT count(*) FILTER (WHERE ss.seat_id = ANY(v_sorted_seat_ids))
  INTO v_locked_inventory_count
  FROM (
    SELECT ss.seat_id, ss.state, ss.hold_expires_at, ss.allocation_booking_id
    FROM public.showtime_seats AS ss
    WHERE ss.showtime_id = p_showtime_id
      AND ss.seat_id = ANY(v_all_sorted_seat_ids)
    ORDER BY ss.seat_id ASC
    FOR UPDATE
  ) AS ss;

  -- Kiểm tra đủ số lượng dòng inventory tồn tại cho ghế yêu cầu (RC04)
  IF v_locked_inventory_count <> v_seat_count THEN
    RAISE EXCEPTION 'INVALID_SEATS'
      USING ERRCODE = 'PT422',
            HINT = 'Một hoặc nhiều ghế không tồn tại trong kho ghế của suất chiếu này.',
            DETAIL = jsonb_build_object('requested_count', v_seat_count, 'found_inventory_count', v_locked_inventory_count)::text;
  END IF;

  -- 7. Closure recheck TRƯỚC booking locks; candidate không phụ thuộc TTL.
  SELECT array_agg(DISTINCT ss.allocation_booking_id ORDER BY ss.allocation_booking_id)
  INTO v_recheck_booking_ids
  FROM public.showtime_seats ss
  WHERE ss.showtime_id = p_showtime_id
    AND ss.seat_id = ANY(v_sorted_seat_ids) AND ss.state = 'HELD';

  SELECT array_agg(DISTINCT q.seat_id ORDER BY q.seat_id) INTO v_recheck_seat_ids
  FROM (
    SELECT unnest(v_sorted_seat_ids) AS seat_id
    UNION
    SELECT ss.seat_id FROM public.showtime_seats ss
    WHERE ss.showtime_id = p_showtime_id AND ss.state = 'HELD'
      AND ss.allocation_booking_id = ANY(v_recheck_booking_ids)
  ) q;
  IF v_recheck_booking_ids IS DISTINCT FROM v_candidate_booking_ids
     OR v_recheck_seat_ids IS DISTINCT FROM v_all_sorted_seat_ids THEN
    RAISE EXCEPTION 'RESOURCE_SET_CHANGED' USING ERRCODE = '55P03';
  END IF; -- Không catch; rollback toàn RPC, retry transaction mới.

  PERFORM 1 FROM public.bookings b WHERE b.id = ANY(v_candidate_booking_ids)
  ORDER BY b.id ASC FOR UPDATE;

  -- 8. Decision time sau đủ khóa; conflict/expiry được recheck ở đây.
  v_decision_time := clock_timestamp();
  SELECT array_agg(ss.seat_id ORDER BY ss.seat_id) INTO v_conflict_seats
  FROM public.showtime_seats ss
  LEFT JOIN public.bookings b ON b.id = ss.allocation_booking_id
  WHERE ss.showtime_id = p_showtime_id AND ss.seat_id = ANY(v_sorted_seat_ids)
    AND NOT (ss.state = 'AVAILABLE' OR
      (ss.state = 'HELD' AND ss.hold_expires_at <= v_decision_time
       AND b.status IN ('PENDING_PAYMENT', 'EXPIRED')
       AND b.expires_at <= v_decision_time));
  IF coalesce(array_length(v_conflict_seats, 1), 0) > 0 THEN
    RAISE EXCEPTION 'SEATS_UNAVAILABLE'
      USING ERRCODE = 'PT409', HINT = 'Một hoặc nhiều ghế vừa được người khác giữ hoặc đã bán.',
            DETAIL = jsonb_build_object('conflict_seat_ids', v_conflict_seats)::text;
  END IF;
  SELECT array_agg(b.id ORDER BY b.id) INTO v_expired_booking_ids
  FROM public.bookings b WHERE b.id = ANY(v_candidate_booking_ids)
    AND b.status IN ('PENDING_PAYMENT', 'EXPIRED') AND b.expires_at <= v_decision_time;

  -- 9. Xác minh toàn diện Catalog & Suất chiếu dưới quyền Server
  SELECT s.id, s.room_id, s.status, s.starts_at, s.sales_open_at, s.sales_close_at
  INTO v_showtime
  FROM public.showtimes AS s
  JOIN public.movies AS m ON m.id = s.movie_id
  JOIN public.screening_rooms AS sr ON sr.id = s.room_id
  JOIN public.cinemas AS c ON c.id = sr.cinema_id
  WHERE s.id = p_showtime_id
    AND s.status = 'SCHEDULED'
    AND m.publication_status = 'PUBLISHED'
    AND sr.is_active = true
    AND c.is_active = true;

  IF NOT FOUND THEN
    RAISE EXCEPTION 'SHOWTIME_NOT_FOUND'
      USING ERRCODE = 'PT404', HINT = 'Suất chiếu không tồn tại hoặc đã bị hủy/ngừng hoạt động.',
            DETAIL = jsonb_build_object('showtime_id', p_showtime_id)::text;
  END IF;

  -- Kiểm tra cửa sổ bán vé & thời gian bắt đầu (Cutoff)
  IF v_showtime.starts_at <= v_decision_time
     OR (v_showtime.sales_open_at IS NOT NULL AND v_showtime.sales_open_at > v_decision_time)
     OR (v_showtime.sales_close_at IS NOT NULL AND v_showtime.sales_close_at <= v_decision_time) THEN
    RAISE EXCEPTION 'SHOWTIME_SALES_CLOSED'
      USING ERRCODE = 'PT422', HINT = 'Suất chiếu không trong thời gian mở bán vé.',
            DETAIL = jsonb_build_object('starts_at', v_showtime.starts_at)::text;
  END IF;

  -- 10. Kiểm tra ghế vật lý hợp lệ (RC04)
  SELECT count(*) INTO v_physical_seat_count
  FROM public.room_seats rs
  WHERE rs.room_id = v_showtime.room_id
    AND rs.id = ANY(v_sorted_seat_ids)
    AND rs.is_active = true;

  IF v_physical_seat_count <> v_seat_count THEN
    RAISE EXCEPTION 'INVALID_SEATS'
      USING ERRCODE = 'PT422',
            HINT = 'Một hoặc nhiều ghế không thuộc phòng chiếu này hoặc đã bị ngừng hoạt động.',
            DETAIL = jsonb_build_object('requested_count', v_seat_count, 'valid_physical_count', v_physical_seat_count)::text;
  END IF;

  -- 11. Tính giá vé & Kiểm tra cấu hình giá PRICING_NOT_CONFIGURED (RC04)
  FOR v_seat IN
    SELECT rs.id AS seat_id, rs.seat_code, rs.seat_category, sp.unit_price_vnd
    FROM public.room_seats AS rs
    LEFT JOIN public.showtime_prices AS sp 
      ON sp.showtime_id = p_showtime_id AND sp.seat_category = rs.seat_category
    WHERE rs.room_id = v_showtime.room_id
      AND rs.id = ANY(v_sorted_seat_ids)
      AND rs.is_active = true
    ORDER BY rs.id ASC
  LOOP
    IF v_seat.unit_price_vnd IS NULL THEN
      RAISE EXCEPTION 'PRICING_NOT_CONFIGURED'
        USING ERRCODE = 'PT422',
              HINT = 'Hệ thống chưa cấu hình giá vé cho hạng ghế này.',
              DETAIL = jsonb_build_object('seat_id', v_seat.seat_id, 'seat_category', v_seat.seat_category)::text;
    END IF;

    v_total_vnd := v_total_vnd + v_seat.unit_price_vnd;
    v_seat_array := v_seat_array || jsonb_build_object(
      'seat_id', v_seat.seat_id,
      'seat_code', v_seat.seat_code,
      'seat_category', v_seat.seat_category,
      'unit_price_vnd', v_seat.unit_price_vnd
    );
  END LOOP;

  -- 12. Reclaim Lifecycle: Terminalize đơn cũ & Giải phóng các ghế sót lại (R2-03)
  IF v_expired_booking_ids IS NOT NULL AND array_length(v_expired_booking_ids, 1) > 0 THEN
    -- Đổi trạng thái đơn cũ sang EXPIRED
    UPDATE public.bookings
    SET status = 'EXPIRED', updated_at = v_decision_time
    WHERE id = ANY(v_expired_booking_ids) AND status = 'PENDING_PAYMENT';

    -- Giải phóng toàn bộ các ghế khác của các đơn cũ đó về AVAILABLE (Đã được khóa từ Tầng 1)
    UPDATE public.showtime_seats
    SET state = 'AVAILABLE',
        allocation_booking_id = NULL,
        hold_expires_at = NULL,
        updated_at = v_decision_time
    WHERE showtime_id = p_showtime_id
      AND seat_id = ANY(v_all_sorted_seat_ids)
      AND allocation_booking_id = ANY(v_expired_booking_ids)
      AND seat_id <> ALL(v_sorted_seat_ids)
      AND state = 'HELD';
  END IF;

  -- 13. Tạo đơn đặt vé PENDING_PAYMENT
  v_expires_at := v_decision_time + interval '10 minutes';
  v_new_booking_id := gen_random_uuid();
  v_booking_code := 'CIN-' || upper(substr(replace(gen_random_uuid()::text, '-', ''), 1, 16));

  INSERT INTO public.bookings (
    id, booking_code, user_id, showtime_id, status, currency,
    subtotal_vnd, discount_vnd, total_vnd, client_request_id,
    expires_at, created_at, updated_at
  ) VALUES (
    v_new_booking_id, v_booking_code, v_user_id, p_showtime_id, 'PENDING_PAYMENT', 'VND',
    v_total_vnd, 0, v_total_vnd, p_client_request_id,
    v_expires_at, v_decision_time, v_decision_time
  );

  -- 14. Tạo chi tiết đơn đặt vé booking_items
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
    v_decision_time
  FROM jsonb_array_elements(v_seat_array) AS s;

  -- 15. Cập nhật trạng thái kho ghế sang HELD & Kiểm tra affected rows (RC04)
  UPDATE public.showtime_seats
  SET state = 'HELD',
      allocation_booking_id = v_new_booking_id,
      hold_expires_at = v_expires_at,
      updated_at = v_decision_time
  WHERE showtime_id = p_showtime_id
    AND seat_id = ANY(v_sorted_seat_ids);

  GET DIAGNOSTICS v_updated_count = ROW_COUNT;
  IF v_updated_count <> v_seat_count THEN
    RAISE EXCEPTION 'INVENTORY_UPDATE_MISMATCH'
      USING ERRCODE = 'PT500',
            HINT = 'Lỗi hệ thống: Số lượng ghế được cập nhật không khớp với yêu cầu.',
            DETAIL = jsonb_build_object('expected', v_seat_count, 'actual', v_updated_count)::text;
  END IF;

  -- 16. Trả về kết quả thành công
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
    'server_time', v_decision_time,
    'hold_duration_seconds', 600,
    'seats', v_seat_array,
    'idempotent_replayed', false
  );
END;
$$;


-- =============================================================================
-- PROPOSAL: RPC get_my_active_hold_seats (v1.0.0 Revision 4)
-- =============================================================================
CREATE OR REPLACE FUNCTION public.get_my_active_hold_seats(p_showtime_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_user_id UUID;
  v_seat_ids UUID[];
BEGIN
  v_user_id := (SELECT auth.uid());
  IF v_user_id IS NULL THEN
    RAISE EXCEPTION 'AUTH_REQUIRED'
      USING ERRCODE = 'PT401', HINT = 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.';
  END IF;

  IF p_showtime_id IS NULL THEN
    RAISE EXCEPTION 'INVALID_SHOWTIME'
      USING ERRCODE = 'PT400', HINT = 'Mã suất chiếu (showtime_id) không được để trống.';
  END IF;

  SELECT coalesce(array_agg(ss.seat_id), ARRAY[]::UUID[])
  INTO v_seat_ids
  FROM public.showtime_seats ss
  JOIN public.bookings b ON b.id = ss.allocation_booking_id
  WHERE ss.showtime_id = p_showtime_id
    AND ss.state = 'HELD'
    AND ss.hold_expires_at > clock_timestamp()
    AND b.user_id = v_user_id
    AND b.status = 'PENDING_PAYMENT';

  RETURN to_jsonb(v_seat_ids);
END;
$$;


-- =============================================================================
-- PROPOSAL: RPC get_booking_hold_status (v1.0.0 Revision 4)
-- =============================================================================
CREATE OR REPLACE FUNCTION public.get_booking_hold_status(p_booking_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
STABLE
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_user_id UUID;
  v_booking RECORD;
  v_seats JSONB;
  v_now TIMESTAMPTZ := clock_timestamp();
  v_is_expired BOOLEAN;
  v_effective_status TEXT;
  v_remaining_seconds INT;
BEGIN
  v_user_id := (SELECT auth.uid());
  IF v_user_id IS NULL THEN
    RAISE EXCEPTION 'AUTH_REQUIRED'
      USING ERRCODE = 'PT401', HINT = 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.';
  END IF;

  IF p_booking_id IS NULL THEN
    RAISE EXCEPTION 'BOOKING_NOT_FOUND'
      USING ERRCODE = 'PT404', HINT = 'Mã đơn hàng không được để trống.';
  END IF;

  SELECT b.id, b.showtime_id, b.user_id, b.status, b.total_vnd, b.currency, b.expires_at
  INTO v_booking
  FROM public.bookings b
  WHERE b.id = p_booking_id;

  IF NOT FOUND THEN
    RAISE EXCEPTION 'BOOKING_NOT_FOUND'
      USING ERRCODE = 'PT404', HINT = 'Không tìm thấy thông tin đơn đặt vé.',
            DETAIL = jsonb_build_object('booking_id', p_booking_id)::text;
  END IF;

  IF v_booking.user_id <> v_user_id THEN
    RAISE EXCEPTION 'NOT_BOOKING_OWNER'
      USING ERRCODE = 'PT403', HINT = 'Bạn không có quyền truy cập vào đơn hàng này.',
            DETAIL = jsonb_build_object('booking_id', p_booking_id)::text;
  END IF;

  v_is_expired := (v_booking.status = 'PENDING_PAYMENT' AND v_booking.expires_at <= v_now);
  v_effective_status := CASE WHEN v_is_expired THEN 'EXPIRED' ELSE v_booking.status END;
  v_remaining_seconds := GREATEST(0, EXTRACT(EPOCH FROM (v_booking.expires_at - v_now))::INT);

  SELECT jsonb_agg(jsonb_build_object(
    'seat_id', bi.seat_id,
    'seat_code', bi.seat_code_snapshot,
    'seat_category', bi.seat_category_snapshot,
    'unit_price_vnd', bi.unit_price_vnd
  ))
  INTO v_seats
  FROM public.booking_items bi
  WHERE bi.booking_id = v_booking.id;

  RETURN jsonb_build_object(
    'booking_id', v_booking.id,
    'showtime_id', v_booking.showtime_id,
    'status', v_effective_status,
    'is_expired', v_is_expired,
    'server_time', v_now,
    'expires_at', v_booking.expires_at,
    'remaining_seconds', v_remaining_seconds,
    'currency', v_booking.currency,
    'total_vnd', v_booking.total_vnd,
    'seats', coalesce(v_seats, '[]'::JSONB)
  );
END;
$$;


-- =============================================================================
-- PROPOSAL: RPC release_seat_hold (v1.0.0 Revision 4 - Global Lock Order)
-- =============================================================================
CREATE OR REPLACE FUNCTION public.release_seat_hold(p_booking_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_user_id UUID;
  v_booking RECORD;
  v_released_count INT;
  v_booking_seat_ids UUID[];
  v_recheck_seat_ids UUID[];
  v_showtime_id UUID;
  v_now TIMESTAMPTZ := clock_timestamp();
BEGIN
  v_user_id := (SELECT auth.uid());
  IF v_user_id IS NULL THEN
    RAISE EXCEPTION 'AUTH_REQUIRED'
      USING ERRCODE = 'PT401', HINT = 'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.';
  END IF;

  IF p_booking_id IS NULL THEN
    RAISE EXCEPTION 'BOOKING_NOT_FOUND'
      USING ERRCODE = 'PT404', HINT = 'Mã đơn hàng không được để trống.';
  END IF;

  -- 1. Discovery không booking lock, không truy cập RECORD chưa được gán.
  SELECT b.showtime_id INTO v_showtime_id
  FROM public.bookings b WHERE b.id = p_booking_id;
  SELECT array_agg(ss.seat_id ORDER BY ss.seat_id) INTO v_booking_seat_ids
  FROM public.showtime_seats ss
  WHERE ss.showtime_id = v_showtime_id
    AND ss.allocation_booking_id = p_booking_id AND ss.state = 'HELD';

  -- 2. Khóa Tầng 1: showtime_seats theo thứ tự seat_id ASC (R2-03)
  IF v_booking_seat_ids IS NOT NULL AND array_length(v_booking_seat_ids, 1) > 0 THEN
    PERFORM 1 FROM public.showtime_seats ss
    WHERE ss.showtime_id = v_showtime_id
      AND ss.seat_id = ANY(v_booking_seat_ids)
    ORDER BY ss.seat_id ASC
    FOR UPDATE;
  END IF;

  -- Closure trước Tier 2; thay đổi tập thì rollback/restart toàn transaction.
  SELECT array_agg(ss.seat_id ORDER BY ss.seat_id) INTO v_recheck_seat_ids
  FROM public.showtime_seats ss
  WHERE ss.showtime_id = v_showtime_id
    AND ss.allocation_booking_id = p_booking_id AND ss.state = 'HELD';
  IF v_recheck_seat_ids IS DISTINCT FROM v_booking_seat_ids THEN
    RAISE EXCEPTION 'RESOURCE_SET_CHANGED' USING ERRCODE = '55P03';
  END IF;

  -- 3. Khóa Tầng 2: bookings row theo id ASC (R2-03)
  SELECT b.id, b.user_id, b.status, b.showtime_id
  INTO v_booking
  FROM public.bookings b
  WHERE b.id = p_booking_id
  FOR UPDATE;

  IF NOT FOUND THEN
    RAISE EXCEPTION 'BOOKING_NOT_FOUND'
      USING ERRCODE = 'PT404', HINT = 'Không tìm thấy thông tin đơn đặt vé.',
            DETAIL = jsonb_build_object('booking_id', p_booking_id)::text;
  END IF;

  IF v_booking.user_id <> v_user_id THEN
    RAISE EXCEPTION 'NOT_BOOKING_OWNER'
      USING ERRCODE = 'PT403', HINT = 'Bạn không có quyền thao tác trên đơn hàng này.',
            DETAIL = jsonb_build_object('booking_id', p_booking_id)::text;
  END IF;

  IF v_booking.status <> 'PENDING_PAYMENT' THEN
    RAISE EXCEPTION 'BOOKING_ALREADY_TERMINAL'
      USING ERRCODE = 'PT409', HINT = 'Đơn hàng không ở trạng thái chờ thanh toán, không thể hủy.',
            DETAIL = jsonb_build_object('status', v_booking.status)::text;
  END IF;

  v_now := clock_timestamp(); -- Sau đủ khóa và owner/status recheck.

  -- 4. UPDATE chỉ resource set đã khóa, đúng allocation_booking_id
  WITH updated AS (
    UPDATE public.showtime_seats
    SET state = 'AVAILABLE',
        allocation_booking_id = NULL,
        hold_expires_at = NULL,
        updated_at = v_now
    WHERE showtime_id = v_booking.showtime_id
      AND seat_id = ANY(v_booking_seat_ids)
      AND allocation_booking_id = p_booking_id
      AND state = 'HELD'
    RETURNING seat_id
  )
  SELECT count(*) INTO v_released_count FROM updated;

  -- 5. Cập nhật trạng thái đơn sang CANCELLED
  UPDATE public.bookings
  SET status = 'CANCELLED',
      cancelled_at = v_now,
      cancellation_reason = 'USER_RELEASED',
      updated_at = v_now
  WHERE id = p_booking_id;

  RETURN jsonb_build_object(
    'success', true,
    'booking_id', p_booking_id,
    'released_seat_count', v_released_count,
    'message', 'Đã giải phóng ghế giữ thành công.'
  );
END;
$$;


-- =============================================================================
-- PROPOSAL: RPC expire_pending_bookings (Revision 4 - One Globally Ordered Batch)
-- =============================================================================
CREATE OR REPLACE FUNCTION public.expire_pending_bookings()
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = ''
AS $$
DECLARE
  v_candidate_ids UUID[];
  v_seat_keys JSONB;
  v_recheck_keys JSONB;
  v_locked_booking RECORD;
  v_scan_time TIMESTAMPTZ := clock_timestamp();
  v_decision_time TIMESTAMPTZ;
  v_total_expired_bookings INT := 0;
  v_total_released_seats INT := 0;
  v_released_count INT;
BEGIN
  -- 1. Batch cố định, discovery không giữ booking locks.
  SELECT array_agg(b.id ORDER BY b.id) INTO v_candidate_ids FROM public.bookings b
  WHERE (b.status = 'PENDING_PAYMENT' AND b.expires_at <= v_scan_time)
     OR (b.status = 'EXPIRED' AND EXISTS (
       SELECT 1 FROM public.showtime_seats ss
       WHERE ss.allocation_booking_id = b.id AND ss.state = 'HELD'));

  SELECT coalesce(jsonb_agg(jsonb_build_object(
    'showtime_id', ss.showtime_id, 'seat_id', ss.seat_id)
    ORDER BY ss.showtime_id, ss.seat_id), '[]'::jsonb)
  INTO v_seat_keys FROM public.showtime_seats ss
  WHERE ss.allocation_booking_id = ANY(v_candidate_ids) AND ss.state = 'HELD';

  -- 2. TOÀN BỘ Tier 1, global composite order kể cả nhiều showtime.
  PERFORM 1 FROM public.showtime_seats ss
  JOIN jsonb_to_recordset(v_seat_keys) AS k(showtime_id UUID, seat_id UUID)
    ON k.showtime_id = ss.showtime_id AND k.seat_id = ss.seat_id
  ORDER BY ss.showtime_id ASC, ss.seat_id ASC FOR UPDATE OF ss;

  -- 3. Closure recheck TRƯỚC mọi booking lock.
  SELECT coalesce(jsonb_agg(jsonb_build_object(
    'showtime_id', ss.showtime_id, 'seat_id', ss.seat_id)
    ORDER BY ss.showtime_id, ss.seat_id), '[]'::jsonb)
  INTO v_recheck_keys FROM public.showtime_seats ss
  WHERE ss.allocation_booking_id = ANY(v_candidate_ids) AND ss.state = 'HELD';
  IF v_recheck_keys IS DISTINCT FROM v_seat_keys THEN
    RAISE EXCEPTION 'RESOURCE_SET_CHANGED' USING ERRCODE = '55P03';
  END IF; -- Exception thoát RPC: rollback toàn batch, retry transaction mới.

  -- 4. TOÀN BỘ Tier 2 một lần, không lấy thêm inventory sau đây.
  PERFORM 1 FROM public.bookings b WHERE b.id = ANY(v_candidate_ids)
  ORDER BY b.id ASC FOR UPDATE;
  v_decision_time := clock_timestamp();

  -- 5. Loop chỉ mutation resources đã khóa, không FOR UPDATE lần nữa.
  FOR v_locked_booking IN
    SELECT b.id, b.showtime_id, b.status, b.expires_at
    FROM public.bookings b WHERE b.id = ANY(v_candidate_ids) ORDER BY b.id ASC
  LOOP
    IF (v_locked_booking.status = 'PENDING_PAYMENT'
        AND v_locked_booking.expires_at <= v_decision_time)
       OR v_locked_booking.status = 'EXPIRED' THEN
      WITH released AS (
        UPDATE public.showtime_seats ss
        SET state = 'AVAILABLE', allocation_booking_id = NULL,
            hold_expires_at = NULL, updated_at = v_decision_time
        WHERE ss.showtime_id = v_locked_booking.showtime_id
          AND ss.allocation_booking_id = v_locked_booking.id AND ss.state = 'HELD'
          AND EXISTS (
            SELECT 1 FROM jsonb_to_recordset(v_seat_keys)
              AS k(showtime_id UUID, seat_id UUID)
            WHERE k.showtime_id = ss.showtime_id AND k.seat_id = ss.seat_id)
        RETURNING ss.seat_id
      ) SELECT count(*) INTO v_released_count FROM released;
      v_total_released_seats := v_total_released_seats + v_released_count;
      IF v_locked_booking.status = 'PENDING_PAYMENT' THEN
        UPDATE public.bookings SET status = 'EXPIRED', updated_at = v_decision_time
        WHERE id = v_locked_booking.id AND status = 'PENDING_PAYMENT';
        v_total_expired_bookings := v_total_expired_bookings + 1;
      END IF;
    END IF;
  END LOOP;
  RETURN jsonb_build_object('success', true,
    'expired_bookings_count', v_total_expired_bookings,
    'released_seats_count', v_total_released_seats, 'executed_at', v_decision_time);
END;
$$;


-- =============================================================================
-- PERMISSION MANAGEMENT: REVOKE ALL FROM PUBLIC & SELECTIVE GRANTS (C06 - CLOSED)
-- =============================================================================
REVOKE ALL ON FUNCTION public.hold_seats_and_create_booking(UUID, UUID[], UUID) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.get_my_active_hold_seats(UUID) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.get_booking_hold_status(UUID) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.release_seat_hold(UUID) FROM PUBLIC, anon;
REVOKE ALL ON FUNCTION public.expire_pending_bookings() FROM PUBLIC, anon, authenticated;

GRANT EXECUTE ON FUNCTION public.hold_seats_and_create_booking(UUID, UUID[], UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_my_active_hold_seats(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_booking_hold_status(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.release_seat_hold(UUID) TO authenticated, service_role;

GRANT EXECUTE ON FUNCTION public.expire_pending_bookings() TO service_role;
```

---

## 11. Các Quyết định Mở về Sản phẩm & Đề xuất (Open Decisions & Proposals)

Các tham số nghiệp vụ dưới đây được phân loại rõ ràng giữa **Đề xuất Kỹ thuật (Proposed Baseline)** và **Trạng thái Phê duyệt từ Product Owner**:

1. **Thời lượng Giữ ghế (`Hold Duration TTL`):**
   - **Đề xuất:** **10 phút** (600 giây).
   - **Lý do:** Khớp chính xác với giá trị mặc định của schema `expires_at TIMESTAMPTZ DEFAULT (now() + interval '10 minutes')` và quy chuẩn ngành rạp chiếu tại Việt Nam (CGV, Galaxy, Lotte đều áp dụng 10 phút đếm ngược).
   - **Trạng thái:** `[OPEN DECISION — PROPOSED BASELINE: 10 PHÚT — CHỜ PO XÁC NHẬN CHÍNH THỨC]`
2. **Số lượng Ghế Giữ Tối đa trong Một Yêu cầu (`Max Seats per Hold`):**
   - **Đề xuất:** **Tối đa 8 ghế/đơn**.
   - **Lý do:** Đảm bảo phục vụ nhóm bạn/gia đình hợp lý nhưng hạn chế triệt để hành vi bot chiếm giữ cả một phòng chiếu.
   - **Trạng thái:** `[OPEN DECISION — PROPOSED BASELINE: 8 GHẾ — CHỜ PO XÁC NHẬN CHÍNH THỨC]`
3. **Chính sách Số lượng Đơn Pending Đồng thời trên Một Tài khoản:**
   - **Đề xuất:** **Tối đa 01 đơn `PENDING_PAYMENT` còn hiệu lực/user**.
   - **Lý do:** Ngăn chặn một người dùng mở nhiều tab/máy để giữ chỗ ảo ở nhiều phim/suất khác nhau mà không thanh toán.
   - **Trạng thái:** `[OPEN DECISION — PENDING PRODUCT OWNER APPROVAL]`
4. **Thời điểm Cutoff Đóng Cổng Giữ Ghế trước Giờ Chiếu:**
   - **Đề xuất:** **15 phút trước giờ chiếu (`starts_at - now() < interval '15 minutes'`)**.
   - **Lý do:** Tránh trường hợp khách giữ ghế 10 phút nhưng phim chiếu sau 2 phút, dẫn tới việc giữ ghế xuyên qua giờ chiếu khi phòng chiếu đã chốt danh sách vào cửa.
   - **Trạng thái:** `[OPEN DECISION — PROPOSED BASELINE: 15 PHÚT — CHỜ PO XÁC NHẬN CHÍNH THỨC]`
5. **Cơ chế Kích hoạt Cron Dọn dẹp (`Cleanup Strategy`):**
   - **Đề xuất kết hợp 2 lớp:**
     - *Lớp 1 (Chính):* Lazy Expiry & Reclaim trực tiếp trong `hold_seats_and_create_booking` và View `seat_availability`. Không phụ thuộc vào pg_cron để hoạt động.
     - *Lớp 2 (Hỗ trợ):* Supabase pg_cron gọi `expire_pending_bookings()` mỗi 1–2 phút để dọn dẹp các đơn bị bỏ rơi mà không có ai đặt lại.
   - **Trạng thái:** `[PROPOSED ARCHITECTURAL STRATEGY]`

---

## 12. Danh mục Thay đổi Cơ sở Dữ liệu Đề xuất (Proposed Database Changes)

Tóm tắt toàn bộ thay đổi database dự kiến cho Task **T06B**:

| Hạng mục thay đổi | Loại đối tượng | Tác động Schema hiện tại | Mục đích & Ý nghĩa |
| :--- | :--- | :--- | :--- |
| **`hold_seats_and_create_booking`** | PostgreSQL Function (RPC) | Không đổi schema (Chỉ thêm Routine) | Thực hiện nguyên tử giữ ghế `HELD` và tạo booking `PENDING_PAYMENT`. Áp dụng pre-lock resource discovery và khóa Tầng 1 (Seats ASC) $\rightarrow$ Tầng 2 (Bookings ASC). |
| **`get_my_active_hold_seats`** | PostgreSQL Function (RPC) | Không đổi schema (Chỉ thêm Routine) | Trả về danh sách ghế tài khoản hiện tại đang giữ để Android phân biệt `HELD_BY_ME` an toàn. |
| **`get_booking_hold_status`** | PostgreSQL Function (RPC) | Không đổi schema (Chỉ thêm Routine) | Read-only projection cho màn hình xác nhận, đồng bộ thời gian và đếm ngược. |
| **`release_seat_hold`** | PostgreSQL Function (RPC) | Không đổi schema (Chỉ thêm Routine) | Giải phóng ghế chủ động khi người dùng bấm Back hoặc Hủy đơn, tuân thủ khóa Tầng 1 $\rightarrow$ Tầng 2. |
| **`expire_pending_bookings`** | PostgreSQL Function (RPC) | Không đổi schema (Chỉ thêm Routine) | Routine dọn dẹp định kỳ với Unlocked Candidate Discovery, bao phủ cả đơn `PENDING_PAYMENT` và `EXPIRED`. |
| **Revoke & Grant Statements** | DCL Commands | Bảo mật quyền thực thi | Thu hồi quyền từ `PUBLIC` và cấp chọn lọc cho `authenticated` và `service_role`. |

> [!TIP]
> **Kết luận:** Thiết kế hoàn toàn **không yêu cầu bất kỳ câu lệnh `ALTER TABLE` nào** trên các bảng hiện có (`bookings`, `showtime_seats`, `booking_items`). Toàn bộ cấu trúc khóa chính, khóa ngoại, kiểu dữ liệu và ràng buộc `CHECK` hiện tại của Supabase Schema đã đủ và tương thích 100% với giải pháp kiến trúc này.

---

## 13. Kết luận Bàn giao & Sẵn sàng cho T06B / Android T07

Bản đặc tả **Backend Contract v1.0.0 Revision 4** sửa RC03 trong phạm vi yêu cầu hiện tại; các mục khác giữ baseline đã đóng:
1. **R2-03 / RC03:** Thống nhất dứt điểm thứ tự khóa toàn cục (Tầng 1: `showtime_seats ORDER BY showtime_id ASC, seat_id ASC` $\rightarrow$ Tầng 2: `bookings ORDER BY id ASC`) cho toàn bộ 4 operations. Loại bỏ hoàn toàn `FOR UPDATE` trong bước discovery của cleanup. Recheck closure trước Tier 2, rollback/restart `55P03` khi tập thay đổi; cleanup khóa toàn batch theo `(showtime_id, seat_id)` rồi bookings UUID.
2. **R2-05 / RC05:** Phân định rõ ràng giữa lỗi domain `PTxyz` và raw database exception `40P01`/`55P03` (HTTP 500 do PostgREST ánh xạ). Cung cấp đầy đủ hướng dẫn cho Android Repository để nhận diện lỗi retryable và giữ nguyên 100% `client_request_id` cùng payload.
3. **Các phần CLOSED:** RC01, RC02, RC04, RC07 và C06 được giữ nguyên vẹn.

**RUNTIME_NOT_TESTED.** Lượt này chỉ sửa tài liệu và re-review RC03/RC08; không bắt đầu T06B hoặc T07. Gate PO/môi trường/verification trong PLAN vẫn áp dụng trước triển khai.