# T06B — Supabase PostgreSQL Dev/Test Runtime Verification Plan & Runbook

**Dự án:** CineApp  
**Mô-đun:** Task T06B — Backend Implementation Runtime Verification (Seat Hold & Booking RPCs)  
**Tài liệu tham chiếu:**
- `agent-review/PLAN.md`
- `agent-review/tasks/T06B-BACKEND-IMPLEMENTATION.md`
- `agent-review/reports/T06_BACKEND_CONTRACT.md` (Backend Contract v1.0.0 Revision 4)
- `agent-review/reports/T06B_BACKEND_REPORT.md` (Implementation Handover)
- `agent-review/reports/T06B_REVIEW.md` (Static Review Verdict: `STATIC_APPROVED_PENDING_RUNTIME_VERIFICATION`)
- `backend/migrations/20261023_001_t06_seat_hold_and_booking_rpcs.sql`
- `backend/migrations/20261023_001_t06_seat_hold_and_booking_rpcs_rollback.sql`
- `backend/verification/verify_t06_scenarios.sql`
- Schema tham chiếu: `C:\Class\App Mobile\cineapp_supabase_schema.sql`

**Ngày lập:** 23/10/2026 (Asia/Bangkok)  
**Trạng thái hiện tại:** **`PLANNING_ONLY` / `RUNTIME_NOT_TESTED`**  
**Cổng nghiệm thu:** **`T07_BLOCKED`** (Chặn hoàn toàn việc mở Task T07 hoặc triển khai Client Android cho đến khi hoàn thành xác minh runtime thực tế và được phê duyệt).

---

> [!CAUTION]
> ### NGUYÊN TẮC BẢO VỆ VÀ GIỚI HẠN THỰC THI (GUARDRAILS)
> 1. **KHÔNG TRIỂN KHAI PRODUCTION:** Kế hoạch này tuyệt đối cấm triển khai, kết nối hoặc thực thi trên môi trường Production của CineApp.
> 2. **CHƯA ĐƯỢC PHÉP CHẠY LỆNH:** Không tự ý kết nối tới bất kỳ instance Supabase remote nào khi chưa có sự ủy quyền chính thức (Authorization Sign-Off) từ Project Leader và Product Owner.
> 3. **KHÔNG THAY ĐỔI MÃ NGUỒN RPC:** Không sửa đổi mã nguồn các hàm RPC đã được Static Review phê duyệt (`STATIC_APPROVED_PENDING_RUNTIME_VERIFICATION`) trừ khi phát hiện lỗi logic cụ thể trong quá trình kiểm thử runtime.
> 4. **KHÔNG BẮT ĐẦU T07 HOẶC PAYMENT:** Không viết mã Java Android (T07), không cấu hình cổng thanh toán (Payment Provider, Webhook, VNPay/Momo) hoặc phát hành vé thật trong bước này.

---

## 1. Yêu cầu Môi trường Supabase Dev/Test Độc lập

Để đảm bảo tính khách quan và an toàn tuyệt đối, việc kiểm thử runtime phải được thực hiện trên một môi trường Supabase dev/test hoàn toàn tách biệt:

### 1.1. Tiêu chí Cách ly (Isolation Criteria)
- **Tách biệt hạ tầng:** Sử dụng instance Supabase Local (chạy qua Docker / Supabase CLI) hoặc một Supabase Cloud Project chuyên biệt cho kiểm thử (`cineapp-dev` / `cineapp-test`). Tuyệt đối không dùng chung database, schema hoặc project ref với production.
- **Không có lưu lượng thực tế (Zero Live Traffic):** Môi trường kiểm thử không được có người dùng thật, ứng dụng khách đang kết nối hoặc các tiến trình background scheduler/cron không kiểm soát.
- **Tắt các worker bên ngoài:** Tạm dừng các cron job định kỳ hoặc payment webhook listeners khác trong quá trình chạy bộ kiểm thử để tránh làm sai lệch trạng thái khóa và giao dịch.
- **Khả năng Snapshot & Restore:** Hệ thống cơ sở dữ liệu phải cho phép tạo snapshot (hoặc backup logic `pg_dump`) và khôi phục nhanh (`pg_restore` / Docker volume reset) về trạng thái fixture ban đầu sau mỗi kịch bản Part B có commit dữ liệu.

### 1.2. Cấu hình Kỹ thuật Bắt buộc của Cơ sở dữ liệu
- **PostgreSQL Version:** PostgreSQL 15.x trở lên (tương đương chuẩn hạ tầng Supabase hiện hành).
- **Transaction Isolation:** Cấu hình mặc định của kết nối là `READ COMMITTED` (`SHOW transaction_isolation;` phải trả về `read committed`).
- **Phần mở rộng bắt buộc (Extensions):**
  - `pgcrypto` hoặc `uuid-ossp` (phục vụ sinh và xử lý UUID v4).
  - `pg_cron` (tùy chọn trong trường hợp kiểm thử tự động hóa scheduler mức database).
- **Hệ thống Vai trò Cơ sở dữ liệu (Database Roles):**
  - Vai trò quản trị (`postgres`): Dùng cho phiên quan sát (Observer Session), tiền kiểm tra (Preflight), chạy migration và snapshot. Cần có quyền `SUPERUSER` hoặc thành viên role `pg_read_all_stats`.
  - `anon`: Vai trò chưa xác thực (dùng để kiểm tra từ chối quyền).
  - `authenticated`: Vai trò người dùng đã xác thực (dùng để chạy các RPC nghiệp vụ đặt vé).
  - `service_role`: Vai trò dịch vụ nội bộ có quyền tối cao (dùng để chạy RPC dọn dẹp `expire_pending_bookings`).

---

## 2. Danh mục Kiểm kê Trước Triển khai (Read-Only Pre-Deployment Inventory Checklist)

Trước khi thực hiện lệnh migration forward, người vận hành bắt buộc phải chạy script kiểm kê chỉ đọc (Read-Only) trên môi trường mục tiêu và ghi lại kết quả vào Biên bản Kiểm kê (Inventory Log):

```sql
-- SCRIPT KIỂM KÊ TRƯỚC TRIỂN KHAI (CHỈ ĐỌC)
-- 1. Kiểm tra phiên bản PostgreSQL & Transaction Isolation
SELECT version() AS pg_version, current_setting('transaction_isolation') AS default_isolation;

-- 2. Kiểm tra các extensions đã cài đặt
SELECT extname, extversion FROM pg_extension WHERE extname IN ('pgcrypto', 'uuid-ossp', 'pg_cron');

-- 3. Kiểm tra các bảng nghiệp vụ cốt lõi theo Schema tham chiếu
SELECT table_name, table_type 
FROM information_schema.tables 
WHERE table_schema = 'public' 
  AND table_name IN (
    'cinemas', 'screening_rooms', 'room_seats', 'showtimes', 
    'showtime_prices', 'showtime_seats', 'bookings', 
    'booking_items', 'payments', 'tickets'
  )
ORDER BY table_name;

-- 4. Kiểm tra View seat_availability
SELECT table_name, view_definition 
FROM information_schema.views 
WHERE table_schema = 'public' AND table_name = 'seat_availability';

-- 5. Kiểm tra ràng buộc CHECK toàn vẹn trạng thái ghế (showtime_seats_valid_state)
SELECT conname, pg_get_constraintdef(oid) AS constraint_def
FROM pg_constraint
WHERE conrelid = 'public.showtime_seats'::regclass
  AND conname = 'showtime_seats_valid_state';

-- 6. Kiểm tra các RPC hiện hữu trên schema public (phát hiện nếu đã có phiên bản cũ)
SELECT 
  p.proname,
  pg_get_function_identity_arguments(p.oid) AS identity_args,
  pg_get_userbyid(p.proowner) AS owner_name,
  p.prosecdef AS is_security_definer,
  p.proconfig AS function_configs,
  p.proacl AS function_acls
FROM pg_proc p
JOIN pg_namespace n ON n.oid = p.pronamespace
WHERE n.nspname = 'public'
  AND p.proname IN (
    'hold_seats_and_create_booking',
    'get_my_active_hold_seats',
    'get_booking_hold_status',
    'release_seat_hold',
    'expire_pending_bookings'
  );

-- 7. Kiểm tra trạng thái RLS (Row Level Security) trên các bảng liên quan
SELECT tablename, rowsecurity, hasrules 
FROM pg_tables 
WHERE schemaname = 'public' 
  AND tablename IN ('bookings', 'booking_items', 'showtime_seats');
```

### Tiêu chí Đạt điều kiện Kiểm kê (Pre-deployment Gate Criteria)
1. Phiên bản PostgreSQL $\ge 15.0$, `transaction_isolation` = `read committed`.
2. Toàn bộ 10 bảng nghiệp vụ và View `seat_availability` tồn tại đầy đủ, đúng tên cột và kiểu dữ liệu.
3. Ràng buộc `showtime_seats_valid_state` tồn tại nguyên vẹn, đảm bảo:
   - `AVAILABLE`/`BLOCKED`: `allocation_booking_id IS NULL` và `hold_expires_at IS NULL`.
   - `HELD`: `allocation_booking_id IS NOT NULL` và `hold_expires_at IS NOT NULL`.
   - `BOOKED`: `allocation_booking_id IS NOT NULL` và `hold_expires_at IS NULL`.
4. Nếu 5 RPC trên **đã tồn tại** từ trước:
   - Bắt buộc trích xuất và sao lưu mã nguồn DDL và ACL hiện tại (`pg_get_functiondef(oid)`) ra file backup trước khi chạy forward migration.
5. Nếu 5 RPC trên **chưa tồn tại**: Ghi nhận trạng thái "Clean Target".

---

## 3. Quy trình Di chuyển Thuận (Forward Migration) & Điều kiện Tiên quyết Hoàn tác (Rollback)

### 3.1. Trình tự Di chuyển Thuận (Forward Migration Sequence)
1. **File nguồn:** `backend/migrations/20261023_001_t06_seat_hold_and_booking_rpcs.sql`.
2. **Đặc điểm giao dịch:** File được đóng gói trọn vẹn trong một transaction duy nhất (`BEGIN; ... COMMIT;`). Mọi lỗi cú pháp hoặc xung đột quyền sẽ tự động rollback toàn bộ, không để lại trạng thái dở dang (partial deployment).
3. **Lệnh thực thi định danh chính xác file:**
   ```powershell
   psql "$DEV_TEST_DSN" -X -v ON_ERROR_STOP=1 -f "backend/migrations/20261023_001_t06_seat_hold_and_booking_rpcs.sql"
   ```
4. **Hậu kiểm tra sau Migration (Post-Migration Verification):**
   - Xác nhận 5 hàm RPC được tạo thành công với owner hợp lệ.
   - Xác nhận cờ `prosecdef = true` (SECURITY DEFINER) và `proconfig = {search_path=""}` cho cả 5 hàm.
   - Xác nhận ACL tối thiểu:
     - `anon`: Không có quyền EXECUTE trên bất kỳ hàm nào trong 5 hàm.
     - `authenticated`: Được cấp quyền EXECUTE trên 4 hàm người dùng (`hold_seats_and_create_booking`, `get_my_active_hold_seats`, `get_booking_hold_status`, `release_seat_hold`). Bị từ chối quyền trên `expire_pending_bookings`.
     - `service_role`: Được cấp quyền EXECUTE trên toàn bộ 5 hàm.

### 3.2. Điều kiện Tiên quyết và Cảnh báo Rủi ro khi Hoàn tác (Rollback Preconditions)
File hoàn tác: `backend/migrations/20261023_001_t06_seat_hold_and_booking_rpcs_rollback.sql`.

> [!WARNING]
> ### Điểm yếu Cần Lưu ý trong Script Rollback Hiện tại:
> - File rollback chứa các câu lệnh `REVOKE ALL ON FUNCTION ...` đứng **trước** `DROP FUNCTION IF EXISTS ...`.
> - Trong PostgreSQL, nếu một hàm **chưa từng tồn tại** (hoặc đã bị xóa trước đó), lệnh `REVOKE` trên hàm đó sẽ ném ra lỗi cú pháp/đối tượng không tồn tại (`42883 undefined_function`) và lập tức làm `ABORT` transaction rollback.
> - **Hệ quả:** Script rollback hiện tại **KHÔNG PHẢI là một script có tính no-op an toàn (không idempotent)** nếu chạy trên một database chưa cài đặt đủ 5 chữ ký hàm.

### Điều kiện Tiên quyết trước khi Kích hoạt Rollback:
1. **Trạng thái cài đặt đầy đủ:** Forward migration phải đã được áp dụng thành công trọn vẹn (toàn bộ 5 chữ ký hàm đều đang tồn tại trong catalog).
2. **Ngắt kết nối người dùng/client:** Tạm dừng toàn bộ ứng dụng khách (Android app, test client) và dừng scheduler cron.
3. **Phạm vi tác động của Rollback:**
   - Script rollback **chỉ xóa bỏ 5 hàm RPC và thu hồi quyền**.
   - Script rollback **TUYỆT ĐỐI KHÔNG xóa các đơn hàng (`bookings`), chi tiết đơn (`booking_items`) hoặc giải phóng ghế (`showtime_seats`)** đã được tạo ra trong quá trình RPC vận hành.
   - Script rollback **KHÔNG tự động khôi phục phiên bản RPC cũ** (nếu có trước đợt deploy này). Việc phục hồi phiên bản cũ đòi hỏi phải chạy script restore đã sao lưu tại Mục 2.
4. **Lệnh thực thi Rollback có kiểm soát:**
   ```powershell
   psql "$DEV_TEST_DSN" -X -v ON_ERROR_STOP=1 -f "backend/migrations/20261023_001_t06_seat_hold_and_booking_rpcs_rollback.sql"
   ```

---

## 4. Biện pháp Cách ly File Rollback trong Đường ống Tự động (Pipeline Isolation Safeguards)

Cả file migration thuận (`20261023_001_t06_seat_hold_and_booking_rpcs.sql`) và file hoàn tác (`20261023_001_t06_seat_hold_and_booking_rpcs_rollback.sql`) hiện đều nằm chung trong thư mục `backend/migrations/`.

> [!CAUTION]
> Nếu sử dụng bất kỳ công cụ migration runner tự động nào (như Supabase CLI `supabase db push`, Flyway, Liquibase, hoặc script shell duyệt thư mục `*.sql`), có nguy cơ runner sẽ quét và thực thi file rollback ngay sau file forward, dẫn tới việc các RPC bị xóa sạch ngay lập tức!

### Biện pháp Phòng ngừa Kỹ thuật:
1. **Nguyên tắc Chỉ định File Tường minh:**
   - Trong mọi runner script / CI/CD pipeline, cấm dùng lệnh quét đại trà `Get-ChildItem backend/migrations/*.sql | ...`.
   - Phải cấu hình danh sách file được áp dụng (allowlist) hoặc lọc rõ ràng:
     ```powershell
     # Chỉ lấy các file forward migration, loại trừ file rollback
     Get-ChildItem -Path "backend/migrations" -Filter "*.sql" | 
       Where-Object { $_.Name -notlike "*_rollback.sql" } | 
       Sort-Object Name
     ```
2. **Khuyến nghị Tái cơ cấu Thư mục (Đề xuất tương lai):**
   - Đưa các script hoàn tác sang một thư mục độc lập: `backend/rollbacks/` hoặc `backend/migrations/rollback/` để các công cụ tự động của Supabase CLI không bao giờ nhận diện nhầm là file forward migration.

---

## 5. Danh mục Tài khoản Kiểm thử, Vai trò & Fixture Dữ liệu Tạm thời (Disposable Fixtures Manifest)

Bộ kiểm thử `verify_t06_scenarios.sql` được thiết kế không tự động tạo dữ liệu mẫu nhằm bảo đảm tính an toàn. Trước khi chạy kiểm thử, môi trường dev/test phải được nạp bộ fixture chuẩn hóa thông qua một kịch bản seed dữ liệu riêng biệt đã được phê duyệt.

### 5.1. Vai trò & Tài khoản Xác thực (Auth Users)
| Khóa Tham số | Loại Đối tượng | Giá trị/Ràng buộc Cần chuẩn bị |
| :--- | :--- | :--- |
| `user_a` | UUID (`auth.users`) | Tài khoản người dùng A hợp lệ, đã kích hoạt email trong Supabase Auth. Dùng làm chủ sở hữu đơn hàng `booking_a` và `expired_booking`. |
| `user_b` | UUID (`auth.users`) | Tài khoản người dùng B hợp lệ, độc lập hoàn toàn với `user_a`. Dùng để kiểm tra tranh chấp (concurrency conflict) và từ chối truy cập chéo (`NOT_BOOKING_OWNER`). |

### 5.2. Suất chiếu & Ghế Vật lý (Physical & Catalog Fixtures)
| Khóa Tham số | Bảng Dữ liệu | Trạng thái Dữ liệu Yêu cầu |
| :--- | :--- | :--- |
| `showtime` | `showtimes` | Suất chiếu hợp lệ: `status = 'SCHEDULED'`, phim gắn kèm có `publication_status = 'PUBLISHED'`, rạp và phòng chiếu đều có `is_active = true`. Giờ chiếu `starts_at > clock_timestamp() + interval '30 minutes'`, khung giờ bán vé `sales_open_at <= now()` và `sales_close_at > now() + interval '15 minutes'`. |
| `free1`, `free2` | `room_seats` / `showtime_seats` | Hai ghế vật lý riêng biệt trong phòng chiếu của `showtime`. Trong `showtime_seats`, cả hai đang có `state = 'AVAILABLE'` và `allocation_booking_id IS NULL`. Cả hai hạng ghế (`seat_category`: `STANDARD` hoặc `VIP`) đều đã có đơn giá hợp lệ trong `showtime_prices`. |
| `held1`, `held2` | `room_seats` / `showtime_seats` | Hai ghế vật lý riêng biệt trong phòng chiếu của `showtime`, hiện đang được giữ bởi `booking_a` (`state = 'HELD'`, `allocation_booking_id = booking_a`, `hold_expires_at > clock_timestamp() + interval '15 minutes'`). |
| `expired1`, `expired2` | `room_seats` / `showtime_seats` | Hai ghế vật lý riêng biệt trong phòng chiếu của `showtime`, hiện đang bị giữ quá hạn bởi `expired_booking` (`state = 'HELD'`, `allocation_booking_id = expired_booking`, `hold_expires_at < clock_timestamp()`). |

### 5.3. Đơn hàng Giữ chỗ & Khóa Idempotency (Booking & Idempotency Fixtures)
| Khóa Tham số | Bảng Dữ liệu | Trạng thái Dữ liệu Yêu cầu |
| :--- | :--- | :--- |
| `booking_a` | `bookings` | Đơn hàng của `user_a`, `status = 'PENDING_PAYMENT'`, `showtime_id = showtime`, `expires_at > clock_timestamp() + interval '15 minutes'`. Có 2 bản ghi `booking_items` tương ứng với `held1` và `held2`. |
| `expired_booking` | `bookings` | Đơn hàng của `user_a`, `status IN ('PENDING_PAYMENT', 'EXPIRED')`, `showtime_id = showtime`, `expires_at < clock_timestamp()`. Có 2 bản ghi `booking_items` tương ứng với `expired1` và `expired2`. **Ràng buộc:** Bắt buộc bảo toàn `created_at < expires_at` để không vi phạm ràng buộc CHECK của schema. |
| `terminal_booking` | `bookings` | Đơn hàng của `user_a`, `status = 'CANCELLED'`. Không còn bất kỳ ghế nào liên kết trong `showtime_seats`. |
| `key_new` | UUID ngẫu nhiên | Khóa Idempotency client mới hoàn toàn, chưa từng tồn tại trong cột `client_request_id` của bảng `bookings`. |
| `key_fail` | UUID ngẫu nhiên | Khóa Idempotency client mới hoàn toàn khác `key_new`, chưa từng tồn tại trong `bookings`. |

### 5.4. Fixtures Bổ sung cho Kịch bản Part B & Biên Ngoại lệ
1. **Fixture Suất chiếu Sắp hết hạn (Near-Expiry Fixture - Kịch bản B4):** Bản ghi `booking_a` có `expires_at` sẽ quá hạn chỉ sau 3–5 giây tính từ thời điểm bắt đầu test để kiểm tra việc chuyển trạng thái TTL xuyên giao dịch.
2. **Fixture Đa Suất Chiếu (Multi-Showtime Fixture - Kịch bản B4):** Hai suất chiếu ở hai rạp/phòng khác nhau kèm các ghế có UUID đan xen để kiểm tra thứ tự khóa toàn cục `(showtime_id ASC, seat_id ASC)`.
3. **Fixture Lỗi Giá (Missing Pricing - Kịch bản B5):** Một suất chiếu hợp lệ nhưng cố tình bị xóa dòng giá vé trong `showtime_prices` để kích hoạt `PT422 PRICING_NOT_CONFIGURED`.
4. **Fixture Đóng Bán Vé (Sales Closed - Kịch bản B5):** Một suất chiếu có `starts_at < clock_timestamp()` hoặc `sales_close_at < clock_timestamp()` để kích hoạt `PT422 SHOWTIME_SALES_CLOSED`.
5. **Fixture Thiếu Ghế Inventory (Missing Inventory - Kịch bản B5):** Một ghế có trong `room_seats` nhưng bị xóa bản ghi tương ứng trong `showtime_seats` để kích hoạt `PT422 INVALID_SEATS`.

---

## 6. Sổ tay Vận hành Thực thi Kiểm thử Runtime (Runbook Chi tiết)

Quy trình xác minh runtime được chia làm 7 giai đoạn tuần tự. Mỗi giai đoạn đều có tiêu chí dừng khẩn cấp (Circuit Breaker) nếu kết quả không khớp với kỳ vọng.

```mermaid
flowchart TD
    P1["Giai đoạn 1: Tiền kiểm tra & Kiểm kê Read-Only"] --> P2["Giai đoạn 2: Triển khai Forward Migration & Kiểm tra ACL"]
    P2 --> P3["Giai đoạn 3: Thực thi Part A (Single-Session Automated Tests)"]
    P3 --> P4["Giai đoạn 4: Thực thi Part B (Coordinated Multi-Session Concurrency)"]
    P4 --> P5["Giai đoạn 5: Kiểm thử HTTP PostgREST & Real JWT Signatures"]
    P5 --> P6["Giai đoạn 6: Xác minh Định kỳ Scheduler & Dọn dẹp Cleanup"]
    P6 --> P7["Giai đoạn 7: Phục hồi Snapshot & Lưu trữ Bằng chứng Audit"]
```

---

### Giai đoạn 1: Tiền kiểm tra & Lưu trữ Snapshot Khởi đầu (Preflight & Base Snapshot)
1. Kết nối vào database dev/test bằng role quản trị (`postgres`).
2. Chạy script kiểm kê tại Mục 2. Xác nhận không có lỗi schema.
3. Tạo snapshot toàn vẹn của database:
   ```powershell
   pg_dump -d "$DEV_TEST_DSN" -F c -b -v -f "agent-review/evidence/snapshots/cineapp_dev_base_pre_t06.dump"
   ```

---

### Giai đoạn 2: Triển khai Forward Migration
1. Thực thi forward migration:
   ```powershell
   psql "$DEV_TEST_DSN" -X -v ON_ERROR_STOP=1 -f "backend/migrations/20261023_001_t06_seat_hold_and_booking_rpcs.sql"
   ```
2. Kiểm tra log thực thi: Đảm bảo xuất hiện `COMMIT` và không có bất kỳ thông báo lỗi/cảnh báo nào.
3. Kiểm tra kiểm kê RPC sau deploy: Chạy mục 6 của Script Kiểm kê tại Mục 2 để xác nhận cả 5 RPC đã được đăng ký với các quyền hạn chính xác.

---

### Giai đoạn 3: Thực thi Part A — Bộ Kiểm thử Tự động Đơn phiên (Single-Session Automated Tests)
Part A kiểm tra toàn bộ các logic kiểm soát quyền, validation tham số, tính nguyên tử, snapshot giá, replay idempotency và cơ chế dọn dẹp đơn lẻ. Toàn bộ các đột biến dữ liệu trong Part A đều được bọc trong giao dịch `ROLLBACK`, đảm bảo database trở về trạng thái sạch sẽ sau khi chạy xong.

#### Lệnh thực thi Part A qua psql:
```powershell
psql "$DEV_TEST_DSN" -X -v ON_ERROR_STOP=1 `
  -v approved_dev_test=true `
  -v run_checks=true `
  -v user_a="<USER_A_UUID>" `
  -v user_b="<USER_B_UUID>" `
  -v showtime="<SHOWTIME_UUID>" `
  -v free1="<FREE1_UUID>" `
  -v free2="<FREE2_UUID>" `
  -v held1="<HELD1_UUID>" `
  -v held2="<HELD2_UUID>" `
  -v booking_a="<BOOKING_A_UUID>" `
  -v expired1="<EXPIRED1_UUID>" `
  -v expired2="<EXPIRED2_UUID>" `
  -v expired_booking="<EXPIRED_BOOKING_UUID>" `
  -v terminal_booking="<TERMINAL_BOOKING_UUID>" `
  -v key_new="<FRESH_UUID_1>" `
  -v key_fail="<FRESH_UUID_2>" `
  -f "backend/verification/verify_t06_scenarios.sql"
```

#### Tiêu chí Nghiệm thu Part A:
- Mã thoát của tiến trình psql phải là **`0`**.
- Không có bất kỳ lỗi ngoại lệ `ASSERTION` nào bị ném ra.
- Dòng chữ xuất hiện cuối cùng:  
  `PART A reached its end; retain actual assertions/logs. PART B and runtime acceptance remain pending.`
- Toàn bộ kết quả đầu ra (stdout và stderr) phải được ghi lưu vào file: `agent-review/evidence/runtime_logs/part_a_execution.log`.

---

### Giai đoạn 4: Thực thi Part B — Giao thức Đồng thời Đa phiên Điều phối (Multi-Session Protocol)

> [!IMPORTANT]
> - Part B tuyệt đối **không được chạy tự động theo kiểu tuần tự trong một file**.
> - Part B yêu cầu **3 phiên kết nối psql đồng thời**:
>   - **Phiên H (Holder / Tác nhân 1):** Thực hiện giữ tài nguyên trước.
>   - **Phiên C (Contender / Tác nhân 2):** Tranh chấp tài nguyên hoặc thực hiện hành động song song.
>   - **Phiên O (Observer / Quản trị viên theo dõi):** Giám sát `pg_stat_activity` và `pg_blocking_pids` để xác nhận Contender thực sự bị nghẽn (Lock Wait), tránh việc test thành công do race condition ngẫu nhiên.

#### Truy vấn Điều phối cho Phiên Quan sát O:
```sql
-- Chạy liên tục hoặc kiểm tra trong Phiên O để xác nhận nghẽn khóa thực tế:
SELECT 
  pid,
  application_name,
  state,
  wait_event_type,
  wait_event,
  pg_blocking_pids(pid) AS blockers,
  query
FROM pg_stat_activity 
WHERE application_name IN ('t06-holder', 't06-contender');
```

---

#### Kịch bản B1: Tranh chấp Giữ Ghế & Tái khởi động Đóng tập Tài nguyên (Deterministic Closure Restart)
1. **Mục tiêu:** Chứng minh rằng khi User B cố giữ ghế mà User A đang thực hiện dở dang, User B phát hiện tập tài nguyên thay đổi trước Tier 2 và ném ra lỗi thô `55P03 RESOURCE_SET_CHANGED`, sau đó tự động retry trong một giao dịch mới để nhận `PT409 SEATS_UNAVAILABLE`.
2. **Trình tự thực thi:**
   - Phiên H (`SET application_name = 't06-holder';`):
     ```sql
     BEGIN ISOLATION LEVEL READ COMMITTED;
     SET LOCAL ROLE authenticated;
     SELECT pg_temp.as_user('user_a');
     SELECT pg_temp.hold(ARRAY[pg_temp.id('free1')], 'key_new');
     -- GIỮ NGUYÊN GIAO DỊCH MỞ, KHÔNG COMMIT.
     ```
   - Phiên C (`SET application_name = 't06-contender';`):
     ```sql
     BEGIN ISOLATION LEVEL READ COMMITTED;
     SET LOCAL ROLE authenticated;
     SELECT pg_temp.as_user('user_b');
     SELECT pg_temp.hold(ARRAY[pg_temp.id('free1')], 'key_fail');
     -- Phiên C sẽ bị nghẽn (Blocked) chờ khóa ghế free1 từ Phiên H.
     ```
   - Phiên O: Kiểm tra `pg_blocking_pids(pid_C)` phải chứa `pid_H`, `wait_event_type = 'Lock'`.
   - Phiên H: Thực hiện `COMMIT;`.
   - Phiên C:
     - Ngay sau khi H commit, Phiên C thoát khỏi hàng đợi chờ khóa và kiểm tra lại closure.
     - **Kết quả bắt buộc của Phiên C:** Phải nhận lỗi thô: **`SQLSTATE 55P03`**, thông báo: **`RESOURCE_SET_CHANGED`**. (Nếu C nhận thành công là lỗi nghiêm trọng!).
     - Phiên C chạy: `ROLLBACK;`.
   - Phiên C (Thử lại trong Giao dịch Mới - Retry in New Transaction):
     ```sql
     BEGIN ISOLATION LEVEL READ COMMITTED;
     SET LOCAL ROLE authenticated;
     SELECT pg_temp.as_user('user_b');
     -- Chạy lại cùng payload và cùng key_fail:
     SELECT pg_temp.expect_error(
       'SELECT pg_temp.hold(ARRAY[pg_temp.id(''free1'')], ''key_fail'')',
       'PT409', 'SEATS_UNAVAILABLE', 
       jsonb_build_object('conflict_seat_ids', jsonb_build_array(pg_temp.id('free1')))
     );
     ROLLBACK;
     ```
   - Phiên O: Xác nhận trong DB chỉ có duy nhất 1 booking của User A với `free1`.
   - Khôi phục snapshot database trước khi sang B2.

---

#### Kịch bản B2: Đồng thời trên Cùng Khóa Idempotency (Same-Key Concurrency & Replay)
1. **Mục tiêu:** Chứng minh Transaction Advisory Lock tuần tự hóa hoàn hảo 2 request trùng `(user_id, client_request_id)`, trả về kết quả replay an toàn với `idempotent_replayed = true` mà không tạo đơn hàng thứ hai.
2. **Trình tự thực thi:**
   - Phiên H: Bắt đầu giao dịch giữ `free1` với `user_a` và `key_new`, giữ nguyên giao dịch mở.
   - Phiên C: Gửi cùng `user_a`, `free1` và `key_new`.
   - Phiên O: Xác nhận Phiên C bị nghẽn tại Advisory Lock (`wait_event = 'advisory'`).
   - Phiên H: Thực hiện `COMMIT;`.
   - Phiên C: Nhận phản hồi thành công, xác nhận `idempotent_replayed = true`, `booking_id` và `expires_at` trùng khớp 100% với Phiên H.
   - Phiên C chạy `ROLLBACK;`.
   - Phiên O: Xác nhận trong bảng `bookings` chỉ có duy nhất 1 bản ghi cho `(user_a, key_new)`.
3. **Biến thể Mismatch (Payload Mismatch Variant):**
   - Lặp lại quy trình trên nhưng Phiên C gửi `free2` thay vì `free1` (vẫn dùng cùng `key_new`).
   - Kết quả bắt buộc của Phiên C: Phải nhận **`PT409 IDEMPOTENCY_PAYLOAD_MISMATCH`** kèm metadata `{"existing_booking_id": "<ID_CỦA_H>"}`. Không tạo thêm đơn hàng nào.

---

#### Kịch bản B3: Đan xen Giành lại Ghế Quá hạn vs Hủy ghế / Dọn dẹp (Reclaim vs Release/Cleanup Interleaving)
1. **Mục tiêu:** Khi User B đang cố giành lại (`reclaim`) ghế `expired1` của đơn `expired_booking`, User A đồng thời bấm Hủy đơn (`release_seat_hold`), hoặc Scheduler chạy dọn dẹp. Đảm bảo ghế sau cùng được cấp phát an toàn cho User B và không bị xóa mất bởi thao tác của User A.
2. **Trình tự thực thi:**
   - Phiên H (User B): Giữ `expired1` với `key_new`, giữ transaction mở sau khi gọi RPC.
   - Phiên C (User A): Gọi `release_seat_hold(expired_booking)`. Phiên C bị nghẽn chờ khóa ghế từ Phiên H.
   - Phiên O: Xác nhận nghẽn khóa.
   - Phiên H: `COMMIT;`.
   - Phiên C: Nhận lỗi `55P03 RESOURCE_SET_CHANGED`. Chạy `ROLLBACK;`.
   - Phiên C (Thử lại trong transaction mới): Gọi lại `release_seat_hold(expired_booking)`. Lần này nhận lỗi **`PT409 BOOKING_ALREADY_TERMINAL`** (vì đơn đã bị hủy/quá hạn bởi H).
   - Phiên O: Xác nhận `expired1` thuộc về User B (`state = 'HELD'`), `expired2` trở thành `AVAILABLE`. Cấp phát mới của User B không bị ảnh hưởng.
   - Lặp lại quy trình tương tự đối với hàm dọn dẹp `expire_pending_bookings()` của `service_role`.

---

#### Kịch bản B4: Vượt Quá Hạn TTL Trong Lúc Chờ Khóa & Thứ tự Khóa Batch Đa Suất Chiếu
1. **Vượt TTL khi chờ khóa:**
   - Phiên H: Khóa hàng tồn kho của `booking_a` (dùng phiên bản near-expiry sắp hết hạn).
   - Phiên C: Gọi giữ ghế tranh chấp trước thời điểm hết hạn.
   - Đợi trong Phiên O cho đến khi thời gian thực tế vượt qua `expires_at` của `booking_a`.
   - Phiên H: `ROLLBACK;`.
   - Phiên C: Nhận khóa, tự động phát hiện đơn cũ đã quá hạn tại thời điểm đưa ra quyết định (`v_decision_time`), thực hiện reclaim thành công và chuyển đơn cũ sang `EXPIRED`.
2. **Thứ tự Khóa Toàn cục Batch Cleanup (Global Multi-Showtime Lock Order):**
   - Chuẩn bị fixture gồm 2 suất chiếu khác nhau (`showtime_1`, `showtime_2`) với các ghế hết hạn có UUID xen kẽ.
   - Phiên H (Scheduler): Gọi `expire_pending_bookings()`.
   - Một phiên quan sát thứ ba cố tình khóa thử từng booking bằng `SELECT ... FOR UPDATE NOWAIT`. Chứng minh rằng Scheduler luôn hoàn thành khóa toàn bộ ghế ở Tầng 1 theo thứ tự `(showtime_id ASC, seat_id ASC)` rồi mới khóa booking ở Tầng 2. Không bao giờ xảy ra tình trạng khóa xen kẽ gây deadlock ứng dụng.

---

#### Kịch bản B5: Các Nhánh Thất bại Biên & Bảo toàn Toàn vẹn (Edge Failure Paths)
1. **Thiếu Cấu hình Giá (`PT422 PRICING_NOT_CONFIGURED`):**
   - Xóa dòng giá vé trong `showtime_prices` của suất chiếu fixture.
   - Gọi `hold_seats_and_create_booking`.
   - Kết quả bắt buộc: Ném lỗi `PT422`, message `PRICING_NOT_CONFIGURED`, details chứa `seat_id` và `seat_category`. Transaction rollback 100%, không sinh booking rác.
2. **Suất Chiếu Đã Đóng Bán Vé (`PT422 SHOWTIME_SALES_CLOSED`):**
   - Đặt `sales_close_at = now() - interval '1 minute'` hoặc `starts_at = now() - interval '1 minute'`.
   - Gọi `hold_seats_and_create_booking`.
   - Kết quả bắt buộc: Ném lỗi `PT422`, message `SHOWTIME_SALES_CLOSED`. Không có ghế nào bị giữ.
3. **Inventory Bị Thiếu / Ghế Hỏng (`PT422 INVALID_SEATS`):**
   - Xóa một bản ghi trong `showtime_seats` tương ứng với ghế yêu cầu.
   - Gọi `hold_seats_and_create_booking`.
   - Kết quả bắt buộc: Ném lỗi `PT422`, message `INVALID_SEATS`, details chứa `{"requested_count": 1, "found_inventory_count": 0}`.
4. **Phòng vệ Sai lệch Số dòng Cập nhật (`INVENTORY_UPDATE_MISMATCH`):**
   - Ghi nhận: Đây là chốt chặn phòng vệ sâu (`GET DIAGNOSTICS v_updated_count = ROW_COUNT;`). Trong điều kiện hoạt động bình thường của PostgreSQL, nhánh này không thể kích hoạt trừ khi có can thiệp mức trigger/fault-injection. Cấm sửa mã nguồn RPC để tạo lỗi giả; ghi nhận trạng thái kiểm tra tĩnh đã đạt.

---

### Giai đoạn 5: Kiểm thử Tầng Mạng HTTP PostgREST & Chữ ký JWT Thật (Real JWT & Wire Gateway Tests)

> [!CAUTION]
> Việc giả lập claim trong SQL (`set_config('request.jwt.claims', ...)`) chỉ kiểm tra được logic bên trong thân hàm PostgreSQL. Nó **HOÀN TOÀN KHÔNG KIỂM CHỨNG ĐƯỢC**:
> 1. Tính hợp lệ của Chữ ký Mật mã JWT (HMAC-SHA256 / EdDSA) do GoTrue / Supabase Auth phát hành.
> 2. Cơ chế bóc tách HTTP Header `Authorization: Bearer <token>` và `apikey: <anon_key>` của Gateway Kong / PostgREST.
> 3. Bảng ánh xạ mã HTTP Status và cấu trúc JSON Error Envelope của PostgREST đối với các lỗi domain `PTxyz` và raw database error `40P01` / `55P03`.

#### Ma trận Kiểm thử HTTP PostgREST Bắt buộc:
Các lệnh `curl` dưới đây phải được thực thi tới endpoint PostgREST của môi trường dev/test:

```powershell
# 1. Gọi với JWT hợp lệ của User A -> Kỳ vọng HTTP 200 OK
curl -X POST "$DEV_TEST_SUPABASE_URL/rest/v1/rpc/hold_seats_and_create_booking" `
  -H "apikey: $DEV_TEST_ANON_KEY" `
  -H "Authorization: Bearer $USER_A_VALID_JWT" `
  -H "Content-Type: application/json" `
  -d '{"p_showtime_id":"...","p_seat_ids":["..."],"p_client_request_id":"..."}'
# Yêu cầu: HTTP 200 OK, JSON chứa booking_id, status: PENDING_PAYMENT.

# 2. Gọi không có Header Authorization -> Kỳ vọng HTTP 401 Unauthorized
curl -X POST "$DEV_TEST_SUPABASE_URL/rest/v1/rpc/hold_seats_and_create_booking" `
  -H "apikey: $DEV_TEST_ANON_KEY" `
  -H "Content-Type: application/json" `
  -d '{"p_showtime_id":"...","p_seat_ids":["..."],"p_client_request_id":"..."}'
# Yêu cầu: HTTP 401 Unauthorized (Bị chặn ngay tại API Gateway/PostgREST).

# 3. Gọi với Token giả mạo hoặc hết hạn -> Kỳ vọng HTTP 401 Unauthorized
curl -X POST "$DEV_TEST_SUPABASE_URL/rest/v1/rpc/hold_seats_and_create_booking" `
  -H "apikey: $DEV_TEST_ANON_KEY" `
  -H "Authorization: Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.tampered.token" `
  -H "Content-Type: application/json" `
  -d '{...}'
# Yêu cầu: HTTP 401 Unauthorized ("Invalid JWT signature").

# 4. User B cố hủy đơn của User A -> Kỳ vọng HTTP 403 Forbidden
curl -X POST "$DEV_TEST_SUPABASE_URL/rest/v1/rpc/release_seat_hold" `
  -H "apikey: $DEV_TEST_ANON_KEY" `
  -H "Authorization: Bearer $USER_B_VALID_JWT" `
  -H "Content-Type: application/json" `
  -d "{\"p_booking_id\":\"$USER_A_BOOKING_ID\"}"
# Yêu cầu: HTTP 403 Forbidden, JSON body:
# {"code":"PT403","message":"NOT_BOOKING_OWNER","hint":"Bạn không có quyền truy cập...","details":"..."}

# 5. User thường (authenticated) cố gọi hàm dọn dẹp hệ thống -> Kỳ vọng HTTP 403 Forbidden
curl -X POST "$DEV_TEST_SUPABASE_URL/rest/v1/rpc/expire_pending_bookings" `
  -H "apikey: $DEV_TEST_ANON_KEY" `
  -H "Authorization: Bearer $USER_A_VALID_JWT" `
  -H "Content-Type: application/json"
# Yêu cầu: HTTP 403 Forbidden / 42501 (Từ chối quyền thực thi function).

# 6. Service Role gọi hàm dọn dẹp hệ thống -> Kỳ vọng HTTP 200 OK
curl -X POST "$DEV_TEST_SUPABASE_URL/rest/v1/rpc/expire_pending_bookings" `
  -H "apikey: $DEV_TEST_SERVICE_ROLE_KEY" `
  -H "Authorization: Bearer $DEV_TEST_SERVICE_ROLE_KEY" `
  -H "Content-Type: application/json"
# Yêu cầu: HTTP 200 OK, JSON body: {"success":true,"expired_bookings_count":...,"released_seats_count":...}

# 7. Tranh chấp ghế (Seats Unavailable) -> Kỳ vọng HTTP 409 Conflict
# Yêu cầu: HTTP 409 Conflict, code: "PT409", message: "SEATS_UNAVAILABLE", details chứa conflict_seat_ids.

# 8. Lỗi Database Deadlock/Timeout (40P01 / 55P03) -> Kỳ vọng HTTP 500 Internal Server Error
# Yêu cầu: HTTP 500, code: "55P03" hoặc "40P01". Client nhận diện isRetryable = true theo đúng RC05.
```

---

### Giai đoạn 6: Kế hoạch Xác minh Định kỳ Scheduler & Dọn dẹp (Cleanup Strategy Plan)
1. **Kiểm tra Hàm `expire_pending_bookings()`:**
   - Đảm bảo hàm xử lý trọn vẹn toàn bộ các đơn `PENDING_PAYMENT` đã quá hạn và các đơn `EXPIRED` còn sót ghế `HELD`.
   - Xác nhận không có `LIMIT` làm nghẽn tiến trình dọn dẹp khi số lượng đơn quá hạn tăng đột biến.
   - Xác nhận thứ tự khóa: Khóa toàn bộ ghế của tất cả các đơn trong đợt quét theo `(showtime_id ASC, seat_id ASC)`, sau đó mới khóa các bản ghi `bookings` theo `id ASC`.
2. **Chiến lược Kích hoạt 2 Lớp (Dual-Layer Cleanup Strategy):**
   - **Lớp 1 (Chính - Lazy Reclaim):** Ngay khi một khách hàng mới bấm giữ ghế (`hold_seats_and_create_booking`), hệ thống tự động kiểm tra nếu ghế đang bị `HELD` bởi một đơn đã quá hạn (`hold_expires_at <= now()` và `booking.expires_at <= now()`), hệ thống sẽ trực tiếp thu hồi ghế đó cho khách mới mà không cần chờ cron job. View `seat_availability` cũng tự động hiển thị ghế này là `AVAILABLE`.
   - **Lớp 2 (Hỗ trợ - pg_cron / Edge Worker):** Cấu hình `pg_cron` (hoặc Supabase Scheduled Edge Function) chạy định kỳ mỗi **1 hoặc 2 phút**:
     ```sql
     -- Cấu hình pg_cron (Nếu môi trường dev/test hỗ trợ pg_cron)
     SELECT cron.schedule('expire-bookings-job', '*/1 * * * *', 'SELECT public.expire_pending_bookings();');
     ```
   - Xác nhận rằng nếu Lớp 2 bị tắt hoặc trễ tick, hệ thống vẫn vận hành an toàn 100% nhờ Lớp 1.

---

### Giai đoạn 7: Phục hồi Snapshot & Lưu trữ Hồ sơ Audit
1. Sau khi hoàn thành toàn bộ kịch bản Part A, Part B và HTTP Wire tests, ngắt toàn bộ kết nối.
2. Nếu database dev/test được tái sử dụng cho các mục đích khác: Chạy lệnh phục hồi snapshot cơ sở đã tạo tại Giai đoạn 1 (`pg_restore`). Tuyệt đối không xóa dữ liệu bằng các câu lệnh `DELETE` đại trà thiếu kiểm soát.
3. Tổng hợp toàn bộ log, bản ghi kết quả, mã lỗi SQLSTATE, thời gian chạy và ảnh chụp màn hình/transcript vào thư mục bằng chứng (Evidence Directory).

---

## 7. Ma Trận Kiểm thử Tổng thể (Comprehensive Verification Matrix)

| ID | Tên Kịch bản | Phương thức / Quyền | Mục tiêu Đầu vào | Mã Lỗi / HTTP Kỳ vọng | Phản hồi JSON / Chi tiết Bắt buộc | Kết quả Giao dịch |
| :--- | :--- | :--- | :--- | :--- | :--- | :--- |
| **A1.1** | Anon bị chặn | `POST` / `anon` | Gọi bất kỳ RPC nào | `42501` / `401 Unauthorized` | Từ chối quyền thực thi ở cấp độ PostgreSQL / Gateway | Abort / Rollback |
| **A1.2** | Authenticated thiếu `auth.uid()` | `POST` / `authenticated` | Claim JWT rỗng | `PT401` / `401` | Message: `AUTH_REQUIRED` | Rollback |
| **A1.3** | Người dùng B xem đơn của A | `GET` / `user_b` | `p_booking_id = booking_a` | `PT403` / `403` | Message: `NOT_BOOKING_OWNER`, metadata: `booking_id` | Rollback |
| **A1.4** | Người dùng B hủy đơn của A | `POST` / `user_b` | `p_booking_id = booking_a` | `PT403` / `403` | Message: `NOT_BOOKING_OWNER`, metadata: `booking_id` | Rollback |
| **A1.5** | Người dùng A lấy ghế đang giữ | `POST` / `user_a` | `p_showtime_id = showtime` | `200 OK` | Mảng JSON các UUID: `["<held1>", "<held2>"]` | Commit / Read |
| **A1.6** | Hủy đơn đã kết thúc (Terminal) | `POST` / `user_a` | `p_booking_id = terminal_booking` | `PT409` / `409` | Message: `BOOKING_ALREADY_TERMINAL`, status: `CANCELLED` | Rollback |
| **A2.1** | Giữ ghế lần đầu thành công | `POST` / `user_b` | Ghế `free1`, `key_new` | `200 OK` / `201` | `status: PENDING_PAYMENT`, `idempotent_replayed: false`, giá tính từ server | Rollback sau probe |
| **A2.2** | Replay cùng key & payload | `POST` / `user_b` | Ghế `free1`, `key_new` | `200 OK` | `idempotent_replayed: true`, giữ nguyên `booking_id` & `expires_at` | Rollback |
| **A2.3** | Mismatch Payload cùng key | `POST` / `user_b` | Đổi sang `free2`, `key_new` | `PT409` / `409` | Message: `IDEMPOTENCY_PAYLOAD_MISMATCH`, details: `existing_booking_id` | Rollback |
| **A3.1** | Tranh chấp nguyên tử (Conflict) | `POST` / `user_b` | Mảng `[free1, held1]`, `key_fail` | `PT409` / `409` | Message: `SEATS_UNAVAILABLE`, details: `conflict_seat_ids: [held1]`. Ghế `free1` không bị giữ dở dang. | Rollback |
| **A4.1** | Người dùng A chủ động hủy đơn | `POST` / `user_a` | `p_booking_id = booking_a` | `200 OK` | `success: true`, `released_seat_count: 2`. Ghế chuyển sang `AVAILABLE`. | Rollback |
| **A5.1** | Reclaim ghế quá hạn | `POST` / `user_b` | Ghế `expired1`, `key_new` | `200 OK` | Đơn cũ chuyển `EXPIRED`, `expired1` chuyển sang booking mới, `expired2` thành `AVAILABLE`. | Rollback |
| **A5.2** | Tra cứu trạng thái read-only | `GET` / `user_a` | `p_booking_id = expired_booking` | `200 OK` | `status: EXPIRED`. Không gây ra đột biến vật lý trên `showtime_seats`. | Read-only |
| **A5.3** | Scheduler cleanup đơn lẻ | `POST` / `service_role`| Không tham số | `200 OK` | `success: true`, `expired_bookings_count >= 1`, giải phóng ghế `HELD` cũ. | Rollback |
| **B1** | Concurrency Conflict & Closure | Multi-session (H, C, O) | Tranh chấp đồng thời `free1` | C nhận `55P03` $\rightarrow$ Retry nhận `PT409` | C nhận `RESOURCE_SET_CHANGED` $\rightarrow$ Transaction mới nhận `SEATS_UNAVAILABLE`. | H Commit, C Rollback/Retry |
| **B2** | Same-Key Race Condition | Multi-session (H, C, O) | Cùng `user_a`, `free1`, `key_new` | C nhận `200 OK` | Advisory Lock chờ H commit $\rightarrow$ C nhận `idempotent_replayed: true`. | Cả 2 cùng nhất quán |
| **B3** | Reclaim vs Release Đan xen | Multi-session (H, C, O) | Reclaim `expired1` vs Release | C nhận `55P03` $\rightarrow$ Retry `PT409` | C nhận `BOOKING_ALREADY_TERMINAL`. Cấp phát mới của H được bảo vệ 100%. | H Commit, C Retry |
| **B4.1** | TTL Crossing lúc chờ khóa | Multi-session (H, C, O) | Chờ khóa xuyên qua giờ hết hạn | C nhận `200 OK` | C lấy decision time mới sau khi nhận khóa $\rightarrow$ Reclaim thành công đơn đã quá hạn. | C Commit |
| **B4.2** | Batch Cleanup Global Lock | Multi-session (H, C, O) | Dọn dẹp 2 showtime đan xen | `200 OK` | Ghế luôn bị khóa ở Tầng 1 trước, không có khóa booking nào đi trước khóa ghế. | H Commit |
| **B5.1** | Suất chiếu chưa cấu hình giá | `POST` / `authenticated` | Thiếu dòng trong `showtime_prices`| `PT422` / `422` | Message: `PRICING_NOT_CONFIGURED`, details: `seat_id`, `seat_category`. | Rollback |
| **B5.2** | Suất chiếu đã đóng bán vé | `POST` / `authenticated` | `starts_at <= now()` | `PT422` / `422` | Message: `SHOWTIME_SALES_CLOSED`. | Rollback |
| **B5.3** | Ghế không có trong inventory | `POST` / `authenticated` | Ghế thiếu trong `showtime_seats` | `PT422` / `422` | Message: `INVALID_SEATS`, details: `found_inventory_count: 0`. | Rollback |

---

## 8. Quy định Ghi chép & Thu thập Bằng chứng Kiểm thử (Evidence & Audit Requirements)

Mọi hoạt động chạy kiểm thử phải tạo ra bằng chứng minh bạch, không thể làm giả:
1. **Thư mục lưu trữ:** Toàn bộ bằng chứng phải được lưu vào thư mục:  
   `agent-review/evidence/runtime_verification_t06b/`.
2. **Các tệp bắt buộc phải thu thập:**
   - `01_pre_deployment_inventory.log`: Kết quả chạy script kiểm kê Mục 2.
   - `02_migration_forward.log`: Output của lệnh thực thi migration thuận.
   - `03_part_a_assertions.log`: Toàn bộ terminal transcript của psql chạy Part A.
   - `04_part_b_concurrency_transcripts.txt`: Transcript đồng thời của cả 3 phiên H, C, O, bao gồm blocking PID, thời điểm chờ khóa và kết quả retry.
   - `05_postgrest_wire_http_evidence.json`: Đầu vào lệnh `curl`, HTTP Headers trả về và JSON body của từng kịch bản Gateway.
   - `06_post_cleanup_verification.log`: Log xác nhận dữ liệu đã được hoàn trả về trạng thái sạch sẽ.
3. **Bảo mật Thông tin (Sanitization):**
   - Tuyệt đối loại bỏ mật khẩu database, service role key thật, private tokens ra khỏi các tệp log và tài liệu báo cáo.
   - Chỉ lưu trữ các UUID ẩn danh và payload nghiệp vụ.

---

## 9. Các Quyết định Sản phẩm Cần Phê duyệt Chính thức (Open Product Decisions)

Trước khi kích hoạt kiểm thử hoặc áp dụng chính thức cho Client Android, Product Owner (PO) bắt buộc phải ký duyệt 4 thông số nghiệp vụ then chốt dưới đây:

| STT | Thông số Nghiệp vụ | Giá trị Hiện tại trong Code | Giá trị Đề xuất Chuẩn | Tình trạng Phê duyệt | Ghi chú & Tác động Nghiệp vụ |
| :---: | :--- | :--- | :--- | :---: | :--- |
| **1** | **Thời lượng Giữ ghế (Hold Duration TTL)** | 600 giây (10 phút) | **10 phút** (`interval '10 minutes'`) | `[CHỜ PO PHÊ DUYỆT]` | Phù hợp tiêu chuẩn rạp CGV/Galaxy/Lotte tại Việt Nam. Khớp với default của schema. |
| **2** | **Số lượng Ghế Giữ Tối đa (Max Seats per Hold)** | 1 đến 8 ghế | **Tối đa 8 ghế / đơn** | `[CHỜ PO PHÊ DUYỆT]` | Ngăn chặn bot gom vé hàng loạt, đáp ứng nhu cầu gia đình/nhóm bạn. |
| **3** | **Chính sách 1 Đơn Pending / Tài khoản** | Đang tắt (Disabled) | **Bật (Enabled): Tối đa 1 đơn pending** | `[CHỜ PO PHÊ DUYỆT]` | Ngăn một người dùng mở nhiều tab giữ chỗ ảo nhiều phim cùng lúc mà không trả tiền. |
| **4** | **Thời điểm Đóng Bán Vé (Sales Cutoff)** | Đóng tại `starts_at <= now()` | **Đóng trước giờ chiếu 15 phút** (`starts_at - now() < 15m`) | `[CHỜ PO PHÊ DUYỆT]` | Tránh trường hợp khách giữ ghế 10 phút khi phim chỉ còn 2 phút là chiếu, gây xung đột kiểm soát vé tại cửa rạp. |

---

## 10. Điều kiện Cần và Đủ Trước Khi Mở Lệnh Chạy Runtime (Execution Gate & Authorizations)

Việc chuyển từ trạng thái `PLANNING_ONLY` sang `EXECUTING_RUNTIME_VERIFICATION` chỉ được phép diễn ra khi hội đủ **100% các điều kiện** sau:

- [ ] **1. Ủy quyền Môi trường (Environment Authorization):** Project Leader phê duyệt bằng văn bản thông tin kết nối của môi trường Supabase Dev/Test độc lập (Host, Port, Database name, DSN). Xác nhận tuyệt đối không phải Production.
- [ ] **2. Phê duyệt Quyết định Sản phẩm (Product Sign-Off):** Product Owner phê duyệt chính thức 4 thông số tại Mục 9 (TTL, Max seats, 1-active-booking, Sales cutoff).
- [ ] **3. Phê duyệt Fixture Manifest:** Danh sách cụ thể các UUID (`user_a`, `user_b`, `showtime`, `free1..2`, `held1..2`, `expired1..2`, `booking_a`, `expired_booking`, `terminal_booking`) được tạo và xác nhận bởi quản trị viên môi trường dev/test.
- [ ] **4. Phê duyệt Quyền Operator:** Người thực thi được cấp tài khoản quản trị có quyền xem `pg_stat_activity` và quyền chạy psql.
- [ ] **5. Khóa Task T07:** Xác nhận Task T07 (Android Booking Flow) tiếp tục duy trì trạng thái đóng/khóa cho đến khi có báo cáo `T06B_RUNTIME_VERIFICATION_REPORT.md` đạt chuẩn nghiệm thu đầy đủ.

---
*Tài liệu này được lập bởi Antigravity — Hệ thống Đại lý Lập trình Cấp cao, tuân thủ nghiêm ngặt Hợp đồng Backend v1.0.0 Revision 4 và Kế hoạch Tổng thể PLAN.md.*
