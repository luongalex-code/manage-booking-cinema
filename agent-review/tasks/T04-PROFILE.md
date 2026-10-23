# T04 — Hồ sơ cá nhân và logout theo quyền người dùng
**Owner đề xuất:** Profile. **Trạng thái:** chờ T01 + gate Profile/RLS của T00.
Độc lập T02/T03/T05 và Booking.

## Mục tiêu
Người dùng đọc/cập nhật phần hồ sơ được phép và đăng xuất từ màn Tài khoản.

## Phạm vi
- Xác minh profiles và grants: user_id, full_name, phone_e164, avatar_path,
  timestamps; email thuộc Auth. Không thêm cột email/username giả.
- Tạo ProfileApi/Repository và ProfileActivity/ViewModel, dùng XML hiện có.
- Họ tên tối đa 120 ký tự và điện thoại E.164 theo schema được xác minh; chỉ
  cập nhật cột đã được cấp quyền. Email chỉ đọc; username không có schema thì ẩn/chỉ đọc.
- JWT/RLS server là ranh giới quyền, không dùng UUID từ Intent thay quyền.
- Tái sử dụng Auth/logout; tự đổi tab Tài khoản từ dialog tạm sang Profile,
  Manifest, Back và logout clear task. Không dồn tích hợp cho T08.

## File được sửa
ui/profile/, DTO/API/Repository Profile, activity_profile.xml, resource riêng.
HomeActivity/Manifest/menu, Auth DTO/API và SessionManager chỉ sửa tối thiểu qua
ownership. Không sửa role, schema/RLS hoặc upload ảnh/thay email-password.

## Dependency
T01 và T00 Profile/Auth/RLS; kiểm thử hồ sơ bằng tài khoản test đã được phép.
Tài khoản A/B cần cho negative permission check; không tự tạo hoặc sửa tài khoản thật.

## Đầu ra
Hồ sơ tích hợp với navigation, evidence quyền đọc/cập nhật đúng tài khoản và
output build. Trường bị giới hạn phải có UI phù hợp.

## Tiêu chí nghiệm thu
Tự build debug qua; đủ loading/error/retry/save state; không thể sửa role hoặc
hồ sơ người khác qua API trong môi trường test được duyệt. Không lộ token/password.
Thiếu quyền hoặc negative test chưa chạy phải ghi rõ, không tự tắt RLS.
