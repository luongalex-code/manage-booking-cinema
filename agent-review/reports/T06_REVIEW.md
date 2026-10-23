# T06 — Review thiết kế Seat Hold & Booking API Contract

Ngày review: **23/10/2026 (Asia/Bangkok)**.

**Quyết định: CHANGES_REQUESTED.** Hướng gộp giữ ghế và tạo booking chờ thanh
toán phù hợp schema tham chiếu, nhưng hai tài liệu chưa cùng contract và còn
thiếu các quy tắc concurrency, idempotency, quyền thực thi và lifecycle cụ thể.
**Chưa cho phép bắt đầu triển khai T07.**

Đây là **duyệt thiết kế tĩnh**, không phải xác nhận concurrency/security đã được
kiểm thử. **RUNTIME_NOT_TESTED. Build / Emulator / Unit Test / API / SQL migration:
NOT RUN.** Không sửa source, schema, RLS hoặc tài liệu của hai Agent.

## 1. Phạm vi và căn cứ

Đã đọc PLAN, brief T06A/T06B và dependency T07; hai tài liệu
`T06_BACKEND_CONTRACT.md`, `T06_ANDROID_INTEGRATION.md`; schema người dùng cung
cấp tại `C:\Class\App Mobile\cineapp_supabase_schema.sql`; source liên quan
Showtime/giá/eligibility, Seat, Booking/BookingItem, TicketApi/TicketRepository,
SessionManager, ApiClient, ApiResult/ApiErrorHandler và route Showtimes hiện có.

Trong findings, **BC** là `agent-review/reports/T06_BACKEND_CONTRACT.md`, **AI**
là `agent-review/reports/T06_ANDROID_INTEGRATION.md`, **SQL** là schema tham chiếu.
Số dòng là nội dung tại thời điểm review. Không coi SQL tham chiếu là metadata
đã xác minh trên cloud; không khẳng định RPC/grants live hiện có hoặc không có.

## 2. Findings cần sửa trước khi duyệt contract

### C01 — P1 — Android và Backend đang thiết kế hai API khác nhau

**Owner: Android Studio Agent + Backend/Antigravity; PL chốt contract version.**

- AI dòng **32–33, 39–99** đề xuất get_showtime_seats, hold_seats, release_seats,
  create_booking; request dùng showtime_id/seat_ids/idempotency_key và hold_id.
- BC dòng **148–155, 261–328, 387–454** lại dùng seat_availability,
  hold_seats_and_create_booking, get_booking_hold_status, release_seat_hold;
  request dùng p_showtime_id/p_seat_ids/p_client_request_id, kết quả là booking_id.
- SQL dòng **175–180** bắt buộc HELD có allocation_booking_id tham chiếu booking.
  Backend nhận diện đúng điều này. Android không thể dùng hợp đồng hold độc lập
  rồi bấm tạo booking lần nữa mà không có thiết kế khác được thống nhất.
- AI dòng **41–50** dùng seat_type/SWEETBOX/HELD_BY_ME/HELD_BY_OTHER/PAID,
  trong khi view/schema trả seat_category STANDARD/VIP, display_state
  AVAILABLE/HELD/BOOKED/BLOCKED và booking CONFIRMED. Không có held_by trong view.
- BC dòng **152–155** ghi cần hỗ trợ is_my_hold nhưng phần endpoint không chốt
  API/cách lấy own-hold tương ứng. Không mở allocation_booking_id/user_id của
  người khác để client tự so sánh.

**Yêu cầu:** bàn giao một contract có version: method/path/tham số/response,
enum, nullability, own-hold mapping và lỗi cho từng endpoint. Chốt bước UI sau
hold đã tạo PENDING_PAYMENT sẽ làm gì, không tạo đơn thứ hai. Bổ sung mapping DTO:
Booking hiện tại map **id**, còn RPC trả **booking_id**, và chưa có expires_at,
server_time, seats; Seat hiện tại map id/seat_type, view trả seat_id/seat_category.
Chỉ rõ DTO RPC mới hoặc mapping dự kiến, không sửa tràn model T05 để khớp một JSON khác.
Chốt route/EXTRA showtime_id và booking_id; route T03 → ghế hiện chưa được triển khai.

### C02 — P1 — Idempotency chưa xử lý request đồng thời và payload khác nhau

**Owner: Backend/Antigravity; Android phối hợp giữ key theo ý định.**

- BC dòng **515–537** chỉ SELECT booking theo (user_id, client_request_id)
  trước khi khóa ghế; không có chiến lược serialize cùng key hoặc xử lý unique
  conflict thành replay. UNIQUE trong SQL dòng **158** ngăn insert trùng, nhưng
  không tự biến request thua thành cùng một kết quả thành công.
- Hai request cùng key đều có thể chưa thấy booking: nếu cùng ghế, request sau
  có thể vào SEATS_UNAVAILABLE sau khi chờ khóa; nếu ghế khác nhau, một insert
  gặp unique violation. Cả hai chưa đáp ứng retry/replay đã cam kết.
- Replay không đối chiếu showtime và tập ghế của yêu cầu cũ. Dòng **527** còn
  trả p_showtime_id mới cạnh booking_id/tổng tiền cũ. Nhánh replay thiếu seats,
  currency/subtotal/discount/hold_duration so với response tạo mới dòng **649–662**.
- p_client_request_id null chưa được từ chối bằng lỗi nghiệp vụ rõ ràng.

**Yêu cầu:** chốt serialize theo user+key, hoặc cơ chế tương đương có phục hồi
unique conflict; chuẩn hóa tập ghế và so payload, khác ý định phải báo mismatch.
Replay dựng từ booking/items đã lưu, cùng response shape, không gia hạn hold.
Định nghĩa retry khi booking terminal/confirmed, timeout/deadlock và mất response.
Android phải giữ key qua double-tap/retry/recreate/process recovery theo cùng ý
định, chỉ sinh key mới khi người dùng bắt đầu ý định khác.

Quy tắc “tối đa một đơn pending còn hiệu lực/user” vẫn là đề xuất mở tại BC
dòng **694–695**, nhưng ACTIVE_BOOKING_EXISTS đã có trong bảng lỗi dòng **372**
và proposal không kiểm tra. Chốt có áp dụng hay không; nếu có, cần serialize
theo user khi kiểm tra/tạo, không chỉ thêm SELECT có thể race.

### C03 — P1 — Chưa có invariant khóa chung cho release, expire và reclaim

**Owner: Backend/Antigravity.**

- BC dòng **192–211, 557–580** mô tả khóa ghế theo UUID và kiểm tra dưới khóa,
  phù hợp cho tranh chấp hold trên cùng inventory. Nhưng release dòng **450–454**
  và cleanup dòng **458–465** chưa chỉ rõ transaction, thứ tự khóa, predicate cập
  nhật, recheck sau chờ khóa và hành vi retry.
- Kịch bản cần được contract bảo vệ: A hết hạn, B reclaim cùng ghế; release/cron
  của A không được reset ghế đang thuộc B. Phải cập nhật theo **allocation_booking_id
  đúng booking**, state và expiry đã recheck, không chỉ lấy seat_id từ items cũ.
- Reclaim hiện chỉ chuyển allocation sang booking mới; chưa chốt cách terminalize
  booking cũ và xử lý các ghế khác của booking cũ trong cùng lifecycle. View
  AVAILABLE là phép chiếu khi đọc, không chứng minh row/booking đã được dọn.
- Sắp xếp khóa ghế không chứng minh mọi RPC không deadlock khi còn khóa booking,
  user/idempotency và các hàng khác. Câu “ngăn Deadlock hoàn toàn” dòng **199–203**
  vượt quá thiết kế đang có.

**Yêu cầu:** một protocol lock/transaction cho hold/replay/release/expiry và ranh
giới finalizer tương lai; all-or-nothing cho nhiều ghế, khóa và kiểm tra ownership
của booking trong cùng transaction, không giải phóng BOOKED/đơn terminal trái phép.
Release lặp phải có kết quả rõ; cleanup chỉ chạy quyền server. Chốt GET status
chỉ tính effective EXPIRED hay cần mutation bằng operation khác; không để polling
tự thay trạng thái theo một đường chưa thiết kế. Ghi chiến lược retry khi deadlock.
Đây là **khoảng trống thiết kế**, không phải khẳng định đã chạy một release làm mất ghế.

### C04 — P1 — Eligibility/thời gian chưa được kiểm tra đủ ở server sau khóa

**Owner: Backend/Antigravity.**

- BC dòng **497** lấy v_now một lần trước khi kiểm tra và chờ khóa dòng
  **557–580**; dòng **549–552, 608** tiếp tục dùng thời điểm cũ. Request chờ lâu
  có thể được chấp nhận sau sales_close/starts_at hoặc tạo hold đã hao hết TTL.
- Proposal kiểm tra suất SCHEDULED, cửa sổ bán và room_seats active, nhưng không
  kiểm tra **screening_rooms/cinemas active, movie PUBLISHED**. Source T03
  Showtime.isEligibleForSelection dòng **270–303** đã xét phòng/rạp active;
  SQL policies dòng **460–474** lọc catalog. Function SECURITY DEFINER không thể
  dựa vào các policy của client thay cho kiểm tra nghiệp vụ của chính nó.
- Count dòng **602–604** xác minh ghế vật lý có giá; chưa nói rõ phải khóa/tìm
  đủ chính các hàng inventory sẽ update và kiểm tra affected-row count. FK có
  thể làm thiếu inventory thất bại/rollback, nhưng không thay lỗi contract rõ ràng.

**Yêu cầu:** định nghĩa thời điểm quyết định sau khi có khóa, recheck hạn/trạng
thái, TTL và cutoff khi gần giờ chiếu; chốt rule với phòng/rạp/phim và cập nhật
catalog đồng thời. Xác minh đủ inventory, giá và ghế đúng phòng dưới transaction;
không tin client eligibility. Lấy giá từ server và snapshot như proposal là đúng;
giữ nguyên nguyên tắc đó, không nhận tổng tiền từ Android.

### C05 — P1 — HTTP/error envelope không khớp proposal và client hiện tại

**Owner: Backend/Antigravity + Android Studio Agent.**

- BC bảng lỗi dòng **365–382** hứa HTTP 409/code=SEATS_UNAVAILABLE; proposal dòng
  **575–579** chỉ RETURN JSONB, không raise lỗi hoặc đặt HTTP status. Theo chính
  proposal này, business failure là kết quả function bình thường, client kiểm
  response.isSuccessful() có thể coi là thành công.
- RAISE ở dòng **506/546** dùng SQLSTATE 28000/P0002, không trực tiếp tạo
  HTTP 401/404 hoặc domain code như bảng. PostgREST mặc định ánh xạ hai mã này
  thành 403/500; trường code mang SQLSTATE. Cần cơ chế lỗi tùy chỉnh và parsing
  thống nhất. [Tài liệu PostgREST](https://docs.postgrest.org/en/stable/references/errors.html).
- AI dòng **126–130** dự kiến 422 cho đóng bán, BC dòng **369** là 400;
  REQUEST_EXPIRED/INVALID_SEATS chưa có matrix hoàn chỉnh cho mọi endpoint.
- ApiResult hiện chỉ giữ httpStatus/message/type, ApiErrorHandler.fromHttp
  không giữ domain code/conflict_seat_ids. Không được giả định các lớp hiện tại
  đã hỗ trợ điều hướng theo metadata lỗi này.

**Yêu cầu:** chốt HTTP status và JSON envelope thực tế của RPC cho mọi nhánh,
bao gồm not-owner/not-found, terminal, conflict, replay/mismatch. Chọn một cách
truyền domain metadata qua Repository/callback tối thiểu có ownership rõ; không
viết lại nền tảng hoặc làm mất metadata bằng đóng errorBody trước khi parse.

### C06 — P1 — Permission matrix chưa đủ cho các RPC SECURITY DEFINER mới

**Owner: Backend/Antigravity.**

- Lấy auth.uid(), không nhận user_id, và SET search_path='' trong proposal là
  đúng hướng. Release có mô tả owner check, nhưng get_booking_hold_status dòng
  **387–419** chưa quy định kiểm tra owner hoặc response khi user B hỏi đơn A.
- BC dòng **667–668** chỉ GRANT authenticated; chưa thu hồi EXECUTE mặc định
  của PUBLIC. Function mới mặc định có PUBLIC EXECUTE; cần revoke rồi grant
  chọn lọc trong cùng migration transaction. [Tài liệu PostgreSQL](https://www.postgresql.org/docs/current/sql-createfunction.html#SQL-CREATEFUNCTION-SECURITY).
- SQL dòng **526–527** chỉ revoke các function schema private; không áp dụng
  tự động cho RPC public mới. REVOKE quyền bảng của client cũng không thay kiểm
  tra caller của function chạy quyền owner.

**Yêu cầu:** ma trận anon/authenticated/owner/non-owner/trusted scheduler cho
từng RPC; owner function và quyền tối thiểu; revoke/grant tường minh kể cả khi
replace function, search_path an toàn, qualify object. get-status/release/replay
đều kiểm owner trước đọc/ghi; cleanup không gọi được bằng JWT client. Không lộ
booking_id/user_id người khác trong inventory hoặc conflict. Không kết luận đã
có bypass live: đây là các điều kiện chưa được đặc tả/kiểm chứng.

### C07 — P1 — Ranh giới thanh toán/phát hành vé đang bị gán sang T07/T08

**Owner: Backend/Antigravity; PL chốt phạm vi, Android đồng bộ UI.**

- BC dòng **170–184** gán HELD → BOOKED/xác nhận trả tiền cho “T07/T08” và tiếp
  đến tickets ISSUED, trong khi PLAN dòng **20–21, 124–132** và brief T07 chỉ cho
  tạo/xem đơn PENDING_PAYMENT; payment/provider/webhook/QR thuộc backlog.
- Proposal hold không insert payment/ticket — điểm này đúng. Nhưng schema
  tickets chỉ có FK booking_item và check trạng thái; payments SUCCEEDED chỉ
  ràng paid_at. Những CHECK này **không chứng minh thanh toán đã xác minh**.

**Yêu cầu:** ghi rõ T06B/T07 không có endpoint client “confirm paid/issue ticket”.
Vé chỉ được phát hành bởi finalizer server được mở trong task payment riêng,
sau xác minh nguồn tiền/provider, ownership/amount/currency, idempotency và còn
quyền allocation của booking. Ghi invariant này làm ranh giới cho release/expiry,
không triển khai payment trong T06. T05 không được thấy ticket mới chỉ vì có hold.

### C08 — P2 — Android chưa chốt recovery/expiry và nguồn trạng thái sau app restart

**Owner: Android Studio Agent, phối hợp Backend/Antigravity.**

- AI dòng **83–110** đề xuất release khi mất kết nối hoặc onDestroy. Không thể
  bảo đảm gửi request khi offline/process kill; onDestroy còn có thể xảy ra do
  đổi cấu hình, làm hủy hold ngoài ý định.
- Timer hết hạn ở client được mô tả như server đã giải phóng; clock-skew được
  ghi là rủi ro nhưng chưa có thuật toán server_time + thời gian trôi monotonic,
  revalidate khi foreground, hay recovery khi response hold bị mất.
- BC get-status chỉ có status/total/expiry, chưa đủ khôi phục ghế/chi tiết đơn;
  chưa chốt endpoint đọc booking/items của mình hoặc replay đầy đủ để phục hồi.

**Yêu cầu:** release theo hành động từ bỏ rõ ràng, server expiry là nguồn sự thật;
không phụ thuộc onDestroy/offline request. Chốt lưu key/booking_id theo account,
recovery sau timeout/restart/401 và đăng nhập lại, không xóa refresh token như
một bước thay thế cho xử lý mọi lỗi mạng. Chọn xử lý Auth theo module hiện có;
không đổi SessionManager để phục vụ một API còn chưa thống nhất.

## 3. Những điểm thiết kế phù hợp và giới hạn bảo đảm

| Hạng mục | Đánh giá tĩnh |
| --- | --- |
| Một inventory row/ghế/suất | PK (showtime_id,seat_id) và state/allocation CHECK là nền tảng tốt. Ordered row locks + kiểm tra state dưới khóa có thể serialize các hold tranh cùng ghế. Không đồng nghĩa booking_items lịch sử chỉ được có một hàng cho ghế đó; không thêm UNIQUE toàn lịch sử một cách máy móc. |
| Atomic hold + pending booking | FK bắt buộc allocation có booking làm thiết kế gộp hợp lý. Proposal cùng function tạo bookings/items rồi update inventory; exception chưa bị nuốt có thể rollback cả thao tác. Không thấy tách commit giữa các bước. C03 còn thiếu protocol liên operation; chưa chứng minh end-to-end double-booking impossible. |
| Giá và dữ liệu đầu vào | Request không có giá/user_id; giá BIGINT từ showtime_prices và snapshot vào items là đúng. Input null/duplicate/multidimensional và inventory thiếu phải có contract lỗi, không để database error ngẫu nhiên thành API chính thức. |
| Privacy inventory | SQL dòng 476–481 chỉ grant các cột inventory an toàn, không grant allocation_booking_id. View security_invoker không công khai owner. Giữ giới hạn này khi bổ sung own-hold, không sửa grant thành SELECT toàn bảng để tiện Android. |
| Session/JWT | SessionManager dòng 42–76 chỉ kiểm expiry/decode claim tại client; lưu session AES-GCM/KeyStore. ApiClient dòng 36–46 thêm apikey/JWT và dùng base URL /rest/v1/. JWT signature/role phải được xác minh ở server; sub client không chứng minh ownership. Retrofit path tương lai dùng rpc/... tương ứng base URL. |
| T03/T05 hiện có | T03 có helper eligibility; nút chọn ghế ở ShowtimesActivity dòng 133–137 vẫn disabled, chưa có Intent ghế chạy thật. T05 chỉ GET tickets/embedded booking, không tạo ticket hay payment. Việc chưa có BookingApi/SeatSelectionActivity là công việc tương lai, không phải lỗi compile của T06 tài liệu. |

## 4. Phân biệt tồn tại, đề xuất và thay đổi database

- **Có trong file schema tham chiếu:** bảng/PK/FK/CHECK của inventory, bookings,
  items, prices, payments/tickets; trigger tạo inventory; seat_availability;
  RLS/grants đọc theo owner. Đây không phải bằng chứng đã deploy giống hệt cloud.
- **Có trong Java:** DTO Booking/BookingItem/Seat/Ticket, API/Repository đọc
  Showtime/Ticket và SessionManager. Không tìm thấy API giữ ghế/booking/payment
  nghiệp vụ đã triển khai trong source đọc ở lượt này. DTO tồn tại không phải
  endpoint transactional tồn tại.
- **Mới được đề xuất:** hold/release/status/expiry RPC, permission của chúng,
  cơ chế scheduler/lazy cleanup và own-hold/recovery. DDL nằm trong BC là proposal,
  không phải migration đã chạy. AI dòng 137–140 nói RPC chưa có trên live là
  khẳng định chưa có evidence; cần đổi thành chưa xác minh deployment.
- **Thay đổi bắt buộc trước thực thi:** function nghiệp vụ được review, ownership
  và EXECUTE revoke/grant, cơ chế read/recovery/expiry đã chốt; có migration và
  rollback trên môi trường được cho phép. Không cần mặc định ALTER TABLE để gộp
  hold+booking; schema hiện tại hỗ trợ hướng này. Nếu chọn thêm request fingerprint,
  storage idempotency hay constraint mới phải liệt kê cụ thể và duyệt riêng.
- **Ảnh hưởng T03/T05 cần giữ:** không đổi enum/cột/join đang dùng hoặc toàn cục
  Gson/ApiResult tùy tiện; không nới quyền UPDATE bảng cho Android. Own-hold có
  thể là API mới, không phá shape seat_availability hiện có. Giữ giá snapshot và
  tickets_read_self; pending booking mới không làm xuất hiện vé trong T05.
- **Các quyết định còn mở:** TTL, max seats, one-active-booking/user và fallback
  khi không có cron (BC dòng 686–695). Chốt baseline version trước approval;
  cron không bắt buộc nếu có lazy expiry/recovery đầy đủ, nhưng polling một mình
  không thay transaction reclaim. Không coi các giả định sản phẩm là đã được duyệt.

## 5. Gate T06B/T07 và quyết định bàn giao

**CHANGES_REQUESTED.** Backend/Antigravity sửa C02–C07 và phần Backend của
C01/C08; Android Studio Agent sửa C01/C08 và thống nhất C05. PL điều phối contract
version, các quyết định sản phẩm và ownership shared DTO/ApiResult/resources.
Không tự giao Agent hoặc sửa các tài liệu contract trong lượt review này.

Sau khi contract được duyệt, bước kế tiếp là **T06B**, không phải mở ngay T07.
T06B cần môi trường test/dev/quyền rõ ràng, migration có review và evidence ít nhất:

- Hai user tranh một ghế chỉ một hold thành công; nhiều ghế có một conflict thì
  rollback toàn bộ; inventory thiếu và ghế sai phòng không tạo booking dở dang.
- Cùng key đồng thời, mất response/retry, payload mismatch và replay terminal;
  response nhất quán, không tạo trùng hoặc kéo dài expiry.
- Release/expire/reclaim đan xen không xóa allocation mới; cùng protocol lock,
  xử lý retry deadlock, không nhận hold sau cutoff khi vừa chờ khóa lâu.
- Token thiếu/hết hạn, user B đọc/release booking A, scheduler gọi bằng client
  bị từ chối; không đọc được owner ghế của người khác; không có direct table write.
- Giá client bị bỏ qua, active/sales window/expiry do server xác minh; hold không
  tạo SUCCEEDED/CONFIRMED/tickets, T03/T05 đọc vẫn giữ contract.

Đây là **các kiểm chứng bắt buộc cho T06B sau này, chưa chạy trong lượt này**.
Chỉ mở T07 khi T03 và T06B deployed/verified qua gate PLAN, có version endpoint
và dữ liệu ghế/giá thật được phép. Phạm vi T07 khi đó: chọn ghế tạm, gọi unified
hold, xem pending booking/timer, recovery/retry/release và navigation bằng API
đã thống nhất; không direct INSERT/UPDATE, payment thật, phát hành vé hoặc QR.

**RUNTIME_NOT_TESTED:** chưa xác minh cloud schema/RPC/grants, concurrency, quyền
A/B, rollback, payment boundary hay lifecycle thiết bị. Không kết luận hệ thống
đã bị khai thác hoặc bảo đảm an toàn đã pass từ một proposal; không deploy hoặc
thay schema/RLS production. Đã tham khảo tài liệu chính thức PostgreSQL/PostgREST
để đối chiếu semantics EXECUTE/lỗi HTTP; không gọi API CineApp/Supabase.
