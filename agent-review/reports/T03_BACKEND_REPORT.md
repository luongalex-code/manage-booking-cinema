# Báo cáo Backend T03 — Showtime (Cập nhật S03 — Timezone Multi-Cinema & Single-Cinema)

**Dự án:** CineApp  
**Mô-đun:** T03 — Ngày và suất chiếu (Showtime)  
**Phụ trách:** Backend & Java Data Layer  
**Cập nhật:** 22/10/2026 — Thống nhất và hoàn thiện S03 (Timezone Multi-Cinema & Single-Cinema), S06, S07

---

## 1. Danh sách file đã chỉnh sửa trong Data Layer

| File | Chi tiết thay đổi |
| :--- | :--- |
| `model/Showtime.java` | • **S03:** Bổ sung `getLocalDateYmd()` và `matchesLocalDate(targetDateYmd)` để so sánh ngày chiếu theo timezone thực tế của từng rạp.<br>• **S06:** Bổ sung kiểm tra `Cinema.isActive`; fail-closed khi timestamp `sales_open_at`/`sales_close_at` lỗi.<br>• **S07:** Chuẩn hóa microseconds/milliseconds bằng `normalizeFractionalSeconds()`, parse strict tiêu thụ trọn vẹn input bằng `tryParseFull()` (ParsePosition). |
| `repository/ShowtimeRepository.java` | • **S03:** Bổ sung `computeWideUtcDateBounds(dateYmd)` (khoảng UTC 72 giờ đảm bảo bao trọn ngày địa phương trên mọi múi giờ từ UTC-12 đến UTC+14).<br>• **S03:** Bổ sung `enqueueListWithDateFilter(call, targetDateYmd, callback)` lọc lại từng suất chiếu theo `showtime.matchesLocalDate(dateYmd)`.<br>• **S03 (Contract):** Cập nhật `getShowtimesByDate(movieId, dateYmd, callback)` mặc định chạy chế độ **Multi-Cinema** (truy vấn mở rộng + lọc theo timezone riêng của từng rạp, không ép UTC+7 cho tất cả).<br>• **S03 (Contract):** Cập nhật `getShowtimesByDate(movieId, dateYmd, cinemaTimeZone, callback)` cho trường hợp **Single-Cinema** (dùng timezone rạp cụ thể để tối ưu truy vấn Supabase).<br>• **S03:** Giữ overload `generateDates(int count, String timeZoneId)` và `generateDates(int count)`. |
| `agent-review/reports/T03_BACKEND_REPORT.md` | Báo cáo này. |

---

## 2. Thống nhất Contract với Android Studio Agent

### 2.1. Phương thức chính Android ViewModel gọi: `getShowtimesByDate`

Android Studio Agent (`ShowtimesViewModel.java`) chỉ cần gọi phương thức sau:

```java
// KHI HIỂN THỊ NHIỀU RẠP (Mặc định - Phương thức ViewModel hiện đang gọi trực tiếp)
Call<List<Showtime>> call = showtimeRepository.getShowtimesByDate(
        movieId, 
        selectedDate.getDateYmd(), // định dạng "YYYY-MM-DD"
        callback
);
```

**Cơ chế hoạt động bên dưới của phương thức 3 tham số này (S03 Multi-Cinema):**
1. Backend tự động gọi `computeWideUtcDateBounds(dateYmd)` để tính khoảng thời gian UTC mở rộng 72 giờ:
   `[ (dateYmd - 1 ngày) 00:00:00Z , (dateYmd + 2 ngày) 00:00:00Z )`.
   *Cơ sở toán học:* Ngày địa phương tại múi giờ sớm nhất Trái Đất (UTC+14) bắt đầu lúc `(D-1) 10:00Z`; tại múi giờ muộn nhất (UTC-12) kết thúc lúc `(D+1) 12:00Z`. Khoảng 72 giờ này đảm bảo 100% không bao giờ bỏ sót bất kỳ suất chiếu nào thuộc ngày đó ở bất kỳ rạp nào trên thế giới.
2. Gửi truy vấn tới Supabase PostgREST lấy danh sách suất chiếu của phim trong khoảng UTC này.
3. Khi nhận response, `enqueueListWithDateFilter` duyệt qua từng suất chiếu và kiểm tra:
   `showtime.matchesLocalDate(dateYmd)`:
   - Suất chiếu ở rạp Việt Nam ("Asia/Ho_Chi_Minh", UTC+7) được chuyển đổi sang giờ Việt Nam để xem có đúng ngày `dateYmd` hay không.
   - Suất chiếu ở rạp Nhật Bản ("Asia/Tokyo", UTC+9) được chuyển đổi sang giờ Tokyo để xem có đúng ngày `dateYmd` hay không.
   - Suất chiếu ở rạp Mỹ ("America/New_York") được chuyển đổi sang giờ New York để xem có đúng ngày `dateYmd` hay không.
4. Chỉ những suất chiếu thực sự diễn ra vào ngày `dateYmd` theo giờ địa phương của rạp đó mới được đưa vào danh sách trả về cho Android. Không áp đặt múi giờ của một rạp cho tất cả các rạp khác!

---

### 2.2. Khi đã chọn một rạp cụ thể: `getShowtimesByDate` (4 tham số)

Nếu giao diện Android ở bước sau đã biết hoặc người dùng đã chọn một rạp cụ thể:

```java
// KHI ĐÃ CHỌN MỘT RẠP CỤ THỂ
Call<List<Showtime>> call = showtimeRepository.getShowtimesByDate(
        movieId,
        dateYmd,
        cinema.getTimeZone(), // ví dụ "Asia/Ho_Chi_Minh" hoặc "Asia/Tokyo"
        callback
);
```
- Backend sẽ sử dụng đúng múi giờ `cinemaTimeZone` để tính khoảng UTC `[00:00:00, 24:00:00)` địa phương của rạp đó, gửi truy vấn chính xác lên Supabase và lọc lại đảm bảo an toàn.

---

### 2.3. Các phương thức hỗ trợ khác trong `Showtime` dành cho UI

| Phương thức trên `Showtime` | Mục đích sử dụng trên UI |
| :--- | :--- |
| `showtime.matchesLocalDate(dateYmd)` | Kiểm tra suất chiếu có thuộc ngày địa phương `dateYmd` theo giờ của rạp đó hay không. |
| `showtime.getLocalDateYmd()` | Trả về chuỗi `"yyyy-MM-dd"` tính theo múi giờ rạp. |
| `showtime.getEffectiveTimeZone()` | Lấy ID múi giờ thực tế của rạp (ví dụ `"Asia/Ho_Chi_Minh"`). |
| `showtime.getFormattedStartTime()` | Giờ bắt đầu hiển thị trên slot (ví dụ `"09:30"`), tự động theo múi giờ rạp. |
| `showtime.getFormattedEndTime()` | Giờ kết thúc hiển thị trên slot (ví dụ `"11:30"`), tự động theo múi giờ rạp. |
| `showtime.getFormattedDate()` | Ngày hiển thị trên slot (ví dụ `"22/10/2026"`), tự động theo múi giờ rạp. |
| `showtime.isEligibleForSelection(nowMs)` | Kiểm tra điều kiện mở/đóng bán và tính hợp lệ của suất chiếu (S06). |

---

## 3. Tổng kết nghiệm thu S03

- **Đã giải quyết triệt để rủi ro lệch ngày biên múi giờ:** Việc truy vấn UTC mở rộng + lọc cục bộ theo timezone từng rạp loại bỏ hoàn toàn việc một rạp ở UTC+9 hay UTC-5 bị sót suất chiếu hoặc bị gán nhầm ngày do query cố định UTC+7.
- **Tương thích 100% với code Android hiện tại:** Android ViewModel gọi `getShowtimesByDate(movieId, dateYmd, callback)` không cần thay đổi chữ ký gọi; Data Layer tự động giải quyết bài toán multi-cinema một cách trong suốt.
- **Không có phụ thuộc giả định:** Dữ liệu timezone lấy trực tiếp từ trường `time_zone` của bảng `cinemas` được PostgREST embed vào `Showtime`.
