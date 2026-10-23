# T02 — Chi tiết phim từ Supabase thật
**Owner đề xuất:** Movie. **Trạng thái:** chờ T01 và gate phim/Storage của T00.

## Mục tiêu
Home mở được chi tiết phim thực từ API, giữ thiết kế XML mới.

## Phạm vi
- Tái sử dụng MovieRepository.getMovieById(), Movie và xử lý lỗi hiện có.
- Tạo MovieDetailActivity/ViewModel trong ui/moviedetail/ nếu chưa tồn tại.
- Nhận EXTRA_MOVIE_ID là UUID, tải lại chi tiết từ Supabase; xử lý ID sai, 404,
  RLS, dữ liệu null, loading/empty/error/retry và lifecycle.
- Hiển thị các trường thực có; không hardcode tên, nội dung, poster hoặc thể loại.
  Dùng Storage đã xác minh ở T00, không thay fixture Java khi API [].
- Tự nối Home.onMovieSelected() → Detail và Manifest/Back trong lượt ownership.
  Nút lịch chưa có đích thì để không khả dụng có giải thích, không Intent tới class thiếu;
  T03 chịu trách nhiệm nối tiếp khi có màn hình lịch.

## File được sửa
ui/moviedetail/, activity_movie_detail.xml và resources riêng của màn hình.
HomeActivity/Manifest và helper URL ảnh chung cần lượt sửa độc quyền.
Không viết lại MovieRepository/ApiClient; sửa contract chỉ khi có lỗi được thống nhất.

## Dependency
T01 qua gate tích hợp; T00 xác minh cột, quyền đọc, ít nhất một phim PUBLISHED
thật và poster Storage. Thiếu phim vẫn code/empty state được, nhưng chưa nghiệm thu dữ liệu thật.

## Đầu ra
Màn chi tiết nối Home, contract movieId cho T03, evidence GET/Storage thật không
lộ key, output build của source đã tích hợp.

## Tiêu chí nghiệm thu
Tự build debug qua; chọn phim từ Home mở đúng UUID và dữ liệu Supabase thật.
Đủ lỗi/empty/retry/null và retention; không dùng mock để thay evidence thật.
Không triển khai Booking/Payment hoặc tự insert dữ liệu.
