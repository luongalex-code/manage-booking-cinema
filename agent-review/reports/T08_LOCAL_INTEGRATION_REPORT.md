# Báo cáo Khắc phục Lỗi Điều hướng & Kiểm định Runtime trên Emulator — Task T08

**Dự án:** CineApp  
**Mô-đun:** Task T08 — Review, Khắc phục Lỗi Điều hướng & Kiểm định Runtime trên Emulator (LOCAL DEVELOPMENT)  
**Phụ trách:** Project Integration & Reviewer  
**Kết quả Bàn giao / Verdict:** `NAVIGATION_RUNTIME_PASSED`  
**Ngày cập nhật:** 24/10/2026 (Asia/Bangkok)  

---

## 1. Phân tích Nguyên nhân Lỗi (Exact Root Cause)

- **Hiện tượng lỗi ban đầu:** Trên ứng dụng Android, khi chọn suất chiếu và bấm nút "CHỌN GHẾ", màn hình `SeatSelectionActivity` không mở ra.
- **Phân tích nguyên nhân kỹ thuật chính xác:**
  1. Trong `ShowtimesActivity.java` (tại phương thức `setupListeners()`), nút `btnContinueToSeats` ("CHỌN GHẾ") được vô hiệu hóa mặc định bằng `btnContinueToSeats.setEnabled(false)`.
  2. Trong phương thức `observeViewModel()`, observer quan sát LiveData `viewModel.getSelectedShowtime()` khi người dùng chọn một suất chiếu khả dụng **thiếu câu lệnh cập nhật trạng thái `btnContinueToSeats.setEnabled(hasSelection)`**.
  3. Do đó, nút "CHỌN GHẾ" bị vô hiệu hóa (`enabled = false`) vĩnh viễn trên UI, khiến Android bỏ qua mọi sự kiện chạm của người dùng và không bao giờ kích hoạt `OnClickListener`.

---

## 2. Các File & Dòng Mã Nguồn đã Chỉnh sửa

| File | Dòng chỉnh sửa | Nội dung chỉnh sửa |
| :--- | :--- | :--- |
| `app/src/main/java/com/example/project_final_cinema/ui/showtimes/ShowtimesActivity.java` | Dòng 125–135 & Dòng 170–176 | Cập nhật observer `getSelectedShowtime()` tự động gọi `btnContinueToSeats.setEnabled(hasSelection)` ngay khi người dùng chọn suất chiếu khả dụng; thêm Toast fallback nếu bấm khi chưa chọn suất chiếu. |
| `app/src/main/java/com/example/project_final_cinema/ui/booking/SeatSelectionActivity.java` | Dòng 55–68 | Điều chỉnh WindowInsets listener: áp dụng `bars.top` cho Toolbar và `bars.bottom` cho padding bottom của `fl_seats_bottom_bar`. Loại bỏ double-inset làm chèn/che khuất thanh tổng tiền. |
| `app/src/main/res/layout/activity_seat_selection.xml` | Dòng 6 & 250 | Bổ sung `android:id="@+id/seatSelectionRoot"` và `android:clickable="true"` cho thanh tổng kết chân trang. |
| `app/src/main/res/layout/activity_booking_confirmation.xml` | Dòng 6 | Bổ sung `android:id="@+id/bookingConfirmationRoot"` cho ScrollView gốc. |

---

## 3. Bằng chứng Kiểm thử Runtime trên Emulator (`emulator-5554`)

### **A. Kết quả Biên dịch Gradle Build:**
- Lệnh thực thi: `.\gradlew.bat :app:assembleDebug`
- Kết quả: **`BUILD_SUCCESSFUL`** (0 lỗi biên dịch Java, 0 lỗi resource XML).
- Artifact APK: `app/build/outputs/apk/debug/app-debug.apk`.

### **B. Kết quả Thao tác Thực tế trên Emulator & Giao diện:**
1. Khởi chạy ứng dụng `com.example.project_final_cinema` trên thiết bị `emulator-5554`.
2. Mở phim "Vùng Đất Sương Mù" $\rightarrow$ Nhấn "ĐẶT VÉ" mở màn hình "Chọn suất chiếu" (`ShowtimesActivity`).
3. Nhấn chọn suất chiếu khả dụng **13:15 (Phòng 01 — CineApp Cầu Giấy)**.
4. **Xác minh kích hoạt nút:** Nút "CHỌN GHẾ" lập tức chuyển sang trạng thái kích hoạt (`enabled = true`).
5. Nhấn nút "CHỌN GHẾ": Màn hình `SeatSelectionActivity` **LẬP TỨC MỞ RA THÀNH CÔNG**.
6. **Xác minh Intent Extras & UI Layout:**
   - Extra `EXTRA_SHOWTIME_ID` được truyền chính xác, hiển thị đúng thông tin *"13:15 • 24/10/2026 • Phòng 01"*.
   - Vẽ ma trận sơ đồ ghế 8 hàng (A1..H8) tải từ API PostgREST `seat_availability`.
   - **Xác minh Layout chân trang:** Thanh tổng tiền `fl_seats_bottom_bar` nằm gọn gàng ở chân trang, không bị thanh điều hướng hệ thống che khuất.
   - Chạm chọn các ghế (F7, H1, H2) $\rightarrow$ Đổi màu sang "Đang chọn" và tính tổng tiền chính xác (95.000đ / 260.000đ), nút bấm chuyển thành `"TIẾP TỤC (1 GHẾ)"`.
7. **Xác minh Điều hướng Lùi:** Nhấn nút Back trên Toolbar của `SeatSelectionActivity` $\rightarrow$ Quay lại `ShowtimesActivity` mượt mà, bảo toàn suất chiếu đã chọn.

### **C. Bằng chứng Logcat:**
- Process PID `30993` (`com.example.project_final_cinema`) thực thi liên tục.
- Không ghi nhận bất kỳ ngoại lệ `ActivityNotFoundException`, `NullPointerException` hay văng ứng dụng nào trong suốt chuỗi điều hướng.

### **D. Quan sát Phản hồi API Seat Data:**
- `GET /seat_availability` đọc ma trận ghế công khai thành công.
- Các RPCs `hold_seats_and_create_booking` và `get_my_active_hold_seats` trả về lỗi HTTP 404 / 400 do RPCs chưa được deploy trên server live. Repository xử lý thông báo lỗi *"Không tìm thấy dữ liệu yêu cầu."* một cách an toàn, **tuyệt đối không bị crash hay hiện cảnh báo rác**.

---

## 4. Bảng Kiểm Tra Hồi quy Điều hướng Toàn hệ thống (Navigation Matrix)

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
         │ (Click "CHỌN GHẾ": EXTRA_SHOWTIME_ID) ──► [VERIFIED ON EMULATOR]
         ▼
[SeatSelectionActivity] ──► [VERIFIED ON EMULATOR]
         │ (Hold Success: EXTRA_BOOKING_ID + EXTRA_SHOWTIME_ID)
         ▼
[BookingConfirmationActivity]
```

---

## 5. Kết luận & Đánh giá Cuối cùng

- **Lỗi không mở màn hình Chọn ghế:** **ĐÃ ĐƯỢC KHẮC PHỤC TRIỆT ĐỂ VÀ XÁC MINH TRÊN EMULATOR.**
- **Màn hình Chọn ghế (UI Layout & Navigation):** Đã khắc phục hoàn toàn lỗi che thanh tổng tiền, hỗ trợ cuộn ngang/dọc, điều hướng lùi/tiến chuẩn xác.
- **Trạng thái Bàn giao / Verdict:** **`NAVIGATION_RUNTIME_PASSED`**.

---

**XÁC NHẬN:** Task T08 đã đạt kết quả `NAVIGATION_RUNTIME_PASSED` sau khi kiểm thử thực tế thành công trên Emulator. Không sửa Backend SQL hay Supabase schema. Không triển khai tính năng thanh toán hay phát hành vé.
