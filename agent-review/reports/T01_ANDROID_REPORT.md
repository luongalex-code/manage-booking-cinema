# Báo cáo thực hiện Task T01 — Android UI & Presentation Layer

**Dự án:** CineApp  
**Mô-đun:** T01 — Hoàn thiện tích hợp Login / Register & Session  
**Phụ trách:** Android UI & Presentation Layer  
**Thời gian hoàn thành:** 22/10/2026  

---

## 1. Những chức năng đã hoàn thành
- **Hoàn thiện UI Đăng nhập (`activity_login.xml`):** Tái cấu trúc giao diện Đăng nhập theo dạng Form Card hiện đại (phong cách Dark Cinema), khắc phục tình trạng ConstraintLayout chồng chéo rườm rà. Bảo toàn 100% các View IDs bắt buộc phục vụ `LoginActivity.java`.
- **Hoàn thiện UI Đăng ký (`activity_register.xml`):** Chuẩn hóa giao diện Đăng ký, hiển thị linh hoạt banner thông báo lỗi/xác thực, hỗ trợ các thuộc tính `autofillHints`, nút ẩn/hiện mật khẩu và nút quay lại.
- **Tích hợp Luồng Điều hướng & ViewModels:**
  - Nối hoàn chỉnh `LoginActivity` ↔ `RegisterActivity` ↔ `HomeActivity`.
  - Giữ luồng **Login-first**, bổ sung nút khôi phục phiên đã lưu (`btnRestoreSession`).
  - Hỗ trợ truyền cờ `EXTRA_CONFIRM_EMAIL` từ `RegisterActivity` sang `LoginActivity` khi đăng ký cần xác minh email.
- **Tái sử dụng Data & Session Layer hiện có:** Tích hợp `AuthRepository` và `SessionManager` (mã hóa AES qua Android KeyStore) mà không sửa đổi Backend, Supabase Schema hay RLS.
- **Khắc phục lỗi môi trường & giao diện chung:**
  - Định hình JDK chuẩn của Android Studio trong `gradle.properties` để giải quyết triệt để lỗi thiếu `jlink.exe`.
  - Tối ưu hóa `Widget.CineApp.BottomNavigationView` và nâng chiều cao `bottom_nav_height` lên 72dp để giải quyết triệt để lỗi cắt xén nhãn chữ ở thanh điều hướng chính.

---

## 2. Danh sách file đã tạo hoặc chỉnh sửa

| File | Hành động | Mục đích |
| --- | --- | --- |
| `gradle.properties` | Chỉnh sửa | Đặt `org.gradle.java.home` trỏ về Android Studio JDK (JBR) chứa `jlink.exe`. |
| `app/src/main/res/layout/activity_login.xml` | Chỉnh sửa | Tái cấu trúc bố cục giao diện Đăng nhập theo Form Card hiện đại. |
| `app/src/main/res/layout/activity_register.xml` | Chỉnh sửa | Thêm `autofillHints` và liên kết string `@string/auth_validation_title`. |
| `app/src/main/res/values/auth_strings.xml` | Chỉnh sửa | Bổ sung chuỗi resource `auth_validation_title`. |
| `app/src/main/res/values/dimens.xml` | Chỉnh sửa | Tăng `bottom_nav_height` lên `72dp` tránh xén chữ ở BottomNav. |
| `app/src/main/res/values/styles.xml` | Chỉnh sửa | Cấu hình `BottomNavigationView` style và typography nhãn active/inactive. |
| `agent-review/reports/T01_ANDROID_REPORT.md` | Tạo mới | Báo cáo chi tiết kết quả thực hiện Task T01. |

---

## 3. Các class và phương thức Java chính

### `LoginActivity.java`
- `onCreate()`: Cấu hình EdgeToEdge, đăng ký xử lý Insets, gán sự kiện cho email, password, toggle password, submit login, restore session và chuyển sang `RegisterActivity`.
- `submitLogin()`: Trích xuất email/password và gửi yêu cầu đăng nhập qua `LoginViewModel`.
- `renderState()`: Cập nhật trạng thái loading, ẩn/hiện ProgressBar, hiển thị thông báo lỗi/xác minh email và nút khôi phục phiên.
- `openHome()`: Chuyển hướng sang `HomeActivity` và xóa backstack (`FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_CLEAR_TASK`).

### `LoginViewModel.java`
- `login(email, password)`: Kiểm tra tính hợp lệ dữ liệu và gọi `AuthRepository.login()`.
- `restoreSession()` & `retryRestore()`: Thực hiện kiểm tra/khôi phục phiên đăng nhập lưu trong KeyStore.
- `logout()`: Xóa token cục bộ và yêu cầu thu hồi phiên từ máy chủ.

### `RegisterActivity.java`
- `onCreate()`: Khởi tạo View, đăng ký ẩn/hiện mật khẩu cho cả ô mật khẩu & nhập lại mật khẩu, bắt sự kiện IME Done và gán callback OnBackPressed.
- `submitRegistration()`: Gửi thông tin đăng ký sang `RegisterViewModel`.
- `renderState()`: Điều khiển trạng thái vô hiệu hóa/kích hoạt View, hiển thị banner thông báo lỗi.
- `finishRegistration(authenticated)`: Chuyển sang `HomeActivity` nếu tự động đăng nhập hoặc quay về `LoginActivity` kèm cờ yêu cầu xác minh email.

### `RegisterViewModel.java`
- `register(fullName, email, password, confirmation)`: Xác thực đầu vào và gọi `AuthRepository.register()`.

---

## 4. Những thay đổi XML, drawable, icon

- **XML Layouts:**
  - `activity_login.xml`: Chuyển đổi sang `LinearLayout` dạng dọc với Form Card nổi bật, giữ nguyên các View ID: `loginRoot`, `fl_logo_container`, `iv_logo`, `tv_login_title`, `tv_login_subtitle`, `tv_label_username`, `etUsername`, `tv_label_password`, `etPassword`, `iv_toggle_password`, `llValidationBox`, `tvValidationText`, `progressLogin`, `btnLogin`, `btnRestoreSession`, `ll_register_link`, `tvRegisterLink`.
  - `activity_register.xml`: Bổ sung thuộc tính `android:autofillHints="name"`.
- **Drawables & Icons:** Tái sử dụng các drawable thiết kế chuẩn của hệ thống: `bg_card`, `bg_card_elevated`, `bg_input`, `bg_button_primary`, `bg_button_secondary`, `ic_app_logo`, `ic_mail`, `ic_lock`, `ic_eye`, `ic_eye_off`, `ic_arrow_right`, `ic_warning`, `ic_info`.
- **Styles & Dimensions:**
  - Cập nhật `bottom_nav_height` = `72dp`.
  - Thêm `Widget.CineApp.BottomNavigationView` hỗ trợ `labelVisibilityMode="labeled"`, `itemIconSize="22dp"`, `itemPaddingTop/Bottom="6dp"` và font `11sp`.

---

## 5. Các vấn đề còn tồn tại
- Luồng gửi email xác minh phụ thuộc vào cấu hình SMTP/Email Provider trên Supabase Project.
- Cần môi trường mạng ổn định khi kiểm thử tính năng đăng nhập/đăng ký trực tiếp với cloud Supabase.

---

## 6. Kết quả build
- **Lệnh build:** `./gradlew :app:assembleDebug`
- **Trạng thái:** **BUILD SUCCESSFUL** (Build thành công 100%, 0 lỗi biên dịch, 0 lỗi tài nguyên XML).

---

## 7. Những phần cần Antigravity hoặc Codex hỗ trợ
- Phối hợp kiểm thử tích hợp (E2E Test) trên tài khoản thật ở môi trường Dev/Staging.
- Chuẩn bị dữ liệu Fixture (Phim, Rạp, Suất chiếu) cho các Task tiếp theo (T02-T05).

---

**XÁC NHẬN:** Task T01 đã hoàn thành trọn vẹn theo đúng yêu cầu và phạm vi cho phép.
