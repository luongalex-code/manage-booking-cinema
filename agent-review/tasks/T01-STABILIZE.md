# T01 — Hoàn thiện tích hợp Login/Register và Session hiện có
**Owner đề xuất:** UI/Auth. **Trạng thái:** sẵn sàng review source; triển khai sau gate T00 Auth/UI/build.

## Mục tiêu
Hoàn thiện luồng và UI đã có, không viết lại Authentication hoặc Data Layer.

## Phạm vi
- Tái sử dụng AuthApi/AuthRepository, DTO, ApiClient, SessionManager và ViewModel.
  Chỉ sửa lỗi cụ thể có evidence; không thay thiết kế, nhân bản lớp hay thêm auth client mới.
- Hoàn thiện Login/Register XML hiện có, email/password/confirmation, loading/error,
  toggle, bàn phím, font lớn và giữ mật khẩu không nằm trong saved state/log/storage.
- Giữ Login-first, nút tiếp tục phiên, confirmation email, refresh và logout.
  Lỗi mạng tạm thời không làm mất refresh token.
- Tự tích hợp Login ↔ Register → Home và back stack, entry point/Manifest cần thiết;
  không dồn phần nối màn hình cho T08.
- Đọc checklist UI_LAYOUT_PLAN nhưng xác minh lại source trước khi sửa.

## File được sửa
ui/auth/; activity_login.xml, activity_register.xml, values/auth_strings.xml.
AuthRepository/SessionManager/AuthApi/DTO/ApiClient chỉ patch tối thiểu khi có lỗi,
qua lượt sửa owner chung. Manifest/HomeActivity/Gradle chỉ khi cần tích hợp/build
và đã nhận quyền sửa. Không thay Movie API, schema/RLS hay module khác.

## Dependency
T00 xác nhận môi trường build, schema/Auth và UI; tài khoản/email test do người
dùng cho phép. Chưa có quyền tài khoản thật thì phần kiểm thử đó pending.

## Đầu ra
Luồng Auth tích hợp được vào app, danh sách patch và nguyên nhân; output build;
evidence confirmation/restore/logout theo môi trường được phép.

## Tiêu chí nghiệm thu
Tự build debug thành công; không thiếu ID/cast sai. Login-first và navigation
đúng; lỗi/loading/validation xử lý đầy đủ; phiên lưu an toàn. Ghi rõ test thiết bị/
Auth thật đã chạy hay chưa. Không dùng report cũ hoặc viết lại Backend để báo xong.
