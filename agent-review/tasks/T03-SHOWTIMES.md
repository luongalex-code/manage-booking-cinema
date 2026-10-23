# T03 — Ngày và suất chiếu từ Supabase thật
**Owner đề xuất:** Showtime. **Trạng thái:** chờ T02 và gate lịch chiếu của T00.

## Mục tiêu
Từ chi tiết phim chọn được ngày và suất chiếu thật, chuẩn bị showtimeId cho Booking.

## Phạm vi
- Xác minh showtimes/cinemas/screening_rooms/showtime_prices, grants/RLS, join và
  JSON alias trước khi tạo DTO, ShowtimeApi/Repository.
- Activity/ViewModel/adapter trong ui/showtimes/; dùng activity_showtimes.xml,
  item_date_card.xml và item_showtime_slot.xml đã có.
- Mọi ngày/suất/giá/rạp/phòng hiển thị phải có nguồn API thật. Query ngày theo
  khoảng đầu ngày đến đầu ngày kế tiếp, timezone rạp và quy tắc bán vé đã chốt.
- Đổi ngày bỏ suất cũ, bỏ callback lỗi thời; không tiếp tục nếu chưa chọn suất hợp lệ.
- Tự nối Detail → Showtimes, Manifest và Back. Trước T07, nút chọn ghế không gọi
  class chưa tồn tại; T07 tự nối đích sau. Không bắt đầu ghi booking ở task này.

## File được sửa
ui/showtimes/, DTO/API/Repository lịch chiếu, ba layout trên và resource riêng.
MovieDetailActivity/Manifest/menu/resource chung qua lượt ownership.

## Dependency
T02 thống nhất EXTRA_MOVIE_ID; T00 có dữ liệu phim, rạp/phòng/giá và suất tương lai
thật trên Supabase test/dev. Không hardcode suất khi bảng rỗng.

## Đầu ra
Luồng Detail → ngày/suất, contract showtimeId, truy vấn và response thực đã che
dữ liệu nhạy cảm; output build sau tích hợp.

## Tiêu chí nghiệm thu
Tự build debug qua; đổi ngày cho kết quả đúng API/timezone, không giữ nhầm suất.
Đủ loading/empty/error/retry/validation/lifecycle. Không gọi API 200 [] là đã
kiểm thử suất thật; thiếu join/grant thì báo blocker, không tự nới RLS.
