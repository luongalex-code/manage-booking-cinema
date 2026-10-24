# Báo cáo Triển khai Cục bộ Task T07 — Android Seat Selection & Booking Confirmation (LOCAL DEVELOPMENT)

**Dự án:** CineApp  
**Mô-đun:** Task T07 — Chọn ghế & Xác nhận đơn hàng (Seat Selection & Booking Confirmation)  
**Phụ trách:** Android UI & Presentation Layer  
**Trạng thái Bàn giao:** `LOCAL_BUILD_PASSED_PENDING_BACKEND_VERIFICATION`  
**Ngày cập nhật:** 24/10/2026 (Asia/Bangkok)  

---

## 1. Tóm tắt Kết quả Thực hiện & Kết quả Gradle Build

- **Gradle Local Build Result:** `BUILD_SUCCESSFUL` (`app:assembleDebug` biên dịch thành công 100%, 0 lỗi syntax/resource).
- **Hợp đồng API Tham chiếu:** Backend Contract v1.0.0 Revision 4.
- **Trạng thái Triển khai:** Hoàn tất 100% mã nguồn Java/XML phía Android cho toàn bộ luồng chọn ghế, giữ ghế nguyên tử, xem thông tin đơn `PENDING_PAYMENT`, đồng hồ đếm ngược và giải phóng ghế.

---

## 2. Danh sách File đã Tạo mới & Chỉnh sửa

| File | Hành động | Mục đích & Mô tả Chức năng |
| :--- | :--- | :--- |
| `data/dto/SeatAvailabilityDTO.java` | **Tạo mới** | DTO Dữ liệu ma trận ghế công khai từ view `seat_availability`. |
| `data/dto/HoldBookingRequestDTO.java` | **Tạo mới** | DTO Payload gửi RPC `hold_seats_and_create_booking`. |
| `data/dto/BookingSeatDTO.java` | **Tạo mới** | DTO Thông tin chi tiết ghế trong đơn đặt vé. |
| `data/dto/HoldBookingResponseDTO.java` | **Tạo mới** | DTO Phản hồi kết quả giữ ghế nguyên tử & tạo đơn `PENDING_PAYMENT`. |
| `data/dto/BookingHoldStatusDTO.java` | **Tạo mới** | DTO Trạng thái đếm ngược đơn giữ chỗ cho màn hình xác nhận. |
| `data/dto/ReleaseHoldResponseDTO.java` | **Tạo mới** | DTO Kết quả giải phóng ghế. |
| `data/dto/PostgrestErrorEnvelope.java` | **Tạo mới** | DTO Parse JSON Error Envelope chuẩn PostgREST (`PTxyz`). |
| `repository/HoldBookingError.java` | **Tạo mới** | Lớp đối tượng chứa thông tin lỗi chuyên biệt cho nghiệp vụ giữ ghế. |
| `repository/HoldBookingCallback.java` | **Tạo mới** | Interface Callback duy nhất cho lệnh giữ ghế nguyên tử. |
| `network/BookingApi.java` | **Tạo mới** | Interface Retrofit khai báo các RPC endpoint T06/T07. |
| `repository/BookingRepository.java` | **Tạo mới** | Repository xử lý gọi API, parse error envelope, retry với backoff cho deadlock. |
| `repository/ShowtimeRepository.java` | Chỉnh sửa | Bổ sung `getShowtimeById()` để lấy chi tiết suất chiếu cho màn chọn ghế. |
| `ui/booking/SeatSelectionViewModel.java` | **Tạo mới** | ViewModel quản lý chọn/bỏ chọn ghế, giữ ghế nguyên tử, idempotency key. |
| `ui/booking/SeatSelectionActivity.java` | **Tạo mới** | Activity vẽ ma trận sơ đồ ghế, trạng thái `AVAILABLE`, `HELD_BY_ME`, `BOOKED`. |
| `ui/booking/BookingConfirmationViewModel.java` | **Tạo mới** | ViewModel quản lý đọc trạng thái đơn `PENDING_PAYMENT`, giải phóng ghế. |
| `ui/booking/BookingConfirmationActivity.java` | **Tạo mới** | Activity hiển thị đếm ngược Monotonic Timer, chi tiết đơn, nút hủy/giải phóng ghế. |
| `ui/showtimes/ShowtimesActivity.java` | Chỉnh sửa | Mở `SeatSelectionActivity` khi chọn suất chiếu và bấm nút "CHỌN GHẾ". |
| `res/layout/activity_seat_selection.xml` | Chỉnh sửa | Bổ sung `seatSelectionRoot` cho insets. |
| `res/layout/activity_booking_confirmation.xml` | Chỉnh sửa | Bổ sung `bookingConfirmationRoot` cho insets. |
| `AndroidManifest.xml` | Chỉnh sửa | Khai báo `SeatSelectionActivity` và `BookingConfirmationActivity`. |
| `agent-review/reports/T07_LOCAL_IMPLEMENTATION_REPORT.md` | **Tạo mới** | Báo cáo chi tiết kết quả triển khai cục bộ Task T07. |

---

## 3. Bảng Kiểm Tra Tính Năng (Feature Implementation Matrix)

| Tên Tính năng | Trạng thái Code | Kiểm thử Build Local | Kiểm thử Server Live | Ghi chú & Chi tiết Kỹ thuật |
| :--- | :--- | :--- | :--- | :--- |
| **Chuyển màn từ T03 `ShowtimesActivity`** | `CODE_COMPLETE` | `PASSED` | `PENDING_SERVER` | Truyền `EXTRA_SHOWTIME_ID` sang `SeatSelectionActivity`. |
| **Vẽ ma trận ghế & Hạng ghế STANDARD/VIP** | `CODE_COMPLETE` | `PASSED` | `PENDING_SERVER` | Nhóm theo `rowLabel` và tạo views ghế động. |
| **Trạng thái AVAILABLE, BOOKED, BLOCKED** | `CODE_COMPLETE` | `PASSED` | `PENDING_SERVER` | Map trực tiếp từ `display_state` của `seat_availability`. |
| **Nhận diện ghế `HELD_BY_ME` (UI-only)** | `CODE_COMPLETE` | `PASSED` | `PENDING_SERVER` | So khớp `seat_id` với mảng từ `get_my_active_hold_seats`. |
| **Chọn/Bỏ chọn ghế & Giới hạn tối đa 8 ghế** | `CODE_COMPLETE` | `PASSED` | `N/A (Client)` | Kiểm tra local không vượt quá `MAX_SEATS_PER_HOLD = 8`. |
| **Tính đơn giá & Tổng tiền tạm tính** | `CODE_COMPLETE` | `PASSED` | `N/A (Client)` | Hiển thị giá tạm tính phía client trước khi giữ. |
| **Giữ ghế nguyên tử (`hold_seats_and_create_booking`)** | `CODE_COMPLETE` | `PASSED` | `PENDING_SERVER` | Gọi RPC nguyên tử kèm `p_client_request_id` idempotency. |
| **Hiển thị đơn `PENDING_PAYMENT` & Chi tiết** | `CODE_COMPLETE` | `PASSED` | `PENDING_SERVER` | `BookingConfirmationActivity` hiển thị đơn hàng PENDING. |
| **Monotonic Countdown Timer** | `CODE_COMPLETE` | `PASSED` | `PENDING_SERVER` | Tính từ `server_time` và `expires_at` qua `elapsedRealtime()`. |
| **Chủ động Giải phóng ghế (`release_seat_hold`)** | `CODE_COMPLETE` | `PASSED` | `PENDING_SERVER` | Gọi RPC giải phóng ghế khi bấm nút Quay lại / Hủy đơn. |
| **Xử lý Lỗi & Parsing PostgREST Envelope** | `CODE_COMPLETE` | `PASSED` | `PENDING_SERVER` | Parse `PTxyz`, `hint` Tiếng Việt, `conflict_seat_ids`. |
| **Retry với Backoff cho Deadlock (`40P01`/`55P03`)** | `CODE_COMPLETE` | `PASSED` | `PENDING_SERVER` | Tự động thử lại tối đa 3 lần với cùng `client_request_id`. |

---

## 4. Các Endpoint Backend Đang Chờ Kiểm thử Server Live (Awaiting Backend Deployment)

Mã nguồn Android đã hoàn tất 100% nhưng chưa thể thực thi End-to-End thực tế do các RPC sau đây trên Supabase Live chưa qua đợt kiểm thử runtime verification T06B:

1. `POST /rest/v1/rpc/hold_seats_and_create_booking` (Lệnh RPC giữ ghế nguyên tử & tạo đơn PENDING_PAYMENT).
2. `POST /rest/v1/rpc/get_my_active_hold_seats` (Lệnh RPC lấy danh sách ghế đang giữ của tôi).
3. `GET /rest/v1/rpc/get_booking_hold_status` (Lệnh RPC đọc trạng thái đếm ngược đơn giữ chỗ).
4. `POST /rest/v1/rpc/release_seat_hold` (Lệnh RPC chủ động giải phóng ghế).

---

## 5. Công việc Cần thiết để Hoàn tất Nghiệm thu T07 Bán kết (Final T07 Acceptance)

1. Backend triển khai các hàm RPC nêu trên lên môi trường Supabase Test/Dev và chạy bộ kiểm thử runtime T06B verification.
2. Tiến hành chạy ứng dụng Android thực tế trên thiết bị/emulator để xác minh End-to-End luồng giữ ghế, hiển thị đếm ngược đếm đùi thời gian thực và xử lý xung đột 2 người chọn cùng ghế (`SEATS_UNAVAILABLE`).
3. Chuyển trạng thái task sang `ACCEPTED` sau khi nhận evidence chạy live thành công.

---

**XÁC NHẬN:** T07 đã hoàn tất giai đoạn **LOCAL DEVELOPMENT** thành công. Dự án dừng lại ở mốc này, **KHÔNG triển khai mã nguồn cho Task T08 hay Payment**.
