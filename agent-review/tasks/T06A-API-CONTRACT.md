# T06A — API Contract giữ ghế và đặt đơn
**Owner đề xuất:** Backend contract. **Trạng thái:** đọc chuẩn bị được; chốt sau gate schema/RPC T00.

## Mục tiêu
Chốt giao diện nghiệp vụ đủ rõ để Backend triển khai và Android tích hợp an toàn.

## Phạm vi
- Đối chiếu schema cũ/live, RPC và quyền đã có; file cũ chỉ thấy trigger private
  không chứng minh cloud thiếu RPC. Không đoán endpoint đang tồn tại.
- Chốt API inventory, giữ/giải phóng ghế, tạo/xem đơn; request/response/errors,
  UUID, VND, server time/expires_at, trạng thái và quyền caller.
- Chủ sở hữu lấy từ JWT; giá/khuyến mãi/tổng tiền do server quyết định.
- Định nghĩa transaction/concurrency, idempotency, retry/mất response, hết hạn,
  app đóng và phân biệt ghế mình giữ trong dữ liệu được phép.
- View AVAILABLE cho HELD hết hạn không đồng nghĩa trạng thái row đã đổi;
  claim ghế phải có quy tắc transaction thực tế.
- Chốt ranh giới: tạo đơn PENDING_PAYMENT, không tự phát hành vé/đã thanh toán.
- Ghi rõ Intent/route T03 → T07 và DTO; task tài liệu không sửa UI vô cớ.

## File được sửa
Khi nhận task: agent-review/contracts/ và tài liệu contract liên quan.
Không code production, migration deployed, Auth/ApiClient hoặc schema/RLS ở T06A.

## Dependency
T00 schema/RPC verified và quy tắc nghiệp vụ nhóm. Thiếu thông tin thì liệt kê
quyết định còn mở, người cần xác nhận; không biến giả định thành API thật.

## Đầu ra
Contract versioned, error matrix, state transition, permission matrix,
acceptance/concurrency cases và approval để T06B thực thi.

## Tiêu chí nghiệm thu
Backend và Android hiểu cùng contract, không còn mâu thuẫn ảnh hưởng triển khai.
Build riêng N/A vì không có artifact code; ghi rõ compatibility/baseline được
tham chiếu và không tuyên bố đã build/deploy Backend. T07 vẫn bị chặn bởi T06B.
