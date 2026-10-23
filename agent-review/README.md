# CineApp — Bàn giao và review giữa các agent

Cập nhật tổ chức tài liệu: **22/10/2026**, Asia/Bangkok.

Thư mục này thay cho file tổng hợp trước đây trong `docs`. Nội dung được tách để
các agent có thể cập nhật bằng chứng, nhận xét và kế hoạch riêng biệt.

| File | Nội dung |
| --- | --- |
| [CONTEXT.md](CONTEXT.md) | Bối cảnh, phạm vi và yêu cầu hiện hành của người dùng |
| [PLAN.md](PLAN.md) | Kế hoạch, mã công việc, điều kiện nghiệm thu và trạng thái |
| [tasks/](tasks/) | Tám brief T01–T08 để giao từng module cho agent |
| [UI_LAYOUT_PLAN.md](UI_LAYOUT_PLAN.md) | Checklist layout C01–C08 đã giữ lại, thuộc T01 |
| [EVIDENCE.md](EVIDENCE.md) | Bằng chứng từ source và các kết quả kiểm tra lịch sử |
| [RESULTS.md](RESULTS.md) | Tổng hợp kết quả đã xác minh và phần chưa xác minh |
| [REVIEW.md](REVIEW.md) | Nhận xét kỹ thuật, vấn đề và đề xuất xử lý |
| [CHANGELOG.md](CHANGELOG.md) | Nhật ký bàn giao và mẫu ghi nhận cho agent tiếp theo |

Đọc `CONTEXT.md` và `PLAN.md` trước khi thực hiện task. Đối chiếu source hiện tại
với ngày ghi bằng chứng; không coi báo cáo cũ là kết quả kiểm thử của code mới.
Thư mục này không tự giao lệnh cho agent khác.

Lộ trình đề xuất: ổn định UI/Auth → Chi tiết phim → Lịch chiếu; Hồ sơ và Vé chỉ
đọc có thể tách việc sau khi chốt file chung. Chọn ghế/đặt vé chờ contract server
được duyệt. Mỗi brief ghi phạm vi và tiêu chí bàn giao, không tự cấp quyền thay
database hoặc kiểm thử tài khoản thật.

Tài liệu kiến trúc vẫn giữ trong `docs`:
[Data Layer](../docs/DATA_LAYER.md), [Movie Frontend](../docs/MOVIE_FRONTEND.md).
