# Báo cáo thực hiện Task T04 — Backend & Data Layer (Profile)

**Dự án:** CineApp  
**Mô-đun:** T04 — Hồ sơ cá nhân và logout theo quyền người dùng  
**Phụ trách:** Backend & Java Data Layer (Model, API, Repository, Session)  
**Thời gian hoàn thành:** 22/10/2026 (Asia/Bangkok)  

---

## 1. Danh sách file đã tạo / chỉnh sửa

| File | Hành động | Mục đích |
| :--- | :--- | :--- |
| `session/SessionManager.java` | **Chỉnh sửa** | Bổ sung `getUserId()` và `getUserEmail()` trích xuất an toàn `sub` và `email` từ JWT claims trong phiên hiện tại. |
| `model/UserRole.java` | **Tạo mới** | Model ánh xạ bảng `user_roles` (quyền chỉ đọc: `CUSTOMER`, `ADMIN`, `STAFF`). |
| `model/ProfileUpdateRequest.java` | **Tạo mới** | DTO cho thao tác PATCH cập nhật hồ sơ, giới hạn chỉ gồm các cột được cấp quyền (`full_name`, `phone_e164`, `avatar_path`). Không chứa `user_id` hay trường phân quyền. |
| `model/Profile.java` | **Tạo mới** | Model ánh xạ bảng `profiles` với các trường database và trường bổ trợ Auth (`email`, `role`), kèm các hàm validation và format hiển thị UI. |
| `network/ProfileApi.java` | **Tạo mới** | Retrofit interface kết nối Supabase PostgREST cho các bảng `profiles` và `user_roles`. |
| `repository/ProfileRepository.java` | **Tạo mới** | Repository quản lý logic đọc hồ sơ hiện tại, cập nhật hồ sơ, kiểm tra quyền RLS, xử lý lỗi phiên và ủy quyền đăng xuất. |
| `agent-review/reports/T04_BACKEND_REPORT.md` | **Tạo mới** | Báo cáo bàn giao contract và tài liệu tích hợp cho Android Studio Agent. |
| `agent-review/CHANGELOG.md` | **Cập nhật** | Ghi nhật ký thực hiện Task T04 Backend. |

---

## 2. API Contract & Phương thức trong `ProfileRepository`

### 2.1. Khởi tạo Repository

Android Studio Agent (`ProfileViewModel.java`) có thể khởi tạo Repository theo một trong các cách sau:

```java
// Cách 1: Khởi tạo tiện lợi qua Context (khuyến nghị cho Factory)
ProfileRepository profileRepository = new ProfileRepository(applicationContext);

// Cách 2: Khởi tạo qua Singleton
ProfileRepository profileRepository = ProfileRepository.getInstance(applicationContext);

// Cách 3: Dependency Injection với các thành phần riêng lẻ
ProfileRepository profileRepository = new ProfileRepository(
        ApiClient.createService(ProfileApi.class),
        SessionManager.getInstance(applicationContext),
        AuthRepository.getInstance(applicationContext)
);
```

---

### 2.2. Lấy thông tin hồ sơ phiên hiện tại: `getCurrentProfile`

```java
Call<List<Profile>> call = profileRepository.getCurrentProfile(result -> {
    if (result.isSuccess()) {
        Profile profile = result.getData();
        // Cập nhật giao diện:
        // tv_profile_display_name <- profile.getDisplayName()
        // tv_profile_handle       <- "@" + profile.getHandle()
        // et_profile_fullname     <- profile.getFullName()
        // et_profile_phone        <- profile.getPhoneDisplay()
        // et_profile_email        <- profile.getEmail() (chỉ đọc)
        // et_profile_username_fixed <- profile.getHandle() (chỉ đọc)
        // badge                   <- profile.getRoleBadge()
    } else {
        // Xử lý lỗi theo typed error:
        // result.getErrorType() == ApiResult.ErrorType.AUTH -> Hết hạn phiên / chưa đăng nhập -> Chuyển hướng Login
        // result.getHttpStatus() == 404 -> Hồ sơ chưa tồn tại
        // Lỗi mạng, timeout -> Hiển thị thông báo và nút Thử lại (btnRetryProfile)
    }
});
```

- **Phân quyền & RLS:** Sử dụng JWT của phiên hiện tại để server áp dụng policy `profile_read_self` (`user_id = auth.uid()`). Không phụ thuộc vào UUID truyền từ bên ngoài.
- **Dữ liệu bổ trợ:** Tự động nạp `email` từ token của phiên và truy vấn vai trò từ `user_roles` (`CUSTOMER`, `ADMIN`, `STAFF`).
- **Xử lý danh sách rỗng (404):** Nếu tài khoản chưa có bản ghi profile trên DB, Repository trả về typed error HTTP 404 để UI hiển thị trạng thái `tvProfileEmpty` phù hợp.

---

### 2.3. Cập nhật hồ sơ người dùng: `updateCurrentProfile`

```java
Call<List<Profile>> call = profileRepository.updateCurrentProfile(
        newFullName, // chuỗi họ và tên từ et_profile_fullname
        newPhone,    // chuỗi số điện thoại từ et_profile_phone (chấp nhận 098... hoặc +84...)
        result -> {
            if (result.isSuccess()) {
                Profile updated = result.getData();
                // Thông báo cập nhật thành công, cập nhật lại UI
            } else {
                // Xử lý lỗi: VALIDATION (tên trống, phone sai chuẩn), AUTH (hết phiên), HTTP...
                String errorMsg = result.getMessage();
            }
        }
);
```

- **Ràng buộc Schema & Validation:**
  - `full_name`: Bắt buộc không trống, tối đa 120 ký tự (ràng buộc `profiles_name_length`).
  - `phone_e164`: Tự động chuẩn hóa từ số nội địa (ví dụ `0987654321` → `+84987654321`). Kiểm tra regex `^\+[1-9][0-9]{7,14}$` (ràng buộc `profiles_phone_format`). Chuỗi trống hoặc null được xử lý an toàn (schema cho phép phone null).
  - **Không gửi các trường bị cấm:** `ProfileUpdateRequest` được thiết kế chặt chẽ, chỉ serialize các trường `full_name`, `phone_e164`, `avatar_path`. Không thể gửi `user_id`, `role`, hay `email` lên server, tuân thủ nghiêm ngặt RLS `profile_edit_self`.

---

### 2.4. Đăng xuất: `logout`

```java
profileRepository.logout(result -> {
    // result.getData() -> "Đã đăng xuất."
    // Token và session.enc đã được xóa trên máy.
    // Điều hướng về LoginActivity với cờ clear task:
    // intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
});
```

- Ủy quyền thực thi cho `AuthRepository.logout()`, thu hồi token trên Supabase Auth (nếu có mạng) và xóa sạch dữ liệu phiên mã hóa trong `SessionManager`.

---

## 3. Bảng ánh xạ trường dữ liệu với View trên `activity_profile.xml`

| View ID trên layout | Cột / Thuộc tính nguồn | Phương thức trên `Profile` | Ghi chú quyền & hành vi |
| :--- | :--- | :--- | :--- |
| `tv_profile_display_name` | `full_name` / `email` | `profile.getDisplayName()` | Ưu tiên họ tên; fallback tiền tố email |
| `tv_profile_handle` | `email` username | `profile.getHandle()` | Phần tên trước `@` của email |
| `iv_profile_avatar` | `avatar_path` | `profile.getAvatarPath()` | Load qua Glide / drawable mặc định |
| `et_profile_fullname` | `full_name` | `profile.getFullName()` | **Được phép chỉnh sửa** (tối đa 120 ký tự) |
| `et_profile_phone` | `phone_e164` | `profile.getPhoneDisplay()` | **Được phép chỉnh sửa** (hiển thị dạng `098...`) |
| `et_profile_email` | Auth User `email` | `profile.getEmail()` | **Chỉ đọc** (không có cột email trong `profiles`) |
| `et_profile_username_fixed` | Handle / Username | `profile.getHandle()` | **Chỉ đọc / Khóa** (`android:enabled="false"`) |
| Badge chức vụ / VIP | `user_roles.role` | `profile.getRoleBadge()` | "Thành viên", "Quản trị viên", "Nhân viên" |

---

## 4. Xử lý lỗi và an toàn bảo mật

1. **Phiên hết hạn / Chưa đăng nhập:**
   - Trả về `ApiResult.failure(ApiResult.ErrorType.AUTH, 401, "...")`.
   - Android Studio Agent chỉ cần quan sát `result.getErrorType() == ApiResult.ErrorType.AUTH` để chuyển hướng người dùng về `LoginActivity`.
2. **Ngăn chặn leo quyền:**
   - Hoàn toàn không sử dụng `service_role` key trên client.
   - Các trường phân quyền `user_roles` chỉ đọc qua policy `roles_read_self`. Không có endpoint hay API nào cho phép client ghi đè bảng `user_roles`.
3. **An toàn vòng đời request:**
   - Các phương thức API đều trả về `Call<?>` giúp `ProfileViewModel` có thể gọi `call.cancel()` khi `onCleared()` để hủy kết nối nếu người dùng thoát màn hình trước khi request hoàn tất.

---

## 5. Phân định hiện trạng kiểm thử (Testing Status)

- **Đã kiểm tra bằng Static Code Review:**
  - [x] Ánh xạ đầy đủ các cột schema `public.profiles` (`user_id`, `full_name`, `phone_e164`, `avatar_path`, `created_at`, `updated_at`).
  - [x] Ánh xạ bảng `public.user_roles` (`user_id`, `role`, `granted_at`).
  - [x] Kiểm tra ràng buộc độ dài tên (≤ 120 ký tự) và chuẩn E.164 của số điện thoại.
  - [x] Phân tách rõ ràng dữ liệu Auth (`email`) và dữ liệu hồ sơ (`profiles`).
  - [x] Đảm bảo DTO `ProfileUpdateRequest` chỉ chứa các cột được cấp quyền UPDATE trong RLS.
  - [x] Tái sử dụng trọn vẹn `ApiClient`, `SessionManager`, `AuthRepository`, `ApiResult`, `RepositoryCallback`.

- **Chưa kiểm thử thực tế (Pending Runtime Verification):**
  - [ ] Chưa chạy build Gradle APK (tuân thủ chỉ thị không tự chạy build).
  - [ ] Chưa chạy trên Emulator / thiết bị thật.
  - [ ] Chưa kiểm thử tương tác live với Supabase Auth và cơ sở dữ liệu cloud.
  - [ ] Chưa kiểm tra kịch bản negative test tài khoản khác cập nhật hồ sơ chéo trên RLS live.

---

**KẾT LUẬN:** Backend & Data Layer của Task T04 đã được triển khai hoàn chỉnh, sẵn sàng để Android Studio Agent xây dựng `ProfileViewModel` và tích hợp `ProfileActivity`.
