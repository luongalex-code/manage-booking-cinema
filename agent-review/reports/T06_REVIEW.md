# T06 — Review thiết kế Seat Hold & Booking API Contract

Ngày review: **23/10/2026 (Asia/Bangkok)**.

**Quyết định hiện tại: CONTRACT_APPROVED_PENDING_IMPLEMENTATION.**
RC03 và RC08 **CLOSED ở mức thiết kế** sau sửa trực tiếp Revision 4.
RC01/RC02/RC04/RC05/RC07 và C06 giữ CLOSED. **Không bắt đầu T06B hoặc T07.**

## Kết luận hiện hành — T06A, Revision 4: chỉ RC03 / RC08

Phạm vi: sửa Backend Contract và Android Integration theo yêu cầu, sau đó đối
chiếu tĩnh invariant, thuật toán, SQL proposal và caller recovery/expiry.
BC = `T06_BACKEND_CONTRACT.md` (Revision 4, **1299 dòng**);
AI = `T06_ANDROID_INTEGRATION.md` (**281 dòng**).
Chỉ cập nhật ba tài liệu được yêu cầu; không mở lại review toàn project hoặc
các finding đã đóng ngoài ảnh hưởng trực tiếp tới hai sửa đổi này.

**RUNTIME_NOT_TESTED. Build / Emulator / Unit Test / API / SQL migration: NOT RUN.**
Không sửa Java/XML, database/schema/RLS, không deploy hoặc gọi production.
SQL trong Markdown chỉ là proposal, chưa thực thi, compile hoặc xác minh runtime.

| Finding | Kết quả | Evidence trong bản Revision 4 |
| --- | --- | --- |
| RC03 / R3-03 — P1 | **CLOSED về thiết kế** | BC 301–377 chốt transaction READ COMMITTED, closure/restart trước booking locks, membership bất biến và batch global order. Proposal hold 664–753, release 1052–1083, cleanup 1159–1226 thể hiện cùng protocol. |
| RC08 / R3-08 — P2 | **CLOSED về thiết kế** | AI 218–225 chia status/replay theo booking_id, own-hold chỉ render và giữ CANCEL_PENDING. AI 255–260 dùng hai operation baseline để reload sau server expiry, không dùng endpoint ngoài contract. |

### RC03 — Đối chiếu resource closure và thứ tự toàn transaction

- Hold discovery mọi allocation HELD trên ghế yêu cầu **không lọc TTL**, rồi
  discovery cả các ghế HELD còn lại. Vì vậy case A giữ S1/S2 chưa hết hạn khi
  discovery, hết hạn lúc chờ S1, đã bao gồm S2 ngay từ đầu. Không phát sinh
  booking candidate mới chỉ vì thời gian đi qua TTL.
- Sau khóa seats, proposal so sánh null-safe candidate IDs và tập ghế thực tế
  với discovery **trước Tier 2**. Allocation/candidate hoặc resource set đổi
  thì raise `55P03 RESOURCE_SET_CHANGED` thoát RPC; rollback toàn transaction,
  giải phóng khóa rồi retry transaction mới. Không lấy thêm seats sau booking.
- Tất cả candidate bookings được khóa theo UUID trước decision time; sau đó mới
  recheck inventory expiry, booking expiry/status và conflict. Reclaim chỉ áp
  dụng pending quá hạn/EXPIRED đủ điều kiện; không release BOOKED hay booking
  đã chuyển trạng thái khác. UPDATE ghế còn lại có showtime, tập đã khóa,
  allocation ID và HELD (BC 822–835).
- Release discovery trực tiếp allocation HELD, khóa/recheck tập này trước khóa
  booking; owner/status checks vẫn giữ và UPDATE giới hạn tập đã khóa
  (BC 1052–1116). Mốc mutation lấy sau đủ khóa, không dùng thời gian trước chờ.
- Cleanup cố định candidate batch, discovery toàn bộ inventory của batch và khóa
  **(showtime_id ASC, seat_id ASC)** trước mọi booking. Sau closure recheck,
  khóa toàn bộ booking theo UUID một lần; loop chỉ recheck/mutation resources
  đã khóa. Không còn seats của lượt B được lấy sau booking của lượt A. Booking
  mới hết hạn ngoài batch để invocation sau, không mở rộng batch giữa chừng.
- Cleanup vẫn bao phủ EXPIRED còn HELD. Các UPDATE release/reclaim/cleanup giữ
  allocation ownership predicate, tránh reset allocation mới của B. Idempotency
  advisory lock, payload match và replay không gia hạn được giữ nguyên.
- Closure restart dùng transport **HTTP 500/code 55P03** đã có; message có thể
  là RESOURCE_SET_CHANGED, không yêu cầu message lock timeout. BC 301–328/408
  và AI 146–156/183 thống nhất retry theo code, cùng key + payload, tối đa ba
  lần; scheduler retry toàn invocation rồi hoãn tick. Không sửa callback/domain
  baseline RC05, không coi mọi HTTP 500 là retryable.
- Closure ổn định trong lúc chờ booking dựa trên membership/showtime bất biến
  sau atomic creation và mọi writer tuân protocol (BC 319–328). Đây là invariant
  thiết kế cho các operation hiện tại và finalizer tương lai, chưa phải bảo đảm
  đã được kiểm chứng trên database live.

### RC08 — Đối chiếu recovery và expiry

- Có booking_id: gọi GET get_booking_hold_status cho đúng booking A.
- Chưa có booking_id: replay POST hold_seats_and_create_booking bằng đúng
  client_request_id, showtime_id và normalized seat_ids gốc của A. Không dùng
  selection B; lưu booking_id từ success/metadata terminal của đúng replay.
- get_my_active_hold_seats chỉ kết hợp seat_availability để render. Kết quả
  rỗng hoặc trùng ghế không chứng minh intent thành công/thất bại, không cho
  phép suy booking_id, release hoặc xóa recovery record.
- Record A chưa rõ kết quả tiếp tục giữ, record B độc lập, CANCEL_PENDING giữ
  đến xác nhận hủy như baseline. Hết lượt retry/lỗi mạng không xóa record.
- Foreground có cùng phân nhánh status/replay. Timer monotonic giữ nguyên;
  timer về 0 chỉ dừng UI/chờ revalidation. Chỉ expiry được server xác minh của
  đúng intent mới cho dọn record thường; CANCEL_PENDING giữ quy tắc riêng.
- Nhánh expiry reload bằng **GET seat_availability + POST
  get_my_active_hold_seats**, cùng showtime; không còn get_showtime_seats trong
  AI. UI không khẳng định inventory đã cleanup hoặc ghế chắc chắn trống.

### Quyết định và giới hạn bàn giao

**CONTRACT_APPROVED_PENDING_IMPLEMENTATION.** Không còn defect RC03/RC08 cần
sửa trước duyệt thiết kế trong phạm vi đã yêu cầu. Các mục CLOSED khác không
bị mở lại; các quyết định PO/môi trường và verification gate hiện hữu vẫn giữ.

Lượt này **không bắt đầu T06B hoặc T07**, không đổi PLAN/brief hay giao Agent.
Theo gate hiện hữu, bước triển khai sau này là T06B và chỉ sau deployed/verified
mới xét T07; phê duyệt contract không phải bằng chứng triển khai đã đạt.

**RUNTIME_NOT_TESTED.** Nhận xét dựa trên đọc tĩnh tài liệu/proposal, không phải
kết quả tranh ghế, deadlock, rollback, grants/security hay recovery trên thiết bị.

---

## Lịch sử Revision 3 — không phải quyết định hiện hành

Các finding OPEN, kết luận và số dòng bên dưới thuộc phiên bản cũ; dùng kết
luận Revision 4 ở đầu file. Giữ lịch sử làm căn cứ, không dùng để mở lại finding.

Ngày review: **23/10/2026 (Asia/Bangkok)**.

**Quyết định hiện tại: CHANGES_REQUESTED.** RC05 đã CLOSED về thiết kế.
RC03 còn thiếu recheck toàn bộ resource set và ranh giới transaction của cleanup;
RC08 đã sửa recovery cốt lõi nhưng còn điểm nối API trong nhánh phục hồi/hết hạn.
RC01/RC02/RC04/RC07 và C06 giữ CLOSED. **Chưa mở T06B hoặc T07 từ lượt review này.**

## Kết luận hiện hành — T06A, Revision 3: chỉ R2-03/R2-05/R2-08

Ngày đối chiếu: **23/10/2026 (Asia/Bangkok)**. Đã đọc PLAN, brief T06A/T06B,
review mới nhất và hai tài liệu cập nhật: Backend v1.0.0 Revision 3 (**1.344
dòng**) và Android Integration (**276 dòng**). BC/AI bên dưới là hai tài liệu
Backend/Android; số dòng thuộc bản này. Không review lại toàn project hoặc các
finding đã đóng ngoài kiểm tra ảnh hưởng trực tiếp.

**RUNTIME_NOT_TESTED. Build / Emulator / Unit Test / API / SQL migration: NOT RUN.**
Chỉ cập nhật báo cáo; không sửa source/schema, deploy hay giao Agent. Không yêu
cầu thực thi SQL để duyệt thiết kế và không dùng việc chưa có test làm lỗi logic.

| Finding | Kết quả hiện hành | Evidence |
| --- | --- | --- |
| R2-03 / RC03 | **PARTIALLY FIXED / OPEN — P1** | Cleanup discovery đã bỏ booking lock; release và từng lượt cleanup đã seats → booking. Hold có pre-discovery và decision time sau hai tầng khóa. Nhưng tập discovery chưa được kiểm tra lại là đầy đủ khi tới Tier 2, và cleanup một function nhiều lượt còn giữ khóa từ lượt trước; xem R3-03. |
| R2-05 / RC05 | **CLOSED về thiết kế đã yêu cầu** | BC 521–546 và AI 91–117 cùng HoldBookingCallback/HoldBookingError; các domain code thiếu đã có ở AI 163–182. BC 468–483/550–556 và AI 146–155 cùng raw 40P01/55P03 → HTTP 500, retryable theo code/timeout, tối đa ba lần với cùng key/payload. Không còn overload ApiResult bốn tham số hoặc HoldSeatResult trong baseline. |
| R2-08 / RC08 | **Core FIXED; còn tích hợp trực tiếp OPEN — P2** | AI 195–220 bảo toàn record A/key/original payload, record B riêng và CANCEL_PENDING; 253–254 không còn khẳng định inventory đã cleanup. Nhưng 218 cho own-hold thay việc xác minh intent, và 255 gọi endpoint ngoài baseline; xem R3-08. |

### R3-03 / RC03 — Pre-discovery chưa bảo đảm resource set kín; cleanup batch chưa giữ global order

**Owner: Backend / Antigravity. Mức độ: P1.**

**A. Tập ghế trước khóa có thể thiếu khi trạng thái/thời gian thay đổi.**

- BC **727–748** tìm candidate expired booking và ghế liên quan bằng các lần
  đọc không khóa; sau đó chỉ khóa v_all_sorted_seat_ids tại **750–764**.
- BC **782–790** lại lấy danh sách expired booking thực tế sau khi khóa, nhưng
  không đối chiếu candidate mới/resource set thực tế với tập đã khóa. **792–797**
  vẫn khóa booking mới phát hiện, rồi **879–887** UPDATE mọi ghế khác của booking
  đó. Điều kiện UPDATE không bị giới hạn bởi tập đã khóa hoặc guard closure.
- Kịch bản cụ thể: A giữ S1/S2, lúc discovery A chưa hết hạn nên S_all chỉ có S1.
  A hết hạn trước khi H lấy khóa S1. Dưới khóa, H cho S1 đi qua như expired,
  phát hiện A và khóa A, sau đó UPDATE S2 chưa từng khóa ở Tier 1. Lỗi acquisition
  seat sau booking cũ vẫn xảy ra ở biên TTL, dù case snapshot không đổi đã được sửa.
- Mục normative **372–388** cũng chưa có bước kiểm tra tập đầy đủ/restart này;
  không phải chỉ thiếu một câu SQL trong implementation tương lai.

**Yêu cầu:** trước Tier 2, xác minh tất cả inventory rows có thể bị mutation
đều đã thuộc resource set khóa. Khi phát hiện allocation/candidate hoặc tập ghế
thay đổi, phải có restart/rollback-retry hay cơ chế serialize khác giữ invariant;
không lấy thêm seat lock sau booking. Ghi transport của retry nếu bổ sung lỗi
nghiệp vụ mới. Giữ decision time **800–801** sau khi thực sự có đủ khóa.

**B. Cleanup nhiều booking vẫn là một transaction giữ khóa qua các lượt.**

- Proposal **1195–1260** xử lý nhiều candidate trong cùng function: lượt A khóa
  seats ở **1213–1219**, booking A ở **1222–1227**, rồi lượt B lại lấy khóa seats.
  Không có ranh giới transaction giải phóng khóa giữa hai lượt.
- Vì vậy thứ tự seats → bookings chỉ đúng theo từng lượt, không đúng toàn
  transaction như invariant **307–310**. Tập ghế khóa thêm cũng chưa chắc tăng
  UUID toàn cục vì candidates đang order theo expires_at.
- Chốt một batch khóa toàn resource set đúng thứ tự rồi recheck, hoặc mỗi
  booking/nhóm độc lập là một transaction do scheduler điều phối, hoặc một
  protocol serialize tương đương. Không chỉ thêm comment “Tier 1” trong loop.
  Nếu chọn chấp nhận inversion kèm deadlock retry, phải sửa invariant/thuật toán
  rõ ràng thay vì tuyên bố đã loại bỏ chu trình ứng dụng.

**Các sửa R2-03 đã ghi nhận đạt:**

- Cleanup **1194–1204** thực sự discovery không FOR UPDATE; không còn booking
  lock ngay trong cursor scan. Release **1110–1124** đã seats trước booking.
- Predicate allocation_booking_id + state=HELD tại **885–887, 1151–1153,
  1241–1243** bảo vệ allocation mới của B khỏi release/cleanup A. Cleanup có
  recheck status dưới khóa tại **1229–1233**. Không khẳng định đã quan sát
  release nhầm ghế hoặc double-booking thực tế.
- Reclaim đã có UPDATE các ghế còn lại và cleanup vẫn bao phủ EXPIRED; không
  yêu cầu viết lại lifecycle đó. Điểm còn thiếu là khóa đủ tập trước mutation
  và xác định transaction boundary. Cơ chế rollback/retry 40P01/55P03 đã thống
  nhất; nó không chứng minh global order hiện tại đúng cho các đường đi trên.

### R3-08 / RC08 — Nhánh recovery/expiry còn dùng API không đủ hoặc ngoài baseline

**Owner: Android Studio Agent. Mức độ: P2.**

- AI **218** cho phép dùng get_my_active_hold_seats **hoặc** replay để xác minh
  intent A chưa rõ kết quả. Own-hold chỉ trả mảng seat UUID theo user/showtime,
  không có client_request_id, booking_id hoặc trạng thái terminal của intent A.
  Nó dùng được để tô màu ghế, nhưng không đủ để kết luận A đã thành công/thất
  bại, xác định booking để release hay xóa record recovery của A.
- Chốt khi đã biết booking_id thì gọi get_booking_hold_status; khi chưa biết
  booking_id thì replay đúng key + original payload để lấy lại kết quả/terminal
  error. Own-hold chỉ hỗ trợ render, không là phương án thay thế xác minh intent.
- AI **255** còn yêu cầu reload bằng `get_showtime_seats`, trong khi baseline
  AI **26–27** dùng GET seat_availability + POST get_my_active_hold_seats và
  Backend không định nghĩa get_showtime_seats. Đổi đúng hai operation baseline
  tại nhánh expiry; không thêm một RPC mới để hợp thức hóa tham chiếu cũ.

**Các sửa R2-08 đã đạt:** record **195–205** có user/key/showtime/normalized
seat IDs; quy tắc **213–220** không ghi đè A, tạo B độc lập và giữ CANCEL_PENDING
khi release chưa xác nhận. UI **253–254** chỉ báo hold hết hiệu lực, không khẳng
định row inventory đã cleanup/ghế đang trống. Thuật toán timer monotonic và
server revalidation giữ nguyên; không mở lại lỗi xóa intent/clock-skew cũ.

### RC05 đã đóng và các mục CLOSED không bị mở lại

- Hai bên cùng callback onSuccess/onError và cùng error fields; matrix đã bổ
  sung INVALID_SHOWTIME, BOOKING_ALREADY_CONFIRMED, PRICING_NOT_CONFIGURED và
  INVENTORY_UPDATE_MISMATCH. Raw SQLSTATE được nhận diện bằng code, không coi
  mọi HTTP 500 là retryable; retry giữ nguyên key/showtime/tập ghế. Các yêu cầu
  R2-05 về transport và symbol sai đã được xử lý ở mức tài liệu.
- RC01 giữ CLOSED về baseline endpoint; R3-08 chỉ sửa caller trong nhánh recovery.
  RC02/RC04/RC07 và C06 giữ CLOSED trong phạm vi kiểm ảnh hưởng trực tiếp; không
  review lại null guard, pricing, permission hay payment module.
- PLAN vẫn yêu cầu T06A duyệt contract → T06B implementation/verification → T07.
  Các quyết định PO/môi trường còn mở là gate trước triển khai, không phải lý
  do yêu cầu chạy SQL trong vòng duyệt thiết kế. Không đổi PLAN hoặc brief.

### Quyết định bàn giao hiện tại

**CHANGES_REQUESTED — còn RC03 và phần tích hợp RC08.** Backend / Antigravity
sửa R3-03; Android Studio Agent sửa R3-08. **RC05 CLOSED**, không yêu cầu làm lại
callback/error matrix đã thống nhất. Chỉ cần đối chiếu lại các điểm trên và
ảnh hưởng trực tiếp sau sửa, không review lại toàn project.

Khi đóng đủ, kết luận có thể là **CONTRACT_APPROVED_PENDING_IMPLEMENTATION**;
bước kế tiếp sẽ là **T06B — Backend Implementation & Verification**, không mở
T07 trực tiếp. Lượt này chưa cấp phép chuyển triển khai từ contract đang review.

**RUNTIME_NOT_TESTED.** Không Build, Emulator, Unit Test, API hoặc SQL migration;
không sửa source/schema/deploy. Nhận xét khóa là suy luận từ thuật toán/proposal,
không phải kết quả đã thực thi hoặc chứng minh concurrency/security runtime.

---

## Lịch sử trước vòng Revision 3 — không phải quyết định hiện hành

Trạng thái/số dòng của Revision 2 và các vòng cũ dưới đây được giữ làm căn cứ.
Kết luận hiện hành dùng phần đầu file; không dùng lịch sử để mở lại RC05 đã đóng.

## Kết luận re-review mới nhất — T06A, Revision 2

Ngày đối chiếu: **23/10/2026 (Asia/Bangkok)**. Đã đọc PLAN, brief T06A/T06B,
schema SQL tham chiếu và hai tài liệu hiện tại: Backend Contract v1.0.0
Revision 2 (**1.446 dòng**) và Android Integration (**276 dòng**), đối chiếu
review trước. Chỉ kiểm RC01/RC02/RC03/RC04/RC05/RC07/RC08 và tích hợp trực tiếp.

**RUNTIME_NOT_TESTED.** Không chạy Build, Emulator, Unit Test, API hoặc SQL
migration; không sửa source/schema/deploy. Không yêu cầu thực thi SQL để duyệt
thiết kế. BC/AI bên dưới lần lượt là hai tài liệu Backend/Android trong reports/;
số dòng thuộc bản mới, thay thế số dòng lịch sử.

| Finding | Trạng thái hiện hành | Evidence và giới hạn |
| --- | --- | --- |
| RC01 — Own-hold/contract | **CLOSED** | BC 150–157/195–214 và AI 24–30/57–67 cùng POST get_my_active_hold_seats, GET status, unified hold và booking_id. Android đã kết hợp display_state với myHeldSeatIds; HELD_BY_ME chỉ là trạng thái UI, không sửa enum DB. |
| RC02 — Null/replay/mismatch | **CLOSED đối với lỗi đã nêu** | BC 777–785 từ chối showtime_id/key null trước advisory lock/lookup; 812–827 dùng IS DISTINCT FROM cho showtime và tập ghế. Replay 842–855 dựng từ DB, không đổi expires_at. Đây là phân tích proposal, không phải kết quả concurrency test. |
| RC03 — Locking/reclaim | **PARTIALLY FIXED / OPEN — P1** | Có cleanup ghế còn lại và predicate allocation đúng, nhưng cron còn khóa booking trước, reclaim còn mở rộng seat locks sau khi khóa booking. Xem R2-03. |
| RC04 — Counts/pricing | **CLOSED** | BC 868–889 kiểm inventory count; 930–942 kiểm ghế vật lý; LEFT JOIN giá và guard 944–960 phát PRICING_NOT_CONFIGURED; 1044–1050 kiểm ROW_COUNT. Matrix BC 620–622 đã có các lỗi tương ứng. |
| RC05 — Error/callback | **PARTIALLY FIXED / OPEN — P1** | Envelope PTxyz/message/hint/details và phần lớn status đã khớp. Android vẫn dùng callback/result khác BC, thiếu nhánh lỗi mới và sai giả định transport deadlock. Xem R2-05. |
| RC07 — Payment/T08 | **CLOSED** | BC 701–710 và AI 113–116 cùng dừng ở pending, không tạo payment thành công/ticket hay tự CONFIRMED/BOOKED; T08 là regression, payment ở backlog. BC không còn mô tả T05 chỉ đọc ISSUED. |
| RC08 — Recovery | **PARTIALLY FIXED / OPEN — P2** | AI 191–215 đã persist key + original showtime/seat payload trước request, có CANCEL_PENDING khi release timeout. Quy tắc đổi ghế tại 212 vẫn cho xóa record cũ trước khi giải quyết kết quả không rõ, và UI còn khẳng định đã giải phóng từ projection. Xem R2-08. |

### R2-03 / RC03 — Thứ tự khóa thực tế vẫn khác protocol đã tuyên bố

**Owner: Backend / Antigravity. Mức độ: P1.**

1. BC **417–419** đặt invariant seats trước, bookings sau, nhưng proposal
   cleanup **1308–1317** dùng `FOR UPDATE SKIP LOCKED` trên bookings ngay trong
   vòng quét, rồi **1325–1330** mới khóa seats. Mẫu tại **493–501** cũng khóa
   booking trước. Comment “Khóa Tầng 1” không thay đổi thứ tự khóa đã xảy ra.
2. Reclaim khóa **chỉ tập ghế yêu cầu** ở **868–881**, khóa booking cũ ở
   **981–986**, rồi UPDATE **994–1001** mới lấy thêm khóa các ghế còn lại của
   booking cũ. Như vậy vẫn có acquisition seat sau booking, không tuân thủ global
   order và chưa có chiến lược xác định/khóa toàn bộ resource set trước Tier 2.
3. Chu trình cụ thể vẫn tồn tại: hold giữ S1 của booking A hết hạn và chờ A;
   cleanup đã khóa A và chờ S1. Hoặc hai hold reclaim các phần khác nhau của A,
   một transaction giữ A rồi chờ ghế còn lại mà transaction kia đang giữ.
   Rollback/deadlock detection có thể bảo toàn atomicity, nhưng không chứng minh
   protocol mà tài liệu gọi là đã thống nhất. Retry transport còn vướng R2-05.

**Yêu cầu:** chốt một thuật toán lấy toàn bộ resource set và khóa/recheck cho
hold/reclaim/release/cleanup; không giữ booking lock ngay trong bước discovery
của cron nếu baseline vẫn là seats → bookings. Khi cần mở rộng tập ghế, phải có
cách khóa đúng thứ tự hoặc restart/retry transaction rõ ràng, không UPDATE tập
mới sau Tier 2 rồi gọi đó là cùng protocol. Tính/recheck decision time sau các
bước chờ khóa cần thiết để không dùng mốc cũ khi reclaim phải chờ thêm booking.
Không yêu cầu chạy SQL hoặc viết đầy đủ implementation ở lượt này; chỉ cần
đặc tả và proposal không mâu thuẫn nhau.

**Ghi nhận đã sửa:** BC **993–1001** thực sự giải phóng các ghế khác của booking
hết hạn; cleanup **1311–1315** bao phủ EXPIRED còn HELD. Predicate allocation ID
và state=HELD tại **999–1001, 1265–1267, 1340–1342** không xóa ghế đã được B
chiếm lại. Không còn finding cũ “không có bước cleanup ghế còn lại”; phần còn
mở là locking/resource set của chính bước bổ sung này, không khẳng định đã quan
sát double-booking hoặc giải phóng nhầm allocation trên server thật.

### R2-05 / RC05 — Callback và error/retry contract chưa đồng nhất

**Owner chính: Android Studio Agent; Backend / Antigravity phối hợp transport.**

- BC **630–664** đã chọn rõ `HoldBookingCallback.onSuccess/onError` cùng
  `HoldBookingError(httpStatus, domainCode, userMessage, conflictSeatIds,
  isRetryable)`. AI **153–154** vẫn dùng `callback.onResult(HoldSeatResult...)`;
  diagram **100** lại gọi `ApiResult.failure(..., hint, conflictSeatIds)` bốn
  tham số. Đây chưa phải callback baseline BC đã chốt; ApiResult hiện hữu không
  có overload mang conflictSeatIds. Đồng bộ tài liệu Android với đúng callback,
  không sửa ApiResult toàn cục để hợp thức hóa diagram.
- AI matrix **165–181** chưa có INVALID_SHOWTIME (BC **607**),
  BOOKING_ALREADY_CONFIRMED (**616**), PRICING_NOT_CONFIGURED (**621**) và
  INVENTORY_UPDATE_MISMATCH (**622**). AI **181** vẫn mô tả thiếu giá là
  INVALID_SEATS, trái phân tách RC04 đã sửa. Bổ sung mapping/fallback và hành vi
  cụ thể; không yêu cầu mỗi lỗi đều có một UI riêng.
- AI **178** gắn raw SQLSTATE `40P01` với HTTP **409** và domain
  DEADLOCK_DETECTED, trong khi BC **505–508** chỉ nói retry raw 40P01/55P03 và
  không có handler chuyển sang envelope đó. Theo mapping mặc định, PostgREST
  ánh xạ nhóm 40*/55* thành 500; muốn 409/domain riêng phải có translation được
  đặc tả. Chọn một cách, đồng bộ cả isRetryable và cách giữ key/payload khi retry;
  không phân loại mọi HTTP 500 thành deadlock. [Mapping lỗi PostgREST](https://docs.postgrest.org/en/stable/references/errors.html).

**Các sửa đã đạt:** AI **123–135** đã dùng code=PTxyz, message=domain, hint,
details dạng chuỗi JSON; không còn ErrorType.CONFLICT. BC **614/616** và proposal
**815/827/858–860** đã thống nhất existing_booking_id và BOOKING_ALREADY_CONFIRMED.
Không yêu cầu hoàn nguyên hoặc làm lại các phần đó. Phòng thủ với body lỗi sai
shape có thể giữ, nhưng không coi HTTP 200 business error là transport chuẩn v1.

### R2-08 / RC08 — Đổi ghế vẫn có thể xóa intent chưa rõ kết quả

**Owner: Android Studio Agent. Mức độ: P2.**

- AI **207–210** đã giải quyết đúng mất response/restart: persist userId/key/
  showtimeId/normalizedSeatIds trước gửi, replay đúng payload; **213–215** giữ
  record CANCEL_PENDING khi release chưa được xác nhận.
- Tuy nhiên **212** lại yêu cầu “hủy bản ghi cũ và sinh client_request_id mới”
  ngay khi thêm/bớt ghế, chưa có điều kiện đối với intent đang INITIATED/không rõ
  kết quả. Ví dụ hold A đã commit nhưng mất response, chưa có bookingId; đổi
  lựa chọn làm mất record A thì không thể replay/resume A dù server còn giữ ghế.
  Đây là nhánh khác của cùng recovery contract, không yêu cầu giữ key cho ý định mới.
- Chốt chỉ thay key sau khi xử lý intent cũ: recover bằng key + original payload,
  xác minh/release nếu cần; hoặc lưu intent cũ tách biệt đến terminal và tạo
  record mới. Không ghi đè record chưa rõ kết quả chỉ vì UI đổi selection.
- AI **247–249** còn nói “Hệ thống đã giải phóng ghế” khi status projection báo
  expired/remaining=0. BC **1159–1184** là read-only, không UPDATE inventory;
  view SQL cũng chỉ tính AVAILABLE cho hold hết hạn. Đổi câu chữ thành hold đã
  hết hiệu lực và reload/revalidate; không khẳng định row đã được cleanup hoặc
  ghế chắc chắn còn trống. Lỗi clock-skew/onDestroy cũ không bị mở lại.

### Phần đã đạt, schema và điều kiện trước triển khai

- Unified hold + pending booking vẫn phù hợp FK/CHECK trong SQL tham chiếu
  **136–199**; không cần tạo hold độc lập hoặc nới RLS/GRANT ghi bảng cho Android.
  Không tự suy metadata/deployment cloud từ file SQL. RC04 mới đủ guard theo
  thiết kế nhưng chưa được chạy để kiểm chứng function/rollback thật.
- **C06 giữ CLOSED core design**; không phát hiện thay đổi trực tiếp buộc mở
  lại permission/ownership trong phạm vi đang kiểm. Quyền và an toàn deploy
  vẫn phải xác minh ở T06B; không có tuyên bố security runtime đã đạt.
- BC **1389–1413** giữ PO approval cho TTL/max seats/one-active/cutoff và đã đổi
  cleanup strategy thành PROPOSED. Đây là các gate sản phẩm/môi trường trước
  triển khai rule tương ứng, không phải yêu cầu phải chạy SQL để duyệt T06A.
- Source/Model/Activity/Auth của T01–T05 không được chỉnh trong lượt này. Chỉ
  cập nhật báo cáo; không sửa hai tài liệu contract thay owner, không tự giao Agent.

### Quyết định hiện hành và bàn giao

**CHANGES_REQUESTED — chỉ RC03/RC05/RC08 còn OPEN.** Backend / Antigravity xử
lý R2-03 và thống nhất transport của R2-05; Android Studio Agent xử lý R2-05/
R2-08. RC01/RC02/RC04/RC07 giữ CLOSED; C06 giữ CLOSED core design.

Sau khi đóng các mâu thuẫn tài liệu cụ thể, có thể duyệt
**CONTRACT_APPROVED_PENDING_IMPLEMENTATION**. Bước kế tiếp khi được duyệt là
**T06B — Backend Implementation & Verification** trên môi trường/quyền được
cho phép; chưa phải T07. T07 vẫn chờ T06B deployed và verification theo PLAN.

**RUNTIME_NOT_TESTED. Build / Emulator / Unit Test / API / SQL migration: NOT RUN.**
Không yêu cầu evidence thực thi để đóng review thiết kế, không khẳng định các
race/security đã xảy ra hoặc đã pass. Lý do chưa duyệt là các contract/invariant
còn mâu thuẫn, không phải thiếu dữ liệu mẫu hoặc chưa thực thi SQL.

---

## Lịch sử trước vòng re-review Revision 2 — không phải quyết định hiện hành

Các RC OPEN/số dòng phía dưới thuộc bản tài liệu cũ. Trạng thái hiện hành dùng
bảng và kết luận ở đầu file; không dùng lịch sử mở lại RC01/RC02/RC04/RC07.

## Kết luận re-review hiện hành — chỉ C01–C08

Ngày đối chiếu: **23/10/2026 (Asia/Bangkok)**. Đã đọc PLAN, brief T06A/T06B,
hai tài liệu mới, review cũ và schema SQL tham chiếu. Chỉ đối chiếu C01–C08 cùng
ảnh hưởng trực tiếp; không mở rộng T01–T05. Đọc thêm ApiResult/SessionManager ở
đúng các điểm tài liệu tuyên bố tái sử dụng, không review lại module Auth.

**Không yêu cầu chạy SQL để duyệt thiết kế.** Không Build, Emulator, Unit Test,
API hoặc migration; không sửa source/schema, không deploy. Chỉ cập nhật review.
**RUNTIME_NOT_TESTED** cho concurrency/security, cloud và thiết bị.

BC = `T06_BACKEND_CONTRACT.md` (1.245 dòng, v1.0.0 RC); AI =
`T06_ANDROID_INTEGRATION.md` (210 dòng). Số dòng dưới đây thuộc tài liệu mới,
thay thế số dòng của vòng lịch sử.

| Finding | Kết quả hiện hành | Điểm đã đạt và phần còn lại |
| --- | --- | --- |
| C01 — Một contract duy nhất | **PARTIALLY FIXED / OPEN — P1** | Hai bên đã thống nhất unified hold + PENDING_PAYMENT, booking_id và enum schema. Android chưa tích hợp endpoint own-hold mới, vẫn coi là dependency chưa có; xem RC01. |
| C02 — Idempotency | **PARTIALLY FIXED / OPEN — P2** | Advisory transaction lock, so sánh tập ghế, replay cùng shape và không gia hạn đã được đặc tả. Proposal còn nhận p_showtime_id null ở đường replay, trái invariant payload match; xem RC02. |
| C03 — Locking/reclaim/expiry | **PARTIALLY FIXED / OPEN — P1** | Allocation predicate, rollback và read-only status đã rõ hơn. Thứ tự khóa giữa các operation chưa thống nhất; proposal terminalize đơn cũ nhưng chưa thực hiện cleanup còn lại như tài liệu cam kết; xem RC03. |
| C04 — Server checks | **PARTIALLY FIXED / OPEN — P2** | Có decision time sau khóa, catalog active/PUBLISHED và server pricing. Proposal chưa thực hiện count inventory đã cam kết, lỗi thiếu giá cũng khác phần normative; xem RC04. |
| C05 — HTTP/domain errors | **OPEN — P1** | Backend chuyển sang PTxyz và PostgREST envelope; Android vẫn mô tả code=domain ở top level/HTTP 200 business error, sai enum và status; xem RC05. |
| C06 — Permission/owner | **CLOSED ở mức thiết kế cốt lõi** | BC 553–607, 941–955, 981–999, 1047–1067, 1171–1182 có matrix, auth.uid, owner checks, search_path và revoke/grant chọn lọc. Điều kiện migration/owner thực tế vẫn phải kiểm chứng tại T06B, không coi security đã pass runtime. |
| C07 — Payment boundary | **Backend FIXED; Android còn điểm tài liệu cần sửa — P2** | BC 615–624 dừng ở pending, cấm payment SUCCEEDED/CONFIRMED/BOOKED/tickets ISSUED, finalizer nằm tương lai. AI 100 vẫn gán thanh toán cho T08, trái PLAN; xem RC07. |
| C08 — Recovery/timer | **PARTIALLY FIXED / OPEN — P2** | Không release khi offline/onDestroy; timer dùng server_time + elapsedRealtime, foreground revalidate. Chưa lưu đủ payload để replay sau process death, và chưa giữ recovery identity khi hủy chưa được server xác nhận; xem RC08. |

### RC01 / C01 — Own-hold API chưa đi vào contract Android

**Owner: Android Studio Agent, phối hợp Backend/Antigravity.**

- BC **148, 190–204, 638–640** đã chốt get_my_active_hold_seats, response mảng
  UUID của chính user. AI bảng endpoint **24–29** thiếu operation này; mục
  **199–201** vẫn đề nghị Backend bổ sung is_my_hold như một API chưa được chốt.
- Bổ sung method/path/params/response và cách kết hợp với display_state từ view,
  chỉ render HELD_BY_ME khi dữ liệu owner còn hợp lệ; không đổi enum database.
- BC bảng **148/150** còn ghi method lựa chọn, trong khi endpoint chi tiết là
  POST own-hold và GET status. Chốt baseline duy nhất theo hai method đó, hoặc ghi
  rõ alias tùy chọn không thuộc baseline. Không cần triển khai endpoint ở T06A.
- Unified hold là khả thi với SQL FK/CHECK hiện tại; không yêu cầu quay lại
  hold_id hay create_booking riêng. DTO riêng bảo toàn T05 ở BC **304–322** là đúng.

### RC02 / C02 — Replay payload null chưa fail đúng invariant

**Owner: Backend/Antigravity.**

- BC **688–705** mới kiểm client_request_id và mảng ghế; chưa từ chối
  p_showtime_id null. So sánh ở **718** dùng `existing.showtime_id <> p_showtime_id`.
- Nếu tái dùng key thật, cùng tập ghế nhưng p_showtime_id=null, biểu thức so sánh
  là NULL; IF không raise mismatch, nhánh **736–762** có thể trả booking cũ.
  Đây là một đường đi cụ thể trong proposal, không cần chạy SQL để thấy thiếu guard.
- Chốt validation showtime bắt buộc và so sánh payload null-safe, cùng domain
  error. Giữ advisory lock **708** trước lookup và response replay dựng từ DB;
  các sửa race chính đã được ghi nhận, không yêu cầu tạo thêm bảng idempotency.
- TTL/max seats/one-active-booking chưa được PO duyệt không bị coi là lỗi tại
  đây nếu giữ chúng là gate trước triển khai, thay vì tuyên bố đã bật.

### RC03 / C03 — Chưa có protocol chung; reclaim còn bỏ dở cleanup đã cam kết

**Owner: Backend/Antigravity.**

- BC **393–403** yêu cầu ordered seat locks. Proposal hold khóa seats trước ở
  **772–797**, sau đó UPDATE booking cũ ở **862–864**; release khóa booking trước
  ở **1053–1058** rồi UPDATE seats không có bước khóa UUID tường minh ở **1077–1088**.
  Cleanup cũng khóa booking trước (**1125–1131**) rồi UPDATE seats (**1134–1145**).
- Có chu trình khóa cụ thể: hold giữ seat của A rồi chờ booking A, release giữ
  booking A rồi chờ chính seat đó. Việc đã thừa nhận deadlock/retry là tiến bộ,
  nhưng không biến các thứ tự khác nhau thành protocol chung như kết luận BC.
  Chốt thứ tự và toàn bộ resource set/recheck cho từng operation; nếu chọn xử lý
  deadlock có chủ đích, phải đặc tả rollback/retry cùng key và transport tương ứng.
- BC **424–435** hứa reclaim terminalize booking A và giải phóng các ghế khác của
  A. Proposal **851–865** chỉ đổi A sang EXPIRED; **898–905** chỉ chuyển các ghế B
  đang yêu cầu. Ví dụ A giữ S1/S2, B reclaim S1: S2 còn HELD gắn A; cron **1128**
  chỉ quét PENDING_PAYMENT nên không dọn được A đã chuyển EXPIRED.
- View vẫn có thể hiển thị S2 AVAILABLE do TTL; không gọi đây là bằng chứng ghế
  bị khóa vĩnh viễn hoặc double-booking đã xảy ra. Lỗi là lifecycle/cleanup thực
  tế của proposal không khớp invariant, nhất là khi không có cron.
- Đồng bộ proposal với một chiến lược đầy đủ: cleanup toàn bộ allocation cũ đúng
  protocol, hoặc thiết kế lazy cleanup khác được ghi rõ, bao phủ cả booking đã
  EXPIRED. Giữ predicate allocation_booking_id và state=HELD đã sửa đúng; không
  được reset allocation mới của B. Chốt release lặp trả terminal theo matrix.

### RC04 / C04 — Inventory count và lỗi giá chưa thống nhất giữa hai phần BC

**Owner: Backend/Antigravity.**

- BC **472** yêu cầu số inventory rows khóa bằng số seat yêu cầu, nhưng proposal
  **772–786** chỉ aggregate conflict; không giữ/kiểm count tất cả inventory rows.
  Kiểm **845–848** lại đếm ghế vật lý JOIN giá, không phải inventory đã khóa;
  UPDATE **899–905** cũng chưa đối chiếu affected-row count.
- FK có thể khiến thiếu inventory rollback ở insert items, nên không kết luận
  proposal sẽ giữ ghế thiếu thành công. Tuy nhiên đó là constraint error, khác
  lỗi INVALID_SEATS có kiểm soát đã cam kết. Đồng bộ guard/count trong đặc tả
  thuật toán hoặc loại đoạn proposal trái invariant khỏi baseline chính thức.
- BC **476** quy định PRICING_NOT_CONFIGURED khi thiếu giá, còn **846–848** gộp
  vào INVALID_SEATS; error matrix **500–515** cũng chưa có PRICING_NOT_CONFIGURED.
  Chọn một cách phân loại rồi đồng bộ. Không cần thực thi SQL để sửa tài liệu.
- Catalog active/PUBLISHED và thời gian bán sau lock ở **796–822** đã đạt đúng
  hướng C04 cũ; không yêu cầu viết lại các kiểm tra đã bổ sung.

### RC05 / C05 — Android vẫn parse envelope cũ và dùng ErrorType không tồn tại

**Owner chính: Android Studio Agent; Backend/Antigravity chốt matrix/transport.**

- BC **483–494** quy định HTTP lỗi, `code=PT409`, `message=SEATS_UNAVAILABLE`,
  `hint` là câu hiển thị, `details` là chuỗi JSON metadata. AI **83–85, 151–162**
  lại mô tả domain ở `code`, conflict_seat_ids top level và chấp nhận HTTP 200
  chứa business failure. Đó không phải cùng envelope v1.
- AI **85** dùng ErrorType.CONFLICT, nhưng enum hiện hành chỉ có HTTP, NETWORK,
  TIMEOUT, PARSE, VALIDATION, UNKNOWN; BC **519–547** cũng đã ghi đúng enum này.
- AI **175** ghi INVALID_SEAT_COUNT là 422, BC **505/695–697** là 400. Android
  matrix thiếu mismatch/terminal và dùng FORBIDDEN thay NOT_BOOKING_OWNER.
- BC **547** vẫn để lựa chọn cách mang metadata qua callback; phải chọn một
  shape cụ thể để ViewModel nhận domain code/conflict IDs mà không đổi nền tảng
  ngầm. Chốt cách nhận retryable 40P01/timeout và giữ cùng key.
- Trong chính BC, replay CONFIRMED trả BOOKING_ALREADY_CONFIRMED (**377/764**),
  matrix chỉ có BOOKING_ALREADY_TERMINAL (**512**); mismatch metadata
  existing_booking_id (**721/732**) khác booking_id trong matrix (**510**).
  Đồng bộ cả các nhánh đó. Lỗi JWT/UUID do gateway/type cast cũng cần fallback
  rõ, không giả định mọi lỗi trước khi vào function đều có PTxyz/hint.

### RC07 / C07 — T08 vẫn bị gọi là bước thanh toán tương lai trong Android

**Owner: Android Studio Agent.**

- AI **100** ghi chuẩn bị thanh toán “T08 tương lai”, trong khi PLAN **49,
  109–110, 124–132** dành T08 cho review/regression; payment là backlog riêng.
- Bỏ gán payment cho T08; giữ BC **615–624** về pending-only/finalizer riêng.
  Đây là sửa phạm vi tài liệu, không yêu cầu xây payment. BC **619** còn nói
  T05 chỉ truy vấn ISSUED; sửa thành T05 đọc vé server hiện có, pending không
  tạo vé. Không cần mở lại review T05 hoặc thêm filter trạng thái vào source.

### RC08 / C08 — Recovery mới lưu key/ID, chưa đủ tái hiện cùng payload

**Owner: Android Studio Agent; Backend hỗ trợ error/terminal contract.**

- AI **110–120** chỉ liệt kê lưu client_request_id/booking_id theo account,
  trong khi mất response lần đầu có thể chưa biết booking_id. Để replay như
  **113** và BC **635–637**, phải phục hồi cả showtime_id và tập seat_ids ban
  đầu. Không được dùng key cũ với lựa chọn hiện tại mới rồi gặp mismatch.
- AI **114–116** cho xóa/thay key khi bấm Hủy/Quay lại nhưng chưa chốt trường
  hợp release timeout/mất response: giữ pending cancellation/recovery identity
  đến khi server xác nhận terminal hoặc có quyết định từ bỏ được phục hồi rõ ràng.
- Chốt record lưu tối thiểu theo user và thời điểm persist trước request, đường
  recovery khi chưa có booking_id, khi hết hạn/401/đổi tài khoản, timer về 0 và
  khi release chưa rõ kết quả. Không mặc định device timer chứng minh row đã dọn.
- SessionManager hiện chỉ persist token/refresh token và clear session file;
  chưa có API booking_intent. Việc mở rộng storage phải được ghi là kế hoạch
  T07 có ownership, không mô tả như cơ chế đã có. Không yêu cầu sửa source ở T06A.
- Phần đã đạt: AI **123–144** không release trong onDestroy/offline, dùng
  elapsedRealtime và revalidate onResume; BC status API là read-only projection
  có seats/expiry/server_time. Giữ nguyên các hướng đó.

### C06 và Open Decisions — phần đạt cùng gate triển khai

- Matrix anon/owner/non-owner/scheduler, owner checks trong get-status/release,
  own-hold chỉ lọc auth.uid và revoke PUBLIC đã có đủ hướng thiết kế. Không lộ
  allocation_booking_id của người khác và không mở direct write bảng cho client.
- T06B phải đóng gói CREATE/REPLACE + REVOKE/GRANT trong transaction migration,
  chỉ rõ function owner/quyền tối thiểu, kiểm existing ACL khi replace và quyền
  scheduler thực tế. Không coi riêng GRANT service_role là bỏ được auth.uid
  guard của các RPC user: matrix phải phân biệt quyền EXECUTE với quyền nghiệp vụ.
  Đây là điều kiện implementation/verification, không yêu cầu chạy migration để
  duyệt tài liệu hay khẳng định security live đã pass.
- BC **1187–1211** đã gắn nhãn PO approval cho TTL/max seats/one-active/cutoff.
  Chấp nhận để OPEN như **điều kiện bắt buộc phê duyệt trước khi triển khai rule**;
  không yêu cầu PO quyết ngay trong lượt review. AI 600 giây/8 ghế phải cùng nhãn
  proposed baseline; SQL sample không chứng minh tham số đã được PO phê duyệt.
- Cutoff 15 phút và one-active chưa có trong proposal không bị coi là function
  đã triển khai sai khi quyết định sản phẩm chưa bật. Sau PO chọn, phải đồng bộ
  thuật toán, user lock order, response/TTL và matrix trước T06B thực thi.
- “ACCEPTED ARCHITECTURAL STRATEGY” tại BC **1211** là nhãn của tác giả, không
  phải approval của reviewer/PO. Lazy + cron là hướng hợp lý, nhưng C03 cần
  được khép kín để hoạt động đúng khi cron không sẵn sàng.

### Quyết định và bước tiếp theo

**CHANGES_REQUESTED.** Backend/Antigravity sửa RC02/RC03/RC04 và phần BC của
RC01/RC05/RC07; Android Studio Agent sửa RC01/RC05/RC07/RC08. C06 ghi nhận đạt
cốt lõi ở mức thiết kế; không yêu cầu làm lại matrix/owner checks đã đúng.

Không yêu cầu đầy đủ implementation hoặc kết quả SQL concurrency test ở T06A.
Yêu cầu hiện tại là **một contract thống nhất, không có proposal trái invariant**.
Sau khi các điểm tài liệu trên đóng, có thể kết luận
CONTRACT_APPROVED_PENDING_IMPLEMENTATION; bước tiếp theo phải là
**T06B — Backend Implementation & Verification** trên môi trường/quyền được duyệt.
T07 vẫn chờ T06B deployed và verification theo PLAN, không mở trực tiếp chỉ vì
contract được duyệt. Không tự sửa PLAN, source/schema hoặc giao Agent.

**RUNTIME_NOT_TESTED:** chưa xác minh transaction/rollback, tranh ghế, quyền A/B,
grants/RPC cloud, expiry/recovery thiết bị hoặc security runtime. Các finding
dựa trên mâu thuẫn/đường đi trong tài liệu, không phải thiếu kiểm thử SQL.

---

## Lịch sử review đầu tiên — không phải kết luận hiện hành

Các vị trí dòng và yêu cầu phía dưới thuộc phiên bản trước. Dùng bảng C01–C08
và các RC ở đầu file để giao sửa hiện tại; không dùng lịch sử mở lại phần đã đạt.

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
