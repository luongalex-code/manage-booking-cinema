# CineApp – Android cinema booking

Ứng dụng Android đặt vé rạp phim dùng Supabase. Project có luồng khách hàng, thanh toán SePay VietQR, vé QR, hủy đặt vé và giao diện quản trị.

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

- Khách hàng: chọn phim → suất chiếu → đăng nhập → giữ ghế → chuyển khoản VietQR → mở vé QR.
- Admin: đăng nhập tài khoản ADMIN → quản lý phim/rạp/phòng/ghế/suất → xem booking → quét QR check-in.
- Kiểm tra cạnh tranh đặt ghế bằng hai tài khoản trên hai thiết bị; chỉ một tài khoản được giữ cùng một ghế.

## Triển khai SePay VietQR

Webhook của project đang cấu hình trong app là `https://otlhrzwjssuciyvetwwl.supabase.co/functions/v1/sepay-webhook`.
Với staging, dùng `https://<project-ref>.supabase.co/functions/v1/sepay-webhook` và cấu hình Android trỏ đúng project đó.

1. Trên staging đã có schema CineApp, chạy [migration SePay](backend/migrations/20261202_001_sepay_vietqr.sql) rồi [migration giữ ghế 5 phút](backend/migrations/20261203_001_checkout_five_minute_hold.sql) trong Supabase SQL Editor. Migration SePay đặt tài khoản nhận VietinBank **105884779343**, tên hiển thị **CINEMA DKT**. Xác nhận lại tài khoản nhận trước khi chuyển tiền thật. Nếu dựng database mới, hoàn tất [các baseline](backend/baseline/README.md) trước.
2. Trong **Supabase → Edge Functions → Secrets**, đặt `SEPAY_WEBHOOK_SECRET` bằng secret dùng chung với SePay HMAC. Supabase cung cấp sẵn `SUPABASE_URL` và `SUPABASE_SECRET_KEYS` hoặc `SUPABASE_SERVICE_ROLE_KEY` cho Edge Function. Android tiếp tục chỉ dùng `SUPABASE_URL` và `SUPABASE_PUBLISHABLE_KEY` trong `local.properties`.
3. Đăng nhập Supabase CLI và chạy từ gốc repo:

   ```powershell
   supabase functions deploy sepay-webhook --project-ref "<project-ref>" --no-verify-jwt --use-api
   ```

   SePay gửi chữ ký HMAC của riêng họ. Edge Function kiểm tra chữ ký và timestamp trước khi gọi RPC đối soát.
4. Trong SePay, tạo webhook cho **tiền vào** của tài khoản VietinBank trên, gửi **JSON**, chọn **HMAC-SHA256**, nhập cùng secret và URL ở trên. Nếu bật nhận diện mã ở SePay, thêm tiền tố **DKT**, hậu tố **20 ký tự**, loại **Số và chữ**. Để bộ lọc chỉ gửi khi có mã ở trạng thái tắt trong lúc thử, vì backend cũng đọc mã từ nội dung chuyển khoản khi SePay để trống trường mã. Nội dung QR có dạng `SEVQR DKT…` và hỗ trợ trường hợp VietinBank chèn nội dung trước `SEVQR`. [Xác thực SePay](https://developer.sepay.vn/vi/sepay-webhooks/xac-thuc) · [Cấu hình mã](https://developer.sepay.vn/vi/sepay-webhooks/cau-hinh-ma-thanh-toan)
5. Chạy [kiểm tra SQL](backend/verification/verify_sepay_vietqr.sql) trên staging riêng. Script tạo đơn mẫu trong một transaction rồi rollback. Chạy test webhook bằng `node --test supabase/functions/sepay-webhook/webhook.test.mjs`. Thử SePay Test mode với webhook và secret của staging trước khi cấu hình Live.
6. Khi thử tiền thật, tạo suất test với giá nhỏ phù hợp, giữ một ghế và mở mã QR từ bản Android mới. Dùng ứng dụng ngân hàng kiểm tra tên và tài khoản nhận, số tiền và nội dung trước khi xác nhận chuyển. Sau đó kiểm tra đơn tự chuyển sang thành công, xuất hiện đúng một vé cho mỗi ghế và giao dịch có `processing_status = 'PROCESSED'` trong `payment_webhook_events`. Dùng chức năng gửi lại cùng webhook trong SePay để xác nhận vé vẫn chỉ phát hành một lần.

Triển khai thời hạn giữ ghế trước khi cài bản Android mới. Các lượt giữ ghế mới có thời hạn 5 phút, còn lượt đã tạo vẫn dùng thời hạn ban đầu.

Triển khai migration và bản Android mới cùng đợt. Sau migration SePay, các bản Android cũ gọi xác nhận demo sẽ không phát hành vé mới. Đơn demo đã hoàn tất vẫn đi qua luồng cũ.

Đơn chưa trả tiền có thể hủy giữ ghế. Khoản chuyển thiếu/thừa, đến sau thời hạn, đến sau khi hủy hoặc chuyển thêm sau khi đơn đã trả tiền được lưu để đối soát. Các giao dịch này không cấp thêm vé. Rạp xử lý hoàn tiền thủ công cho giao dịch SePay. App chặn hủy đơn SePay đã thanh toán qua nút hủy vé cũ để tránh trả ghế khi chưa đối soát.

Truy vấn đọc dành cho người vận hành khi đối soát:

```sql
select e.provider_event_id, p.booking_id, e.error_message, e.sanitized_payload, e.received_at
from public.payment_webhook_events e
left join public.payments p on p.id = e.payment_id
where e.provider = 'SEPAY' and e.processing_status = 'IGNORED'
order by e.received_at desc;
```
