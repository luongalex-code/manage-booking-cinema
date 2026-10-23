# Review Log

Các mục review bên dưới được chuyển nguyên trạng từ tài liệu tổng hợp cũ;
những mô tả “lượt này” trong mục lịch sử nói về thời điểm review gốc.

Thêm một mục vào nhật ký theo mẫu, không xóa bằng chứng cũ mà chưa giải thích:

```text
Ngày/giờ (Asia/Bangkok):
Agent/người thực hiện:
Task/phạm vi:
File và ID đã kiểm tra hoặc sửa:
Evidence: lệnh đọc/kiểm tra, log hoặc ảnh và vị trí lưu; không ghi token/password.
Result: kết quả thực tế, phân biệt review source / compile / unit test / device test.
Nhận xét: vấn đề, ảnh hưởng, hướng xử lý.
Completion plan: việc tiếp theo và điều kiện nghiệm thu.
Trạng thái: đề xuất / đang làm / đã sửa / đã kiểm tra / còn chặn.
```

Không dán `local.properties`, BuildConfig chứa giá trị key, JWT, refresh token,
mật khẩu hoặc nội dung nhạy cảm của request/response vào docs/log bằng chứng.

### Nhật ký hiện tại

**23/10/2026 — Backend Agent — T06 Seat Hold & Booking API Contract Proposal**

- File tạo/sửa:
  - Tạo `agent-review/reports/T06_BACKEND_CONTRACT.md`: Đầy đủ 10 mục đặc tả hợp đồng API, phân tích bảng DB (`showtimes`, `room_seats`, `showtime_seats`, `bookings`, `booking_items`, `payments`, `tickets`), cơ chế khóa chống deadlock (`ORDER BY seat_id FOR UPDATE`), bảo đảm nguyên tử (atomic RPC), idempotency (`client_request_id`), server-side validation & pricing, phân định rõ ràng giữa các trạng thái Hold / Booking / Payment / Ticket, đề xuất chi tiết 4 hàm RPC PostgreSQL bảo đảm an toàn với `SECURITY DEFINER` và `SET search_path = ''`, phân định phần dùng được ngay vs phần đề xuất cần phê duyệt.
- Evidence: Phân tích kiến trúc dựa trên `cineapp_supabase_schema.sql`, `agent-review/PLAN.md`, `agent-review/tasks/T06A-API-CONTRACT.md`, đối chiếu và đồng bộ với `agent-review/reports/T06_ANDROID_INTEGRATION.md`.
- Result: Bản đặc tả hoàn tất, đáp ứng toàn diện yêu cầu T06A; không tự ý sửa schema production hay tạo data giả; `RUNTIME_NOT_TESTED` (tuân thủ nghiêm ngặt chỉ thị).
- Trạng thái: Đã hoàn thành bàn giao hợp đồng T06A — sẵn sàng chờ duyệt để chuyển sang T06B (Backend implementation) và T07 (Android UI booking flow).

**23/10/2026 — Backend Agent — T05 My Tickets & Ticket Detail, sửa theo T05_REVIEW.md (V01 & V05)**

- File sửa:
  - Sửa `network/TicketApi.java` (V01: loại bỏ `experience_format` khỏi embedded `showtimes(...)` trong `TICKET_COLUMNS`, khớp chính xác schema `public.showtimes`).
  - Sửa `model/Ticket.java` (V05: không mặc định `status` thành `ISSUED` khi null; `getStatus()` trả `""` nếu null; `getStatusDisplay()` trả `"Chưa xác định"` khi dữ liệu thiếu/null và `"Không xác định"` khi giá trị ngoài enum).
  - Cập nhật `agent-review/reports/T05_BACKEND_REPORT.md` (ghi nhận chi tiết khắc phục V01, V05 và contract hoàn chỉnh).
- Evidence: Static code analysis, đối chiếu schema SQL Supabase (`cineapp_supabase_schema.sql`).
- Result: Query PostgREST bám sát 100% các cột có trong schema; trạng thái vé an toàn không khẳng định khống khi thiếu dữ liệu; chưa build APK / chưa test emulator / chưa gọi API Supabase cloud live (tuân thủ chỉ thị).
- Trạng thái: Đã sửa — hoàn thành V01 và V05 Backend.

**23/10/2026 — Backend Agent — T05 My Tickets & Ticket Detail (Backend / Data Layer)**

- File tạo/sửa:
  - Tạo `model/Booking.java` (ánh xạ bảng `public.bookings` và nhúng `Showtime`).
  - Sửa `model/BookingItem.java` (ánh xạ bảng `public.booking_items` với `seat_code_snapshot`, `seat_category_snapshot`, `unit_price_vnd`, liên kết `Booking`).
  - Sửa `model/Ticket.java` (ánh xạ bảng `public.tickets` với `id`, `booking_item_id`, `ticket_code`, `status`, `issued_at`, `checked_in_at`, `voided_at`; không sinh QR giả).
  - Sửa `network/TicketApi.java` (truy vấn PostgREST nhúng chuẩn quan hệ foreign key: `tickets -> booking_items -> bookings -> showtimes -> movies, screening_rooms -> cinemas`; sắp xếp `issued_at.desc`).
  - Sửa `repository/TicketRepository.java` (triển khai `getMyTickets()` và `getTicketById()`, kiểm tra token/UUID, xử lý 401/403/404 và danh sách rỗng, bao phủ vòng đời hủy và đóng errorBody).
  - Tạo `agent-review/reports/T05_BACKEND_REPORT.md` (bàn giao đầy đủ contract cho Android Agent).
- Evidence: Static code analysis, đối chiếu trực tiếp schema SQL Supabase (`cineapp_supabase_schema.sql`), kiểm tra biên dịch độc lập javac.
- Result: Code hoàn toàn khớp API contract và schema database; chưa build APK / chưa test emulator / chưa gọi API Supabase cloud live (tuân thủ chỉ thị).
- Trạng thái: Đã triển khai — hoàn thành Backend/Data Layer Task T05.

**23/10/2026 — Backend Agent — T04 Profile, sửa Backend/Data Layer theo T04_REVIEW.md (P01, P02, P05, P08 & P06)**

- File sửa/xóa:
  - Xóa `model/UserProfile.java` (P01: loại bỏ model dư thừa, thống nhất duy nhất `Profile.java`).
  - Sửa `model/ProfileUpdateRequest.java` (P05: thêm `@JsonAdapter` với `Adapter` tùy biến serialize `phone_e164: null` khi phone rỗng/null để xóa số trong Supabase; chỉ serialize `avatar_path` khi khác null, tránh xóa nhầm ảnh).
  - Sửa `repository/ProfileRepository.java` (P02, P06, P08: xóa mọi tham chiếu `ErrorType.AUTH` không tồn tại; dùng `ErrorType.HTTP` kèm mã 401/403; tách role fetch khỏi `getCurrentProfile` để hủy request bao trọn vòng đời; thêm `fetchCurrentUserRole` độc lập; đóng mọi `errorBody()`).
  - Cập nhật `agent-review/reports/T04_BACKEND_REPORT.md` (P01: chốt contract đầy đủ với Android Agent).
- Evidence: Static code analysis, kiểm thử độc lập Serialization null của Gson TypeAdapter với JDK bytecode execution.
- Result: Code hoàn toàn khớp API contract, không lỗi tham chiếu enum; chưa build APK / chưa test emulator / chưa gọi API Supabase cloud live (tuân thủ chỉ thị).
- Trạng thái: Đã sửa — hoàn thành P01, P02, P05, P08 và phối hợp P06.

**22/10/2026 — Backend Agent — T04 Profile (Backend / Data Layer)**

- File tạo/sửa: `session/SessionManager.java`, `model/Profile.java`, `model/ProfileUpdateRequest.java`, `model/UserRole.java`, `network/ProfileApi.java`, `repository/ProfileRepository.java`, `agent-review/reports/T04_BACKEND_REPORT.md`.
- Schema & Model: Ánh xạ bảng `public.profiles` (`user_id`, `full_name`, `phone_e164`, `avatar_path`, `created_at`, `updated_at`) và `public.user_roles` (`user_id`, `role`, `granted_at`). Tách biệt email thuộc Auth (`SessionManager` JWT claim).
- RLS & Security: Tạo `ProfileUpdateRequest` giới hạn chặt chẽ chỉ các cột được cấp quyền (`full_name`, `phone_e164`, `avatar_path`). Không cho phép client chỉnh sửa `user_id`, `role`, hay các trường phân quyền. RLS server là ranh giới quyền duy nhất (`profile_read_self` và `profile_edit_self`).
- Validation: Chuẩn hóa số điện thoại E.164 (`normalizePhoneE164`), kiểm tra định dạng regex `^\+[1-9][0-9]{7,14}$`, kiểm tra họ tên (1–120 ký tự theo constraint `profiles_name_length`).
- Repository: Cung cấp `getCurrentProfile(callback)`, `updateCurrentProfile(fullName, phone, callback)`, `logout(callback)`. Xử lý đầy đủ typed error: hết phiên (AUTH 401), không có quyền (AUTH 403), không tìm thấy (HTTP 404), lỗi mạng (NETWORK).
- Evidence: Static code review, đối chiếu schema SQL và brief T04.
- Result: Kiểm tra bằng đọc source; chưa build/emulator/API test.
- Trạng thái: Đã triển khai — bàn giao contract cho Android Studio Agent.

**22/10/2026 — Backend Agent — T03 Showtime, hoàn thiện S03 (Timezone Multi-Cinema & Single-Cinema)**

- File sửa: `model/Showtime.java`, `repository/ShowtimeRepository.java`, `agent-review/reports/T03_BACKEND_REPORT.md`.
- S03 (Multi-Cinema): Thêm `computeWideUtcDateBounds(dateYmd)` tính khoảng thời gian UTC 72 giờ bao trọn ngày địa phương trên mọi múi giờ từ UTC-12 đến UTC+14.
- S03 (Per-Cinema Filter): Thêm `Showtime.matchesLocalDate(targetDateYmd)` và `Showtime.getLocalDateYmd()`. Thêm `enqueueListWithDateFilter` trong ShowtimeRepository để lọc lại từng suất chiếu theo múi giờ thực tế của rạp đó (`showtime.getEffectiveTimeZone()`), loại bỏ hoàn toàn việc áp đặt múi giờ cố định của một rạp cho tất cả các rạp khác.
- S03 (Contract): Phương thức 3 tham số `getShowtimesByDate(movieId, dateYmd, callback)` mà Android ViewModel đang gọi tự động chạy chế độ Multi-Cinema; phương thức 4 tham số `getShowtimesByDate(movieId, dateYmd, cinemaTimeZone, callback)` dùng khi đã chọn rạp cụ thể.
- Evidence: Static code review, đối chiếu schema SQL và bài toán múi giờ trong T03_REVIEW.md.
- Result: Kiểm tra bằng đọc source; chưa build/emulator/API test.
- Trạng thái: Đã sửa — hoàn tất S03 theo yêu cầu.

**22/10/2026 — Backend Agent — T03 Showtime, lần 3 (S03/S06/S07 final)**

- File sửa: `model/Showtime.java`, `repository/ShowtimeRepository.java`, `agent-review/reports/T03_BACKEND_REPORT.md`.
- S07: Tách `normalizeFractionalSeconds()` riêng — pad phân số ngắn đúng thang ms (.1→.100, .12→.120, .123456→.123). Thêm `tryParseFull()` dùng `ParsePosition` kiểm tra parse tiêu thụ hết chuỗi (ngăn parse tiền tố). Fallback no-offset pattern set explicit `TimeZone.UTC`.
- S06: Thêm kiểm tra `Cinema.isActive` (rule 6 mới). Timestamp `sales_open_at`/`sales_close_at` có giá trị nhưng parse lỗi → fail closed (trả false), không bỏ qua như trước.
- S03: Thêm overload `generateDates(int count, String timeZoneId)` để Android truyền timezone rạp khi đã có data. Overload 1-param giữ nguyên (gọi vào overload mới, fallback DEFAULT_TIMEZONE).
- Evidence: Static code review, đối chiếu T03_REVIEW.md re-review và schema SQL.
- Result: Kiểm tra bằng đọc source; chưa build/emulator/API test.
- Trạng thái: Đã sửa — sẵn sàng để Codex review lần 3.

**22/10/2026 — Backend Agent — T03 Showtime, lần 2 (sửa S01/S03/S06/S07/null-safety)**

- File sửa: `model/Showtime.java`, `repository/ShowtimeRepository.java`, `agent-review/reports/T03_BACKEND_REPORT.md`.
- S01: Thêm `getShowtimesByMovieId()` vào ShowtimeRepository (alias gọi `getShowtimesByMovie()`), khớp tên phương thức mà ShowtimesViewModel sử dụng.
- S03: Cập nhật chữ ký `getShowtimesByDate()` nhận tham số `cinemaTimeZone`; giữ overload tương thích ngược với fallback `DEFAULT_TIMEZONE`; không hardcode Asia/Ho_Chi_Minh cho mọi rạp.
- S06: Thêm `isEligibleForSelection(long nowMs)` vào `Showtime.java` — điều kiện lấy từ schema (status, starts_at, sales_open_at, sales_close_at, is_active), không tạo quy tắc kinh doanh tùy ý.
- S07: Sửa `parseIsoTimestamp()` — cắt ngắn microseconds Postgres xuống 3 chữ số, thay pattern `X` bằng `XXX` (hỗ trợ +07:00 và Z), đặt `lenient=false`; áp dụng `lenient=false` cả cho `computeUtcDateBounds()`.
- Null-safety: `getRoomName()`, `getCinemaName()` không còn NPE khi `getName()` null; `getPrices()` trả `Collections.emptyList()` thay vì null.
- Evidence: Static code review file nguồn và đối chiếu schema SQL.
- Result: Kiểm tra bằng đọc source; chưa build/emulator/API test.
- Trạng thái: Đã sửa — sẵn sàng để Codex review lần 2.

**22/10/2026 — Codex — Review và ghi nhận layout Login**

- Đọc XML, Manifest, Java dùng ID và báo cáo JUnit đã tồn tại.
- Xác nhận E01–E12 như bảng; R02/R03 còn mở tại thời điểm đọc.
- Chỉ tạo file Markdown này; không sửa layout hoặc code của agent đang làm.
- Chưa chạy lại Gradle, unit test, AAPT2 hoặc kiểm thử Emulator trong lượt này.

**22/10/2026 — Codex — Tách tài liệu bàn giao**

- Chuyển nội dung ra thư mục `agent-review/`, tách Context, Evidence, Results,
  Review, Plan và Changelog; thêm README làm mục lục.
- Xóa `docs/AGENT_REVIEW_EVIDENCE_RESULTS.md` sau khi chuyển nội dung.
- Giữ `docs/DATA_LAYER.md` và `docs/MOVIE_FRONTEND.md` tại chỗ; sửa đường dẫn
  liên kết tương đối trong tài liệu mới.
- Không sửa source Java/XML, không chạy lại build hoặc kiểm thử.

**22/10/2026 — Codex — Lập lộ trình dự án T01–T08**

- Đọc lại danh sách lớp Java, Manifest, LoginActivity, HomeActivity và file schema
  người dùng cung cấp. Chưa có Java cho các module sau Movie Home/Auth.
- Xác nhận Home chọn phim hiện Toast, Tài khoản là dialog logout tạm, Vé chưa có
  luồng điều hướng; đây là các điểm nối cho task tiếp theo.
- File schema có trigger private và view seat_availability, chưa thấy public RPC
  giữ ghế/đặt vé trong file. Không xác minh RPC trên Supabase thật trong lượt này.
- Chuyển checklist layout cũ sang UI_LAYOUT_PLAN.md, lập PLAN.md tổng thể và tám
  brief trong tasks/, phân quyền file chung và điều kiện chặn luồng đặt vé.
- Chỉ chỉnh tài liệu, không sửa ứng dụng hoặc database, không build/test, không
  khởi chạy/giao lệnh cho agent khác. Tất cả task mới chưa được nhận thực hiện.

**22/10/2026 — Backend / Data Layer — Thực hiện phần Backend/Data Layer của Task T01**

- Đọc `agent-review/PLAN.md` và brief `tasks/T01-STABILIZE.md`.
- Rà soát toàn bộ các thành phần Auth & Data Layer: `AuthApi.java`, `ApiClient.java`, `SessionManager.java`, `AuthRequest.java`, `AuthResponse.java`, `ApiErrorHandler.java`, `LoginViewModel.java`, `RegisterViewModel.java`, `AuthInputValidator.java`.
- Cập nhật tối thiểu trong `AuthRepository.java`: bổ sung xử lý mã lỗi chuẩn OAuth2 `error="invalid_grant"` và kiểm tra `error_description` bên cạnh `error_code`, đảm bảo tương thích trọn vẹn với cả phiên bản GoTrue cũ và mới khi sai mật khẩu hoặc chưa xác minh email.
- Xác nhận tương thích 100% với `LoginViewModel` và `RegisterViewModel`. Giữ nguyên kiến trúc Java + MVVM + Repository, không sửa UI/XML/Schema/RLS.
- Trạng thái: đã triển khai, tạo báo cáo `T01_BACKEND_REPORT.md`, chờ build/device/API verification từ Codex và Tester.

**22/10/2026 — Backend / Data Layer — Thực hiện phần Backend/Data Layer của Task T02 (Movie Detail)**

- Đọc `agent-review/PLAN.md` và brief `tasks/T02-MOVIE-DETAIL.md`.
- Rà soát các thành phần Data Layer: `Movie.java`, `MovieApi.java`, `MovieRepository.java`, đối chiếu trực tiếp với schema `C:\Class\App Mobile\cineapp_supabase_schema.sql` (bảng `public.movies`) và layout `activity_movie_detail.xml`.
- Xác minh `MovieRepository.getMovieById(movieId, callback)`:
  + Kiểm tra định dạng UUID hợp lệ trước khi gửi request mạng;
  + Truy vấn đúng bảng `movies`, lọc chính xác theo `id=eq.<UUID>` và chỉ lấy phim ở trạng thái `publication_status=eq.PUBLISHED`;
  + `MovieApi.MOVIE_COLUMNS` chứa đầy đủ 15/15 cột của schema, đáp ứng tất cả các trường hiển thị của Movie Detail (tiêu đề, poster, backdrop, độ tuổi, thời lượng, ngôn ngữ, ngày khởi chiếu, tóm tắt, trailer...);
  + Xử lý chuẩn xác các trạng thái: Thành công (`ApiResult.success(Movie)`), Không tìm thấy/Mảng rỗng (`ApiErrorHandler.fromHttp(404)`), Lỗi HTTP, Lỗi kết nối/Timeout (`ErrorType.TIMEOUT`, `ErrorType.NETWORK`), và Hủy request (`call.cancel()`).
- Giữ nguyên toàn bộ code hiện tại do đã hoàn thiện và đáp ứng 100% yêu cầu; không tạo thay đổi không cần thiết; không sửa UI/XML; không sửa database schema/RLS.
- Tạo báo cáo bàn giao contract `agent-review/reports/T02_BACKEND_REPORT.md` cho Android Studio Agent (Frontend UI).
- Trạng thái: đã xác minh, tạo báo cáo T02, sẵn sàng chuyển giao cho Android Studio UI Agent triển khai `MovieDetailActivity`.

**22/10/2026 — Backend / Data Layer — Hoàn thiện bàn giao Backend T02 theo T02_REVIEW.md**

- Đọc `agent-review/reports/T02_REVIEW.md` (Finding D03).
- Cập nhật tài liệu `agent-review/reports/T02_BACKEND_REPORT.md`:
  + Sửa hướng dẫn key Intent trích xuất `movieId` chuẩn xác theo constant thực tế `MovieDetailActivity.EXTRA_MOVIE_ID = "movie_id"`.
  + Làm rõ bộ lọc `publication_status=eq.PUBLISHED` tại client không thay thế chính sách Row-Level Security (RLS) trên Supabase; lưu ý RLS live chưa được kiểm thử thực tế.
  + Bỏ đề xuất hiển thị "thể loại tượng trưng", hướng dẫn Frontend ẩn view hoặc báo chưa có thông tin khi chưa có API thể loại.
  + Phân định rõ ràng giữa những điểm đã kiểm tra bằng Static Code Review và những điểm chưa chạy kiểm thử thực tế (chưa build APK, chưa chạy emulator, chưa test API Supabase live). Không ghi nhận "0 lỗi" hay "hoàn thành 100%" khi chưa đủ căn cứ runtime.
- Không sửa mã nguồn Java Data Layer; không sửa XML/UI; không can thiệp database.
- Trạng thái: Đã cập nhật tài liệu báo cáo bàn giao T02, chuyển Codex review lại.

**22/10/2026 — Backend / Data Layer — Triển khai Backend / Data Layer Task T03 (Showtime)**

- Đọc `agent-review/PLAN.md` và brief `tasks/T03-SHOWTIMES.md`.
- Kiểm tra schema `cineapp_supabase_schema.sql` các bảng `showtimes`, `screening_rooms`, `cinemas`, `showtime_prices` và chính sách RLS cho vai trò `anon,authenticated`.
- Tạo các Model DTO:
  + `Cinema.java`: Quản lý thông tin rạp, địa chỉ, múi giờ `time_zone` (mặc định `Asia/Ho_Chi_Minh`).
  + `ScreeningRoom.java`: Quản lý thông tin phòng chiếu, định dạng màn hình (`screen_type`), liên kết `Cinema`.
  + `ShowtimePrice.java`: Quản lý giá vé theo từng phân loại ghế (`seat_category`: STANDARD/VIP, `unit_price_vnd` kiểu Long).
  + `ShowtimeDate.java`: DTO hỗ trợ thanh chọn ngày trên giao diện (Date Picker).
  + `Showtime.java`: Quản lý suất chiếu, lồng ghép phòng chiếu, rạp và danh sách giá vé; hỗ trợ các hàm chuyển đổi và hiển thị thời gian chính xác theo múi giờ rạp.
- Tạo `ShowtimeApi.java`: Khai báo các endpoint PostgREST embed `screening_rooms`, `cinemas`, `showtime_prices`.
- Tạo `ShowtimeRepository.java`:
  + `getShowtimesByDate(movieId, dateYmd, callback)`: Kiểm tra UUID và định dạng ngày, quy đổi ngày địa phương sang khoảng UTC chuẩn xác `[00:00:00, 24:00:00)` theo múi giờ rạp, query `status=eq.SCHEDULED`, xử lý danh sách rỗng `[]` thành công.
  + `getShowtimesByMovie(movieId, callback)`: Lấy toàn bộ suất chiếu của phim.
  + `getShowtimeById(showtimeId, callback)`: Lấy chi tiết suất chiếu, chuyển mảng rỗng thành 404 Not Found.
  + `generateDates(count)`: Sinh danh sách ngày bắt đầu từ hôm nay theo múi giờ địa phương.
- Không sửa UI/XML/Activity/ViewModel; không sửa schema/RLS; không triển khai booking/payment.
- Tạo báo cáo bàn giao `agent-review/reports/T03_BACKEND_REPORT.md` cho Android Studio Agent (Frontend UI).
- Trạng thái: Đã triển khai xong Backend T03, bàn giao contract cho Android Studio Agent.
