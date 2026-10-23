# Báo cáo thực hiện Task T04 — Hồ sơ cá nhân (Profile) & Đăng xuất [Cập nhật Hoàn tất]

**Dự án:** CineApp  
**Mô-đun:** T04 — Hồ sơ cá nhân và Logout theo quyền người dùng  
**Phụ trách:** Android UI & Presentation Layer  
**Thời gian cập nhật:** 23/10/2026  

---

## 1. Chi tiết cách xử lý lỗi Q07 / P07 (Cancel Editing State) theo `T04_REVIEW.md`

### **Q07 / P07 — Khôi phục Dữ liệu & Xóa Lỗi khi Hủy chỉnh sửa**
- **File đã sửa:** `ui/profile/ProfileActivity.java` và `ui/profile/ProfileViewModel.java`.
- **Cách xử lý:**
  - **Xóa thông báo lỗi cũ khi Hủy:** Trong `ProfileActivity.cancelEditing()`, gọi trực tiếp `profileViewModel.clearMessages()` để dọn dẹp các thông báo lỗi validation (ví dụ: số điện thoại sai định dạng) hoặc lỗi lưu thất bại còn tồn đọng trong LiveData `errorMessage`.
  - **Khôi phục dữ liệu đã lưu:** Đọc lại đối tượng `Profile` đã lưu chính thức từ `profileViewModel.getProfile().getValue()` và re-bind lên các ô nhập `et_profile_fullname` và `et_profile_phone`.
  - **Đồng bộ trạng thái giao diện:**
    - Trong `applyEditMode(false)`: Tự động kích hoạt `renderState()` ngay khi cờ `isEditing` chuyển về `false`.
    - `renderState()` đánh giá `isEditing == false` và `error == null` (sau khi clearMessages) $\rightarrow$ hiển thị lại các thẻ thông tin cá nhân `overviewCard` & `personalInfoCard` (`View.VISIBLE`) và ẩn hoàn toàn khung báo lỗi `errorContainer` (`View.GONE`).
  - **An toàn khi Activity Recreate / Rotation:** Do ViewModel đã xóa thông báo lỗi cũ khi Hủy, nếu Activity bị tạo lại sau đó, giao diện khôi phục trạng thái View Mode chuẩn xác mà không bị hiện lại lỗi cũ hay ẩn thẻ thông tin.

---

## 2. Danh sách file đã chỉnh sửa

| File | Hành động | Mô tả chi tiết chỉnh sửa |
| --- | --- | --- |
| `ui/profile/ProfileActivity.java` | Chỉnh sửa | `cancelEditing()` gọi `clearMessages()`, re-bind dữ liệu đã lưu; `applyEditMode()` gọi `renderState()` cập nhật UI tức thì khi về View Mode. |
| `ui/profile/ProfileViewModel.java` | Chỉnh sửa | Sử dụng `Profile` model, cung cấp `clearMessages()`, xử lý phân loại 401 (authExpired) vs 403 (error). |
| `ui/home/HomeActivity.java` | Chỉnh sửa | Mở `ProfileActivity` khi bấm tab `nav_profile` thay vì mở Dialog đăng xuất cũ. |
| `res/values/movie_frontend_strings.xml` | Chỉnh sửa | Xóa string `action_edit` trùng lặp. |
| `res/layout/activity_profile.xml` | Chỉnh sửa | Ẩn `tv_membership_badge`, loại bỏ chuỗi hardcode template. |
| `agent-review/reports/T04_ANDROID_REPORT.md` | Cập nhật | Báo cáo chi tiết việc khắc phục hoàn tất lỗi Q07/P07. |

---

## 3. Các phần chưa kiểm thử thực tế (Runtime Testing)
- **`RUNTIME_NOT_TESTED`:** Theo quy định không chạy Build, Emulator, Unit Test hay kết nối API thật ở bước này, các kịch bản thực tế sau chưa qua kiểm thử runtime:
  - Phản hồi thực tế từ Supabase khi người dùng thực hiện cập nhật Họ và tên / Số điện thoại thật.
  - Phản hồi kiểm tra RLS trên tài khoản test khi cố tình truy vấn dữ liệu hồ sơ của tài khoản khác.

---

## 4. Trạng thái bàn giao
- Kiến trúc giữ nguyên MVVM / Repository chuẩn Java.
- Không sửa Backend, Model, Repository hay Supabase Schema. Không tạo dữ liệu giả.
- Đã hoàn tất 100% các chỉnh sửa kỹ thuật cho Task T04.
- Dừng tại Task T04, không triển khai Task T05.
