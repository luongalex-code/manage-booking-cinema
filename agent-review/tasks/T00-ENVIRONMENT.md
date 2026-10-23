# T00 — Chuẩn bị môi trường, schema và dữ liệu
**Owner đề xuất:** môi trường/Backend + UI phối hợp. **Trạng thái:** sẵn sàng kiểm kê, chưa giao agent.

## Mục tiêu
Mở gate có bằng chứng cho từng module; không để agent đoán schema hoặc demo bằng Java hardcode.

## Phạm vi
- Đối chiếu file schema cũ với Supabase test/dev: cột, kiểu, FK, trạng thái,
  grants/RLS, view, RPC và Auth trigger đang thực sự có. Sai khác phải được ghi lại.
- Kiểm tra cấu hình URL/publishable key mà không in giá trị; JDK đầy đủ, baseline
  Gradle build, launcher/theme/ID và nguồn ZIP UI.
- Storage: xác minh bucket public movie-posters, path tương đối, URL thực và ảnh
  lỗi/thiếu. Không tự đổi bucket visibility hoặc policy.
- Lập fixture tối thiểu theo module: phim PUBLISHED có poster thật; rạp/phòng,
  ghế chuẩn, suất tương lai ở ít nhất hai ngày với giá hợp lệ; hai tài khoản test
  do người dùng cho phép để kiểm tra quyền; hồ sơ tương ứng.
- T05 cần vé thuộc một tài khoản và case tài khoản khác không đọc được. Dùng
  dữ liệu test có nguồn gốc được duyệt; không tự tạo payment thành công để sinh vé.
- Thiếu dữ liệu thì chuẩn bị SQL seed riêng, có ID ổn định/idempotency và cleanup,
  để người có quyền review/chạy trên test/dev. Không chạy production hoặc đổi RLS.

## File được sửa
Khi thực thi, có thể tạo hồ sơ môi trường/gate và SQL đề xuất trong
agent-review/environment/; cấu hình local qua cơ chế hiện có, không commit key.
Gradle/Manifest/resources chỉ sửa khi có lỗi xác minh và có lượt ownership.
Không sửa code nghiệp vụ hoặc schema gốc để làm khớp giả.

## Dependency
Cần source, schema, project/test environment và người cấp quyền. Kiểm kê local
bắt đầu được ngay; cloud/fixture đang thiếu thì ghi blocked ở gate tương ứng.

## Đầu ra
Ma trận gate Auth/UI, Movie/Storage, Showtime, Profile/RLS, Ticket/RLS và
Booking/RPC; kèm nguồn schema, ID fixture được phép, thiếu sót và người xử lý.
Baseline build output và route hiện hành; không thay điều hướng khi không cần.

## Tiêu chí nghiệm thu
Gate mỗi module phải có bằng chứng đúng môi trường. Baseline Android build qua
hoặc ghi blocker chính xác; schema và RLS không chỉ suy từ HTTP 200 [].
Gate chưa đủ không được đánh dấu pass. T00 không cấp quyền deploy hay tự seed.
