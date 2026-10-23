# Evidence

## Bổ sung khi lập kế hoạch dự án — 22/10/2026

- Đã đọc danh sách `app/src/main/java`, Manifest, LoginActivity và HomeActivity.
  Hiện thấy các lớp Auth và Movie Home; chưa thấy Activity/Repository cho các
  module chi tiết phim, lịch chiếu, hồ sơ, vé hoặc đặt vé.
- HomeActivity.onMovieSelected() vẫn thông báo bằng Toast; nav_profile mở dialog
  logout; nav_tickets chưa mở màn riêng.
- Đã đọc `C:\Class\App Mobile\cineapp_supabase_schema.sql`: có các bảng lịch,
  phòng/ghế, booking/payment/ticket và view seat_availability; các function thấy
  trong file là trigger private. Chưa thấy public RPC giữ ghế/đặt vé trong file.
  Chưa kiểm tra schema/RPC đang triển khai thật trên Supabase.
- Chỉ đọc source/schema và viết kế hoạch; không chạy build, test hoặc Auth thật.

| ID | Nguồn | Quan sát | Giới hạn kết luận |
| --- | --- | --- | --- |
| E01 | `app/src/main/res/layout/activity_login.xml` | Root ScrollView, một con trực tiếp LinearLayout dọc | Hợp lý về cấu trúc; chưa chứng minh giao diện hiển thị đúng trên thiết bị |
| E02 | Cùng file | Không còn thuộc tính `app:layout_constraint...` | Đã dọn constraint khi chuyển layout; không đánh giá được tốc độ render |
| E03 | Cùng file, `etUsername` | `layout_width="match_parent"` trong LinearLayout ngang, cùng icon email | Có nguy cơ ô nhập vượt vùng rộng còn lại; cần kiểm tra và sửa cách chia chiều rộng |
| E04 | Cùng file, `etPassword` | `layout_width="0dp"`, `layout_weight="1"`, `saveEnabled="false"` | Cách chia chiều rộng phù hợp; chỉ xác nhận không lưu trạng thái View của mật khẩu |
| E05 | Cùng file, `iv_toggle_password` | Kích thước View 24 × 24dp | Vùng View nhỏ; chưa xác minh có TouchDelegate từ code khác hay không |
| E06 | Cùng file | Còn `progressLogin`, `btnRestoreSession`, `llValidationBox`, `tvValidationText` | Các thành phần trạng thái Auth chưa bị xóa |
| E07 | Java và layout Login/Register/Home/item_movie, cộng menu | Không thiếu ID được gọi bằng `R.id` trong bốn lớp UI đang hoạt động | Kiểm tra tên ID, không kiểm tra kiểu View khi cast hoặc toàn bộ runtime behavior |
| E08 | Toàn bộ `app/src/main/res/**/*.xml` | Parser XML không báo lỗi | Không thay thế AAPT2 link, Java compile hoặc chạy trên thiết bị |
| E09 | `AndroidManifest.xml` | LoginActivity có MAIN/LAUNCHER; Home/Register không exported; theme Theme.CineApp | Xác nhận entry point khai báo; task đang tồn tại trong Recent Apps có thể được khôi phục khác cold launch |
| E10 | `ui/auth/LoginActivity.java` | Không còn gọi tự động `viewModel.restoreSession()` | Phù hợp yêu cầu hiện Login trước; vẫn cần kiểm tra nút tiếp tục phiên |
| E11 | `.backups/before-ui-refresh-20261021-214946.zip` | Có bản sao lưu trước nhập UI mới | Không chứa mọi thay đổi sau nhập; không dùng làm bản hoàn tác trực tiếp cho agent hiện tại |
| E12 | `app/build/test-results/testDebugUnitTest/TEST-*.xml` | Báo cáo cũ ghi tổng cộng 26 test, không có failure | Báo cáo ngày 21/10; không chứng minh source hiện tại đã qua test |

Các đường dẫn Java trong bảng thuộc:
`app/src/main/java/com/example/project_final_cinema/`.

### Bằng chứng lịch sử, không phải kiểm thử lại hôm nay

- Khi nhập UI mới ngày 21/10: 73 tài nguyên Android gồm 15 layout, 51 drawable,
  4 file values, 2 color selector và 1 menu. Một số tài nguyên cũ được giữ để
  tương thích; số file hiện tại có thể lớn hơn số trong gói.
- Sau nhập: AAPT2 **compile tài nguyên** thành công. Chưa chạy Gradle full build
  để nghiệm thu toàn bộ UI mới trong lượt nhập đó.
- Task A/B trước đó: ba GET Supabase trả HTTP 200 và `[]`. Không xác nhận đã
  lấy được phim thật, không kết luận bảng trống vì RLS cũng có thể lọc dữ liệu.
- Task C trước đó: build và 26 unit test đã qua. Những báo cáo này có trước
  thay đổi Auth/UI mới và lần đổi Login sang LinearLayout.
- Đối chiếu Login trong ZIP với snapshot ở lần review trước: cùng 28 View và
  độ sâu tối đa 5. Không có cơ sở kết luận việc đổi layout tự động làm nhanh hơn.
