# CineApp — Kế hoạch thực hiện dưới góc nhìn Project Leader

Cập nhật: **22/10/2026**, Asia/Bangkok. Lượt này chỉ điều chỉnh PLAN và brief,
không triển khai code, không chạy build/API/SQL và không giao task cho agent.

## 1. Baseline và quyết định phạm vi

- Source đã có Auth, Session và Movie Home/Data Layer; phải tái sử dụng.
- XML các màn hình đã có. Đọc source mới nhất trước khi tạo class hoặc đổi ID.
- Login vẫn là launcher; hiện Login trước, tiếp tục phiên lưu qua nút người dùng.
- Schema cũ tham chiếu: `C:\Class\App Mobile\cineapp_supabase_schema.sql`.
  File này là đầu mối đối chiếu, không chứng minh schema/RLS/RPC trên cloud giống hệt.
- Storage được người dùng xác nhận: bucket public `movie-posters`, poster_path
  là path tương đối; project URL lấy từ BuildConfig. T00 phải xác minh hoạt động thật.
- Kết quả 26 unit test và GET 200 [] trước đây là lịch sử, không thay build hoặc
  kiểm thử dữ liệu thật cho bản source hiện tại.
- Giữ hướng T01–T08; bổ sung T00, tách T06 thành T06A/T06B. Có **10 brief thực thi**.
- T01 không được viết lại Authentication/Data Layer. T02/T03 dùng Supabase thật.
  T04/T05 độc lập sau T01, không phụ thuộc Booking hoặc lẫn nhau.
- T07 chỉ gọi API nghiệp vụ server; không INSERT/UPDATE booking, payment hoặc
  seat state từ Android, không tự xác nhận trả tiền hay phát hành vé.

## 2. Lộ trình và dependency

```text
T00 — môi trường, schema, fixture, Storage, UI
 ├─ T01 — hoàn thiện tích hợp Login/Register/Session
 │   ├─ T02 — chi tiết phim thật → T03 — suất chiếu thật ───┐
 │   ├─ T04 — hồ sơ cá nhân, RLS                          │
 │   └─ T05 — vé chỉ đọc, RLS                             ├─ T08 review/regression
 └─ T06A — API Contract → duyệt → T06B Backend kiểm chứng ─┤
                                    + T03 → T07 đặt đơn ──┘
```

Ưu tiên bàn giao: **Auth/UI ổn định → Home/chi tiết phim/lịch chiếu → hồ sơ và vé
chỉ đọc → chọn ghế/đơn chờ thanh toán**. Không gọi mốc cuối là hoàn tất thanh toán.

| Task | Mục tiêu/đầu ra | Dependency mở triển khai | Readiness hiện tại |
| --- | --- | --- | --- |
| [T00](tasks/T00-ENVIRONMENT.md) | Ma trận môi trường/schema/dữ liệu/Storage/UI | Source và tài liệu đã được cung cấp | **Sẵn sàng bắt đầu kiểm kê**; cloud/fixture chờ quyền và dữ liệu |
| [T01](tasks/T01-STABILIZE.md) | Hoàn thiện tích hợp Auth/UI hiện có | T00 xác nhận môi trường build và phần Auth/UI | Sẵn sàng review source; chưa mở triển khai đầy đủ trước gate T00 |
| [T02](tasks/T02-MOVIE-DETAIL.md) | Chi tiết phim thật, nối Home → Detail | T01 + T00 gate phim/Storage | Chờ gate |
| [T03](tasks/T03-SHOWTIMES.md) | Chọn ngày/suất thật, nối Detail → Showtimes | T02 + T00 gate rạp/phòng/lịch/giá | Chờ T02 và dữ liệu |
| [T04](tasks/T04-PROFILE.md) | Hồ sơ và logout, điều hướng hoàn chỉnh | T01 + T00 gate Auth/profiles/RLS | Chờ gate; độc lập T02/T03/T05 |
| [T05](tasks/T05-TICKETS.md) | Danh sách/chi tiết vé thật, chỉ đọc | T01 + T00 gate vé/RLS/fixture | Chờ gate; độc lập T04/T06/T07 |
| [T06A](tasks/T06A-API-CONTRACT.md) | Contract API giữ ghế/đặt đơn được duyệt | T00 xác minh schema, RPC và quy tắc nghiệp vụ | Có thể đọc chuẩn bị; chốt contract sau T00 |
| [T06B](tasks/T06B-BACKEND-IMPLEMENTATION.md) | Backend thực thi, deployed và kiểm chứng an toàn | T06A được duyệt + môi trường/quyền triển khai cụ thể | Chưa sẵn sàng |
| [T07](tasks/T07-BOOKING-FLOW.md) | Android chọn/giữ ghế, tạo/xem đơn qua API | T03 + **T06B đã triển khai và kiểm chứng** | Bị chặn; tài liệu contract chưa đủ |
| [T08](tasks/T08-INTEGRATION.md) | Review, regression và nghiệm thu cuối | Task trong mốc bàn giao tự tích hợp và build xong | Chờ các module |

T00 dùng gate theo module; thiếu fixture vé không chặn T02 nếu gate phim đã qua.
T05 được code độc lập nhưng thiếu vé thật thì chưa nghiệm thu dữ liệu thật.
Mốc chỉ đọc có thể được review riêng; không ghi T07 đã hoàn thành nếu server chưa có.

## 3. File ownership — ai chịu trách nhiệm sửa

Tất cả owner hiện **chưa được gán tên agent**. Khi được giao việc, ghi task,
người giữ quyền, file, thời điểm nhận/trả quyền và trạng thái vào nhật ký bàn giao.
Owner là trách nhiệm chuyên môn; quyền sửa file chung phải được điều phối riêng.

| File/nhóm file | Owner trách nhiệm | Quy tắc |
| --- | --- | --- |
| ApiClient, ApiResult, RepositoryCallback, ApiErrorHandler | Backend nền tảng, PL điều phối | Không nhân bản; sửa tối thiểu theo lỗi/contract đã thống nhất |
| SessionManager, AuthApi/AuthRepository, DTO Auth | Auth hiện có, PL điều phối | T01 chỉ tái sử dụng/sửa lỗi cụ thể; T04 xin lượt sửa mở rộng tối thiểu |
| Manifest, HomeActivity, menu điều hướng | Task tích hợp liên quan, PL giữ lịch | Từng task tự sửa và build trong lượt độc quyền; không dồn sang T08 |
| Gradle, version catalog, settings, wrapper | Owner môi trường/build | Khóa sửa độc quyền; không nâng version/JDK theo ý riêng |
| colors/dimens/styles/theme/strings chung, drawable dùng chung | Owner UI | Không ghi đè file nguyên khối; ưu tiên resource riêng theo module |
| Layout Login/Register | T01 | Không đồng thời refactor cùng agent UI khác |
| Layout Detail, Showtimes và item tương ứng | T02/T03 | Một owner cho mỗi layout; đọc lại ID trước sửa |
| Layout Profile, MyTickets/TicketDetail/item vé | T04/T05 | Không sửa chéo module khi không có lý do |
| Layout ghế/xác nhận, API/DTO Booking | T07 | Chỉ mở khi T06B qua gate |
| SQL/RPC/grants của Backend Booking | T06B | Không ghi đè schema cũ; migration có review và quyền môi trường rõ |

Cơ chế file chung: yêu cầu lượt sửa → owner điều phối xác nhận không trùng →
đọc lại diff → task tự tích hợp → build → trả quyền kèm evidence.
Nếu có xung đột, dừng ghi file chung và điều phối; không bỏ dở điều hướng rồi báo xong.
Agent không được khôi phục backup đè source mới hoặc xóa code của agent khác.

## 4. Quy tắc dữ liệu và môi trường

- T00 kiểm tra schema cũ/live, grants/RLS, RPC thực tế; không xin đưa secret/service
  role vào APK/chat. Chỉ dùng quyền đã được cung cấp đúng môi trường.
- Fixture tối thiểu nằm trong Supabase test/dev được cho phép, có ID thực và
  quan hệ đúng schema; không đặt phim/suất/ghế/vé giả vào Java.
- SQL seed/migration phải được review và có quyền chạy rõ; tài liệu kế hoạch
  không cấp quyền ghi production, đổi RLS hoặc tự tạo tài khoản.
- T02/T03 nghiệm thu bằng dữ liệu Supabase thật. Nếu [], hiển thị empty đúng;
  ghi thiếu dữ liệu và chờ fixture, không kết luận test dữ liệu thật thành công.
- T04/T05 dùng JWT/RLS theo người dùng; UUID/filter client không phải cơ chế cấp quyền.
- Giá VND BIGINT dùng long/Long; lịch TIMESTAMPTZ theo timezone rạp.
- Không network đồng bộ trên main thread; giữ Java/XML, MVVM/Repository và giao diện.
- Không để dữ liệu nhạy cảm, password, token hoặc key trong evidence/log/docs.

## 5. Mỗi task tự tích hợp và kiểm tra build

Quy định này thay cho kế hoạch cũ từng dồn điều hướng/build vào người tích hợp.
Khi được giao thực thi task, agent chịu trách nhiệm chạy build liên quan trong
môi trường được phép, ghi lệnh/kết quả và mốc source (commit nếu có, nếu không dùng
thời điểm + danh sách/hash file). **Lượt chỉnh tài liệu này không chạy build.**

- Task Android: tự nối entry point, Manifest, Intent/back stack/menu trong phạm vi;
  không tham chiếu Activity chưa có. Build app debug thành công trước bàn giao.
- T00/T06A không tạo màn hình: xác minh route/Intent contract hiện có, không cần
  sửa điều hướng vô cớ; T00 xác nhận baseline build, T06A ghi build compatibility.
- T06B: tự kiểm chứng migration/function/API trong test/dev được duyệt, ghi kết quả
  build/lint/compile phù hợp công nghệ Backend; không thay thế bằng Android APK build.
- T06A là tài liệu: không có artifact code để build riêng; phải ghi N/A cùng lý do,
  kèm baseline/compatibility, không giả vờ có backend đã build/deploy.
- T08 chỉ review, regression và nghiệm thu; lỗi chưa tích hợp hoặc chưa build phải
  trả lại task owner. T08 không trở thành task viết nốt các module.
- Nếu thiếu quyền build/device/cloud, ghi BLOCKED hoặc pending verification theo
  phần bị thiếu; không đánh dấu task đã nghiệm thu.
- Device/Auth thật và ghi dữ liệu test phải nằm trong môi trường/tài khoản người
  dùng cho phép. Không tự thêm bộ test/script ngoài nhu cầu task; thống nhất phạm vi
  kiểm thử, ưu tiên case kiểm tra hành vi quan trọng.

Mỗi bàn giao có đủ: mục tiêu đã đạt, file sửa, API/Intent contract, output build,
evidence dữ liệu thật/RLS hoặc phần còn thiếu, lỗi còn mở và đường dẫn kết quả.
Trạng thái chuẩn: chưa nhận → đang làm → đã triển khai/chờ xác minh → nghiệm thu,
hoặc blocked có lý do/người cần cung cấp. Không dùng test report cũ để nghiệm thu mới.

## 6. Backlog chưa được mở triển khai

| Hạng mục | Điều kiện mở riêng |
| --- | --- |
| Payment thật, provider/webhook, đối soát, refund | Chốt nghiệp vụ, môi trường/provider và phê duyệt Backend |
| QR Ticket thực tế, xác minh/check-in, chống dùng lại | Vé hợp lệ từ server và contract xác minh, quyền nhân viên |
| Admin CRUD/quản lý nội dung/phòng/ảnh | Quyền Admin phía server, UI và API riêng |
| Sơ đồ ghế tùy chỉnh, layout phòng không đều | Mô hình sơ đồ/phối hợp UI-Backend được duyệt; T07 chỉ sơ đồ chuẩn từ dữ liệu |
| Auto-login, thay đổi hành vi khởi động | Chỉ khi người dùng đổi yêu cầu Login-first |

Không mở rộng âm thầm backlog để đủ demo. Đơn PENDING_PAYMENT không phải vé đã trả tiền.

## 7. Hướng dẫn nhận task

Đọc PLAN + brief tương ứng và CONTEXT; yêu cầu mới trong PLAN này được ưu tiên
nếu checklist cũ còn ghi không build hoặc dồn tích hợp sang T08.
Xác nhận dependency, gate dữ liệu và lượt sửa shared files trước khi code.
Tự tích hợp điều hướng + kiểm tra build, rồi bàn giao evidence để review.
Không có agent nào tự động được giao việc từ các tài liệu này.

Checklist layout cũ vẫn ở [UI_LAYOUT_PLAN.md](UI_LAYOUT_PLAN.md); đọc như lịch sử
và danh sách kiểm tra, không ghi đè yêu cầu Project Leader mới.
