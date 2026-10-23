# Results — Kết quả kiểm tra

Mốc bằng chứng: **22/10/2026**, Asia/Bangkok. Việc tách tài liệu không thực hiện
lại kiểm thử source. Chi tiết nguồn và giới hạn nằm trong [EVIDENCE.md](EVIDENCE.md).

## Kết quả kiểm tra source tại mốc review

| Nội dung | Kết quả | Bằng chứng |
| --- | --- | --- |
| Cấu trúc Login | ScrollView chứa một LinearLayout dọc | E01 |
| Constraint cũ trong Login | Không còn thuộc tính layout_constraint | E02 |
| ID Java dùng trong Login/Register/Home/Adapter | Không phát hiện thiếu tên ID | E07 |
| Cú pháp XML tài nguyên | Parser không báo lỗi | E08 |
| Màn hình khởi đầu khai báo | LoginActivity | E09 |
| Tự khôi phục phiên từ Login | Không còn lời gọi tự động trong snapshot đã đọc | E10 |

## Vấn đề còn mở

- **R02 / C02:** ô email dùng match_parent trong hàng ngang có icon; cần điều
  chỉnh cách chia chiều rộng hoặc ghi bằng chứng rằng đã được sửa.
- **R03 / C03:** View nút mắt có kích thước 24 × 24dp; cần xác minh hoặc mở rộng
  vùng chạm mà không làm lệch bố cục.
- C04–C07: kiểm tra giao diện, hành vi và build của source hiện tại còn chờ
  người dùng hoặc agent được giao thực hiện.

Nhận xét đầy đủ: [REVIEW.md](REVIEW.md). Trạng thái công việc: [PLAN.md](PLAN.md).

## Kết quả lịch sử cần phân biệt

- Báo cáo JUnit cũ ghi **26 test, 0 failure** ngày 21/10/2026; không phải kết quả
  test lại sau thay đổi Auth/UI và lần đổi layout hiện tại.
- AAPT2 compile đã thành công trong lượt nhập UI trước đó; không đồng nghĩa full
  build hoặc kiểm thử trên thiết bị của bản mới nhất đã qua.
- Các GET Supabase trước đó trả HTTP 200 và `[]`; chưa xác minh nhận phim thật.

## Chưa xác minh

- Full Gradle build và test lại sau các thay đổi layout mới nhất.
- Bố cục trên màn hình nhỏ, landscape, font lớn và khi mở bàn phím.
- Vùng chạm thực tế, thao tác password toggle, loading/error và tiếp tục phiên.
- Khả năng render nhanh hơn sau chuyển đổi layout.

Không đánh dấu nghiệm thu toàn bộ app từ các kiểm tra source kể trên.
