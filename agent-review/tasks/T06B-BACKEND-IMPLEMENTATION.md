# T06B — Triển khai Backend giữ ghế/đặt đơn an toàn
**Owner đề xuất:** Backend implementation. **Trạng thái:** chưa sẵn sàng.
Đây là triển khai thực, không dừng ở viết tài liệu contract.

## Mục tiêu
Có endpoint hoạt động và kiểm chứng được để Android gọi nghiệp vụ đặt đơn an toàn.

## Phạm vi
- Triển khai đúng contract T06A bằng công nghệ phù hợp hệ thống hiện có (ví dụ
  PostgreSQL RPC); không mặc định phải tạo Edge Function hoặc backend framework mới.
- Khóa/transaction và ràng buộc đảm bảo không giữ/đặt trùng ghế; giữ nhiều ghế
  hoặc thành công toàn bộ hoặc rollback toàn bộ.
- Kiểm tra JWT/người sở hữu, showtime/phòng/ghế, sales window, trạng thái và expiry.
- Tính tiền phía server, idempotency theo cùng ý định đặt đơn; xử lý release,
  hết hạn, retry, mất response và rollback đúng contract.
- Áp dụng quyền execute/grants/RLS tối thiểu; nếu dùng security definer phải
  kiểm tra caller và cấu hình search_path an toàn. Không mở ghi bảng cho Android.
- Chỉ tạo trạng thái chờ thanh toán. Payment thật/phát hành QR không thuộc task.

## File được sửa
Migration/function Backend và cấu hình liên quan trong thư mục backend/migration
thực tế của repo; chỉ tạo thư mục tối thiểu khi chưa có. Giữ schema gốc làm mốc.
Contract T06A chỉ đổi có version và thống nhất. Không sửa UI/Auth Android.

## Dependency
T06A đã được duyệt; T00 môi trường/schema/fixture; quyền triển khai ghi rõ project
và test/dev. Cần thay schema/RLS/grants hoặc deploy phải có review, quyền rõ ràng
và phương án rollback. Kế hoạch không cấp quyền ghi production.

## Đầu ra
Code/migration có thể tái lập; endpoint đã triển khai trong môi trường cho phép,
contract thực tế, báo cáo kiểm chứng và version để T07 tích hợp.
Kiểm tra build/lint/compile phù hợp công nghệ Backend; đối với SQL là migration,
function resolution và thực thi các case trên test DB, không giả có APK build.

## Tiêu chí nghiệm thu
Hai người tranh một ghế: tối đa một thành công; giữ nhiều ghế rollback khi lỗi;
retry cùng key không tạo trùng; tài khoản khác không thao tác được đơn/ghế giữ;
giá bị sửa ở client bị bỏ qua; expiry/release hoạt động và không lộ danh tính.
Chưa deploy hoặc chưa kiểm chứng an toàn thì ghi blocked/pending; không mở T07
chỉ vì có file SQL. Không thay kiểm chứng server bằng mock client.
