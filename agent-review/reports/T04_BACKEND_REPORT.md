# Báo cáo thực hiện Task T04 — Backend & Data Layer (Profile) — Cập nhật lần 2

**Dự án:** CineApp  
**Mô-đun:** T04 — Hồ sơ cá nhân và logout theo quyền người dùng  
**Phụ trách:** Backend & Java Data Layer (Model, API, Repository, Session)  
**Thời gian hoàn thành:** 23/10/2026 (Asia/Bangkok)  
**Căn cứ xử lý:** Báo cáo phản biện `agent-review/reports/T04_REVIEW.md` (P01, P02, P05, P08 và phối hợp P06).

---

## 1. Tóm tắt kết quả xử lý theo `T04_REVIEW.md`

| Finding | Mức độ | Trách nhiệm | Kết quả xử lý |
| :--- | :--- | :--- | :--- |
| **P01** | P1 | Backend & Android | **Đã chốt contract duy nhất:** Xóa bỏ hoàn toàn model trùng lặp `UserProfile.java`. Thống nhất toàn bộ dự án sử dụng `Profile.java`, `ProfileRepository.getCurrentProfile()` và `updateCurrentProfile()`. Cung cấp đầy đủ chữ ký constructor, kiểu dữ liệu, callback và quy tắc trả về. |
| **P02** | P1 | Backend | **Đã xóa bỏ toàn bộ tham chiếu `ApiResult.ErrorType.AUTH`** không tồn tại trong enum chung. Tái sử dụng chuẩn lỗi hiện có: `ApiResult.ErrorType.HTTP` kết hợp với `getHttpStatus() == 401` (xác thực/hết hạn phiên) và `403` (phân quyền/RLS). |
| **P05** | P2 | Backend | **Đã xử lý xóa số điện thoại an toàn:** Thêm `TypeAdapter` riêng cho `ProfileUpdateRequest` qua annotation `@JsonAdapter`. Khi số điện thoại rỗng/null, adapter serialize tường minh `"phone_e164": null` để PostgREST xóa phone trong DB; đồng thời **không serialize** `avatar_path` nếu null, ngăn chặn nguy cơ vô tình xóa ảnh đại diện khi chỉ sửa họ tên/số điện thoại. Không can thiệp cấu hình toàn cục `ApiClient`. |
| **P08** | P2 | Backend | **Tách biệt hoàn toàn request vai trò (role) khỏi luồng tải hồ sơ chính:** `getCurrentProfile()` chỉ gọi REST `profiles`, trả về chính xác `Call<List<Profile>>` của thao tác đó. Việc hủy Call (`call.cancel()`) bao phủ 100% vòng đời request. Không biến bảng `user_roles` thành phụ thuộc bắt buộc làm chậm hoặc hỏng tải hồ sơ. Bổ sung `fetchCurrentUserRole()` độc lập, không che lỗi xác thực 401 và luôn đóng `errorBody()` khi có lỗi HTTP. |
| **P06** | P2 | Phối hợp Android | **Phân định rõ ràng HTTP 401 và 403:** Giúp UI phân biệt chính xác phiên hết hạn (401 → điều hướng đăng nhập lại) và lỗi quyền RLS (403 → hiển thị cảnh báo không có quyền, không ép đăng xuất). |

---

## 2. Danh sách file đã chỉnh sửa / xóa bỏ

| File | Hành động | Chi tiết thay đổi |
| :--- | :--- | :--- |
| `model/UserProfile.java` | **Xóa bỏ** | Loại bỏ model dư thừa, trùng lặp và sai khóa (`id` thay vì `user_id`). Toàn dự án chỉ dùng `Profile.java`. |
| `model/ProfileUpdateRequest.java` | **Chỉnh sửa** | Bổ sung `@JsonAdapter(ProfileUpdateRequest.Adapter.class)` và class tĩnh `Adapter extends TypeAdapter<ProfileUpdateRequest>` điều khiển serialize: luôn ghi `"phone_e164": null` khi phone rỗng/null, chỉ ghi `avatar_path` khi khác null. |
| `repository/ProfileRepository.java` | **Chỉnh sửa** | - Sửa toàn bộ `ApiResult.ErrorType.AUTH` thành `ApiResult.ErrorType.HTTP` kèm status 401/403.<br>- Loại bỏ chuỗi gọi `fetchUserRoleAndDeliver` bên trong `getCurrentProfile()`, trả về Call trực tiếp.<br>- Tách `fetchCurrentUserRole()` thành phương thức độc lập, hỗ trợ hủy và không che lỗi 401.<br>- Đảm bảo luôn đóng `errorBody()` trên mọi nhánh lỗi HTTP.<br>- Bổ sung constructor 2 tham số `(ProfileApi, SessionManager)` bên cạnh constructor 3 tham số và Context. |
| `agent-review/reports/T04_BACKEND_REPORT.md` | **Cập nhật** | Báo cáo chi tiết contract cuối cùng, các điểm khắc phục P01, P02, P05, P06, P08 và danh mục giới hạn chưa kiểm thử. |

---

## 3. Contract cuối cùng bàn giao cho Android Agent

### 3.1. Model `Profile.java`

- **Package:** `com.example.project_final_cinema.model.Profile`
- **Các trường ánh xạ Supabase (`profiles`):**
  - `user_id` (String): UUID người dùng (`auth.users(id)`). Getter: `getUserId()`.
  - `full_name` (String): Họ và tên (tối đa 120 ký tự). Getter: `getFullName()`.
  - `phone_e164` (String, nullable): Chuỗi số điện thoại chuẩn quốc tế (ví dụ: `+84987654321` hoặc `null`). Getter: `getPhoneE164()`.
  - `avatar_path` (String, nullable): Đường dẫn lưu trữ ảnh đại diện. Getter: `getAvatarPath()`.
  - `created_at` (String), `updated_at` (String): Dấu thời gian do Supabase sinh.
- **Các trường bổ trợ Client (từ Auth & Session):**
  - `email` (String, read-only): Email trích xuất từ JWT claim. Getter: `getEmail()`.
  - `role` (String, mặc định `"CUSTOMER"`): Vai trò người dùng. Getter: `getRole()`.
- **Hàm tiện ích UI & Validation:**
  - `getDisplayName()`: Trả về họ tên nếu có; nếu rỗng trả về phần tiền tố email; mặc định `"Người dùng"`.
  - `getHandle()`: Trả về username từ email (ví dụ `"nguyenvana"`).
  - `getPhoneDisplay()`: Chuyển đổi định dạng `+8498...` thành `098...` để hiển thị trên ô nhập liệu thân thiện tại Việt Nam.
  - `getRoleBadge()`: Nhãn tiếng Việt ("Quản trị viên", "Nhân viên", "Thành viên").
  - `Profile.normalizePhoneE164(String rawPhone)`: Chuẩn hóa số điện thoại nội địa thành `+84...`; trả về `null` nếu chuỗi rỗng hoặc chỉ có khoảng trắng.
  - `Profile.isValidPhoneE164(String phone)`: Kiểm tra regex `^\+[1-9][0-9]{7,14}$`. Cho phép `null`.
  - `Profile.isValidFullName(String name)`: Kiểm tra họ tên không rỗng và không quá 120 ký tự.

---

### 3.2. Khởi tạo `ProfileRepository`

Android Studio Agent (`ProfileViewModel.java` / `Factory`) có thể khởi tạo Repository theo các cách:

```java
// Cách 1: Qua Context (khuyến nghị cho Factory ViewModel)
ProfileRepository repo = new ProfileRepository(context);

// Cách 2: Singleton
ProfileRepository repo = ProfileRepository.getInstance(context);

// Cách 3: Dependency Injection 3 thành phần
ProfileRepository repo = new ProfileRepository(profileApi, sessionManager, authRepository);

// Cách 4: Dependency Injection 2 thành phần (không dùng auth)
ProfileRepository repo = new ProfileRepository(profileApi, sessionManager);
```

---

### 3.3. Tải hồ sơ hiện tại: `getCurrentProfile`

```java
Call<List<Profile>> call = profileRepository.getCurrentProfile(new RepositoryCallback<Profile>() {
    @Override
    public void onResult(ApiResult<Profile> result) {
        if (result.isSuccess()) {
            Profile profile = result.getData(); // Non-null Profile object
            // Bind lên UI:
            // tvDisplayName.setText(profile.getDisplayName());
            // tvHandle.setText("@" + profile.getHandle());
            // etFullName.setText(profile.getFullName());
            // etPhone.setText(profile.getPhoneDisplay()); // "098..." hoặc rỗng
            // etEmail.setText(profile.getEmail());
            // etUsernameFixed.setText(profile.getHandle());
        } else {
            int status = result.getHttpStatus();
            ApiResult.ErrorType type = result.getErrorType();
            String message = result.getMessage();

            if (status == 401) {
                // Phiên hết hạn / không xác thực -> điều hướng về LoginActivity
            } else if (status == 403) {
                // Không có quyền truy cập hồ sơ (RLS) -> thông báo lỗi trên UI, không đăng xuất
            } else if (status == 404) {
                // Tài khoản chưa có hồ sơ trên DB -> hiển thị empty state
            } else {
                // Lỗi mạng, timeout, parse -> hiển thị thông báo và nút Thử lại
            }
        }
    }
});

// Hủy request khi ViewModel onCleared():
if (call != null) {
    call.cancel();
}
```

- **Quyền & RLS:** Request gửi kèm header `Authorization: Bearer <token>`, server áp dụng policy `profile_read_self` (`user_id = auth.uid()`).
- **Cancellation:** Trả về trực tiếp Retrofit `Call<List<Profile>>`. Khi gọi `call.cancel()`, kết nối HTTP bị hủy ngay lập tức và callback không bị kích hoạt.
- **Độc lập vai trò:** Không còn chờ gọi bảng `user_roles`. Tải hồ sơ hoàn tất trong 1 round-trip duy nhất.

---

### 3.4. Cập nhật hồ sơ người dùng: `updateCurrentProfile`

```java
Call<List<Profile>> call = profileRepository.updateCurrentProfile(
        fullNameInput, // String từ etFullName
        phoneInput,    // String từ etPhone (có thể để rỗng để xóa số điện thoại)
        new RepositoryCallback<Profile>() {
            @Override
            public void onResult(ApiResult<Profile> result) {
                if (result.isSuccess()) {
                    Profile updatedProfile = result.getData();
                    // Bind trực tiếp dữ liệu chuẩn từ server trả về vào UI:
                    // etFullName.setText(updatedProfile.getFullName());
                    // etPhone.setText(updatedProfile.getPhoneDisplay());
                    // Đóng chế độ sửa (setEditingMode(false))
                } else {
                    if (result.getHttpStatus() == 401) {
                        // Phiên hết hạn -> điều hướng LoginActivity
                    } else if (result.getHttpStatus() == 403) {
                        // Bị chặn quyền cập nhật (RLS)
                    } else if (result.getErrorType() == ApiResult.ErrorType.VALIDATION) {
                        // Lỗi validation tên hoặc định dạng số điện thoại
                    } else {
                        // Lỗi mạng hoặc lỗi hệ thống khác
                    }
                }
            }
        }
);
```

- **Cơ chế xóa số điện thoại (P05):**
  - Khi người dùng xóa trắng ô `etPhone` (chuỗi rỗng), `Profile.normalizePhoneE164("")` trả về `null`.
  - `ProfileUpdateRequest.Adapter` sẽ serialize JSON: `{"full_name":"...","phone_e164":null}`.
  - Supabase PostgREST cập nhật cột `phone_e164` về `NULL` trong database.
  - Trường `avatar_path` không được gửi (omitted), do đó ảnh đại diện cũ **không bao giờ bị xóa nhầm**.
- **Header Prefer:** Gửi kèm `Prefer: return=representation` để nhận lại bản ghi vừa cập nhật từ server, đảm bảo tính toàn vẹn dữ liệu hiển thị.

---

### 3.5. Truy vấn vai trò người dùng (Tùy chọn): `fetchCurrentUserRole`

Nếu có nhu cầu kiểm tra vai trò riêng biệt (Admin/Staff/Customer):

```java
Call<List<UserRole>> call = profileRepository.fetchCurrentUserRole(result -> {
    if (result.isSuccess()) {
        String role = result.getData(); // "CUSTOMER", "ADMIN", "STAFF"
    } else if (result.getHttpStatus() == 401) {
        // Lỗi xác thực 401 không bị che giấu
    }
});
```

---

### 3.6. Đăng xuất: `logout`

```java
profileRepository.logout(result -> {
    // result.getData() -> "Đã đăng xuất."
    // Token và phiên đã được xóa khỏi SessionManager.
    // Điều hướng LoginActivity với FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_CLEAR_TASK
});
```

---

## 4. Các giới hạn chưa kiểm thử (Runtime Testing Status)

Tuân thủ nghiêm ngặt chỉ thị không tự chạy môi trường thử nghiệm:
1. **Gradle Build / APK Compilation:** Chưa thực hiện lệnh `gradlew build` hay `assembleDebug`. Toàn bộ kiểm tra được thực hiện qua Static Code Review và phân tích cú pháp Java bytecode/jar.
2. **Thiết bị thật / Emulator:** Chưa kiểm thử hành vi UI thực tế, render giao diện khi bàn phím ảo hiển thị (IME insets) hay xoay màn hình.
3. **Supabase Cloud Live:** Chưa thực hiện gọi API live tới instance Supabase thật để kiểm chứng RLS `profile_read_self` và `profile_edit_self`.
4. **Negative Test RLS chéo:** Chưa test tình huống token tài khoản A cố tình cập nhật hồ sơ tài khoản B trên database production.

---

**KẾT LUẬN:** Backend & Data Layer đã hoàn thành 100% các yêu cầu P01, P02, P05, P08 và sẵn sàng phối hợp P06 với Android Studio Agent. Dữ liệu contract đã được chốt và đồng bộ. Model trùng lặp `UserProfile.java` đã được dọn dẹp triệt để.