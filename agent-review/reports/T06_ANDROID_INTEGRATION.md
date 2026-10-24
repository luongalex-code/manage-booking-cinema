# Báo cáo Lập Kế hoạch Tích hợp Android (Android Integration Planning) — Task T06

**Dự án:** CineApp  
**Mô-đun:** Task T06 — Android Integration Planning cho Chọn ghế & Đặt đơn (Seat Selection & Booking Integration)  
**Phụ trách:** Android UI & Presentation Layer (R2-05/RC05 & R2-08/RC08)  
**Hợp đồng API Tham chiếu:** Backend Contract v1.0.0 Revision 4 (`agent-review/reports/T06_BACKEND_CONTRACT.md`)  
**Ngày cập nhật:** 23/10/2026 (Asia/Bangkok)  

> [!IMPORTANT]
> **Tuyên bố Phạm vi & Giới hạn Kiểm chứng (Scope & Verification Guardrails):**
> - Tài liệu này là **Đặc tả Kế hoạch Tích hợp Android (Android Integration Specification)** được đồng bộ 100% với **Backend Contract v1.0.0 Revision 4** mới nhất và chỉ đạo khắc phục **R2-05/RC05** và **R2-08/RC08** từ `T06_REVIEW.md`.
> - **Chưa triển khai Task T07:** Không chỉnh sửa Activity, ViewModel, Repository, SessionManager, XML layout hay Database.
> - **Không tạo dữ liệu giả:** Không tạo dữ liệu ghế, booking, giá tiền hay QR code giả.
> - **RUNTIME_NOT_TESTED:** Chưa thực hiện kiểm thử runtime, build APK hay gọi API live.

---

## 1. Đồng bộ API Contract v1.0.0 Revision 4 & Bảng Ánh xạ DTO (RC01 - CLOSED)

Căn cứ theo Backend Contract v1.0.0 Revision 4, Android loại bỏ hoàn toàn thiết kế giữ ghế hai bước cũ (`hold_seats` riêng + `create_booking` riêng) và chuyển sang **Cơ chế Nguyên tử Gộp (Atomic Unified Operation)**.

### **1.1. Bảng Ánh xạ Endpoint Contract v1.0.0 Revision 4**

| Chức năng Android | Endpoint Path PostgREST | HTTP Method | Quyền | Request Parameters / Payload | Response Object DTO |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **1. Đọc sơ đồ ma trận ghế** | `/rest/v1/seat_availability` | `GET` | `anon`, `authenticated` | `showtime_id=eq.<UUID>&order=row_label.asc,seat_number.asc` | `List<SeatAvailabilityDTO>` |
| **2. Lấy ghế đang giữ của tôi** | `/rest/v1/rpc/get_my_active_hold_seats` | `POST` | `authenticated` | `{"p_showtime_id": "<UUID>"}` | `List<UUID>` (Mảng UUID ghế đang HELD bởi `auth.uid()`) |
| **3. Giữ ghế & Tạo đơn PENDING** | `/rest/v1/rpc/hold_seats_and_create_booking` | `POST` | `authenticated` | `{"p_showtime_id": UUID, "p_seat_ids": UUID[], "p_client_request_id": UUID}` | `HoldBookingResponseDTO` |
| **4. Kiểm tra trạng thái đơn giữ** | `/rest/v1/rpc/get_booking_hold_status` | `GET` | `authenticated` | `p_booking_id=<UUID>` | `BookingHoldStatusDTO` |
| **5. Chủ động giải phóng ghế** | `/rest/v1/rpc/release_seat_hold` | `POST` | `authenticated` | `{"p_booking_id": UUID}` | `ReleaseHoldResponseDTO` |

---

### **1.2. Bảng Quy chuẩn Tên Trường (Field Name) & Enum Mappings**

| Lớp DTO / Model Android | Tên trường JSON Server | Kiểu dữ liệu Java | Enum / Giá trị Hợp lệ | Ghi chú & Quy tắc Mẫu |
| :--- | :--- | :--- | :--- | :--- |
| **SeatAvailabilityDTO** | `seat_id` | `String` (UUID) | UUID hợp lệ | Định danh duy nhất ô ghế |
| | `seat_code` | `String` | "A1", "F12"... | Mã hiển thị ghế |
| | `seat_category` | `String` | `STANDARD`, `VIP` | **Tuyệt đối không dùng `SWEETBOX`** (Schema chưa hỗ trợ) |
| | `display_state` | `String` | `AVAILABLE`, `HELD`, `BOOKED`, `BLOCKED` | Trạng thái hiển thị chung từ View |
| **HoldBookingResponseDTO** | `booking_id` | `String` (UUID) | UUID đơn đặt vé | **Khóa chính đại diện cho đơn PENDING_PAYMENT** |
| | `booking_code` | `String` | "CIN-8F3B2A11..." | Mã đơn hàng công khai |
| | `status` | `String` | `PENDING_PAYMENT` | Trạng thái mặc định khi vừa giữ ghế |
| | `currency` | `String` | "VND" | Đơn vị tiền tệ |
| | `subtotal_vnd` | `Long` | BIGINT (> 0) | Tổng tiền gốc |
| | `discount_vnd` | `Long` | BIGINT ($\ge 0$) | Số tiền giảm giá |
| | `total_vnd` | `Long` | BIGINT (> 0) | **Tổng tiền phải thanh toán chính thức** |
| | `expires_at` | `String` | TIMESTAMPTZ (ISO-8601) | Mốc thời gian hết hạn đơn |
| | `server_time` | `String` | TIMESTAMPTZ (ISO-8601) | Đồng hồ server tại thời điểm xử lý |
| | `hold_duration_seconds` | `Integer` | 600 (10 phút) | Thời lượng đếm ngược |
| | `seats` | `List<BookingSeatDTO>` | List DTOs | Danh sách các ghế được giữ |
| | `idempotent_replayed` | `Boolean` | `true` / `false` | Cờ báo request replay từ cache |

---

### **1.3. Cơ chế Khôi phục Hiển thị Ghế Của Tôi (`HELD_BY_ME`)**
- View `seat_availability` bảo vệ quyền riêng tư nên chỉ trả về `display_state = 'HELD'` chung, không tiết lộ `user_id` hay `booking_id`.
- **Giải pháp kết hợp phía Android Client:**
  1. Gọi `GET /seat_availability?showtime_id=eq.<UUID>` $\rightarrow$ Nhận danh sách ghế với `display_state`.
  2. Gọi `POST /rpc/get_my_active_hold_seats` với `{"p_showtime_id": "<UUID>"}` $\rightarrow$ Nhận mảng `myHeldSeatIds` (List<UUID>) đại diện cho các ghế thuộc về đơn `PENDING_PAYMENT` còn hiệu lực của `auth.uid()`.
  3. **Quy tắc render UI:**
     - Nếu `display_state == 'AVAILABLE'` $\rightarrow$ Render màu ghế trống (Green/White outline).
     - Nếu `display_state == 'BOOKED'` hoặc `'BLOCKED'` $\rightarrow$ Render màu ghế đã bán/khóa (Gray/Disabled).
     - Nếu `display_state == 'HELD'`:
       - Nếu `seat_id` nằm trong danh sách `myHeldSeatIds` $\rightarrow$ Render trạng thái **`HELD_BY_ME`** (Highlight màu xanh đậm đang giữ).
       - Ngược lại $\rightarrow$ Render trạng thái **`HELD_BY_OTHER`** (Màu xám nhạt / Khóa bởi người khác).

---

## 2. Luồng UI Màn hình & Ranh giới Thanh toán (RC01 & RC07 - CLOSED)

- **Đơn gộp nguyên tử (`hold_seats_and_create_booking`):** Khi chọn ghế và bấm "TIẾP TỤC", Android gửi 1 request RPC duy nhất. Server giữ ghế và tạo đơn `PENDING_PAYMENT` đồng thời.
- **Ranh giới Task T07:** Sau khi giữ ghế thành công, Android chuyển sang `BookingConfirmationActivity` hiển thị đếm ngược và thông tin đơn chờ thanh toán. **T07 dừng tại `PENDING_PAYMENT`, tuyệt đối không tạo payment giả hay phát hành vé giả.**
- **Ranh giới Task T08:** `T08` trong [`PLAN.md`](file:///C:/Users/luongtrieudi/AndroidStudioProjects/project_final_cinema/agent-review/PLAN.md) là task dành cho **"Integration, Regression & Demo Preparation"**, KHÔNG phải task thanh toán. Thanh toán thật và phát hành vé `tickets` (`ISSUED`) thuộc Backlog riêng biệt sau tích hợp.

---

## 3. Cấu trúc Lỗi Envelope, Callback & Ma trận Lỗi Chuẩn hóa (R2-05 / RC05)

### **3.1. Đồng bộ Callback Phía Android Repository (R2-05)**
Để phù hợp với thiết kế của Backend Contract v1.0.0 Revision 4, Android Repository cho Task T07 sẽ sử dụng duy nhất giao thức Callback chuyên dụng:

```java
package com.example.project_final_cinema.repository;

import com.example.project_final_cinema.data.dto.HoldBookingResponseDTO;
import java.util.List;

// Callback duy nhất đồng bộ với Backend Baseline
public interface HoldBookingCallback {
    void onSuccess(HoldBookingResponseDTO data);
    void onError(HoldBookingError error);
}

// Đối tượng chứa thông tin lỗi chuyên biệt cho nghiệp vụ Giữ ghế
public class HoldBookingError {
    private final int httpStatus;
    private final String domainCode;           // Mã lỗi domain (ví dụ: SEATS_UNAVAILABLE, INVALID_SHOWTIME...)
    private final String userMessage;          // Chuỗi hiển thị tiếng Việt trích xuất từ "hint"
    private final List<String> conflictSeatIds; // Mảng UUID ghế trùng trích xuất từ "details"
    private final boolean isRetryable;         // true nếu là timeout mạng hoặc SQLSTATE 40P01 / 55P03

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

> [!NOTE]
> **Loại bỏ thiết kế không thuộc baseline (R2-05):**
> 1. Đã loại bỏ hoàn toàn các thiết kế `HoldSeatResult` hoặc `callback.onResult(HoldSeatResult...)` không thuộc baseline contract.
> 2. Không mở rộng hoặc thêm overload 4 tham số vào lớp `ApiResult.java` hiện hữu (bảo toàn 100% lớp `ApiResult.java` của T01-T05). `HoldBookingError` là lớp DTO riêng dành cho giao thức Callback T07.

---

### **3.2. Cấu trúc PostgREST Error Envelope & Quy trình Parsing (R2-05)**
- Server PostgREST trả về lỗi HTTP với JSON Payload:
  ```json
  {
    "code": "PT409",
    "message": "SEATS_UNAVAILABLE",
    "hint": "Một hoặc nhiều ghế vừa được người khác giữ hoặc đã bán.",
    "details": "{\"conflict_seat_ids\": [\"12a3b4c5-67d8-90ef-ab12-34cd56ef7891\"]}"
  }
  ```
- **Quy trình Parsing tại Repository:**
  - `code`: Chứa mã SQLSTATE (ví dụ `PT409`, `PT401`, `PT422`). **Không giả định Domain Code nằm ở top-level `code`.**
  - `message`: Chứa Domain Error Code chính thức (`SEATS_UNAVAILABLE`, `INVALID_SHOWTIME`, `PRICING_NOT_CONFIGURED`...).
  - `hint`: Trích xuất thành `userMessage` để hiển thị trên UI Toast/Dialog.
  - `details`: Parse chuỗi JSON string để trích xuất `conflict_seat_ids` (nếu có).

---

### **3.3. Xử lý Lỗi Retryable & SQLSTATE `40P01` / `55P03` (R2-05)**
1. **Phân biệt HTTP 500 với Lỗi Tranh chấp Tạm thời:**
   - PostgREST mặc định ánh xạ các ngoại lệ PostgreSQL nội bộ như `40P01` (`deadlock_detected`) và `55P03` (`lock_not_available`) thành **HTTP 500 Internal Server Error** (không chuyển thành HTTP 409 hay `DEADLOCK_DETECTED` ở top-level).
   - `55P03` cũng có thể mang message `RESOURCE_SET_CHANGED` từ closure recheck RC03; retry theo code, cùng giới hạn ba lần và original payload, không phụ thuộc message lock timeout.
   - Android Repository **tuyệt đối không đánh đồng mọi HTTP 500 là Deadlock**.
2. **Quy tắc xác định `isRetryable = true`:**
   - Bắt được ngoại lệ timeout mạng (`SocketTimeoutException`, `TimeoutException`, HTTP 408, HTTP 504), HOẶC
   - Nhận HTTP 500 và parse được trường `code == "40P01"` hoặc `code == "55P03"` trong JSON body.
   - Mọi mã HTTP 500 khác (như `INVENTORY_UPDATE_MISMATCH`) có `isRetryable = false`.
3. **Thao tác khi Lỗi Retryable (`isRetryable == true`):**
   - Repository tự động gửi lại request với **chính xác `client_request_id` cũ và cùng original payload** (`p_showtime_id`, `p_seat_ids`). Thử lại tối đa 3 lần với exponential backoff (50ms, 150ms, 300ms).

---

### **3.4. Bảng Ánh xạ Lỗi Toàn diện Đồng bộ (Domain Error Matrix - R2-05)**

| HTTP Status | PostgREST `code` | Domain Code (`message`) | Message Tiếng Việt (`hint`) | Metadata (`details`) | Phân loại & Hành vi Client |
| :--- | :--- | :--- | :--- | :--- | :--- |
| `401` | `PT401` | `AUTH_REQUIRED` | Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại. | `null` | JWT hết hạn. Gọi `SessionManager.clearSession()`, chuyển sang LoginActivity. |
| `403` | `PT403` | `NOT_BOOKING_OWNER` | Bạn không có quyền truy cập hoặc thao tác trên đơn hàng này. | `{"booking_id":"..."}` | Người dùng B cố ý thao tác đơn của người dùng A. |
| `400` | `PT400` | `INVALID_SHOWTIME` | Mã suất chiếu (showtime_id) không được để trống. | `null` | `p_showtime_id` null hoặc sai định dạng UUID. |
| `400` | `PT400` | `INVALID_IDEMPOTENCY_KEY` | Khóa yêu cầu không hợp lệ. | `null` | `p_client_request_id` null hoặc sai định dạng UUID. |
| `400` | `PT400` | `INVALID_SEAT_COUNT` | Số lượng ghế giữ phải từ 1 đến 8 ghế. | `{"provided_count": 0}` | Mảng ghế rỗng hoặc vượt quá 8 ghế. |
| `400` | `PT400` | `DUPLICATE_SEATS_REQUESTED` | Danh sách ghế yêu cầu chứa ghế trùng lặp. | `null` | Mảng `p_seat_ids` gửi lên chứa các UUID trùng nhau. |
| `404` | `PT404` | `SHOWTIME_NOT_FOUND` | Không tìm thấy suất chiếu yêu cầu hoặc đã ngừng chiếu. | `{"showtime_id":"..."}` | Suất chiếu không tồn tại trong hệ thống. |
| `404` | `PT404` | `BOOKING_NOT_FOUND` | Không tìm thấy thông tin đơn đặt vé. | `{"booking_id":"..."}` | Đơn đặt vé không tồn tại khi tra cứu hoặc hủy. |
| `409` | `PT409` | `SEATS_UNAVAILABLE` | Một hoặc nhiều ghế bạn chọn vừa được người khác giữ hoặc đã bán. | `{"conflict_seat_ids":["..."]}` | Ghế bị tranh chấp. **Tô đỏ ghế trùng**, reload ma trận ghế, chọn lại. |
| `409` | `PT409` | `IDEMPOTENCY_PAYLOAD_MISMATCH` | Khóa yêu cầu đã được sử dụng cho một suất chiếu hoặc tập ghế khác. | `{"existing_booking_id":"..."}` | Cùng `client_request_id` nhưng đổi showtime hoặc tập ghế. Sinh key mới. |
| `409` | `PT409` | `ACTIVE_BOOKING_EXISTS` | Bạn đang có một đơn giữ chỗ khác chưa hoàn tất. | `{"active_booking_id":"..."}` | Vi phạm chính sách 1 đơn pending (nếu bật). Hiển thị dialog mở đơn cũ. |
| `409` | `PT409` | `BOOKING_ALREADY_CONFIRMED` | Đơn đặt vé này đã được thanh toán hoàn tất thành công. | `{"booking_id":"..."}` | Replay đơn đã ở trạng thái `CONFIRMED`. Thông báo đơn đã hoàn thành. |
| `409` | `PT409` | `BOOKING_ALREADY_TERMINAL` | Đơn hàng không ở trạng thái chờ thanh toán, không thể thao tác. | `{"status":"CANCELLED"}` | Cố giải phóng đơn đã hủy hoặc đã kết thúc. |
| `410` | `PT410` | `REQUEST_EXPIRED` | Yêu cầu giữ chỗ này đã hết hạn hoặc bị hủy. Vui lòng tạo yêu cầu mới. | `{"booking_id":"..."}` | Replay đơn PENDING_PAYMENT đã quá hạn. |
| `422` | `PT422` | `SHOWTIME_SALES_CLOSED` | Suất chiếu đã đóng bán vé hoặc đã bắt đầu chiếu. | `{"starts_at":"..."}` | Ngoài khung giờ bán vé hoặc quá giờ cutoff 15 phút. |
| `422` | `PT422` | `INVALID_SEATS` | Một hoặc nhiều ghế không hợp lệ trong phòng chiếu hoặc không hoạt động. | `{"requested_count":2}` | Ghế sai phòng, ghế hỏng hoặc thiếu kho ghế. **Phân biệt với thiếu giá.** |
| `422` | `PT422` | `PRICING_NOT_CONFIGURED` | Hệ thống chưa cấu hình giá vé cho hạng ghế này. | `{"seat_category":"VIP"}` | **Phân biệt với ghế hỏng:** Ghế vật lý hợp lệ nhưng `showtime_prices` chưa cài đơn giá. |
| `500` | `PT500` | `INVENTORY_UPDATE_MISMATCH` | Lỗi hệ thống: Số lượng ghế được cập nhật không khớp với yêu cầu. | `{"expected": 2}` | Affected row count mismatch sau UPDATE. `isRetryable = false`. |
| `500` | `40P01` | *deadlock_detected* | Hệ thống đang bận do tranh chấp tài nguyên. Đang thử lại... | `null` | Raw PostgreSQL deadlock (`isRetryable = true`, retry với cùng key + payload). |
| `500` | `55P03` | *lock_not_available* | Hệ thống đang bận khóa tài nguyên. Đang thử lại... | `null` | Lock timeout hoặc `RESOURCE_SET_CHANGED` yêu cầu rollback/restart (`isRetryable = true`, retry cùng key + payload). |

---

## 4. Kế hoạch Lưu trữ, Phục hồi Tiến trình & Quy tắc Đổi Ghế (R2-08 / RC08)

> [!IMPORTANT]
> **Tuyên bố về Cơ chế Lưu trữ Booking Intent:**  
> Cơ chế lưu và khôi phục tiến trình đặt vé dưới đây là **Kế hoạch Thiết kế dành riêng cho Task T07 tương lai**. Hiện tại lớp `SessionManager.java` chưa có các hàm này và **không thực hiện sửa đổi code ở Task T06**.

### **4.1. Cấu trúc Record Lưu trữ Đơn giữ chỗ Tạm thời (`BookingIntentRecord`)**
Để phục hồi chính xác tiến trình sau sự cố (mất mạng, app crash, kill process) hoặc replay khi mất response đầu tiên, Android cần lưu trữ một Record tối thiểu trước khi gửi request giữ ghế:
```java
public class BookingIntentRecord {
    public String userId;               // Định danh tài khoản (Lọc cách ly theo user)
    public String clientRequestId;      // UUID Idempotency Key
    public String showtimeId;           // UUID suất chiếu
    public List<String> normalizedSeatIds; // Mảng UUID ghế đã sắp xếp Alphabet
    public String bookingId;            // UUID đơn hàng (Cập nhật ngay khi nhận từ server)
    public String intentStatus;         // INITIATED, HELD_SUCCESS, CANCEL_PENDING
    public long createdRealtimeMs;      // mốc SystemClock.elapsedRealtime() khi bắt đầu
    public String serverTimeIso;        // server_time nhận từ response
    public String expiresAtIso;         // expires_at nhận từ response
}
```

---

### **4.2. Quy tắc Đổi Lựa chọn Ghế & Bảo vệ Record Cũ (R2-08)**
- **Rủi ro:** Khi hold request A đã được gửi và commit thành công trên server nhưng response đầu tiên bị mất (mạng rớt / app crash), client chưa nhận được `booking_id`. Nếu người dùng thay đổi lựa chọn chọn tập ghế mới B mà client **xóa hoặc ghi đè ngay record A**, hệ thống sẽ mất dấu vết của intent A và không bao giờ replay hay giải phóng được đơn A.
- **Quy tắc xử lý bắt buộc (R2-08):**
  1. **Không ghi đè hoặc xóa Record A khi chưa rõ kết quả:**
     Nếu request A đang ở trạng thái `INITIATED` hoặc chưa xác minh được kết quả từ server, Android **tuyệt đối không được xóa hoặc ghi đè record A**.
  2. **Quản lý Record độc lập:**
     Ý định chọn tập ghế mới B bắt buộc phải sinh một `client_request_id` mới hoàn toàn và lưu thành một Record B độc lập (hoặc đưa Record A vào trạng thái chờ xác minh `RECOVERY_PENDING`).
  3. **Phục hồi & Replay Intent A:**
     Khi có mạng trở lại hoặc lên Foreground, phân nhánh theo Record A:
     - **Đã biết booking_id:** gọi `GET get_booking_hold_status(p_booking_id)` để xác minh đơn A.
     - **Chưa biết booking_id:** replay `POST hold_seats_and_create_booking` với đúng `p_client_request_id` A, `p_showtime_id` A và `p_seat_ids = normalizedSeatIds` gốc của A; không lấy selection B. Lưu booking_id khi nhận success hoặc metadata terminal của đúng replay; xử lý terminal error theo matrix.
     - `POST get_my_active_hold_seats(p_showtime_id)` **chỉ render ghế** cùng `GET seat_availability`; không xác định intent thành công/thất bại, không suy booking_id, không dùng để release hoặc xóa record A. Mảng rỗng/trùng ghế không chứng minh kết quả intent A.
     - Lỗi mạng/retry hết lượt hoặc lỗi chưa xác minh terminal: giữ record A để recovery sau; chỉ release khi biết booking_id và người dùng đã yêu cầu hủy.
  4. **Giải phóng dở dang (`CANCEL_PENDING`):**
     Nếu request `release_seat_hold` bị timeout hoặc mất mạng, Android giữ nguyên record A với `intentStatus = CANCEL_PENDING` cho đến khi server xác nhận đơn đã hủy (`status = CANCELLED`) mới xóa record.

---

### **4.3. Quản lý Đăng xuất / Login lại & Bảo mật Dữ liệu**
- Record `BookingIntentRecord` bắt buộc lưu theo chìa khóa cách ly `booking_intent_<user_id>`.
- Khi người dùng Đăng xuất (`logout`), gọi `SessionManager.clearSession()`, xóa sạch toàn bộ `booking_intent` của tài khoản đó.
- Nếu Tài khoản B đăng nhập vào thiết bị, B tuyệt đối không đọc được `booking_id` hay `client_request_id` của Tài khoản A.

---

### **4.4. Nguyên tắc Không Tự động Release Bừa bãi**
- **Mạng mất / Mất kết nối:** **Không gọi `release_seat_hold`** vì thiết bị không thể kết nối tới server.
- **App bị Kill / Crash / Xoay màn hình (`onDestroy`):** **Không gọi `release_seat_hold` trong `onDestroy`**. Xoay màn hình sẽ hủy và tạo lại Activity; nếu gọi release trong `onDestroy` sẽ làm hủy nhầm đơn giữ chỗ của người dùng.
- **Giải phóng duy nhất khi:** Người dùng **chủ động** chọn hành động hủy ("Hủy đặt vé" / "Quay lại chọn ghế"), hoặc để Server tự động giải phóng qua cơ chế đếm ngược 10 phút (TTL Expiry).

---

## 5. Quản lý Thời gian Server, Chống Lệch Đồng hồ & Thông báo Hết hạn (R2-08)

1. **Server là Nguồn Sự thật Duy nhất (Single Source of Truth):**
   - Mốc thời gian hết hạn giữ ghế `expires_at` và thời gian đồng hồ server `server_time` lấy duy nhất từ Response payload từ Server.
   - Client **không sử dụng** `System.currentTimeMillis()` của hệ thống điện thoại.
2. **Thuật toán đếm ngược Monotonic Timer:**
   - **Mốc đếm ngược ban đầu:**
     $$\text{initialRemainingSeconds} = \frac{\text{expires\_at} - \text{server\_time}}{1000}$$
   - **Lưu mốc thời gian thiết bị:**
     $$\text{startRealtime} = \text{SystemClock.elapsedRealtime()}$$
   - **Thời gian còn lại tại mỗi tích tắc:**
     $$\text{currentRemaining} = \text{initialRemainingSeconds} - \left(\frac{\text{SystemClock.elapsedRealtime()} - \text{startRealtime}}{1000}\right)$$
3. **Revalidate khi ứng dụng quay lại Foreground (`onResume`) & Thông báo Hết hạn (R2-08):**
   - Khi `onResume`, đã biết booking_id thì gọi `GET get_booking_hold_status(p_booking_id)`; chưa biết thì replay đúng key + showtime + seat_ids gốc theo 4.2. Timer cục bộ về 0 chỉ dừng UI/chờ revalidation, không tự xóa record.
   - Nếu Server trả về `is_expired == true` hoặc `remaining_seconds == 0`:
     - Dừng đếm ngược, hiển thị `MaterialAlertDialog`: *"Thời gian giữ ghế đã hết hạn. Vui lòng chọn lại ghế."*
     - **Không tự khẳng định trạng thái kho ghế:** UI chỉ thông báo thời gian giữ chỗ của đơn hàng đã hết hạn; **không khẳng định kho ghế trên database chắc chắn đã được cleanup hoặc ghế chắc chắn đang trống** (vì việc cleanup thực tế phụ thuộc vào Server).
     - Xóa bản ghi `BookingIntentRecord` trong máy, đóng màn hình Xác nhận và đưa người dùng về lại màn hình Chọn ghế với sơ đồ làm mới bằng `GET /rest/v1/seat_availability?showtime_id=eq.<UUID>&order=row_label.asc,seat_number.asc` và `POST /rest/v1/rpc/get_my_active_hold_seats` với `p_showtime_id` tương ứng. Chỉ xóa record sau expiry được server xác minh của đúng intent; `CANCEL_PENDING` tiếp tục giữ theo 4.2 đến khi server xác nhận hủy, không suy trạng thái hủy từ timer/sơ đồ ghế.

---

## 6. Giao thức Truyền Dữ liệu Màn hình (Activity Extras Contract)

1. **`ShowtimesActivity` $\rightarrow$ `SeatSelectionActivity`:** Extra Key `EXTRA_SHOWTIME_ID` (String UUID).
2. **`SeatSelectionActivity` $\rightarrow$ `BookingConfirmationActivity`:** Extra Keys `EXTRA_BOOKING_ID` (String UUID) và `EXTRA_SHOWTIME_ID` (String UUID).

---

## 7. Các Điểm Phụ thuộc Cần Backend Hỗ trợ Thêm (Open Dependencies)

1. **Đồng bộ mã lỗi PostgREST `PTxyz`:** Đảm bảo Backend trả về đúng JSON Error Envelope với `code` = `PT409`, `message` = `SEATS_UNAVAILABLE`, `hint` = Tiếng Việt và `details` chứa JSON `conflict_seat_ids`.
2. **Đồng bộ RPC `get_my_active_hold_seats`:** Đảm bảo RPC này trả về mảng UUID ghế đang thuộc đơn `PENDING_PAYMENT` của `auth.uid()` để Android phân biệt `HELD_BY_ME` an toàn.

---

## 8. Trạng thái Bàn giao & Bước Tiếp theo

- **Đã hoàn thành 100% tài liệu Android Integration Planning cho Task T06** theo đúng các chỉ đạo **R2-05/RC05** và **R2-08/RC08** cùng Backend Contract v1.0.0 Revision 4.
- **RUNTIME_NOT_TESTED.** Chỉ sửa tài liệu và re-review RC03/RC08; **không bắt đầu T06B hoặc T07**.
