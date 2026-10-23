# T01 — Project Leader / Code Review

Ngày review: **22/10/2026 (Asia/Bangkok)**. Quyết định: **CHANGES_REQUESTED**.

Build debug và 26 unit test hiện có đã qua. Chưa nghiệm thu T01: còn lỗi thông báo
refresh phiên, vấn đề vùng bấm UI và thiếu evidence Auth/device cho các nhánh quan trọng.
Không sửa Java/XML/Gradle, không thay schema/RLS và không khởi chạy Agent trong lượt review.
Phân công dưới đây là yêu cầu bàn giao lại cho owner, không phải tác vụ đã được tự động giao.

## 1. Căn cứ và giới hạn Git diff

Đã đọc PLAN, `tasks/T01-STABILIZE.md`, hai báo cáo Android/Backend; đối chiếu
Activity, ViewModel, validator, Auth API/DTO/Repository, SessionManager, ApiClient,
Manifest, layout Login/Register/Home, styles/dimens và các điểm sử dụng resource.

- `git status --short` trả `fatal: not a git repository`. Không có Git diff/commit
  để xác minh đầy đủ tác giả, thứ tự ghi đè hoặc baseline riêng của hai Agent.
- Đối chiếu nội dung với `.backups/before-ui-refresh-20261021-214946.zip`:
  phần thay đổi AuthRepository đúng là nhánh parse `error`, `error_description`
  và ánh xạ `invalid_grant` như Backend báo cáo.
- Backup nằm **trước đợt thay bộ UI**. Các delta layout, Manifest, MovieAdapter
  so với backup không thể quy hết cho T01 hay một Agent cụ thể.
- Không thấy marker merge conflict trong Java/XML. Chữ ký gọi lớp tương thích.
  Điều này không chứng minh chưa từng có ghi đè âm thầm.
- Snapshot SHA-256 của 125 file source/resource/cấu hình: không thay đổi từ lúc
  chụp snapshot đến cuối kiểm tra. Snapshot được chụp sau build; không phải commit
  hay baseline trước khi Agent sửa.

Evidence cục bộ:

- [Snapshot source](../../app/build/reviews/T01-source-sha256.json).
- [Diff AuthRepository với backup cũ](../../app/build/reviews/T01-auth-backup.diff).
- Log/screenshot trong `app/build/reviews/` là output build, có thể mất khi clean;
  cần lưu vào hệ thống evidence của nhóm trước khi dọn build nếu muốn giữ lâu dài.

## 2. Kết quả từng Agent và ownership

| Agent | Nhận xét | Kết quả |
| --- | --- | --- |
| Android/UI | Tái sử dụng Activity/ViewModel/Auth hiện có, giữ ID cần dùng, form Login và banner Register hoạt động ở smoke test tương ứng. Không có bằng chứng viết lại Data Layer. | Yêu cầu xử lý A01 và bổ sung A02/A03. Không chấp nhận kết luận “hoàn thành trọn vẹn” khi E2E chưa chạy. |
| Backend/Data Layer | Patch AuthRepository nhỏ, không đổi API signatures; so với backup, SessionManager/ApiClient/Auth DTO/ViewModel không đổi. Không thấy thay schema/RLS trong patch được đối chiếu. | Yêu cầu sửa B01, chỉnh báo cáo B02 và bổ sung verification B03. |

Các file Android tự khai sửa: `gradle.properties`, `activity_login.xml`,
`activity_register.xml`, `auth_strings.xml`, `dimens.xml`, `styles.xml` và báo cáo.
Backend tự khai sửa: `AuthRepository.java`, CHANGELOG và báo cáo.
Hai danh sách này không trùng file ứng dụng; chưa thấy xung đột tích hợp hiện tại.

Tuy nhiên chưa có bản ghi nhận/trả quyền sửa file chung theo PLAN. Thay BottomNav
trong styles/dimens ảnh hưởng Home, Main, Profile và MyTickets, vượt phần form Auth
đơn thuần. Sửa JDK phục vụ build có lý do kỹ thuật, nhưng vẫn cần owner môi trường
xác nhận. Không yêu cầu rollback mù khi thiếu baseline; phải bàn giao diff và lý do.

## 3. Findings và yêu cầu sửa theo owner

### B01 — P2 — `invalid_grant` bị hiểu là sai mật khẩu trong luồng refresh

- File: `app/src/main/java/com/example/project_final_cinema/repository/AuthRepository.java`.
- Đoạn liên quan: `refreshSession()` dòng 121–128 gọi chung `authError()`;
  `authError()` dòng 176–194 chuyển mọi `error="invalid_grant"` thành
  “Email hoặc mật khẩu không đúng”, trừ mô tả email chưa xác minh.
- Kịch bản: refresh trả HTTP 400 với `error=invalid_grant`, không có `error_code`,
  mô tả refresh token không hợp lệ. Source sẽ xóa phiên và báo sai mật khẩu dù
  người dùng chỉ bấm tiếp tục phiên, không gửi email/mật khẩu.
- Đây là đường đi xác định từ source, **chưa tái hiện trên Supabase thật**.
- **Owner Backend:** phân biệt ngữ cảnh login và restore/refresh khi ánh xạ lỗi.
  Giữ thông báo an toàn, không hiển thị nguyên văn body server; không viết lại Auth.
  Xác minh login sai mật khẩu, email chưa xác minh và refresh bị từ chối cho thông báo
  đúng từng trường hợp. Không thay đổi quy tắc giữ token khi mất kết nối.

### A01 — P2 — Vùng bấm password toggle quá nhỏ

- `activity_login.xml` dòng 179–185: `iv_toggle_password` chỉ 24×24dp.
- `activity_register.xml` dòng 207–213 và 252–258: hai toggle cũng 24×24dp.
- Listener chỉ gắn trên chính ImageView ở LoginActivity dòng 38 và
  RegisterActivity dòng 70–79; chưa thấy vùng bấm mở rộng/TouchDelegate.
- UI dump Login có bounds 84×84px tại density 560dpi, tương ứng 24×24dp:
  vùng bấm nhỏ là hiện trạng đã kiểm tra, không phải resource bị thiếu.
- **Owner Android/UI:** mở vùng tương tác tối thiểu 48×48dp trong khi giữ kích thước
  icon phù hợp, kiểm tra focus/description và trạng thái icon trước/sau toggle.
  Giữ ID và hợp đồng Activity. Xác minh trên Login và cả hai ô Register.

### A02 — Bàn giao file chung và regression UI chưa đủ

- `values/styles.xml` dòng 28–53, `values/dimens.xml` dòng 31;
  `gradle.properties` dòng cấu hình `org.gradle.java.home`.
- **Owner Android/UI, phối hợp owner UI/build:** ghi rõ quyền sửa và delta của mỗi
  file dùng chung. Kiểm tra BottomNav Home sau đổi chiều cao/typography; không kết
  luận Home không bị ảnh hưởng chỉ từ build hoặc unit test.
- Đường dẫn JDK tuyệt đối chạy được trên máy hiện tại, có rủi ro không dùng được
  trên máy khác. Ghi yêu cầu môi trường hoặc thống nhất cấu hình với owner build;
  không tự nâng JDK/AGP hay mở rộng sửa các module khác.
- Đây là thiếu evidence/khả năng bàn giao; chưa có bằng chứng BottomNav đang hỏng.

### B02 — Báo cáo bảo mật mô tả quá mức thực tế

- `T01_BACKEND_REPORT.md` mục 1.1 và 5.4 nói mật khẩu được xóa ngay sau tạo request.
  Thực tế `AuthRepository.java` dòng 48–54 và 65–83 chỉ `clearPassword()` trong
  `finally`, sau khi execute kết thúc.
- `AuthRequest.clearPassword()` chỉ bỏ tham chiếu String của DTO, không bảo đảm
  xóa mọi bản sao password trong bộ nhớ JVM/HTTP hoặc ô nhập UI.
- **Owner Backend:** sửa mô tả, phân biệt biện pháp đã có và giới hạn; không tuyên bố
  xóa sạch bộ nhớ hay kiểm thử KeyStore phần cứng khi chưa có evidence.

### A03 / B03 — Gate nghiệm thu Auth/device còn thiếu

**Android/UI** kiểm tra font lớn, màn hình nhỏ, IME, toggle, xoay màn hình,
validation/loading; back stack sau login/signup/logout, Home và BottomNav.
**Backend** phối hợp tester xác minh Auth thật bằng tài khoản test được phép:
login đúng/sai, confirmation ON/OFF theo cấu hình môi trường, restore token còn hạn,
refresh gần/hết hạn, refresh bị từ chối, lỗi mạng giữ token, logout online/offline.

Không cần tắt RLS, tạo dữ liệu sản xuất hay tự mở rộng test framework để hoàn thành
các việc này. Ghi từng case PASS/FAIL/NOT RUN kèm evidence đã che thông tin nhạy cảm.
Gate T00 Auth/UI/build chưa có báo cáo đủ căn cứ trong hai bản bàn giao hiện tại.

## 4. Đối chiếu tích hợp và bảo mật từ source

| Hạng mục | Kết quả source review |
| --- | --- |
| Activity → ViewModel → Repository | Lời gọi, kiểu Boolean/String và callback `onResult` khớp. Repository chạy execute trên single worker; callback về main Handler. Không thấy network execute trên main thread trong luồng Auth. |
| ID và resource | Login/Register đủ ID Activity tìm; Home đủ ID màn hình, `nav_home/nav_profile` nằm trong menu. Các toggle là ImageView, input là EditText, validation là TextView phù hợp cast. Resource linking/build qua. |
| Launcher | Manifest chỉ Login có MAIN/LAUNCHER. Register/Home không exported. Login không tự restore ở onCreate; nút tiếp tục phiên gọi retryRestore, đúng Login-first của PLAN. |
| Register | Họ tên vào `data.full_name`; có token → Home, không token nhưng user hợp lệ → Login với EXTRA_CONFIRM_EMAIL. Có chặn submit trùng, validation và loading. |
| Back stack | Login thành công và kết thúc Register dùng NEW_TASK/CLEAR_TASK. Register back quay Login; Home logout callback mở Login và clear task. Các nhánh authenticated chưa kiểm thử E2E. |
| Lưu phiên | AES-256-GCM, AndroidKeyStore, AtomicFile trong noBackupFilesDir. Không thấy lưu password hoặc log token trong các lớp Auth/Session/ApiClient đã kiểm tra. Chưa xác minh persistence qua restart/process death trên device. |
| JWT | Chỉ đọc cấu trúc/exp ở client; không coi đó là xác minh chữ ký. Restore token còn hạn gọi `/user`; Supabase/RLS vẫn chịu trách nhiệm xác thực/phân quyền. |
| Refresh/logout | Worker tuần tự tránh rotation đồng thời trong app; lỗi mạng không clear token khi restore. Logout luôn clear local ở finally, có thông báo khi chưa xác nhận revoke server. B01 còn mở. |
| Request config | URL/key từ BuildConfig, REST lấy token hiện tại; Auth dùng Bearer riêng cho `/user` và logout. Không thấy service_role/secret key literal trong source kiểm tra. Không in local.properties hoặc token vào evidence. |
| Movie/Home | Không thấy thay contract Movie từ patch Backend. 25 unit test liên quan Movie/Home qua; 1 example test qua. Shared BottomNav có ảnh hưởng giao diện cần regression. Home hết token ở onStart đưa về Login; refresh thực hiện qua nút tiếp tục phiên, không có refresh tự động xuyên suốt foreground. |

Giới hạn: Home kiểm tra exp cục bộ không chứng minh tài khoản vẫn được server chấp
nhận. Không kết luận quyền dữ liệu/RLS đã đúng từ việc mở được Activity hoặc build qua.

## 5. Build và kiểm thử thực tế trong lượt review

| Kiểm tra | Kết quả |
| --- | --- |
| Gradle lần đầu trong sandbox | Không chạy tới compile: tải distribution bị `SocketException: Permission denied: getsockopt`. Đây là hạn chế môi trường, không phải lỗi source. |
| Chạy lại với quyền mạng, JAVA_HOME Android Studio JBR | `gradlew.bat :app:assembleDebug :app:testDebugUnitTest --console=plain` → **BUILD SUCCESSFUL in 28s**, 39 tasks, 8 executed/31 up-to-date. Java compile và test task đã thực thi. Không dùng init script thay cấu hình app. |
| Unit test hiện có | **26 tests, 0 failures, 0 errors, 0 skipped**: MovieRepository 12, HomeViewModel 9, PosterUrlResolver 3, MovieAdapterDiff 1, Example 1. Các test này không kiểm tra AuthRepository mới sửa. |
| APK / Emulator | `adb install -r` thành công trên emulator-5554; mở Login cold thành công. Không clear app data, không bấm tiếp tục phiên đã lưu. |
| Smoke Login | Hiện form; submit rỗng báo “Vui lòng nhập địa chỉ email hợp lệ.”; nút đăng ký mở được Register và đủ input/toggle. Font scale 1.0, density 560dpi, màn hình 1440×3120. |
| Smoke Register tiếp theo | **INCONCLUSIVE**: dump sau thao tác submit rỗng lại thấy Login, không còn Register. Không đủ evidence để quy nguyên nhân hoặc gọi đây là test validation/back PASS; cần chạy lại trong device session độc quyền. |
| Auth E2E / session / Home logout | **NOT RUN**: không gửi login/signup/refresh/logout thật, không dùng tài khoản đang lưu để thử. Không xác nhận confirmation, rotation, offline/revocation, Home sau login, logout hoặc RLS thật. |
| UI khác / instrumentation | Chưa chạy font lớn, màn hình nhỏ, IME, rotate, Home BottomNav regression hoặc connected instrumentation test. Không tuyên bố Gradle Sync trong IDE đã được kiểm tra riêng. |

Evidence:

- [Build lần đầu](../../app/build/reviews/T01-build.log), [build/test thành công](../../app/build/reviews/T01-build-retry.log).
- [JUnit XML](../../app/build/test-results/testDebugUnitTest), [HTML test report](../../app/build/reports/tests/testDebugUnitTest/index.html).
- [Login screenshot](../../app/build/reviews/T01-login.png), [Login UI](../../app/build/reviews/T01-login-ui.xml),
  [Login validation](../../app/build/reviews/T01-login-validation.xml), [Register UI](../../app/build/reviews/T01-register-ui.xml).
- `T01-register-validation.xml` và `T01-back-login.xml` là lần smoke không đủ căn cứ,
  không sử dụng làm bằng chứng Register/back stack thành công.

## 6. Quyết định và điều kiện review lại

**CHANGES_REQUESTED — không cập nhật T01 thành APPROVED.**

1. Backend sửa B01 và mô tả B02; cung cấp evidence cho thông báo login/refresh.
2. Android/UI sửa A01; hoàn tất bàn giao shared files A02, không refactor module khác.
3. Hai owner/tester bổ sung A03/B03 và gate T00 tương ứng; ghi rõ case còn NOT RUN.
4. Build lại source hợp nhất sau sửa, chạy regression phù hợp và gửi diff/baseline
   có thể kiểm chứng. PL review lại trước khi nghiệm thu.

**T02 chưa được mở triển khai theo gate hiện tại.** Có thể đọc brief và chuẩn bị
kiểm kê trong T00; chưa coi T01 đã nghiệm thu để bắt đầu sửa tích hợp Home/Manifest.
Sau khi T01 được duyệt và T00 xác minh phim PUBLISHED thật/Storage, công việc kế
tiếp giữ nguyên brief T02: tái sử dụng getMovieById, xây MovieDetail Activity/ViewModel,
nối UUID từ Home trong lượt ownership riêng, kiểm tra dữ liệu Supabase thật và build.
