# Báo cáo Lập Kế hoạch Tích hợp Android (Android Integration Planning) — Task T06

**Dự án:** CineApp  
**Mô-đun:** Task T06 — Android Integration Planning cho Chọn ghế & Đặt đơn (Seat Selection & Booking Integration)  
**Phụ trách:** Android UI & Presentation Layer (C01, C05, C08)  
**Hợp đồng API Tham chiếu:** Backend Contract v1.0.0 (`agent-review/reports/T06_BACKEND_CONTRACT.md`)  
**Ngày lập tài liệu:** 23/10/2026 (Asia/Bangkok)  

> [!IMPORTANT]
> **Tuyên bố Phạm vi & Giới hạn Kiểm chứng:**
> - Tài liệu này là **Đặc tả Kế hoạch Tích hợp Android (Android Integration Specification)** được đồng bộ 100% với **Backend Contract v1.0.0** của Antigravity.
> - **Chưa triển khai Task T07:** Không tạo/sửa Activity, ViewModel, Repository, SessionManager, XML layout hay Database.
> - **Không tạo dữ liệu giả:** Không tạo dữ liệu ghế, booking, giá tiền hay QR code giả.
> - **RUNTIME_NOT_TESTED:** Chưa thực hiện kiểm thử runtime, build APK hay gọi API live.

---

## 1. Đồng bộ API Contract v1.0.0 & Bảng Ánh xạ DTO (API Mapping)

Căn cứ theo Backend Contract v1.0.0, Android loại bỏ thiết kế giữ ghế hai bước cũ (`hold_seats` riêng + `create_booking` riêng) và chuyển sang **Cơ chế Nguyên tử Gộp (Atomic Unified Operation)**.

### **Bảng Ánh xạ Endpoint & Parameter Contract v1.0.0**

| Chức năng Android | Endpoint Path PostgREST | HTTP Method | Request Parameters / Payload | Response Object DTO |
| :--- | :--- | :--- | :--- | :--- |
| **1. Đọc sơ đồ ma trận ghế** | `/rest/v1/seat_availability` | `GET` | `showtime_id=eq.<UUID>&order=row_label.asc,seat_number.asc` | `List<SeatAvailabilityDTO>` |
| **2. Giữ ghế & Tạo đơn PENDING** | `/rest/v1/rpc/hold_seats_and_create_booking` | `POST` | `p_showtime_id`: UUID<br>`p_seat_ids`: Array[UUID]<br>`p_client_request_id`: UUID | `HoldBookingResponseDTO` |
| **3. Kiểm tra trạng thái đơn giữ** | `/rest/v1/rpc/get_booking_hold_status` | `GET` | `p_booking_id=<UUID>` | `BookingHoldStatusDTO` |
| **4. Chủ động giải phóng ghế** | `/rest/v1/rpc/release_seat_hold` | `POST` | `p_booking_id`: UUID | `ReleaseHoldResponseDTO` |

---

### **Bảng Quy chuẩn Tên Trường (Field Name) & Enum Mappings**

| Lớp DTO / Model Android | Tên trường JSON Server | Kiểu dữ liệu Java | Enum / Giá trị Hợp lệ | Ghi chú & Quy tắc Mẫu |
| :--- | :--- | :--- | :--- | :--- |
| **SeatAvailabilityDTO** | `seat_id` | `String` (UUID) | UUID hợp lệ | Định danh duy nhất ô ghế |
| | `seat_code` | `String` | "A1", "F12"... | Mã hiển thị ghế |
| | `seat_category` | `String` | `STANDARD`, `VIP` | **Tuyệt đối không dùng `SWEETBOX`** (Schema chưa có) |
| | `display_state` | `String` | `AVAILABLE`, `HELD`, `BOOKED`, `BLOCKED` | State tổng quan từ View |
| **HoldBookingResponseDTO** | `booking_id` | `String` (UUID) | UUID đơn đặt vé | **Khóa chính duy nhất đại diện cho đơn giữ chỗ** |
| | `booking_code` | `String` | "CIN-8F3B2A11..." | Mã đơn hàng công khai |
| | `status` | `String` | `PENDING_PAYMENT` | Trạng thái mặc định khi vừa giữ ghế thành công |
| | `currency` | `String` | "VND" | Đơn vị tiền tệ |
| | `subtotal_vnd` | `Long` | BIGINT (> 0) | Tổng tiền gốc |
| | `discount_vnd` | `Long` | BIGINT ($\ge 0$) | Số tiền giảm giá |
| | `total_vnd` | `Long` | BIGINT (> 0) | **Tổng tiền phải thanh toán chính thức** |
| | `expires_at` | `String` | TIMESTAMPTZ (ISO-8601) | Mốc thời gian hết hạn đơn |
| | `server_time` | `String` | TIMESTAMPTZ (ISO-8601) | Thời gian đồng hồ server tại thời điểm xử lý |
| | `hold_duration_seconds` | `Integer` | 600 (10 phút) | Thời lượng đếm ngược |
| | `seats` | `List<BookingSeatDTO>` | List DTOs | Danh sách các ghế được giữ |
| | `idempotent_replayed` | `Boolean` | `true` / `false` | Cờ báo request được phát lại từ cache server |

---

## 2. Thiết kế Luồng Màn hình & Chuyển đổi Trạng thái (UI Flow & State Transitions)

```mermaid
sequenceDiagram
    autonumber
    actor User as Khách hàng
    participant ST as ShowtimesActivity (T03)
    participant SS as SeatSelectionActivity (T07)
    participant BC as BookingConfirmationActivity (T07)
    participant Repo as BookingRepository
    participant Server as Supabase PostgREST RPC

    User->>ST: Chọn Suất chiếu (showtime_id)
    ST->>SS: Open Intent(EXTRA_SHOWTIME_ID)
    SS->>Repo: fetchSeatAvailability(showtime_id)
    Repo->>Server: GET /seat_availability
    Server-->>SS: Return List<SeatAvailabilityDTO> (AVAILABLE/HELD/BOOKED)
    
    User->>SS: Chọn các ghế tạm (CLIENT_SELECTED) & Bấm "TIẾP TỤC"
    SS->>Repo: holdSeatsAndCreateBooking(showtime_id, seat_ids, client_request_id)
    Repo->>Server: POST /rpc/hold_seats_and_create_booking
    
    alt Thành công (HTTP 200/201)
        Server-->>Repo: Return HoldBookingResponseDTO (status = PENDING_PAYMENT, booking_id)
        Repo-->>SS: ApiResult.success(HoldBookingResponseDTO)
        SS->>BC: Open Intent(EXTRA_BOOKING_ID, EXTRA_SHOWTIME_ID)
        BC->>User: Hiển thị đếm ngược (Timer) & Thẻ thông tin đơn PENDING_PAYMENT
    else Ghế bị trùng / Tranh chấp (HTTP 409 / SEATS_UNAVAILABLE)
        Server-->>Repo: JSON Error { code: "SEATS_UNAVAILABLE", conflict_seat_ids: [...] }
        Repo-->>SS: ApiResult.failure(ErrorType.CONFLICT, 409, message)
        SS->>User: Toast "Ghế vừa được người khác giữ" + Reload ma trận ghế
    end

    alt Người dùng bấm "Quay lại" trên Booking Confirmation
        User->>BC: Bấm "Hủy đơn / Quay lại chọn ghế"
        BC->>Repo: releaseSeatHold(booking_id)
        Repo->>Server: POST /rpc/release_seat_hold
        Server-->>BC: Return success: true (booking -> CANCELLED, seats -> AVAILABLE)
        BC->>SS: Finish Activity & Refresh Seat Selection
    end
```

### **Đặc điểm trọng tâm của Luồng mới (C01):**
1. **Không tạo đơn thứ hai:** Lệnh `hold_seats_and_create_booking` giữ ghế và khởi tạo đơn `PENDING_PAYMENT` trong một thao tác duy nhất.
2. **Không gọi API `create_booking` riêng:** Màn hình `BookingConfirmationActivity` chỉ đọc thông tin đơn `PENDING_PAYMENT` đã tạo để hiển thị cho người dùng kiểm tra thông tin và chuẩn bị chuyển sang bước thanh toán (T08 tương lai).

---

## 3. Idempotency Key, Phục hồi Tiến trình & Lifecycle Management (C08)

### **A. Quy tắc Sinh và Bảo tồn `client_request_id`**
- **Định nghĩa:** `client_request_id` là chuỗi UUID ngẫu nhiên đại diện cho **duy nhất một ý định đặt vé** (`1 Booking Intent`).
- **Khởi tạo:** Được sinh ra khi người dùng bắt đầu nhấn nút "TIẾP TỤC" trên màn hình Chọn ghế.
- **Bảo tồn qua Lifecycle (Anti-Double-Submit & Process Recovery):**
  - `client_request_id` và `booking_id` hiện tại được lưu tạm thời vào `SavedStateHandle` của ViewModel và lưu an toàn trong `SessionManager` gắn liền với `user_id` đang đăng nhập (`key: booking_intent_<user_id>`).
  - **Trường hợp Double-Tap:** Nếu người dùng chạm liên tiếp nút "TIẾP TỤC", Android disable nút bấm ngay lập tức và gửi duy nhất 1 request.
  - **Trường hợp Retry sau Lỗi Mạng / Timeout:** Khi bấm "Thử lại", Android gửi lại request với **chính xác `client_request_id` cũ**.
  - **Trường hợp Xoay Màn hình / Activity Recreate / App Process Restart:** Android đọc lại `client_request_id` từ `SavedStateHandle` hoặc `SessionManager`. Nếu người dùng ấn tiếp tục lại cùng ý định, gửi lại key cũ để Server nhận biết và trả về kết quả đơn đã tạo (`idempotent_replayed: true`).
- **Hủy & Sinh Key mới:** `client_request_id` chỉ được xóa/thay mới khi:
  1. Người dùng bấm "Hủy đặt vé" / "Quay lại" chọn lại danh sách ghế mới.
  2. Đơn đặt vé hiện tại đã chuyển sang trạng thái cuối (`CONFIRMED`, `CANCELLED`, `EXPIRED`).

### **B. Quản lý Đăng xuất / Login lại & Bảo mật Tài khoản**
- `client_request_id` và `booking_id` lưu trong `SessionManager` bắt buộc phải kèm tiền tố `user_id` (`booking_intent_<user_id>`).
- Khi người dùng Đăng xuất (`logout`), gọi `SessionManager.clearSession()`, xóa toàn bộ `booking_intent` của user đó khỏi máy.
- Nếu Tài khoản B đăng nhập vào thiết bị, B tuyệt đối không đọc được `booking_id` hay `client_request_id` của Tài khoản A.

### **C. Nguyên tắc Không Tự động Release bừa bãi**
- **Mạng mất / Mất kết nối:** **Không gọi `release_seat_hold`** vì thiết bị không thể kết nối tới server.
- **App bị Kill / Crash / Xoay màn hình (`onDestroy`):** **Không gọi `release_seat_hold` trong `onDestroy`**. Xoay màn hình sẽ hủy và tạo lại Activity; nếu gọi release trong `onDestroy` sẽ làm hủy nhầm đơn giữ chỗ của người dùng.
- **Giải phóng duy nhất khi:** Người dùng **chủ động** chọn hành động hủy ("Hủy đặt vé" / "Quay lại chọn ghế"), hoặc để Server tự động giải phóng qua cơ chế đếm ngược 10 phút (TTL Expiry).

---

## 4. Quản lý Thời gian Server & Chống Lệch Đồng hồ (Server-Driven Expiry & Clock Skew) (C08)

1. **Server làm Nguồn Sự thật duy nhất (Single Source of Truth):**
   - Mốc thời gian hết hạn giữ ghế `expires_at` và thời gian đồng hồ server `server_time` hoàn toàn do Server quyết định trong Response payload.
   - Client **không sử dụng** `System.currentTimeMillis()` của hệ thống điện thoại (vì người dùng có thể chỉnh sai giờ điện thoại).
2. **Thuật toán tính CountDownTimer trên Android:**
   - **Bước 1:** Ngay khi nhận Response từ RPC, tính khoảng thời gian còn lại chính thức từ Server:
     $$\text{initialRemainingSeconds} = \frac{\text{expires\_at} - \text{server\_time}}{1000}$$
   - **Bước 2:** Lưu mốc thời gian thực của thiết bị tại thời điểm nhận response bằng đồng hồ đơn điệu `SystemClock.elapsedRealtime()` (không bị ảnh hưởng khi người dùng chỉnh giờ máy):
     $$\text{startRealtime} = \text{SystemClock.elapsedRealtime()}$$
   - **Bước 3:** Tại mỗi tích tắc `CountDownTimer`, thời gian còn lại được tính:
     $$\text{currentRemaining} = \text{initialRemainingSeconds} - \left(\frac{\text{SystemClock.elapsedRealtime()} - \text{startRealtime}}{1000}\right)$$
3. **Revalidate khi ứng dụng quay lại Foreground (`onResume`):**
   - Khi ứng dụng quay lại màn hình từ Background (`onResume`), Android gọi API `get_booking_hold_status(p_booking_id)` để cập nhật chính xác thời gian còn lại và cờ `is_expired` trực tiếp từ Server.
   - Nếu Server trả về `is_expired == true` hoặc `status == "EXPIRED"`: Dừng đếm ngược, hiển thị Dialog thông báo *"Thời gian giữ chỗ đã hết hạn"*, đưa người dùng về lại màn hình Chọn ghế và tự động làm mới ma trận ghế.

---

## 5. Cấu trúc Error Envelope & Bảng Ánh xạ Lỗi Domain (C05)

### **A. Cơ chế Nhận dạng Lỗi Nghiệp vụ (Business Failure Parsing)**
- Server RPC có thể trả về HTTP Status `200 OK` hoặc `409 Conflict` nhưng chứa JSON Error Envelope nghiệp vụ trong Response Body:
  ```json
  {
    "code": "SEATS_UNAVAILABLE",
    "message": "Một hoặc nhiều ghế bạn chọn vừa được người khác giữ.",
    "conflict_seat_ids": ["12a3b4c5-67d8-90ef-ab12-34cd56ef7891"]
  }
  ```
- **Quy tắc cho Repository:**
  - Repository **không được chỉ kiểm tra `response.isSuccessful()`** để kết luận thành công.
  - Khi `response.isSuccessful() == true`, Repository bắt buộc phải kiểm tra Body: Nếu Body chứa thuộc tính `"code"` đại diện cho lỗi nghiệp vụ (ví dụ `SEATS_UNAVAILABLE`, `ACTIVE_BOOKING_EXISTS`), Repository phải parse và chuyển đổi thành **`ApiResult.failure()`**, không được trả về `ApiResult.success()`.
  - **Không đóng `errorBody` trước khi parse:** Khi nhận HTTP Status lỗi (401, 403, 409, 422), Repository phải đọc stream của `response.errorBody().string()` để trích xuất JSON Error Envelope trước khi đóng stream.

---

### **B. Bảng Ánh xạ Lỗi Domain & Hành vi Chuyển đổi UI**

| HTTP Status | Domain Error Code (`code`) | Message Hiển thị UI Android | Hành vi Chuyển đổi UI trên Android |
| :--- | :--- | :--- | :--- |
| `401` | `AUTH_REQUIRED` | Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại. | Gọi `SessionManager.clearSession()`, chuyển hướng về `LoginActivity` với cờ `CLEAR_TASK`. |
| `403` | `FORBIDDEN` | Bạn không có quyền thực hiện thao tác này. | Hiển thị Toast thông báo, giữ nguyên màn hình an toàn. |
| `409` | `SEATS_UNAVAILABLE` | Một hoặc nhiều ghế vừa được người khác giữ hoặc đã bán. | **Highlight ghế bị trùng:** Gọi lại API `seat_availability`, cập nhật ô ghế bị trùng sang màu đỏ/khóa, yêu cầu người dùng chọn lại. |
| `409` | `ACTIVE_BOOKING_EXISTS` | Bạn đang có một đơn giữ chỗ khác chưa hoàn tất. | Hiển thị Dialog mở lại đơn hàng `PENDING_PAYMENT` hiện có hoặc yêu cầu hủy đơn cũ. |
| `410` | `REQUEST_EXPIRED` | Yêu cầu giữ chỗ này đã hết hạn. | Đóng màn hình Xác nhận, quay về màn hình Chọn ghế và reload. |
| `422` | `INVALID_SEAT_COUNT` | Số lượng ghế giữ phải từ 1 đến 8 ghế. | Hiển thị Toast thông báo lỗi validation. |
| `422` | `SHOWTIME_SALES_CLOSED` | Suất chiếu đã đóng bán vé hoặc đã bắt đầu chiếu. | Hiển thị Dialog thông báo, đưa người dùng về danh sách suất chiếu. |
| `500` / Net | `NETWORK_ERROR` | Lỗi kết nối mạng. Vui lòng thử lại. | Hiển thị Error Container kèm nút **"Thử lại"** (giữ nguyên `client_request_id` cũ). |

---

## 6. Giao thức Truyền Dữ liệu Màn hình (Activity Extras Contract)

Để đảm bảo kết nối mượt mà từ **T03 (Showtimes)** $\rightarrow$ **T07 (Seat Selection & Booking Confirmation)**:

1. **`ShowtimesActivity` $\rightarrow$ `SeatSelectionActivity`:**
   - Extra Key: `EXTRA_SHOWTIME_ID` (String UUID).
   - `SeatSelectionActivity` đọc `EXTRA_SHOWTIME_ID` và gọi `fetchSeatAvailability(showtime_id)`.

2. **`SeatSelectionActivity` $\rightarrow$ `BookingConfirmationActivity`:**
   - Extra Keys:
     - `EXTRA_BOOKING_ID` (String UUID) — Định danh đơn `PENDING_PAYMENT`.
     - `EXTRA_SHOWTIME_ID` (String UUID) — Định danh suất chiếu.
   - `BookingConfirmationActivity` đọc `EXTRA_BOOKING_ID` và gọi `get_booking_hold_status(p_booking_id)` để khởi tạo đồng hồ đếm ngược và kiểm tra thông tin đơn hàng.

---

## 7. Các Điểm Phụ thuộc Cần Backend Hỗ trợ Thêm (Open Dependencies)

1. **Hỗ trợ cờ `is_my_hold` trong API ma trận ghế:**
   - *Vấn đề:* View `seat_availability` hiện tại chỉ trả về `display_state = 'HELD'` chung, không phân biệt được ghế do chính người dùng hiện tại giữ hay do người khác giữ.
   - *Đề xuất:* Đề nghị Backend hỗ trợ cờ `is_my_hold` trong endpoint đọc ma trận ghế hoặc RPC kiểm tra để Android có thể tô màu xanh lá (`HELD_BY_ME`) cho ghế của chính mình khi người dùng quay lại màn hình chọn ghế.
2. **Thống nhất Mã Lỗi HTTP Status:**
   - *Đề xuất:* Đề nghị Backend đảm bảo các lỗi tranh chấp ghế (`SEATS_UNAVAILABLE`) luôn trả về đúng HTTP Status `409 Conflict` kèm JSON Error Envelope đầy đủ `code`, `message`, và `conflict_seat_ids`.

---

## 8. Trạng thái Bàn giao & Bước Tiếp theo

- **Đã hoàn tất 100% tài liệu Android Integration Planning cho Task T06** theo đúng chỉ đạo C01, C05, C08 và Backend Contract v1.0.0.
- **Tùy chọn dừng:** Dừng lại tại Task T06, **KHÔNG triển khai mã nguồn cho Task T07 hay T08**.
