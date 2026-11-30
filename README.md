# CineApp – Android cinema booking

Ứng dụng Android đặt vé rạp phim dùng Supabase. Project có luồng khách hàng, thanh toán demo, vé QR, hủy/hoàn tiền và giao diện quản trị.

## Yêu cầu

- Android Studio tương thích AGP 9.3.3, Android SDK 37.
- JetBrains Runtime/JDK 25; Gradle tự tìm toolchain qua Foojay khi máy có mạng.
- Một Supabase project đã có schema CineApp.

## Chạy project

1. Sao chép `local.properties.example` thành `local.properties`.
2. Điền Android SDK, `SUPABASE_URL` và publishable key của project; không dùng service-role key trong ứng dụng.
3. Chạy `./gradlew testDebugUnitTest assembleDebug lintDebug` hoặc mở bằng Android Studio.

Trên PowerShell dùng `./gradlew.bat`. File `local.properties` đã được Git bỏ qua.

## Database

- `backend/baseline/20261130_current_rpc_baseline.sql`: bản nguồn các RPC, quyền gọi và nghiệp vụ hiện đang dùng.
- `backend/baseline/20261130_public_tables_baseline.sql`: 23 bảng, constraint, index và view để tạo project mới.
- `backend/baseline/20261130_security_triggers_baseline.sql`: trigger, RLS, policy và quyền bảng hiện hành.
- `backend/migrations/20261023_001_t06_seat_hold_and_booking_rpcs.sql`: phần giữ ghế/đặt vé gốc.
- `backend/verification/verify_current_rpc_contract.sql`: kiểm tra contract và phân quyền sau khi cài database.
- `backend/verification/verify_admin_bulk_seats_rollback.sql`: kiểm tra tạo nhiều ghế và backfill sơ đồ, luôn rollback.
- `backend/demo/refresh_demo_schedule.sql`: làm mới mốc thời gian demo khi dữ liệu sắp hết hạn.

Baseline chỉ chạy sau schema bảng CineApp và nên thử trên project staging trước. Không chạy script demo trên database production có booking thật.

## Build bản nộp

`./gradlew.bat bundleRelease` tạo AAB tối ưu. Khóa ký phải đặt ngoài Git và cấu hình cục bộ trong Android Studio trước khi xuất bản signed bundle.

## Kiểm thử nhanh

- Khách hàng: đăng nhập → chọn phim → suất chiếu → ghế → thanh toán demo → mở vé QR → hủy vé đủ điều kiện.
- Admin: đăng nhập tài khoản ADMIN → quản lý phim/rạp/phòng/ghế/suất → xem booking → quét QR check-in.
- Kiểm tra cạnh tranh đặt ghế bằng hai tài khoản trên hai thiết bị; chỉ một tài khoản được giữ cùng một ghế.
