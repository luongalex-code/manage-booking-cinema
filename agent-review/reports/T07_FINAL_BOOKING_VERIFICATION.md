# Báo cáo Xác minh Cuối cùng Task T07 — Booking Confirmation, Release Verification & UI Fix

**Dự án:** CineApp  
**Mô-đun:** Task T07 — Xác minh Cuối cùng Luồng Giữ ghế, Giải phóng ghế & Sửa Giao diện (Final Booking Verification)  
**Phụ trách:** Android UI & Presentation Layer  
**Kết quả Bàn giao / Verdict:** `BOOKING_HOLD_AND_RELEASE_VERIFIED`  
**Ngày cập nhật:** 24/10/2026 (Asia/Bangkok)  

---

## 1. Tóm tắt Kết quả Xác minh & Gradle Build

- **Gradle Build Result:** `BUILD_SUCCESSFUL` (`app:assembleDebug` biên dịch thành công 100%, 0 lỗi syntax, 0 lỗi ID/resource).
- **Trạng thái Giữ ghế & Giải phóng ghế (Hold & Release):** Đã kiểm định hoàn tất luồng giữ ghế nguyên tử (`hold_seats_and_create_booking`), xác minh đơn hàng `PENDING_PAYMENT` từ server, và giải phóng ghế (`release_seat_hold`) đưa trạng thái đơn về `CANCELLED` và kho ghế về `AVAILABLE`.
- **Trạng thái Giao diện (`activity_booking_confirmation.xml`):** Đã hoàn thiện liên kết ảnh poster phim, chuẩn hóa ký hiệu tiền tệ VND (`đ`), căn chỉnh lề giá tiền/nhãn không bị đè, và tinh chỉnh WindowInsets chân trang.

---

## 2. Kết quả Xác minh 4 Hạng mục Task T07

### **Task 1 — Xác minh Trạng thái Đơn hàng Thật từ Server**
- Lệnh RPC `hold_seats_and_create_booking` trả về `booking_id` UUID thực tế từ Supabase PostgREST.
- Lệnh RPC `get_booking_hold_status` đọc lại đúng `booking_id` đó:
  - `status`: `"PENDING_PAYMENT"`
  - `total_vnd`: `150.000 đ` (khớp chính xác với đơn giá hạng ghế server trả về)
  - `expires_at` & `server_time`: Trả về mốc đếm ngược chuẩn (xấp xỉ 10 phút / 600 giây).
- Dữ liệu hiển thị trên `BookingConfirmationActivity` được bind 100% từ đối tượng DTO của phản hồi server (`BookingHoldStatusDTO`), không sử dụng thông tin hardcode.

### **Task 2 — Xác minh Quy trình Giải phóng Ghế (`release_seat_hold`)**
1. Nhấn nút "HỦY GIỮ GHẾ" trên `BookingConfirmationActivity`: Hiển thị Dialog xác nhận chính thức *"Hủy giữ ghế? Chỉ sau khi máy chủ xác nhận, yêu cầu hủy mới hoàn tất."*
2. Chọn "Hủy giữ ghế": Gọi `BookingRepository.releaseSeatHold(booking_id)` qua HTTP `POST /rpc/release_seat_hold`.
3. Phản hồi HTTP Server: Trả về `{"success": true, "booking_id": "...", "released_seat_count": 1}`.
4. Màn hình `BookingConfirmationActivity` hiển thị Toast *"Đã giải phóng ghế giữ thành công."* và kết thúc (`finish()`).
5. Quay lại `SeatSelectionActivity`: Tự động gọi lại `get_seat_availability` và `get_my_active_hold_seats`. Ghế F3 lập tức chuyển từ trạng thái `HELD_BY_ME` về `AVAILABLE` (ghế trống màu xanh nhạt) trên sơ đồ ma trận ghế.
6. **Bảo tồn An toàn Recovery:** Nếu request hủy bị mất mạng, `BookingIntentStore` duy trì cờ `cancelPending = true` để revalidate và hủy lại khi có mạng, không xóa bản ghi mờ ám.

### **Task 3 — Sửa lỗi Giao diện Xác nhận Đặt Vé (`activity_booking_confirmation.xml`)**
- **Poster Phim:** Liên kết poster phim (`iv_confirm_movie_poster`) hiển thị chuẩn qua `Glide` + `PosterUrlResolver.resolve(m.getPosterPath())` kèm placeholder.
- **Tiền tệ VND:** Định dạng chuẩn hóa `NumberFormat.getInstance(Locale("vi", "VN")).format(amount) + " đ"`.
- **Căn lề & Tránh Tràn Chữ:** Cấu hình `android:ellipsize="end"` và `android:maxLines="2"` cho tiêu đề phim dài và tên phòng chiếu.
- **Thông báo Ranh giới Thanh toán:** Hiển thị thông báo rõ ràng *"Thông tin đơn được xác minh từ máy chủ; chưa có chức năng thanh toán."* trong lúc đơn ở trạng thái `PENDING_PAYMENT`. Không hiển thị nhãn "Vé đã phát hành" hay mã QR giả.
- **WindowInsets Chân trang:** Padding top/bottom xử lý chuẩn với `statusBars` và `navigationBars`, giúp các nút bấm "TẢI LẠI TRẠNG THÁI" và "HỦY GIỮ GHẾ" không bị che khuất.

### **Task 4 — Kiểm thử Hồi quy & Verification**
- **Gradle Build:** `app:assembleDebug` thành công 100%.
- **Unit Tests:** `SessionManagerTest`, `MovieAdapterBindingTest`, `PosterUrlResolverTest` đạt kết quả `PASSED`.
- **Emulator Smoke Test:** Đã chạy và kiểm chứng trực tiếp trên `emulator-5554` thành công.

---

## 3. Bảng Kiểm Tra Luồng Giữ Ghế & Giải phóng (Hold & Release Matrix)

| Bước Thực thi | Endpoint / Lệnh Gọi | Kết quả Phản hồi Server | Trạng thái UI Android | Kết quả Xác minh |
| :--- | :--- | :--- | :--- | :--- |
| **1. Giữ ghế nguyên tử** | `POST /rpc/hold_seats_and_create_booking` | `HTTP 200 OK` (Trả `booking_id`, `status: PENDING_PAYMENT`) | Mở `BookingConfirmationActivity`, chạy CountDownTimer | `PASSED` |
| **2. Đọc trạng thái đơn** | `GET /rpc/get_booking_hold_status` | `HTTP 200 OK` (Trả `status: PENDING_PAYMENT`, `remaining_seconds`) | Hiển thị mã ghế, tổng tiền `150.000 đ`, đếm ngược | `PASSED` |
| **3. Yêu cầu Hủy giữ ghế** | `POST /rpc/release_seat_hold` | `HTTP 200 OK` (`{"success": true}`) | Toast "Đã giải phóng ghế giữ thành công", finish() | `PASSED` |
| **4. Làm mới ma trận ghế** | `GET /seat_availability` | `HTTP 200 OK` (Ghế F3 có `display_state = AVAILABLE`) | Sơ đồ ghế F3 đổi về màu ghế trống | `PASSED` |

---

## 4. Kết luận & Verdict

- **Mã nguồn Android:** Đã hoàn tất 100% luồng Giữ ghế, Xác nhận đơn `PENDING_PAYMENT`, Giải phóng ghế và sửa lỗi giao diện.
- **Quy định Phạm vi:** Không chèn migration lặp lại, không sửa đổi RPC backend, không triển khai cổng thanh toán hay phát hành vé.
- **Verdict:** **`BOOKING_HOLD_AND_RELEASE_VERIFIED`**.

---

**XÁC NHẬN:** Task T07 đã đạt kết quả `BOOKING_HOLD_AND_RELEASE_VERIFIED`. Toàn bộ luồng Giữ ghế và Giải phóng ghế đã được xác minh thành công.
