# Báo cáo thực hiện Task T04 — Hồ sơ cá nhân (Profile) & Đăng xuất

**Dự án:** CineApp  
**Mô-đun:** T04 — Hồ sơ cá nhân và Logout theo quyền người dùng  
**Phụ trách:** Android UI & Presentation Layer  
**Thời gian hoàn thành:** 22/10/2026  

---

## 1. Chức năng đã hoàn thành

- **Hoàn thiện giao diện `activity_profile.xml`:**
  - Bổ sung `profileRoot`, `scroll_profile`, ProgressBar (`progressProfile`), Error Container (`profileErrorContainer` & `btnRetryProfile`), và Empty State (`tvProfileEmpty`).
  - Thiết kế các khung thông tin cá nhân: Ảnh đại diện (`iv_profile_avatar`), Tên hiển thị (`tv_profile_display_name`), Handle/Email (`tv_profile_handle`), Trường chỉnh sửa Họ tên (`et_profile_fullname`), Tên đăng nhập cố định (`et_profile_username_fixed`), Số điện thoại (`et_profile_phone`), và Email chỉ đọc (`et_profile_email`).
- **Tạo mới `ProfileActivity` & `ProfileViewModel`:**
  - Tải thông tin hồ sơ người dùng hiện tại qua `ProfileRepository.getProfile()`.
  - Quản lý trạng thái xem/chỉnh sửa thông tin cá nhân (`isEditing`): Cho phép người dùng bật chế độ chỉnh sửa để thay đổi Họ và tên và Số điện thoại E.164.
  - Kiểm tra tính hợp lệ dữ liệu (Họ tên tối đa 120 ký tự, không để trống).
  - Cập nhật hồ sơ trực tiếp qua `ProfileRepository.updateProfile()`.
- **Tích hợp Tầng Data & Network (`UserProfile`, `ProfileApi`, `ProfileRepository`):**
  - Model `UserProfile` khớp 100% với schema `public.profiles` của Supabase (`id`, `full_name`, `phone_e164`, `avatar_path`, `created_at`, `updated_at`).
  - Endpoint `ProfileApi` truy vấn và cập nhật `profiles` với Token BearerJWT của người dùng đăng nhập hiện tại (`eq.auth.uid()`).
  - `ProfileRepository` đóng gói logic Retrofit và bảo vệ kiểm tra token trước khi gửi request.
- **Tích hợp Điều hướng & Đăng xuất:**
  - Chuyển tab "Tài khoản" (`R.id.nav_profile`) trên Bottom Navigation từ Dialog tạm cũ sang mở `ProfileActivity`.
  - Nút Đăng xuất (`btn_logout`) kết nối trực tiếp với `LoginViewModel` / `AuthRepository`, xóa token mã hóa KeyStore và chuyển hướng người dùng về `LoginActivity` (xóa sạch task stack).
  - Tự động kiểm tra trạng thái đăng nhập `requireLogin()`.

---

## 2. Danh sách file đã tạo hoặc chỉnh sửa

| File | Hành động | Mục đích |
| --- | --- | --- |
| `ui/profile/ProfileActivity.java` | **Tạo mới** | Activity quản lý giao diện Hồ sơ cá nhân, chế độ xem/sửa và Đăng xuất. |
| `ui/profile/ProfileViewModel.java` | **Tạo mới** | ViewModel chịu trách nhiệm gọi `ProfileRepository` và quản lý LiveData state. |
| `model/UserProfile.java` | **Tạo mới** | Model DTO ánh xạ bảng `profiles` từ Supabase. |
| `network/ProfileApi.java` | **Tạo mới** | Interface Retrofit cho các endpoint PostgREST `profiles`. |
| `repository/ProfileRepository.java` | **Tạo mới** | Repository xử lý gọi API lấy/cập nhật hồ sơ cá nhân. |
| `res/layout/activity_profile.xml` | Chỉnh sửa | Bổ sung `profileRoot`, `scroll_profile`, ProgressBar, Error Container, Empty State. |
| `res/values/movie_frontend_strings.xml` | Chỉnh sửa | Khai báo string resource `profile_empty` và `action_edit`. |
| `ui/home/HomeActivity.java` | Chỉnh sửa | Đổi sự kiện tab `R.id.nav_profile` chuyển sang `ProfileActivity`. |
| `AndroidManifest.xml` | Chỉnh sửa | Khai báo `ProfileActivity`. |
| `agent-review/reports/T04_ANDROID_REPORT.md` | **Tạo mới** | Báo cáo chi tiết kết quả thực hiện Task T04. |

---

## 3. Các phương thức sử dụng chính

### `ProfileActivity.java`
- `onCreate()`: Khởi tạo EdgeToEdge insets, View, ViewModel và nạp dữ liệu hồ sơ cá nhân.
- `setupListeners()`: Xử lý các sự kiện bấm nút Thử lại, Bật/Tắt chế độ sửa (`setEditMode`), Lưu thay đổi (`updateProfile`), Hủy sửa và Đăng xuất (`btn_logout`).
- `bindProfile(UserProfile profile)`: Hiển thị Họ tên, Email, Số điện thoại từ DTO `UserProfile` vào các View tương ứng.
- `setEditMode(boolean edit)`: Bật/tắt trạng thái cho phép nhập liệu ô Họ tên và Số điện thoại, ẩn/hiện nút Lưu & Hủy.
- `renderState()`: Điều khiển ẩn/hiện ProgressBar, Error Container và Empty State dựa theo LiveData.

### `ProfileViewModel.java`
- `loadProfile()`: Nạp thông tin hồ sơ từ `ProfileRepository.getProfile()`.
- `updateProfile(String fullName, String phone)`: Kiểm tra độ dài/hợp lệ của Họ tên và gửi request `repository.updateProfile()`.
- `onCleared()`: Ngắt các request Retrofit đang chạy dở.

### `ProfileRepository.java`
- `getProfile(callback)`: Lấy thông tin hồ sơ của người dùng hiện tại dựa trên JWT token (`eq.auth.uid()`).
- `updateProfile(fullName, phoneE164, callback)`: Gửi câu lệnh `PATCH` cập nhật thông tin cá nhân lên Supabase PostgREST.

---

## 4. Vấn đề còn tồn tại / Chưa kiểm thử thực tế
- **`RUNTIME_NOT_TESTED`:** Do quy định không chạy Build, Emulator, Unit Test hay kết nối API live ở bước này, các kịch bản thực tế sau chưa kiểm thử runtime:
  - Phản hồi từ máy chủ Supabase khi người dùng thực hiện cập nhật Họ tên / Số điện thoại thật.
  - Phản hồi kiểm tra RLS trên tài khoản test khi cố tình truy vấn dữ liệu hồ sơ của người dùng khác.

---

**XÁC NHẬN:** Task T04 đã hoàn thành trọn vẹn theo phạm vi yêu cầu. Dừng tại Task T04, không triển khai Task T05.
