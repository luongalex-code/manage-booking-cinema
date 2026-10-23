# T08 — Review, regression và nghiệm thu cuối
**Owner đề xuất:** Project Leader/reviewer/QA. **Trạng thái:** chờ các task thuộc mốc bàn giao.

## Mục tiêu
Đánh giá bản đã tích hợp; không trở thành task viết nốt điều hướng/build cho các module.

## Phạm vi
- Review dependency, contract, ownership và evidence của từng task.
- Regression Login-first, Register/confirmation, tiếp tục phiên, logout/back stack;
  Home → Detail → Showtimes → Seats/đơn nếu T07 đã sẵn sàng; tab Profile/Vé.
- Kiểm tra UUID sai/thiếu, RLS A/B, token hết hạn, mất mạng, retry/double-submit,
  [], dữ liệu null, lifecycle, bàn phím/font lớn và tài nguyên UI.
- Không coi PUBLISHED là đang có lịch; không coi pending là payment thành công.
- Chạy build/regression phù hợp bản tích hợp và thiết bị/môi trường được phép;
  đối chiếu version source, không tái dùng test report cũ để ghi pass.
- Phát hiện lỗi: tạo issue trả owner T01–T07 và yêu cầu build lại sau sửa; không
  tự nhận làm toàn bộ phần tích hợp còn thiếu.

## File được sửa
PLAN và báo cáo review/regression/evidence/result theo quy trình nhóm khi được
giao T08. Không sửa code module, Manifest, Gradle hoặc UI ngoài một correction
nhỏ đã được giao rõ, có ownership và build lại. Lỗi chưa có quyền sửa phải trả owner.

## Dependency
Mỗi task trong mốc bàn giao đã tự tích hợp navigation liên quan, có output build
và checklist kiểm chứng. Với mốc chỉ đọc, ghi T06B/T07 chưa thuộc nghiệm thu;
nghiệm thu toàn bộ core yêu cầu T06B/T07 qua gate, không bao gồm backlog Payment/QR/Admin.

## Đầu ra
Báo cáo regression theo version, danh sách lỗi mức độ/owner, build và device/API
evidence thực tế, phạm vi nghiệm thu và backlog chưa hoàn tất.

## Tiêu chí nghiệm thu
Không còn blocker trong mốc đã tuyên bố; case hồi quy có kết quả, lỗi còn lại được
ghi rõ. Thiếu build, integration hoặc RLS/concurrency evidence phải trả task owner.
Không báo toàn dự án hoàn thành nếu chỉ chứng minh code compile hoặc mock test.
