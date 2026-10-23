# Review

### R01 — Hướng đổi Login được đánh giá phù hợp

Login là form tuần tự từ trên xuống: logo → tiêu đề → email → mật khẩu → lỗi →
nút đăng nhập → liên kết đăng ký. ScrollView + LinearLayout giúp đọc và bảo trì
dễ hơn trong trường hợp này. Các nhóm ngang như icon + ô nhập vẫn dùng
LinearLayout ngang; FrameLayout cho logo là hợp lý.

**Trạng thái:** chấp nhận về hướng thiết kế, còn các điểm cần chỉnh bên dưới.

### R02 — Chiều rộng ô email cần chỉnh

Trong hàng ngang, icon đã chiếm một phần chiều rộng. Ô email đang match_parent
thay vì chiếm phần còn lại. Đề xuất `layout_width="0dp"` và `layout_weight="1"`
tương tự ô mật khẩu, giữ padding/margin và ID `etUsername`.

**Trạng thái:** chưa sửa trong lượt review này. Cần agent đang làm UI xác nhận.

### R03 — Vùng chạm nút mắt cần kiểm tra

Icon có thể giữ hình vẽ 24dp, nhưng vùng chạm nên đạt ít nhất 48 × 48dp bằng
padding/container phù hợp hoặc TouchDelegate. Không chỉ phóng to hình vẽ, không
làm ô mật khẩu bị co hoặc mất nút toggle. Kiểm tra tương tự Register.

**Trạng thái:** View hiện tại 24 × 24dp; chưa xác minh vùng chạm mở rộng runtime.

### R04 — Không áp dụng chuyển đổi đồng loạt

| Trường hợp | Hướng bố cục |
| --- | --- |
| Login/Register xếp dọc | ScrollView + LinearLayout khi đủ đơn giản |
| Home/chi tiết có toolbar và bottom bar cố định | Giữ ConstraintLayout nếu đang bố trí tốt |
| Badge/nội dung phủ trên poster | FrameLayout |
| Danh sách phim, suất chiếu, ghế | RecyclerView cùng LayoutManager phù hợp |

LinearLayout không luôn nhanh hơn ConstraintLayout. Tránh tăng nhiều tầng lồng
nhau và nhiều `layout_weight` khi cấu trúc không cần chúng. Chỉ đổi layout khi
có lý do cụ thể và giữ hành vi hiện tại.

## References

- [Android LinearLayout và layout weight](https://developer.android.com/develop/ui/views/layout/linear).
- [Android accessibility: vùng chạm của View](https://developer.android.com/guide/topics/ui/accessibility/views/apps-views).
- [Android responsive layouts](https://developer.android.com/develop/ui/views/layout/responsive-adaptive-design-with-views).
