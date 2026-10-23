# Plan / Completion Plan

Mốc trạng thái kế thừa từ review ngày **22/10/2026**. Đọc lại source trước khi
chuyển công việc sang “đã sửa” hoặc “đã kiểm tra”.

Bằng chứng: [EVIDENCE.md](EVIDENCE.md). Kết quả: [RESULTS.md](RESULTS.md).
Nhận xét: [REVIEW.md](REVIEW.md). Nhật ký cập nhật: [CHANGELOG.md](CHANGELOG.md).

Thứ tự đề xuất: C01 → C02/C03 → C04/C05 → C06 → C07; cập nhật C08 sau mỗi bước.

Đây là danh sách công việc đề xuất cho agent phụ trách UI; chưa phải xác nhận
đã thực hiện. Không có lệnh giao việc trực tiếp tới agent Android Studio từ chat.

| Mã | Công việc | Điều kiện nghiệm thu | Trạng thái |
| --- | --- | --- | --- |
| C01 | Đọc lại Login và diff mới nhất trước khi sửa | Không ghi đè công việc agent khác đang làm | Cần thực hiện trước mỗi lần sửa |
| C02 | Chỉnh chiều rộng email trong hàng ngang | Icon và text không chồng/cắt; giữ `etUsername` | Mở |
| C03 | Mở vùng chạm password toggle | Chạm dễ, không lệch hàng; giữ listener và nội dung hỗ trợ accessibility | Mở |
| C04 | Kiểm tra form trên màn hình nhỏ, landscape, font lớn, bàn phím mở | Cuộn tới được nút chính và liên kết; không che input đang focus | Chưa xác minh trên thiết bị |
| C05 | Kiểm tra loading/error/tiếp tục phiên và link Register | Không mất điều khiển khi View gone/visible; không tự nhảy Home | Chưa xác minh trên thiết bị với layout hiện tại |
| C06 | Rà soát Register trước khi đổi tương tự | Giữ ID, validation, confirmation flow, trạng thái mật khẩu | Chưa triển khai trong review này |
| C07 | Người phụ trách chạy build và kiểm thử theo phạm vi được giao | Ghi rõ lệnh, thời điểm, kết quả và lỗi còn lại | Chờ người dùng/agent được giao kiểm thử |
| C08 | Cập nhật bảng evidence/result sau thay đổi | Mỗi nhận xét có file/ID/bằng chứng và trạng thái | Mở liên tục |

Không xem C02/C03 là đã hoàn thành chỉ vì có đề xuất trong tài liệu. Không chạy
Auth thật bằng tài khoản bất kỳ hoặc thay dữ liệu Supabase để kiểm tra layout.
