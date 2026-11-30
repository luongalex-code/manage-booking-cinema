# Supabase baseline

`20261130_current_rpc_baseline.sql` được xuất trực tiếp từ project Supabase đã link, không chứa dữ liệu hay secret. File giữ đúng phần RPC mà Android đang gọi, các helper giao dịch và quyền `EXECUTE`.

Thứ tự cài cho một project staging:

1. Trên Supabase project mới, chạy `20261130_public_tables_baseline.sql` để tạo 23 bảng, constraint, index và view; bỏ qua bước này nếu đã có schema CineApp.
2. Chạy `20261130_security_triggers_baseline.sql` để đồng bộ trigger, RLS, policy và quyền bảng.
3. Chạy `20261023_001_t06_seat_hold_and_booking_rpcs.sql` nếu schema nền chưa có nghiệp vụ giữ ghế.
4. Chạy `20261130_current_rpc_baseline.sql` để đồng bộ RPC hiện tại.
5. Chạy `backend/verification/verify_current_rpc_contract.sql`.

Không chạy thẳng lên production trước khi thử trên staging. Khi RPC trên Supabase thay đổi, phải xuất lại baseline trong cùng commit với Android client.
