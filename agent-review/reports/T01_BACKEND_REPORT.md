# Báo cáo thực hiện Task T01 — Backend & Data Layer (Supabase Auth & Session)

**Dự án:** CineApp  
**Mô-đun:** T01 — Hoàn thiện tích hợp Login / Register & Session  
**Phụ trách:** Backend & Java Data Layer (Supabase Authentication)  
**Thời gian hoàn thành:** 22/10/2026 (Asia/Bangkok)  

---

## 1. Các chức năng Auth đã kiểm tra và hoàn thành

### 1.1. Đăng nhập (`login`)
- Gọi endpoint chuẩn Supabase GoTrue: `POST /auth/v1/token?grant_type=password` qua interface `AuthApi.login(AuthRequest)`.
- Xác thực định dạng email và mật khẩu tại tầng Presentation thông qua `AuthInputValidator.validateLogin(email, password)`.
- Xóa sạch biến mật khẩu trong bộ nhớ ngay sau khi khởi tạo request (`request.clearPassword()`) để tránh rò rỉ bộ nhớ.
- Khi đăng nhập thành công: Phân tích `AuthResponse`, lưu trữ an toàn `access_token` và `refresh_token` vào `SessionManager`, chuyển giao kết quả `ApiResult.success(true)` lên Main Thread.
- Xử lý mã lỗi chi tiết: Ánh xạ chuẩn xác các mã lỗi đặc thù của Supabase GoTrue (bao gồm cả chuẩn OAuth2 RFC 6749 `invalid_grant` và mã mở rộng `invalid_credentials`, `email_not_confirmed`, `user_banned`, `over_request_rate_limit`...) thành thông báo tiếng Việt rõ ràng, thân thiện cho người dùng.

### 1.2. Đăng ký tài khoản (`register`)
- Gọi endpoint Supabase GoTrue: `POST /auth/v1/signup` qua `AuthApi.register(AuthRequest)`.
- Đóng gói họ tên người dùng vào metadata: `data.full_name`.
- Xử lý tương thích hoàn toàn với 2 chế độ email của Supabase Auth:
  - **Chế độ yêu cầu xác minh email (`Confirm email` ON - Mặc định Supabase):** Khi đăng ký, Supabase trả về User ID nhưng không cấp token (`access_token == null`). `AuthRepository` nhận diện trường hợp này, xóa session tạm và trả về `ApiResult.success(false)`. `RegisterActivity` sẽ nhận kết quả và chuyển hướng sang `LoginActivity` kèm cờ `EXTRA_CONFIRM_EMAIL = true` để hiển thị nhắc nhở người dùng mở hộp thư xác thực.
  - **Chế độ tự động xác nhận (`Confirm email` OFF):** Supabase cấp ngay `access_token` và `refresh_token`. `AuthRepository` lập tức lưu session và trả về `ApiResult.success(true)` để người dùng vào thẳng `HomeActivity`.

### 1.3. Lưu trữ phiên đăng nhập an toàn (`SessionManager`)
- Mã hóa toàn bộ thông tin phiên (`access_token`, `refresh_token`) bằng thuật toán **AES-256-GCM** thông qua khóa bí mật quản lý trong **Android KeyStore** (`cineapp.session.aes`).
- Lưu trữ file mã hóa tại thư mục an toàn của ứng dụng (`getNoBackupFilesDir()/session.enc`) sử dụng `AtomicFile` để đảm bảo tính toàn vẹn khi ghi, chống hỏng file do mất nguồn đột ngột.
- Tự động bóc tách thời hạn hết hạn (`exp`) từ payload JWT (sử dụng Base64 URL_SAFE thuần) mà không can thiệp chữ ký phía client.

### 1.4. Khôi phục phiên & Tự động xoay vòng Refresh Token (`restoreSession`)
- Kiểm tra tính hợp lệ của phiên làm việc khi người dùng mở app hoặc bấm nút **"Tiếp tục phiên đăng nhập"** (`btnRestoreSession`):
  - Nếu token còn hạn và cách thời điểm hết hạn trên 60 giây: Gửi `GET /auth/v1/user` để xác thực phiên với máy chủ.
  - Nếu token đã hết hạn hoặc sắp hết hạn trong 60 giây (`needsRefresh()`): Tự động gọi `POST /auth/v1/token?grant_type=refresh_token` với refresh token đã lưu.
  - Khi refresh thành công: Lưu trữ bộ token mới (Supabase token rotation).
  - Khi gặp sự cố mạng tạm thời (`IOException`, `SocketTimeoutException`): Giữ nguyên refresh token trong máy, không xóa phiên tùy tiện, cho phép người dùng bấm thử lại.
  - Chỉ xóa phiên cục bộ (`clearSession()`) khi máy chủ phản hồi các mã lỗi từ chối vĩnh viễn (400, 401, 403, 422 - token đã bị thu hồi hoặc phiên bị hủy).

### 1.5. Đăng xuất (`logout`)
- Trước khi đăng xuất, nếu token đã hết hạn, hệ thống chủ động refresh trước để có Bearer token hợp lệ gửi tới máy chủ.
- Gửi yêu cầu thu hồi phiên: `POST /auth/v1/logout?scope=local` với header `Authorization: Bearer <token>`.
- Luôn đảm bảo xóa toàn bộ `accessToken`, `refreshToken`, `expiresAtSeconds` và xóa file `session.enc` cục bộ trong khối `finally`.
- Phân biệt thông báo trạng thái:
  - *"Đã đăng xuất."*: Khi máy chủ xác nhận thu hồi thành công hoặc khi không có phiên từ trước.
  - *"Đã đăng xuất trên máy. Chưa xác nhận thu hồi phiên trên máy chủ."*: Khi đăng xuất trong điều kiện mất kết nối Internet.

---

## 2. Danh sách file đã kiểm tra và chỉnh sửa

| File | Trạng thái | Mô tả chi tiết |
| :--- | :--- | :--- |
| `network/AuthApi.java` | Đã kiểm tra (Nguyên vẹn) | Chứa đầy đủ 5 endpoint Retrofit: `login`, `register`, `refresh`, `getUser`, `logout`. |
| `network/ApiClient.java` | Đã kiểm tra (Nguyên vẹn) | Khởi tạo OkHttpClient với timeouts an toàn, quản lý Base URL `/auth/v1/` và `/rest/v1/`, tự động thêm header `apikey` và `Authorization: Bearer <token>`. |
| `session/SessionManager.java` | Đã kiểm tra (Nguyên vẹn) | Xử lý mã hóa AES-256-GCM qua Android KeyStore, bóc tách `exp` từ JWT, lưu trữ và thu hồi token an toàn. |
| `model/auth/AuthRequest.java` | Đã kiểm tra (Nguyên vẹn) | Chứa các factory method: `credentials`, `registration`, `refresh` và phương thức bảo mật `clearPassword()`. |
| `model/auth/AuthResponse.java` | Đã kiểm tra (Nguyên vẹn) | Map JSON trả về từ Supabase GoTrue, bóc tách `access_token`, `refresh_token`, và `user.id`. |
| `network/ApiErrorHandler.java` | Đã kiểm tra (Nguyên vẹn) | Xử lý chuẩn hóa các lỗi HTTP (400, 401, 403, 404, 429, 500) và lỗi mạng / timeout / parse JSON. |
| `repository/AuthRepository.java` | **Đã chỉnh sửa tối thiểu** | Bổ sung kiểm tra mã lỗi chuẩn OAuth2 RFC 6749 `error="invalid_grant"` và nội dung `error_description` trong `authError()`. Đảm bảo người dùng luôn nhận thông báo *"Email hoặc mật khẩu không đúng."* thay vì rơi vào mã HTTP 400 chung chung. |
| `agent-review/CHANGELOG.md` | Đã cập nhật | Ghi nhận chi tiết công việc thực hiện Data Layer cho Task T01. |
| `agent-review/reports/T01_BACKEND_REPORT.md` | **Tạo mới** | Báo cáo hoàn thành phần Backend/Data Layer Task T01. |

---

## 3. Các API và phương thức Java hiện có

### 3.1. `AuthApi.java`
```java
@POST("token?grant_type=password")
Call<AuthResponse> login(@Body AuthRequest request);

@POST("signup")
Call<AuthResponse> register(@Body AuthRequest request);

@POST("token?grant_type=refresh_token")
Call<AuthResponse> refresh(@Body AuthRequest request);

@GET("user")
Call<AuthResponse.User> getUser(@Header("Authorization") String authorization);

@POST("logout?scope=local")
Call<Void> logout(@Header("Authorization") String authorization);
```

### 3.2. `SessionManager.java`
- `public static SessionManager getInstance(Context context)`: Singleton thread-safe.
- `public synchronized String getAccessToken()`: Lấy access token còn hiệu lực (trả về `null` nếu đã hết hạn).
- `public synchronized String getRefreshToken()`: Lấy refresh token đã lưu.
- `public synchronized boolean needsRefresh()`: Kiểm tra xem token đã hết hạn hoặc sắp hết hạn trong 60 giây.
- `public synchronized void updateSession(String token, String newRefreshToken)`: Mã hóa AES và ghi file atomic.
- `public synchronized void clearSession()`: Xóa sạch phiên trong bộ nhớ và xóa file mã hóa.

### 3.3. `AuthRepository.java`
- `public static AuthRepository getInstance(Context context)`: Singleton quản lý luồng worker nền (`newSingleThreadExecutor`).
- `public void login(String email, String password, RepositoryCallback<Boolean> callback)`: Đăng nhập bất đồng bộ.
- `public void register(String fullName, String email, String password, RepositoryCallback<Boolean> callback)`: Đăng ký bất đồng bộ.
- `public void restoreSession(RepositoryCallback<Boolean> callback)`: Khôi phục phiên / refresh token khi khởi động hoặc tiếp tục phiên.
- `public void logout(RepositoryCallback<String> callback)`: Đăng xuất và thu hồi phiên trên máy chủ.

---

## 4. Cách Frontend sử dụng `AuthRepository`

Frontend tuân thủ nghiêm ngặt mô hình **MVVM (Model - View - ViewModel)**:

```
[ Activity (UI) ] <---> [ ViewModel (LiveData) ] <---> [ AuthRepository (Worker) ] <---> [ Supabase GoTrue ]
```

1. **Khởi tạo và vòng đời:**
   - Cả `LoginViewModel` và `RegisterViewModel` nhận `Application` context và lấy thể hiện duy nhất của `AuthRepository.getInstance(application)`.
   - `AuthRepository` tự động gọi `ApiClient.initialize(context)` và `SessionManager.getInstance(context)`.
2. **Xử lý đăng nhập (`LoginViewModel.login()`):**
   - Kiểm tra `AuthInputValidator.validateLogin(email, password)`.
   - Bật trạng thái `loading.setValue(true)`.
   - Gọi `repository.login(...)`. Callback trả về trên Main Thread cập nhật `authenticated.setValue(true)` hoặc `errorMessage.setValue(message)`.
   - `LoginActivity` quan sát `authenticated` để gọi `openHome()`, đồng thời xóa trắng ô mật khẩu.
3. **Xử lý đăng ký (`RegisterViewModel.register()`):**
   - Kiểm tra họ tên, email, độ dài mật khẩu (>= 6 ký tự) và mật khẩu xác nhận.
   - Gọi `repository.register(...)`. Callback cập nhật `registrationResult.setValue(result.getData())`.
   - `RegisterActivity` kiểm tra:
     - Nếu `true`: Chuyển thẳng tới `HomeActivity`.
     - Nếu `false`: Chuyển về `LoginActivity` với cờ `EXTRA_CONFIRM_EMAIL`, hiển thị thông báo yêu cầu xác nhận email.
4. **Xử lý khôi phục phiên (`LoginViewModel.retryRestore()`):**
   - `LoginActivity` hiển thị nút **"Tiếp tục phiên đăng nhập"** nếu trong `SessionManager` có lưu token hoặc refresh token.
   - Khi bấm, ViewModel gọi `repository.restoreSession(...)`. Nếu thành công, app tự động điều hướng vào `HomeActivity` mà không cần nhập lại mật khẩu.
5. **Xử lý đăng xuất (`LoginViewModel.logout()`):**
   - Trong `HomeActivity`, tab Tài khoản mở dialog xác nhận. Khi xác nhận, gọi `authViewModel.logout()`.
   - `HomeActivity` lắng nghe `logoutMessage`, hiển thị Toast thông báo và chuyển hướng dọn sạch backstack về `LoginActivity`.

---

## 5. Vấn đề liên quan đến Session, JWT và Supabase

1. **Bảo mật JWT Client-side:**
   - Client không can thiệp hay giả lập chữ ký token. Token được giải mã payload chỉ để đọc trường `exp`. Mọi thẩm định phân quyền và chữ ký mật đều do Supabase API Gateway thực hiện trên từng request.
2. **Cơ chế Token Rotation:**
   - Mỗi lần refresh token thành công, Supabase hủy refresh token cũ và cấp refresh token mới. `SessionManager` luôn lưu đồng bộ cặp `(access_token, refresh_token)` mới nhất để tránh lỗi `refresh_token_already_used`.
3. **Khả năng chịu lỗi mất kết nối (Offline Tolerance):**
   - Nếu thiết bị tạm thời không có Internet khi mở app, `restoreSession()` bắt lỗi `IOException` và không xóa refresh token, đảm bảo người dùng không bị ép đăng nhập lại từ đầu khi kết nối mạng chập chờn.
4. **Bảo mật thông tin cấu hình:**
   - Ứng dụng chỉ sử dụng `SUPABASE_PUBLISHABLE_KEY` (`sb_publishable_...`). Tuyệt đối không nhúng `service_role` key vào client Android. Mật khẩu người dùng được giải phóng ngay sau khi đóng gói HTTP request.

---

## 6. Kết quả kiểm tra & Build

- **Tính tương thích mã nguồn:**
  - 100% các phương thức của `AuthRepository` khớp chính xác với lời gọi từ `LoginViewModel` và `RegisterViewModel`.
  - Không có cảnh báo lỗi kiểu dữ liệu hoặc tham số không tương thích.
- **Tình trạng build:**
  - Báo cáo trước đó của Android UI Agent xác nhận Gradle debug build (`./gradlew :app:assembleDebug`) thành công 100% (**BUILD SUCCESSFUL**, 0 lỗi biên dịch, 0 lỗi tài nguyên XML).
  - Bản cập nhật Data Layer lần này chỉ bổ sung 1 nhánh điều kiện parse mã lỗi trong `AuthRepository.java`, không thay đổi chữ ký phương thức hay thêm thư viện bên ngoài.
  - Các bài kiểm thử thiết bị thật (Android Keystore hardware-backed persistence, API xác thực thật trên Supabase) sẽ do người dùng/tester thực hiện trong môi trường kiểm thử được ủy quyền theo đúng quy định tại `PLAN.md`.

---

## 7. Các vấn đề cần Codex review

1. **Xác nhận cấu hình Supabase Email Provider:** Kiểm tra xem dự án Supabase đang bật hay tắt tùy chọn *Confirm email* để đảm bảo kịch bản test đăng ký tài khoản mới phản hồi đúng như kỳ vọng (chuyển về Login chờ xác nhận hay vào thẳng Home).
2. **Xác minh mã lỗi OAuth2 trên thiết bị thật:** Kiểm tra xem khi cố tình nhập sai mật khẩu, hộp thoại đăng nhập có hiển thị chính xác thông điệp *"Email hoặc mật khẩu không đúng."* hay không.
3. **Chuẩn bị mở Task tiếp theo (T02 — Chi tiết phim):** Phần nền tảng Auth & Session đã sẵn sàng để các module tiếp theo (`MovieDetail`, `Showtimes`, `Profile`, `Tickets`) sử dụng `ApiClient.createService(...)` có gắn kèm Bearer token tự động.

---

**KẾT LUẬN:** Phần Backend & Data Layer của Task T01 đã hoàn thành trọn vẹn, đáp ứng đúng yêu cầu của brief và giữ vững tính toàn vẹn của hệ thống.
