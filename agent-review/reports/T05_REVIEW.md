# T05 — Static Code Review / Re-review V01–V06

Ngày cập nhật: **23/10/2026 (Asia/Bangkok)**.

**Quyết định hiện tại: LOGIC_APPROVED_PENDING_BUILD.** R03/V03 và R04/V04 đã
được xử lý; V01/V02/V05/V06 giữ CLOSED. **Cho phép chuyển sang T06** theo
dependency và phạm vi trong PLAN; không tự giao Agent hoặc triển khai T06.
**RUNTIME_NOT_TESTED** cho Supabase, RLS live và hành vi trên thiết bị.

## Kết luận cuối hiện hành — chỉ R03/V03 và R04/V04

Ngày đối chiếu: **23/10/2026 (Asia/Bangkok)**. Đã đọc báo cáo Android cập nhật
và source tại hai điểm còn mở, đối chiếu ảnh hưởng trực tiếp tới các finding đã
đóng. Không review toàn project; không Build, Emulator, Unit Test, API hoặc sửa
source. Chỉ cập nhật tài liệu này. Kết luận dưới đây thay thế các vòng lịch sử.

Đường dẫn Java rút gọn tính từ
`app/src/main/java/com/example/project_final_cinema/`; resource tính từ
`app/src/main/res/`.

| Nội dung xác minh | Evidence source hiện tại | Kết quả |
| --- | --- | --- |
| R03/V03 — Nhãn loại ghế không có nguồn | layout/activity_ticket_detail.xml dòng 330–358 đã bỏ TextView seat_type_adjacent. Vùng ghế chỉ giữ nhãn vị trí và tv_ticket_detail_seat; A4 là tools:text. TicketDetailActivity.java dòng 199–207 vẫn bind ticket.getSeatName(), ẩn fallback thiếu thông tin. Không còn khẳng định loại STANDARD/VIP hoặc quan hệ liền kề từ template này. | **CLOSED.** |
| R04/V04 — Đổi lọc trong loading rồi lỗi | MyTicketsViewModel.java dòng 101–105 kiểm tra cả loading và error trước khi lọc, giữ empty=false. Nhánh lỗi dòng 92–96 cũng đặt empty=false trước khi phát errorMessage. MyTicketsActivity.java dòng 190–197 ưu tiên error khi !loading và error khác null, không còn yêu cầu !empty. | **CLOSED.** Đường đi gây mất Error/Retry đã được xử lý về logic. |
| Retry và kết quả hợp lệ | Activity dòng 95–97 vẫn nối Retry với viewModel.retry(); requestTickets dòng 71–83 đặt loading, xóa lỗi và lọc lại bằng currentFilter khi thành công. Callback tắt loading trước applyFilter nên guard mới không chặn bind kết quả thành công. [] vẫn đi vào nhánh empty ở dòng 108–111. Nút btnRetryMyTickets vẫn nằm trong myTicketsErrorContainer (XML dòng 228–257). | Không thấy lỗi tích hợp trực tiếp mới. |

Đường đi R04 đã đối chiếu: trong loading, đổi filter vẫn cập nhật currentFilter
nhưng không đặt empty=true. Nếu API lỗi mạng/403/500, callback chuyển sang lỗi
và render hiện errorContainer cùng Retry, bất kể empty. Nếu thành công, danh sách
được lọc theo lựa chọn mới; không biến lỗi thành danh sách rỗng thành công.
Đây là phân tích source, chưa phải tương tác đã chạy trên thiết bị.

### Kiểm tra ảnh hưởng trực tiếp tới các finding đã CLOSED

- **V01 giữ CLOSED:** TicketApi.java dòng 21–35 vẫn dùng select đã bỏ
  experience_format và order=issued_at.desc. Hai bản sửa R03/R04 không đòi đổi
  contract Repository/API; không review lại schema hoặc gọi Supabase.
- **V02 giữ CLOSED:** ticket_empty_title vẫn chỉ có một khai báo trong values
  mặc định ở strings.xml dòng 107. Bỏ TextView loại ghế không tạo resource/ID mới
  hoặc bỏ ID tv_ticket_detail_seat mà Activity cần.
- **V05 giữ CLOSED:** TicketDetailActivity.java dòng 263–267 vẫn điều khiển
  banner cùng showContent. Ticket.java dòng 68/169–183 vẫn không mặc định ISSUED
  khi status thiếu; không thấy ảnh hưởng từ bản sửa lọc/nhãn ghế.
- **V06 giữ CLOSED:** ProfileActivity.java dòng 165–169 vẫn mở MyTicketsActivity
  bằng route đã duyệt. Không mở lại review toàn bộ Profile/Auth/navigation.
- Báo cáo Android mô tả đúng ba thay đổi source: bỏ nhãn loại ghế, guard loading
  trong applyFilter và ưu tiên error khi render; callback cũng đã reset empty.

**Không còn lỗi logic cụ thể trong phạm vi R03/R04 và tích hợp trực tiếp.**
Kết luận **LOGIC_APPROVED_PENDING_BUILD**, cho phép chuyển sang T06 theo PLAN.
Không cập nhật PLAN hoặc tự khởi chạy công việc tiếp theo trong lượt review này.

**Build / Emulator / Unit Test / API: NOT RUN. RUNTIME_NOT_TESTED** cho UI thật,
kịch bản loading/error/retry trên thiết bị, dữ liệu vé Supabase và grants/RLS live.
Duyệt logic không đồng nghĩa build hoặc runtime đã thành công; không yêu cầu
dữ liệu mẫu Supabase để đóng hai lỗi source này.

---

## Lịch sử trước quyết định LOGIC_APPROVED_PENDING_BUILD

Các trạng thái OPEN/CHANGES_REQUESTED dưới đây thuộc các vòng trước, đã được thay
thế bởi kết luận ở đầu file. Không dùng lịch sử để mở lại R03/R04 đã CLOSED.

## Kết luận re-review hiện hành — chỉ V01–V06

Đã đọc hai báo cáo cập nhật và đối chiếu source mới nhất tại các điểm cần sửa.
Chỉ kiểm tra V01–V06 và ảnh hưởng tích hợp trực tiếp; không review lại toàn bộ
T01–T04 hoặc mở rộng sang T06/T07. Không Build, Emulator, Unit Test, API hay sửa
source. Chỉ cập nhật báo cáo này; các nhận xét/số dòng ở phần lịch sử bên dưới
không phải trạng thái hiện hành.

Đường dẫn Java rút gọn tính từ
`app/src/main/java/com/example/project_final_cinema/`; resource tính từ
`app/src/main/res/`.

| Finding | Trạng thái hiện hành | Evidence source mới |
| --- | --- | --- |
| V01 — Query/schema | **CLOSED** | TicketApi.java dòng 21–32 đã bỏ experience_format; embedded showtimes dòng 27 chỉ lấy id/movie_id/room_id/starts_at/ends_at/status. Các cột đang select phù hợp bảng tương ứng trong schema SQL tham chiếu. issued_at.desc và id=eq.<ticketId> giữ nguyên; không tự thêm cột/schema. Không xác nhận schema cloud hoặc query live. |
| V02 — Resource trùng | **CLOSED** | ticket_empty_title chỉ còn một khai báo ở values/strings.xml dòng 107; movie_frontend_strings.xml đã bỏ định nghĩa trùng. Các XML vẫn tham chiếu cùng resource. Không thay thế AAPT/build. |
| V03 — Template vé | **PARTIALLY FIXED / OPEN** | Activity đã bind ghế thật, địa chỉ và ngày/giờ; badge 2D/phụ đề và nhãn ngày/ca chiếu giả đã ẩn/bỏ. Còn nhãn loại ghế cố định trong chính vùng ghế vừa sửa, xem R03. |
| V04 — Error/Empty/Retry | **PARTIALLY FIXED / OPEN** | applyFilter dòng 101–104 đã giữ error và empty=false nếu lỗi có sẵn. Kịch bản đổi lọc sau lỗi cũ đã được sửa; đổi lọc lúc request đang chạy rồi request thất bại vẫn tạo empty=true cùng error khác null, xem R04. |
| V05 — Banner/status | **CLOSED trong phạm vi finding** | XML dòng 61 và Activity dòng 109 ẩn banner ban đầu; renderState dòng 263–267 điều khiển banner cùng showContent. Ticket.getStatus dòng 68 không mặc định ISSUED; getStatusDisplay dòng 169–183 hiển thị Chưa xác định/Không xác định cho dữ liệu thiếu/sai. |
| V06 — Profile → Vé | **CLOSED** | ProfileActivity.java dòng 22 import MyTicketsActivity; dòng 165–169 mở đúng Activity với CLEAR_TOP/SINGLE_TOP, finish và return true. Không còn rơi về return nav_profile khi bấm nav_tickets. Back stack thực tế chưa chạy. |

### R03 / V03 — Nhãn loại ghế vẫn khẳng định dữ liệu không có nguồn

**Owner: Android Studio Agent. Mức độ: P2.**

- `layout/activity_ticket_detail.xml` dòng **342–346** vẫn có TextView hiện
  `@string/seat_type_adjacent`, không ID và không bị ẩn.
- `values/strings.xml` dòng **116** định nghĩa nhãn là **“Ghế tiêu chuẩn liền kề”**.
- `ui/tickets/TicketDetailActivity.java` dòng **199–207** chỉ bind mã ghế vào
  tv_ticket_detail_seat, chưa bind/ẩn nhãn loại ghế này. Schema booking_items
  có seat_category_snapshot STANDARD/VIP, nhưng nhãn luôn nói tiêu chuẩn và liền kề.
- Vì vậy vé ghế VIP hoặc vé một ghế vẫn hiện khẳng định trên sau khi dữ liệu thật
  đã được bind. Đây là phần còn sót ngay trong vùng dữ liệu ghế của V03, không
  phải yêu cầu thêm tính năng mới.
- **Yêu cầu tối thiểu:** ẩn/bỏ nhãn khi chưa bind được nguồn, hoặc bind loại ghế
  từ snapshot thật; không suy quan hệ liền kề từ một Ticket. Không sửa schema.

Các phần V03 đã đạt không cần làm lại:

- Activity dòng **170–197** lấy địa chỉ từ Cinema.address_line và ngày/giờ từ
  Showtime.getFormattedDate/getFormattedStartTime; thiếu dữ liệu thì ẩn View.
  Hai formatter dùng cùng getEffectiveTimeZone của rạp (Showtime dòng 123–154).
- Activity dòng **199–207** dùng ticket.getSeatName(), ẩn fallback “Ghế”; XML
  dòng **354–363** chỉ còn một View ghế, A4 là tools:text. Không còn A4/A5 runtime.
- Format badge trong XML chi tiết dòng **165–175** và item dòng **39–52** đều
  GONE; địa chỉ/ngày/giờ mẫu chuyển sang tools:text hoặc được bind trước khi hiện
  content. Adapter dòng **87–98** vẫn bind giá/trạng thái/ghế từ Ticket.

### R04 / V04 — Đổi bộ lọc trong loading vẫn có thể làm mất Error/Retry

**Owner: Android Studio Agent. Mức độ: P2.**

File/đoạn liên quan:

- `ui/tickets/MyTicketsViewModel.java` dòng **65–68**, **71–95**, **100–110**.
- `ui/tickets/MyTicketsActivity.java` dòng **100–109**, **182–200**.

Đường đi cụ thể suy ra từ source, chưa chạy trên thiết bị:

1. Tải danh sách lần đầu hoặc Retry khi danh sách rỗng: requestTickets đặt
   loading=true, error=null, empty=false ở dòng 73–75.
2. Trong lúc chờ, người dùng bấm bộ lọc khác. Các nút vẫn có listener, không bị
   disable/guard theo loading. setFilter gọi applyFilter; error lúc này còn null
   nên guard mới không chặn, danh sách rỗng đặt **empty=true** ở dòng 107–110.
3. Request trả lỗi mạng/403/500: callback dòng 79 và 92–95 đặt loading=false,
   xóa danh sách và đặt errorMessage; **không đặt lại empty=false**.
4. Activity có error khác null và empty=true: showError yêu cầu !empty, còn
   showEmpty/showList yêu cầu error==null. Cả ba vùng đều GONE, gồm nút Retry.

**Yêu cầu tối thiểu:** bảo đảm nhánh lỗi và thao tác lọc khi đang tải không để
empty che error; error/retry phải còn truy cập được khi request thất bại.
Có thể đồng bộ state ở callback và/hoặc ưu tiên error khi render, quản lý lọc
trong loading phù hợp. Không chỉ xóa error để biến request thất bại thành [] hợp lệ.
Giữ bản sửa đổi lọc sau lỗi đã đạt; không cần viết lại Repository.

### Tích hợp trực tiếp và đối chiếu hai báo cáo

- Các getter mới Activity gọi (Cinema.getAddressLine, Showtime.getScreeningRoom,
  ScreeningRoom.getCinema) tồn tại và khớp kiểu. Các ID mới địa chỉ/ghế/banner
  có trong XML. Không phát hiện lỗi symbol/ID trực tiếp từ các điểm bind này.
- Backend giữ select GET và contract với hai ViewModel; thay fallback status
  không gây null cho đường lọc/Adapter. Không phát hiện lỗi tích hợp mới từ V01/V05;
  không yêu cầu Backend sửa lại query/Model đã đóng.
- Profile chỉ nối thêm route Vé trong listener. Các guard saving, hai đường Hủy,
  clearMessages/bind Profile/setEditingMode và applyEditMode gọi renderState vẫn
  còn ở các đoạn liên quan; không thấy hoàn nguyên trực tiếp bản sửa P07 của T04.
  Không mở lại review Auth/Profile/Movie/Showtime tổng thể.
- Android report mô tả đúng các sửa bind, resource, banner và route; kết luận
  “100% V02–V06” cần giới hạn bởi R03/R04. Backend report mô tả đúng việc bỏ cột
  và xử lý status. getQrCode thực tế vẫn là getter của field nullable, không phải
  hàm luôn trả null; select hiện không lấy qr_code nên không có nguồn QR từ API này.
  Không yêu cầu triển khai QR trong lượt review này.

### Quyết định bàn giao hiện tại

**CHANGES_REQUESTED — chỉ R03/V03 và R04/V04 cần Android Studio Agent sửa.**
V01/V02/V05/V06 giữ CLOSED. Sau sửa, đối chiếu lại hai điểm này và ảnh hưởng
trực tiếp; không cần review lại toàn project hoặc yêu cầu dữ liệu mẫu Supabase.

**Build / Emulator / Unit Test / API: NOT RUN. RUNTIME_NOT_TESTED** cho dữ liệu
vé thật, grants/RLS cloud, quyền tài khoản A/B, tương tác lọc/loading và navigation
trên thiết bị. Chưa chạy runtime không phải lý do CHANGES_REQUESTED; quyết định
dựa trên hai đường đi source cụ thể nêu trên.

---

## Lịch sử review đầu tiên — không phải quyết định hiện hành

Các finding/số dòng và nhận xét dưới đây được giữ làm căn cứ của vòng đầu.
Trạng thái hiện hành dùng bảng và kết luận ở đầu tài liệu; không dùng lịch sử để
mở lại V01/V02/V05/V06 đã đóng.

Ngày review: **23/10/2026 (Asia/Bangkok)**.

**Quyết định: CHANGES_REQUESTED.** Contract Java cơ bản đã khớp, nhưng còn query
khác schema tham chiếu, resource trùng, dữ liệu template chưa được bind/ẩn và lỗi
state/navigation cụ thể bên dưới.
**RUNTIME_NOT_TESTED** cho Supabase, RLS live và hành vi trên thiết bị.

Đã đọc brief `agent-review/tasks/T05-TICKETS.md`, hai báo cáo T05 và source liên
quan. Đối chiếu schema tham chiếu người dùng cung cấp tại
`C:\Class\App Mobile\cineapp_supabase_schema.sql`; không coi file này là bằng
chứng đã kiểm tra schema đang triển khai trên cloud.
Chỉ review tĩnh; không Build, Emulator, Unit Test, API hoặc sửa source. Không mở
rộng sang T06/T07 và không review lại logic T01–T04 ngoài tích hợp trực tiếp.

Đường dẫn Java rút gọn dưới đây tính từ
`app/src/main/java/com/example/project_final_cinema/`; XML/resource tính từ
`app/src/main/res/`. Số dòng là source tại thời điểm review.

## 1. Findings cần sửa

### V01 — P1 — Ticket query lấy cột showtimes không có trong schema tham chiếu

**Owner: Backend / Antigravity.**

- `network/TicketApi.java` dòng **21–32**, cụ thể dòng **27**, đưa
  `experience_format` vào danh sách cột của embedded `showtimes`.
- Schema SQL dòng **104–120** không có cột này trong `public.showtimes`;
  `screening_rooms.screen_type` đã được query riêng ở dòng **28** của API.
- Cả danh sách và chi tiết dùng chung TICKET_COLUMNS, nên cùng bị ảnh hưởng.
  Nếu cloud dùng schema tham chiếu, PostgREST sẽ từ chối query thay vì trả vé;
  đây là suy luận từ source/schema, **không phải HTTP đã chạy thử**.
- Sửa select theo schema đã bàn giao; không tự thêm cột hoặc migration để hợp
  thức hóa query. Nếu có schema cập nhật được phê duyệt, cần dẫn chứng thay cho
  khẳng định “chuẩn xác theo Schema SQL” trong báo cáo.

### V02 — P1 — String resource ticket_empty_title bị định nghĩa hai lần

**Owner: Android Studio Agent.**

- `values/movie_frontend_strings.xml` dòng **18** khai báo ticket_empty_title.
- `values/strings.xml` dòng **107** cũng khai báo cùng tên trong cấu hình
  values mặc định, với nội dung khác.
- Đây là xung đột resource khi tích hợp; tái sử dụng một định nghĩa hoặc đặt tên
  riêng theo ý nghĩa thực sự. Không ghi đè toàn bộ file resource.
- Chưa chạy AAPT/Gradle; không báo đã quan sát build fail thực tế.

### V03 — P1 — Chi tiết vé vẫn hiện ghế và giờ giả sau khi có dữ liệu thật

**Owner: Android Studio Agent.**

- `layout/activity_ticket_detail.xml` dòng **355–375** giữ hai badge ghế
  **A4/A5**. `ui/tickets/TicketDetailActivity.java` dòng **133–186** không bind
  container này hoặc gọi `ticket.getSeatName()` để thay bằng snapshot ghế thật.
  Một Ticket tương ứng một booking_item; không được mặc định hai ghế từ template.
- Activity dòng **160–162** đưa cả ngày/giờ thật vào tvScreeningDate, nhưng
  tvScreeningTime được tìm ở dòng **96** rồi không cập nhật. XML dòng **298**
  tiếp tục hiện **09:30**; dòng **272/305** vẫn hiện **Thứ Năm / Suất sáng**.
- XML dòng **233** còn địa chỉ rạp cố định qua cinema_address; dòng **172** còn
  nhãn định dạng tag_subtitled. Các View này không được bind hoặc ẩn trong Activity.
- `layout/item_ticket_card.xml` dòng **39–50** cũng giữ badge **2D** không có
  đường bind trong `ui/tickets/TicketAdapter.java` dòng **84–108**.
- Đây không phải yêu cầu xóa mọi XML template: tiêu đề, giá và một số trường đã
  được bind lại đúng. Lỗi là những giá trị trên vẫn tồn tại khi hiển thị vé thật.
  Bind từ snapshot/Showtime/cinema thực tế, thống nhất ngày giờ theo timezone rạp;
  trường không có nguồn thì ẩn hoặc thể hiện thiếu thông tin. Không tự tạo ghế,
  giờ, địa chỉ hay định dạng thay thế.

### V04 — P2 — Đổi bộ lọc sau lỗi làm mất cả error và nút Thử lại

**Owner: Android Studio Agent.**

- `ui/tickets/MyTicketsViewModel.java` dòng **92–95** xử lý lỗi mạng/HTTP bằng
  cách xóa danh sách và giữ errorMessage. setFilter dòng **65–68** vẫn gọi
  applyFilter; với danh sách rỗng, dòng **100–104** đặt emptyState=true mà không
  giải quyết trạng thái lỗi đang tồn tại.
- `ui/tickets/MyTicketsActivity.java` dòng **190–200** yêu cầu !empty để hiện
  error, nhưng yêu cầu error==null để hiện empty/list.
- Đường đi source: request thất bại → bấm bộ lọc khác → error khác null đồng
  thời empty=true → cả error/retry, empty và list đều bị ẩn. Không có guard ở
  listener bộ lọc dòng **100–109** ngăn đường đi này.
- Giữ error/retry cho đến khi tải lại hoặc có kết quả hợp lệ; không biến lỗi API
  thành empty bằng thao tác lọc. Không chỉ xóa error để che thất bại tải dữ liệu.

### V05 — P2 — Banner vẫn khẳng định trạng thái vé khi chưa có vé hợp lệ

**Owner chính: Android Studio Agent. Backend / Antigravity xử lý fallback Model.**

- `layout/activity_ticket_detail.xml` dòng **52–80** đặt banner mặc định VISIBLE,
  nhãn ticket_status_active là “Đã đặt”. Banner nằm ngoài stitchedCard.
- `ui/tickets/TicketDetailActivity.java` dòng **133–138** chỉ đổi nhãn khi Ticket
  khác null; renderState dòng **205–208** chỉ ẩn card/policy/action, không ẩn
  banner. Vì vậy loading ban đầu hoặc lỗi/404 vẫn có thể hiện “Đã đặt”; sau retry
  lỗi có thể giữ trạng thái của lần tải trước dù nội dung vé đã bị ẩn.
- **Android:** chỉ hiện banner khi có Ticket hợp lệ trong content state; không
  giữ trạng thái khẳng định của template/dữ liệu cũ khi loading/error/empty.
- **Backend:** `model/Ticket.java` dòng **68** trả **ISSUED** khi status null;
  getStatusDisplay dòng **169–185** biến nó thành “Đã đặt thành công”. Đây là rủi
  ro với JSON thiếu/sai trường, không phải bằng chứng response hợp lệ của bảng
  có status NOT NULL sẽ bị null. Không suy trạng thái phát hành từ dữ liệu thiếu;
  dùng trạng thái chưa xác định hoặc báo dữ liệu không hợp lệ có kiểm soát.

### V06 — P2 — Tab Vé từ Profile chưa được nối vào luồng T05

**Owner: Android Studio Agent; phối hợp ownership file ProfileActivity đã có.**

- Home đã mở MyTicketsActivity, và MyTicketsActivity dòng **113–128** cho phép
  chuyển sang Profile. Nhưng `ui/profile/ProfileActivity.java` dòng **155–165**
  chỉ xử lý nav_home và nav_profile, không có nhánh nav_tickets.
- Đường đi My Tickets → Profile → bấm Vé của tôi không mở lại danh sách vé.
  Đây là điểm nối trực tiếp với tab chung trong phạm vi T05, không phải yêu cầu
  review lại chức năng chỉnh sửa Profile của T04.
- Bổ sung route đến Activity thật theo quy tắc back stack hiện có; giữ nguyên
  Save/Cancel/Logout của Profile. Đồng bộ lượt sửa file chung giữa các Agent.

## 2. Các điểm đã khớp khi đối chiếu source

| Hạng mục | Kết quả review tĩnh |
| --- | --- |
| Contract Java | Hai Factory khởi tạo TicketRepository(api, session) đúng constructor. getMyTickets(callback) trả Call<List<Ticket>> và ApiResult<List<Ticket>>; getTicketById(id, callback) trả Call<List<Ticket>> nhưng callback ApiResult<Ticket>, khớp hai ViewModel. Không thấy lỗi symbol/type tương tự các task trước trong đường gọi này. |
| API/Model embed | Chuỗi tickets → booking_items → bookings → showtimes → movies/screening_rooms → cinemas phù hợp các FK trong schema tham chiếu; SerializedName/alternate trong Ticket, BookingItem, Booking và Showtime nhận được các tên embed. Cột sai cụ thể thuộc V01. |
| Đúng tài khoản | Repository dòng 77–83/145–151 kiểm tra phiên và sub hợp lệ; request dùng JWT hiện tại qua ApiClient. tickets không có user_id, nên không yêu cầu filter giả theo cột này. Policy tickets_read_self trong SQL dòng 514–517 truy quyền qua bookings.user_id=auth.uid(). Chưa xác minh policy/grants trên cloud; UUID validation không thay RLS. |
| ticketId | MyTicketsActivity dòng 175–179 truyền ticket.getId() qua TicketDetailActivity.EXTRA_TICKET_ID. Detail dòng 24/73 dùng cùng key ticket_id và ViewModel đọc lại qua Repository, không tin toàn bộ object từ Intent. Repository validate UUID và dùng id=eq.<ticketId>. |
| []/404/null | Repository phân biệt [] thành công ở list với 404 khi detail không có hàng; body null hoặc chứa phần tử null trả parse error. Detail ViewModel có nhánh empty/error/auth riêng. Hạn chế state/UI nêu tại V03–V05. |
| Callback/lifecycle | Retrofit enqueue bất đồng bộ; hai ViewModel giữ Call và cancel khi onCleared. Repository bỏ callback của request đã cancel và đóng errorBody khi HTTP lỗi. Không thấy request execute đồng bộ trong module Ticket được đọc. |
| 401/403 | 401 phát authExpired và Activity mở Login với clear task; 403 đi qua error, không tự coi là đăng nhập hết hạn. Việc khôi phục/refresh phiên của T01 không được review lại trong lượt này. |
| ID/Manifest | Các R.id được Activity/Adapter tham chiếu có trong hai layout, item và menu tương ứng; hai Ticket Activity đã khai báo exported=false. Điều này không thay thế compile/AAPT. Thiếu bind dữ liệu khác với thiếu ID; V02 là resource trùng. |
| Giá/trạng thái | Giá được lấy từ booking_items.unit_price_vnd; danh sách dùng getSeatName() từ snapshot. Không thấy tự chuyển USED theo giờ chiếu. Nhãn/nhóm cần bám ISSUED/USED/VOID theo brief; các alias trạng thái legacy không chứng minh schema có thêm enum. V03/V05 còn dữ liệu khẳng định sai hoặc thiếu nguồn. |
| READ ONLY/QR | TicketApi chỉ khai báo GET, không thấy INSERT/UPDATE booking/payment/ticket trong module. Nút hủy disabled kèm giải thích. Select hiện không lấy qr_code và schema không có cột này nên khung QR bị ẩn khi bind; không thấy tạo QR mới. Không nghiệm thu QR thực tế/check-in và không mở rộng chức năng này. |

## 3. Ownership, diff và đối chiếu báo cáo

- Git hiện có staged, unstaged và untracked files. Ticket.java, TicketApi.java và
  TicketRepository.java có cả staged lẫn unstaged changes; hai báo cáo cũng cùng
  nhận tạo/chỉnh các thành phần này. Cần chốt Backend giữ DTO/API/Repository và
  Android giữ Activity/ViewModel/Adapter/XML; review dựa trên working tree hợp nhất.
  Không đủ căn cứ quy chính xác ai ghi đè nội dung chỉ từ trạng thái Git này.
- Có các thay đổi T04 còn trong working tree. Không coi mọi diff Profile/Session
  là do T05 hoặc tự kết luận chúng ngoài phạm vi khi thiếu mốc commit bàn giao.
- Diff trực tiếp của Showtime thêm field Movie/SerializedName và getter/setter
  phục vụ embed; không thấy hoàn nguyên parser/eligibility T03 trong diff này.
  Home thêm route Vé và Manifest thêm hai Activity; các file chung cần ownership.
  Không thấy conflict marker trong các source Ticket đã kiểm tra; V02 vẫn là
  xung đột resource tích hợp thực tế dù không có marker.
- Android report dòng 23 khẳng định đã hiển thị đầy đủ ghế/ngày giờ nhưng source
  còn V03. Dòng 61 còn ghi order=created_at.desc trong khi API mới dùng issued_at.
  Mô tả join qua showtimes/seats cần cập nhật theo contract Booking thực tế.
- Backend report mô tả đúng hướng join/READ ONLY/401/403, nhưng khẳng định chuẩn
  schema và hợp nhất 100% chưa phù hợp với V01 và các điểm nối UI còn thiếu.
  Việc Agent báo đã kiểm tra javac không phải kết quả reviewer chạy build và
  không xác minh AAPT, query PostgREST hoặc runtime.

## 4. Kết luận và bàn giao

**CHANGES_REQUESTED.** Backend / Antigravity sửa **V01** và fallback Model của
**V05**; Android Studio Agent sửa **V02–V06**, phối hợp file chung với owner T04.
Sau khi sửa, cập nhật hai báo cáo theo source hợp nhất; chỉ cần review lại các
finding và ảnh hưởng tích hợp trực tiếp. Không tự sửa source thay Agent.

**Build / Emulator / Unit Test / API: NOT RUN.** Không xác nhận build thành công
hoặc thất bại thực tế. **RUNTIME_NOT_TESTED** cho tải vé thật, quyền A/B, grants/RLS
live, navigation/render trên thiết bị và xử lý phiên thực tế.
Thiếu dữ liệu Supabase không phải lỗi logic và không phải lý do CHANGES_REQUESTED;
quyết định dựa trên source/resource/schema tham chiếu nêu trên. Không yêu cầu seed,
nới RLS, tạo vé hoặc xác nhận thanh toán để vượt gate.
