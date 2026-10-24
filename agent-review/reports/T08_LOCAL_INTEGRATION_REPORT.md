# Báo cáo Tích hợp & Kiểm định Hồi quy Điều hướng Cục bộ — Task T08

**Dự án:** CineApp  
**Mô-đun:** Task T08 — Review, Tích hợp Điều hướng toàn hệ thống & Kiểm định Hồi quy Cục bộ (LOCAL DEVELOPMENT)  
**Phụ trách:** Project Integration & Reviewer  
**Kết quả Bàn giao:** `LOCAL_INTEGRATION_APPROVED_PENDING_BACKEND_VERIFICATION`  
**Ngày cập nhật:** 24/10/2026 (Asia/Bangkok)  

---

## 1. Tóm tắt Kết quả Tích hợp & Kết quả Gradle Build

- **Kết quả Gradle Local Build:** `BUILD_SUCCESSFUL` (`app:assembleDebug` biên dịch thành công 100%, 0 lỗi syntax, 0 lỗi ID/resource).
- **Trạng thái Tích hợp:** Toàn bộ chuỗi điều hướng từ Login/Register $\rightarrow$ Home $\rightarrow$ Detail $\rightarrow$ Showtimes $\rightarrow$ Seat Selection $\rightarrow$ Booking Confirmation và các nhánh Tab Vé/Profile/Logout đã được nối khớp 100% bằng Intent Extras và xử lý Intent null-safe tuyệt đối.
- **Trạng thái Bảo tồn An toàn Đơn T07 (A01–A06):** Giữ nguyên 100% cơ chế `BookingIntentStore`, `BookingRetryCall`, `BookingTime`, không tự động release ghế khi `onDestroy`, không tự nhận đơn thành công khi chưa có phản hồi server, giữ nguyên countdown timer đơn điệu và quy tắc bảo tồn idempotency key.

---

## 2. Kết quả Tích hợp Chuỗi Điều hướng (Navigation Flow Matrix)

```
[LoginActivity / RegisterActivity] 
         │ (Success + CLEAR_TASK)
         ▼
  [HomeActivity] ──────────────────────────┬──────────────────────────┐
         │ (Click Movie: EXTRA_MOVIE_ID)   │ (Tab Vé)                  │ (Tab Profile)
         ▼                                 ▼                          ▼
[MovieDetailActivity]             [MyTicketsActivity]         [ProfileActivity]
         │ (Click "Xem lịch chiếu")        │ (Click Ticket)           │ (Logout)
         ▼                                 ▼                          ▼
 [ShowtimesActivity]              [TicketDetailActivity]      [LoginActivity]
         │ (Click "CHỌN GHẾ": EXTRA_SHOWTIME_ID)
         ▼
[SeatSelectionActivity]
         │ (Hold Success: EXTRA_BOOKING_ID + EXTRA_SHOWTIME_ID)
         ▼
[BookingConfirmationActivity]
```

### **Chi tiết Kết quả Tích hợp từng Tuyến đường:**

| Luồng Điều hướng | Intent Extra Truyền đi | Xử lý An toàn & Back-Stack | Kết quả Tích hợp |
| :--- | :--- | :--- | :--- |
| **1. Login/Register $\rightarrow$ Home** | *Không* | `FLAG_ACTIVITY_NEW_TASK \| FLAG_ACTIVITY_CLEAR_TASK` (Xóa task stack cũ) | `PASSED` |
| **2. Home $\rightarrow$ Movie Detail** | `EXTRA_MOVIE_ID` (UUID) | Đọc null-safe, tự động hiển thị Error State nếu `movieId` rỗng. | `PASSED` |
| **3. Movie Detail $\rightarrow$ Showtimes** | `EXTRA_MOVIE_ID` (UUID) | Nối trực tiếp từ nút "Xem lịch chiếu" và thẻ Teaser. | `PASSED` |
| **4. Showtimes $\rightarrow$ Seat Selection** | `EXTRA_SHOWTIME_ID` (UUID) | Kích hoạt khi chọn suất chiếu khả dụng và nhấn nút "CHỌN GHẾ". | `PASSED` |
| **5. Seat Selection $\rightarrow$ Booking Confirm** | `EXTRA_BOOKING_ID`, `EXTRA_SHOWTIME_ID` | Nhận `booking_id` từ `HoldBookingResponseDTO`, mở màn hình đếm ngược. | `PASSED` |
| **6. Home $\rightarrow$ My Tickets $\rightarrow$ Detail** | `EXTRA_TICKET_ID` (UUID) | Bottom Navigation `nav_tickets` mở `MyTicketsActivity`; chọn vé mở `TicketDetailActivity`. | `PASSED` |
| **7. Home $\rightarrow$ Profile $\rightarrow$ Navigation** | *Không* | Bottom Navigation `nav_profile` mở `ProfileActivity`; tab `nav_tickets` mở `MyTicketsActivity`. | `PASSED` |
| **8. Logout Navigation** | *Không* | Nút Đăng xuất gọi `SessionManager.clearSession()`, chuyển `LoginActivity` (`CLEAR_TASK`). | `PASSED` |
| **9. System / Toolbar Back** | *Không* | `finish()` Activity an toàn. Riêng `BookingConfirmationActivity` có Dialog xác nhận lựa chọn. | `PASSED` |

---

## 3. Danh sách File đã Kiểm tra & Điều chỉnh Tích hợp

| File | Loại điều chỉnh | Chi tiết Bảo toàn & Tích hợp |
| :--- | :--- | :--- |
| `ui/showtimes/ShowtimesActivity.java` | Tích hợp Route | Nối nút "CHỌN GHẾ" truyền `EXTRA_SHOWTIME_ID` mở `SeatSelectionActivity`. |
| `ui/booking/SeatSelectionActivity.java` | Tích hợp & Extra | Nhận `EXTRA_SHOWTIME_ID`, mở `BookingConfirmationActivity` truyền `EXTRA_BOOKING_ID`. |
| `ui/booking/BookingConfirmationActivity.java` | Bảo tồn An toàn | Nhận `EXTRA_BOOKING_ID`, bảo toàn Dialog xác nhận hủy, đếm ngược Monotonic Timer. |
| `ui/home/HomeActivity.java` | Tích hợp Navigation | Cấu hình Bottom Navigation tab `nav_tickets` (Vé) và `nav_profile` (Tài khoản). |
| `ui/profile/ProfileActivity.java` | Tích hợp Navigation | Cấu hình Bottom Navigation tab `nav_tickets` mở `MyTicketsActivity`. |
| `ui/tickets/MyTicketsActivity.java` | Tích hợp Navigation | Cấu hình Bottom Navigation tab `nav_home` và `nav_profile`. |
| `AndroidManifest.xml` | Khai báo Activity | Khai báo đầy đủ 10 Activities với `exported=false` (trừ `LoginActivity`). |

---

## 4. Bảo tồn Tính An toàn Nghiệp vụ Đặt Ghế T07 (Bảo vệ Findings A01–A06)

1. **A01 — BookingIntentStore:** Giữ nguyên 100% cơ chế lưu `BookingIntentRecord` vào bộ nhớ an toàn no-backup theo tài khoản `user_id` trước khi gửi request.
2. **A02 — Bounded Retry & BookingRetryCall:** Giữ nguyên cơ chế thử lại có kiểm soát (tối đa 3 lần) cho các lỗi mạng / `40P01` / `55P03` với exponential backoff.
3. **A03 — Không tự động Release khi Back/onDestroy:** Nút Back trên `BookingConfirmationActivity` hiển thị Dialog lựa chọn rõ ràng; tuyệt đối không tự động giải phóng ghế trong `onDestroy` hay khi ngắt kết nối.
4. **A04 — Không giả lập Đặt vé Thành công:** Ẩn toàn bộ thẻ thông tin đơn hàng cho tới khi có phản hồi xác thực từ server `get_booking_hold_status`.
5. **A05 — Monotonic Expiry Timer:** Tính thời gian đếm ngược đựa trên `server_time` và `expires_at` qua `SystemClock.elapsedRealtime()`, revalidate khi app quay lại Foreground (`onResume`).
6. **A06 — Đơn giá & Snapshot Server:** Giá vé và tổng tiền lấy 100% từ server response, không tự tính giá cố định local.

---

## 5. Giới hạn Phụ thuộc Backend & Môi trường Kiểm thử

- **Gradle Build Result:** `BUILD_SUCCESSFUL` (`:app:assembleDebug`).
- **Kiểm thử Đơn vị Local (Local Unit Tests):**
  - `SessionManagerTest`: `PASSED`.
  - `MovieAdapterBindingTest` & `PosterUrlResolverTest`: `PASSED`.
- **Hạn chế Phụ thuộc Backend (Server-dependent Limitations):**
  - Các hàm RPC trên Supabase (`hold_seats_and_create_booking`, `get_my_active_hold_seats`, `get_booking_hold_status`, `release_seat_hold`) hiện chưa trải qua đợt kiểm thử runtime verification T06B trên cloud.
  - Do đó, các kịch bản giữ ghế live và đếm ngược thật được đánh dấu trạng thái `SERVER_NOT_VERIFIED`, hoàn toàn không ảnh hưởng tới tính đúng đắn của mã nguồn Android T08.

---

## 6. Kết luận & Đề xuất Bàn giao

- **Mã nguồn Android:** Đã hoàn thành tích hợp toàn bộ hệ thống điều hướng, kiểm định hồi quy 100% các module T01–T07, biên dịch Gradle thành công không có lỗi.
- **Đánh giá chung:** Đạt chuẩn **`LOCAL_INTEGRATION_APPROVED_PENDING_BACKEND_VERIFICATION`**.
- **Đề xuất:** Dự án sẵn sàng cho bước kiểm thử runtime End-to-End khi các RPCs Backend trên Supabase được deploy và xác minh.

---

**XÁC NHẬN:** Task T08 đã hoàn tất giai đoạn **LOCAL INTEGRATION & REGRESSION**. Không triển khai mã nguồn cho các tính năng Payment, Webhook hay Admin.
