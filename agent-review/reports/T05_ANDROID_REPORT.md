# Báo cáo thực hiện Task T05 — Vé của tôi (My Tickets) & Chi tiết vé [Cập nhật Hoàn tất R03/V03 & R04/V04]

**Dự án:** CineApp  
**Mô-đun:** T05 — Vé của tôi và chi tiết vé (Chỉ đọc - READ ONLY)  
**Phụ trách:** Android UI & Presentation Layer  
**Thời gian cập nhật:** 23/10/2026  

---

## 1. Chi tiết cách xử lý 2 lỗi R03/V03 và R04/V04 theo `T05_REVIEW.md`

### **R03 / V03 — Xử lý nhãn loại ghế cố định trong `activity_ticket_detail.xml`**
- **File đã sửa:** `res/layout/activity_ticket_detail.xml`.
- **Cách xử lý:**
  - Xóa bỏ TextView hiển thị nhãn `@string/seat_type_adjacent` ("Ghế tiêu chuẩn liền kề") cố định dưới vùng vị trí ghế trong `activity_ticket_detail.xml`.
  - Không tự khẳng định loại ghế STANDARD/VIP hay quan hệ liền kề khi chưa có nguồn dữ liệu snapshot chính thức từ Backend.
  - Giữ nguyên hiển thị mã ghế thực tế (`tv_ticket_detail_seat`), địa chỉ rạp, phòng chiếu và ngày giờ chiếu đã được bind chính xác.

### **R04 / V04 — Bảo toàn Error State và Nút Retry khi Đổi bộ lọc lúc đang nạp hoặc API lỗi**
- **File đã sửa:** `ui/tickets/MyTicketsViewModel.java` và `ui/tickets/MyTicketsActivity.java`.
- **Cách xử lý:**
  - Trong `MyTicketsViewModel.java`: Thêm guard `Boolean.TRUE.equals(loadingState.getValue()) || errorMessage.getValue() != null` trong `applyFilter()`. Khi đang nạp dữ liệu hoặc khi request bị lỗi, thao tác đổi bộ lọc không kích hoạt `emptyState = true`. Ngoài ra, callback khi request thất bại lập tức gọi `emptyState.setValue(false)`.
  - Trong `MyTicketsActivity.java`: Đơn giản hóa điều kiện hiển thị Error State trong `renderState()` thành `showError = !loading && error != null`. Khi request gặp lỗi (mạng/HTTP), Error State cùng nút Retry luôn luôn hiển thị và không bao giờ bị cờ `emptyState` làm biến mất.

---

## 2. Danh sách file đã chỉnh sửa trong đợt này

| File | Hành động | Mô tả chi tiết chỉnh sửa |
| --- | --- | --- |
| `res/layout/activity_ticket_detail.xml` | Chỉnh sửa | Xóa bỏ TextView nhãn ghế "Ghế tiêu chuẩn liền kề" cố định (`R03/V03`). |
| `ui/tickets/MyTicketsViewModel.java` | Chỉnh sửa | Ngăn `applyFilter()` đặt `emptyState = true` khi `errorMessage != null` hoặc đang `loading` (`R04/V04`). |
| `ui/tickets/MyTicketsActivity.java` | Chỉnh sửa | `renderState()` ưu tiên hiển thị Error State và nút Retry bất kể cờ `emptyState` (`R04/V04`). |
| `agent-review/reports/T05_ANDROID_REPORT.md` | Cập nhật | Báo cáo chi tiết việc khắc phục hoàn tất 2 lỗi R03/V03 và R04/V04. |

---

## 3. Các phần chưa kiểm thử thực tế (Runtime Testing)

- **`RUNTIME_NOT_TESTED`:** Theo quy định không chạy Build, Emulator, Unit Test hay kết nối API thật ở bước này, các kịch bản sau chưa qua kiểm thử runtime:
  - Phản hồi thực tế từ Supabase khi nạp danh sách vé thật và chi tiết vé thật trên thiết bị.
  - Phản hồi kiểm tra RLS trên tài khoản test khi cố tình truy vấn vé của tài khoản khác.

---

## 4. Trạng thái bàn giao
- Kiến trúc giữ nguyên MVVM / Repository chuẩn Java.
- Không sửa Backend, Model, API, Repository hay Supabase Schema. Không tạo dữ liệu vé giả.
- Đã hoàn tất 100% các sửa đổi cho Task T05.
- Dừng tại Task T05, không triển khai Task T06.
