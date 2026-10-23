# T03 — Static Code Review / Re-review S01–S07

Ngày review: **22/10/2026 (Asia/Bangkok)**.

**Quyết định hiện tại: LOGIC_APPROVED_PENDING_BUILD.** S03 và S05 đã được xử lý.
S01/S02/S04/S06/S07 giữ CLOSED; không thấy lỗi tích hợp trực tiếp mới trong phạm vi
hai thay đổi được yêu cầu kiểm tra. **Cho phép triển khai T04.**
**Runtime: RUNTIME_NOT_TESTED.** Thiếu dữ liệu Supabase không được tính là lỗi logic.

## Kết luận cuối hiện hành — đóng F03/S03 và F05/S05

Ngày: **22/10/2026 (Asia/Bangkok)**. Chỉ đối chiếu hai điểm source cần sửa và
ảnh hưởng trực tiếp; không review lại toàn project, không chạy Build, Emulator,
Unit Test hoặc API. Không sửa source; chỉ cập nhật báo cáo này.

| Điểm kiểm tra | Evidence source hiện tại | Kết quả |
| --- | --- | --- |
| S03 — Contract multi-cinema | ShowtimesViewModel.java dòng **166** gọi getShowtimesByDate(currentMovieId, date.getDateYmd(), callback), không còn truyền timezone của suất chọn/default vào overload bốn tham số. ShowtimeRepository.java dòng **159–161** chuyển sang chế độ null timezone; dòng **121–143** chọn wide UTC bounds và lọc local date từng rạp. | **CLOSED** — khớp contract multi-cinema đã bàn giao. |
| S05 — Clear selection xuống Adapter | ShowtimesActivity.java dòng **164–167** tính selectedId = showtime != null ? showtime.getId() : null rồi luôn gọi setSelectedShowtimeId(selectedId). ShowtimeSlotAdapter.java dòng **38–40** nhận cả null và notify; dòng **55–56** chỉ highlight khi ID khớp. | **CLOSED** — lựa chọn bị clear/từ chối được đồng bộ xuống Adapter, không giữ highlight từ ID cũ. |

Kiểm tra ảnh hưởng trực tiếp:

- **S01:** lời gọi ba tham số tồn tại, Call/callback và kiểu dữ liệu khớp; không
  tái xuất hiện lỗi symbol do đổi overload.
- **S02:** thay đổi không đưa lại nhánh ẩn toàn scroll/datepicker khi empty/error.
- **S04:** card Movie vẫn ẩn khi null; không thay đổi cơ chế giữ/hủy request.
- **S06:** Adapter bind/click và ViewModel chọn/revalidate vẫn dùng helper
  isEligibleForSelection; onResume vẫn gọi revalidateSelection. Truyền null xuống
  Adapter bổ sung đúng phần đồng bộ còn thiếu sau revalidation.
- **S07:** sửa đường gọi Repository và observer không thay parser; không có dấu hiệu
  ảnh hưởng trực tiếp tới các lỗi parser đã đóng. Không mở lại review toàn parser.

**Không còn lỗi logic cụ thể trong phạm vi F03/F05 và tích hợp trực tiếp đã kiểm tra.**
Kết luận **LOGIC_APPROVED_PENDING_BUILD** thay thế CHANGES_REQUESTED ở các vòng trước.
Cho phép tiếp tục **T04**, không tự triển khai/giao Agent hoặc thay PLAN trong lượt này.

Build/compile/test: **NOT RUN**. Supabase/Storage/RLS live và tương tác thiết bị:
**RUNTIME_NOT_TESTED**. Đây là duyệt logic source trong phạm vi yêu cầu, chưa phải
xác nhận APK build thành công hoặc nghiệm thu runtime. Không yêu cầu dữ liệu mẫu.

---

## Lịch sử trước quyết định LOGIC_APPROVED_PENDING_BUILD

Các findings OPEN và quyết định CHANGES_REQUESTED bên dưới là lịch sử, đã được
thay thế bởi kết luận ở đầu tài liệu; không dùng chúng để mở lại task đã đóng.

## Kết quả vòng review cuối được yêu cầu — S03, S05, S06

Đã đối chiếu hai báo cáo mới với source Repository, ViewModel, Activity, Adapter
và helper Model ở đúng các điểm liên quan. Không mở rộng review toàn project.
Không chạy Build, Emulator, Unit Test, API; không sửa source. Không yêu cầu dữ liệu mẫu.
**Phần này là kết luận hiện hành, thay thế trạng thái ở các vòng lịch sử bên dưới.**

| Finding | Kết luận hiện hành |
| --- | --- |
| S03 | **OPEN** — Backend đã có chế độ multi-cinema đúng hướng, nhưng ViewModel gọi overload single-timezone, vô hiệu hóa khoảng query mở rộng. |
| S05 | **OPEN** — Membership, retry và revalidation đã bổ sung; Activity vẫn chỉ cập nhật selection Adapter khi khác null. |
| S06 | **CLOSED** — Adapter bind/click và ViewModel chọn/revalidate cùng dùng isEligibleForSelection(nowMs); Activity.onResume gọi revalidateSelection(). Lỗi highlight sau clear thuộc S05. |

### F03 / S03 — ViewModel không dùng contract multi-cinema mà Backend đã bàn giao

- `ui/showtimes/ShowtimesViewModel.java` dòng **166–169** lấy tz từ
  selectedShowtime, nếu null dùng DEFAULT_TIMEZONE, rồi gọi overload **bốn tham số**.
- Nhưng loadShowtimes/retry/selectDate dòng **64, 70, 78** đều xóa selection trước
  khi fetch. Vì vậy các luồng tải bình thường đi vào timezone mặc định, không lấy
  được timezone rạp như báo cáo Android mô tả.
- `repository/ShowtimeRepository.java` dòng **121–129** chọn khoảng hẹp khi tz khác
  null/rỗng; dòng **159–161** mới là overload ba tham số truyền null để dùng khoảng
  rộng multi-cinema. Lọc lại local date ở dòng **362–381** không lấy lại được các
  suất đã nằm ngoài khoảng query hẹp trước đó.
- Ví dụ suy luận: với ngày 22/10, suất 00:30 tại Asia/Tokyo là 21/10 15:30Z.
  Query ngày 22/10 theo UTC+7 bắt đầu 21/10 17:00Z, nên bỏ sót suất này trước bước
  matchesLocalDate, dù ngày hiển thị của slot theo Tokyo là đúng.
- **Owner Android:** màn hình hiện chưa chọn rạp riêng nên dùng contract
  getShowtimesByDate(movieId, dateYmd, callback) của Backend cho multi-cinema,
  không suy timezone query từ suất đang chọn. Backend report dòng **24–45** đã
  mô tả chế độ này; Android report dòng **15–16** cần đồng bộ lại sau sửa.
- Với chế độ multi-cinema, dateYmd là ngày lịch được chọn và từng slot được đối
  chiếu bằng ngày địa phương của chính rạp; không yêu cầu chọn timezone của một
  rạp để áp lên mọi rạp. Không mở thêm yêu cầu UI chọn rạp trong bản sửa này.

### F05 / S05 — Observer vẫn không truyền null xuống Adapter

- **File cần sửa:** `ui/showtimes/ShowtimesActivity.java` dòng **164–168**:
  bindSelectedShowtime(showtime) chạy cho cả null, nhưng setSelectedShowtimeId chỉ
  chạy trong `if (showtime != null)`.
- `ShowtimeSlotAdapter.java` dòng **38–40** đã hỗ trợ nhận null và notify;
  không cần viết lại Adapter để khắc phục điểm nối thiếu này.
- Kịch bản trực tiếp từ source: đã chọn A, app ở nền tới khi hết bán; onResume
  dòng **280–285** gọi revalidateSelection, ViewModel dòng **105–115** clear null.
  Summary được xóa nhưng Adapter không nhận null/notify nên highlight cũ có thể
  còn trên View đã bind cho đến lần bind khác. Không coi có revalidate là đã đồng
  bộ UI hoàn chỉnh.
- **Owner Android:** gọi setter Adapter cho cả giá trị ID và null, đúng như Android
  report dòng **21–23** đã mô tả nhưng source hiện chưa thực hiện. Các sửa membership,
  clear retry và validate list trong ViewModel đã được ghi nhận, không yêu cầu làm lại.

### S06 và kiểm tra ảnh hưởng trực tiếp tới findings đã đóng

- **S06 CLOSED:** ShowtimeSlotAdapter dòng **51–57, 84–92** dùng helper chung khi
  bind/click; ViewModel dòng **82–102, 105–115, 192–208** dùng cùng helper khi chọn
  và revalidate. Không còn isAvailable riêng bỏ qua sales window. Helper Model
  xét startsAt, sales window/parse lỗi và active như bản đã review.
- **S01 giữ CLOSED:** chữ ký overload bốn tham số tồn tại và khớp kiểu callback;
  lỗi chọn chế độ query là S03, không phải lỗi symbol cũ tái xuất hiện.
- **S02 giữ CLOSED:** Activity vẫn giữ scroll/datepicker hiện khi list empty/error;
  không phát hiện thay đổi trực tiếp đưa lại nhánh ẩn toàn scroll.
- **S04 giữ CLOSED:** card Movie vẫn ẩn khi null; Call/callback lifecycle còn quản lý.
- **S07 giữ CLOSED:** bổ sung local-date matching sử dụng parser/formatter hiện có;
  không phát hiện thay đổi trực tiếp hoàn nguyên các sửa parser đã duyệt. Không
  mở lại review toàn bộ parser trong vòng này.

### Quyết định bàn giao

**CHANGES_REQUESTED — chỉ F03 và F05 cần sửa bởi Android**, phối hợp Backend nếu
cần giải thích contract multi-cinema; không yêu cầu Backend viết lại query/helper.
Hai báo cáo chưa thể dùng để nghiệm thu khi đường gọi và observer thực tế còn khác mô tả.

Chưa cấp phép chuyển tiếp T04 từ lần review này vì còn lỗi logic cụ thể; không
thay đổi dependency T04 trong PLAN. Sau hai sửa nhỏ trên, chỉ cần đối chiếu lại
F03/F05 và ảnh hưởng trực tiếp, không review lại toàn module.

**RUNTIME_NOT_TESTED** cho Supabase, thiết bị và hành vi runtime. Build/test/API
đều **NOT RUN**; thiếu dữ liệu thật không phải lý do CHANGES_REQUESTED.

---

## Lịch sử trước vòng review cuối — không phải quyết định hiện hành

## Vòng re-review hiện hành — S03–S07 sau bản sửa tiếp theo

Phạm vi: chỉ S03–S07 và tích hợp trực tiếp Repository → ViewModel → Adapter →
helper mở bán. S01/S02 giữ **CLOSED**, không review lại. Chỉ đọc source/báo cáo,
không chạy Build, Emulator, Unit Test, API hoặc parser; không sửa source.
Không yêu cầu dữ liệu mẫu Supabase. Phần này thay thế trạng thái các vòng cũ bên dưới.

| Finding | Kết quả hiện hành | Bằng chứng source mới |
| --- | --- | --- |
| S03 — Timezone | **OPEN** | Repository đã có generateDates(count, timeZoneId) và query nhận cinemaTimeZone; ViewModel vẫn gọi hai overload mặc định. Chưa thống nhất timezone giữa query/ngày và slot. |
| S04 — Movie/lifecycle | **CLOSED trong phạm vi lỗi đã nêu** | ViewModel dòng 111–118 đưa Movie về null khi tải lỗi; Activity dòng 176–182 ẩn card nếu null và chỉ hiện khi có Movie. Call và onCleared vẫn được quản lý. Không còn đường giữ card template nguyên trạng khi Movie chưa có/lỗi sau observer null. |
| S05 — Selection | **PARTIALLY FIXED / OPEN** | ViewModel dòng 64, 70, 78 clear khi đổi phim/retry/đổi ngày; dòng 145–175 kiểm tra selection với list mới, các nhánh lỗi cũng clear. Nhưng observer null chưa clear Adapter, và selectShowtime chưa kiểm tra membership. |
| S06 — Eligibility | **PARTIALLY FIXED / OPEN** | Model đã fail closed với sales parse lỗi và kiểm tra cinema inactive; ViewModel gọi helper khi chọn. Adapter vẫn dùng hàm riêng bỏ qua sales window. Chưa revalidate selection khi màn hình trở lại. |
| S07 — Parser | **CLOSED đối với lỗi phân số/offset/full parse đã báo** | Showtime.java dòng 313–342, 358–391, 408–424 pad/cắt phân số về milliseconds, dùng XXX, ParsePosition kiểm tra hết input, lenient=false và UTC explicit cho no-offset. Không còn các lỗi cũ .1/.12 hoặc bỏ hậu tố qua fallback. Đây là kết luận source, không phải test parser đã chạy. |

### C03 / S03 — Overload timezone đã có nhưng UI chưa sử dụng

- **File/đoạn cần sửa:**
  - `ui/showtimes/ShowtimesViewModel.java` dòng **90–94**: generateDates(7).
  - Cùng file dòng **137**: getShowtimesByDate(movieId, dateYmd, callback).
  - `repository/ShowtimeRepository.java` dòng **96–123, 137–139, 221–239,
    262–263**: overload đầy đủ có timezone nhưng bản UI đang gọi vẫn dùng DEFAULT_TIMEZONE.
- Showtime.getFormattedDate/StartTime lấy timezone của từng rạp, còn ngày chọn
  và UTC range truy vấn vẫn cố định Asia/Ho_Chi_Minh. Đây là lỗi tích hợp còn nguyên
  khi rạp có timezone khác, dù Backend đã bổ sung overload sinh ngày đúng.
- **Owner Android**, phối hợp **Backend/Antigravity** về contract ngữ cảnh rạp:
  dùng cùng timezone cho generateDates và getShowtimesByDate, bảo đảm tập suất
  được query phù hợp ngữ cảnh đó. Không lấy một timezone tùy ý từ một slot rồi
  áp cho mọi rạp; không cần dữ liệu mẫu để chốt contract này.

### C05 / S05 — Chưa đồng bộ clear selection xuống Adapter

- **File/đoạn cần sửa:** `ShowtimesActivity.java` dòng **164–168** chỉ gọi
  setSelectedShowtimeId khi showtime khác null. Nhánh null chỉ đổi summary qua
  bindSelectedShowtime, không xóa ID active trong Adapter.
- `ShowtimesViewModel.java` dòng **82–87** kiểm tra eligibility nhưng không đối
  chiếu ID với showtimesForDate/ngày hiện tại trước khi nhận lựa chọn.
- Phần sửa retry/list mới đã đúng: không tiếp tục khẳng định retry trả [] vẫn
  giữ summary cũ như vòng trước. Phần còn thiếu là invariant giữa state ViewModel
  và Adapter khi bị từ chối/clear selection, cùng validation ở đầu vào chọn.
- Kịch bản trực tiếp: Adapter tự gán selectedShowtimeId trước callback; ViewModel
  từ chối do điều kiện bán không đạt, phát null, nhưng Adapter chưa nhận clear.
  Kịch bản này hiện có thể xảy ra do C06, không phải giả định một caller ngoài app.
- **Owner Android:** truyền cả null vào setter selection Adapter; chọn bằng ID
  thuộc list hiện hành và dùng item hiện hành để validate. Giữ các sửa retry,
  validateSelectedShowtime(list) đã đạt, không refactor lại toàn bộ state.

### C06 / S06 — Adapter vẫn dùng điều kiện mở bán khác ViewModel/Model

- **File/đoạn cần sửa:** `ui/showtimes/ShowtimeSlotAdapter.java` dòng
  **82–89, 125–151** gọi isAvailable riêng. Hàm chỉ kiểm tra CANCELLED/CLOSED và
  startsAt đã qua, cho timestamp parse null đi qua, không xét sales_open_at,
  sales_close_at hoặc active của phòng/rạp.
- `ShowtimesViewModel.java` dòng **82–87** nay gọi isEligibleForSelection đúng hơn;
  `model/Showtime.java` dòng **234–272** đã kiểm tra sales window, timestamp lỗi,
  trạng thái SCHEDULED, phòng/rạp inactive. Hai tầng đang dùng hai định nghĩa khác nhau.
- Kết quả source: một suất chưa mở bán/đã đóng bán vẫn có thể hiện “Suất khả dụng”,
  được Adapter nhận click và đánh dấu ID, rồi bị ViewModel từ chối. Khi đó C05 còn
  làm radio/highlight không khớp summary. Không phải đã có thao tác booking.
- `ShowtimesActivity.java` dòng **274–277** chỉ kiểm tra đăng nhập khi onStart;
  chưa kiểm tra lại selectedShowtime đã hết thời gian bán trong lúc app ở nền.
- **Owner Android:** dùng cùng helper Model khi bind/click, clear/revalidate
  selection khi quay lại foreground. ViewModel cũng cần giữ invariant của C05.
  **Backend/Antigravity:** phần sửa helper sales parse lỗi/cinema active đã được
  ghi nhận; không yêu cầu viết lại helper hoặc thay schema/RLS trong vòng này.

### Báo cáo Agent và mức duyệt

- Android report nói Adapter đã dùng isEligibleForSelection và selection null
  đã đồng bộ ngay; source Adapter/Activity còn C05/C06, nên báo cáo chưa khớp.
- Backend report đã mô tả các overload timezone và parser mới phù hợp source.
  Việc bổ sung overload không tự sửa đường gọi mặc định của Android trong C03.
- S04 được đóng cho lỗi template/null/lifecycle đã báo. Source chưa đưa lý do
  Movie failure thành một thông báo riêng; đây là giới hạn UX cần ghi nhận, không
  mở lại lỗi lộ template khi card đã được ẩn. Không yêu cầu thêm tầng state mới chỉ
  để đáp ứng một cách triển khai cụ thể.
- **CHANGES_REQUESTED**, chưa chuyển sang LOGIC_APPROVED_PENDING_BUILD.
  Các sửa còn lại thuộc Android (C03/C05/C06), có phối hợp Backend chốt timezone.
- **RUNTIME_NOT_TESTED**; không yêu cầu seed/sample Supabase, không dùng việc thiếu
  dữ liệu làm lý do từ chối logic. Build/Emulator/Unit Test/API đều **NOT RUN**.
- Chỉ cập nhật báo cáo; không thay PLAN, không sửa code và không tự giao Agent.

---

## Lịch sử các vòng trước — kết luận hiện hành dùng bảng ở đầu tài liệu

## Kết quả re-review mới nhất — chỉ S01–S07 và tích hợp trực tiếp

Đã đọc hai báo cáo mới và source liên quan đến các findings cũ; không review lại
toàn bộ project. Không chạy Gradle, Emulator, Unit Test, API hay thực thi parser.
Không sửa source hoặc báo cáo Agent; chỉ cập nhật file review này.
Các vị trí dòng dưới đây là source tại thời điểm re-review, thay thế vị trí cũ.

| Finding | Trạng thái hiện tại | Evidence |
| --- | --- | --- |
| S01 — Contract ViewModel/Repository | **CLOSED** | ViewModel dòng 130 dùng getShowtimesByDate(movieId, dateYmd, callback), khớp overload Repository dòng 137–139. Backend cũng đã thêm alias getShowtimesByMovieId dòng 51–54; alias không còn cần cho đường gọi UI hiện tại. Callback và Call<List<Showtime>> khớp. |
| S02 — Ngày rỗng ẩn thanh chọn ngày | **CLOSED về điều kiện visibility** | ShowtimesActivity dòng 249–264 giữ scrollShowtimes VISIBLE, chỉ ẩn rvShowtimes khi loading/error/empty. Không còn nhánh GONE toàn bộ scroll do ngày rỗng. Render/touch thực tế chưa chạy. |
| S03 — Timezone/ngày | **OPEN — sửa một phần** | Đã dùng generateDates và API date range, bỏ startsWith UTC; nhưng UI vẫn gọi overload mặc định UTC+7, không truyền timezone rạp. Chi tiết R03 bên dưới. |
| S04 — Movie và lifecycle | **OPEN — sửa một phần** | ViewModel dòng 36–37, 150–165 giữ/hủy Call và đánh dấu cleared đúng hơn. Tuy nhiên dòng 106–111 vẫn bỏ qua Movie failure, Activity vẫn hiện card trước khi có Movie. Chi tiết R04. |
| S05 — Selection | **OPEN — sửa một phần** | Adapter đã nhận selected date/slot ID từ ViewModel và giữ highlight khi recreate. Chưa clear/validate selection khi retry hoặc kết quả danh sách thay đổi; observer null không clear highlight. Chi tiết R05. |
| S06 — Điều kiện mở bán | **OPEN — chưa tích hợp helper mới** | Model có isEligibleForSelection(nowMs), nhưng Adapter dùng isAvailable riêng và ViewModel nhận suất không kiểm tra eligibility. Chi tiết R06. |
| S07 — ISO parser/ngày strict | **OPEN — sửa một phần** | Backend đã dùng XXX, cắt phân số dài và setLenient(false); date bounds đã strict hơn. Parser vẫn sai phân số ngắn và có fallback bỏ offset. Chi tiết R07. |

### R03 / S03 — Timezone thực tế chưa đi hết contract

- **File:** `ui/showtimes/ShowtimesViewModel.java` dòng **84–85, 130**;
  `repository/ShowtimeRepository.java` dòng **96–123, 137–139, 213–220**.
- Backend đã thêm overload nhận cinemaTimeZone, nhưng UI gọi bản ba tham số
  fallback DEFAULT_TIMEZONE; generateDates vẫn cố định DEFAULT_TIMEZONE.
- API theo ngày không lọc cinema/room để bảo đảm mọi suất thuộc cùng timezone.
  Với rạp có time_zone khác UTC+7, khoảng query vẫn theo Việt Nam trong khi
  Showtime.getFormattedDate/StartTime dùng timezone từng rạp. Ngày có thể sai tại
  biên; việc sửa Repository đơn lẻ chưa khắc phục tích hợp.
- **Owner Android + Backend/Antigravity:** thống nhất ngữ cảnh rạp/timezone cho
  danh sách ngày và query. Nếu phạm vi thực sự chỉ có rạp cùng timezone thì cần
  contract rõ và dữ liệu/query bảo đảm điều đó; không suy ra từ giá trị DEFAULT.
  Đồng bộ báo cáo Backend đang chỉ mô tả API ba tham số với overload timezone mới.

### R04 / S04 — Movie thất bại vẫn bị bỏ qua, card template luôn hiện

- **File:** `ShowtimesViewModel.java` dòng **106–111, 130–146**;
  `ShowtimesActivity.java` dòng **174–175, 249–250**;
  `activity_showtimes.xml` dòng **84–180**.
- Movie callback chỉ cập nhật success; HTTP/404/network error chưa có state.
  Request suất tự tắt loading mà không quản lý trạng thái Movie.
- Activity giữ toàn scroll VISIBLE cả lúc loading/error, bindMovieSummary(null)
  return; card có tên/độ tuổi/rating template chưa bị ẩn nếu Movie chưa về hoặc lỗi.
  Đây là ảnh hưởng tích hợp trực tiếp của cách sửa S02, không phải phản đối XML
  template: chỉ cần card chưa có dữ liệu được ẩn/hiện trạng thái phù hợp.
- **Owner Android:** xử lý failure/null/loading Movie riêng, giữ thanh ngày nhưng
  không hiện card chưa bind như dữ liệu thật. Phần lưu/hủy Call đã được ghi nhận đạt,
  không yêu cầu viết lại Repository hoặc ApiClient.

### R05 / S05 — Selection còn stale sau retry và khi bị xóa

- **File:** `ShowtimesViewModel.java` dòng **73–81, 92–114, 130–146**;
  `ShowtimesActivity.java` dòng **156–166**.
- selectDate đã clear selectedShowtime. Nhưng retry → requestData không clear nó;
  callback danh sách mới, empty hoặc error cũng không kiểm tra/xóa suất đã chọn.
- Kịch bản: chọn suất A, retry trả [] hoặc A đã bị hủy/không còn trong list.
  selectedShowtime và summary vẫn giữ A; Activity luôn hiện bottomBar.
- Observer selectedShowtime chỉ gọi setSelectedShowtimeId khi khác null. Khi
  ViewModel clear null, highlight cũ trong Adapter chưa được clear ngay, có thể
  còn trong khoảng chuyển ngày trước khi list mới tới.
- selectShowtime vẫn chỉ setValue, không xác minh item thuộc list/ngày hiện tại.
- **Owner Android:** quản lý selection bằng ID hiện hành; đồng bộ null xuống
  Adapter, clear/revalidate ở retry và mọi kết quả dữ liệu thay đổi, kiểm tra
  membership/eligibility trước khi ghi nhận lựa chọn. Không quay lại state theo position.

### R06 / S06 — Hai định nghĩa “khả dụng” không thống nhất

- **File:** `model/Showtime.java` dòng **194–221**;
  `ui/showtimes/ShowtimeSlotAdapter.java` dòng **82–89, 125–151**;
  `ShowtimesViewModel.java` dòng **80–81**;
  `ShowtimesActivity.java` dòng **267–270**.
- Model đã có helper xét SCHEDULED, startsAt, sales_open_at/sales_close_at và
  roomActive. Nhưng UI **không gọi helper này**. isAvailable riêng của Adapter
  chỉ loại CANCELLED/CLOSED và startsAt đã qua; timestamp null còn trả true.
- Vì thế suất tương lai có sales_close_at đã qua hoặc sales_open_at chưa đến
  vẫn hiện “Suất khả dụng” và bấm chọn được; helper Backend tồn tại không thay
  đổi kết quả của đường chạy UI hiện tại.
- ViewModel không validate khi chọn; onStart chỉ requireLogin, chưa revalidate
  selection khi quay lại màn hình. Helper mới cũng chưa xét Cinema.isActive;
  sales timestamp khác null nhưng parse lỗi đang được bỏ qua thay vì fail closed.
- **Owner Android:** dùng cùng contract eligibility với Backend lúc bind/click,
  validate ở ViewModel và revalidate lựa chọn theo thời gian hiện tại.
  **Owner Backend/Antigravity:** hoàn thiện helper cho cinema/room active và timestamp
  bán vé không hợp lệ; chốt cách xử lý nullable theo contract, không giả định RLS
  live thay mọi kiểm tra nghiệp vụ. Không yêu cầu giữ ghế/ghi booking ở T03.

### R07 / S07 — Phân số giây ngắn và parse không tiêu thụ hết input

- **File:** `model/Showtime.java` dòng **248–266**.
- Regex chỉ cắt xuống tối đa ba chữ số, không chuẩn hóa phân số một/hai chữ số:
  `.1` phải biểu diễn 100 ms và `.12` là 120 ms, trong khi trường S của
  SimpleDateFormat đọc chúng như 1/12 milliseconds. Đây là suy luận trực tiếp
  từ cách parse, chưa chạy test trong lượt này.
- Dòng 257–258 còn pattern không offset; dòng 265 dùng parse(String) không kiểm
  tra hết input, chưa setTimezone UTC cho fallback. Nếu pattern có offset thất
  bại, pattern thiếu offset có thể nhận tiền tố timestamp rồi bỏ phần hậu tố;
  timestamp không offset lại lệ thuộc timezone thiết bị dù comment nói UTC.
- **Owner Backend/Antigravity:** chuẩn hóa phân số đúng thang milliseconds,
  kiểm tra parse toàn input và quy định rõ offset bắt buộc hoặc timezone fallback.
  Không coi setLenient(false) là đã kiểm tra toàn chuỗi. Phần date bounds nay có
  setLenient(false) đã được ghi nhận, không cần hoàn nguyên.

### Đối chiếu hai báo cáo và quyết định chuyển tiếp

- Android report đã mô tả đúng việc đổi API, dùng ShowtimeDate và đồng bộ ID
  selection, nhưng kết luận “100% S01–S06” chưa đúng với R03–R06. Mục eligibility
  của báo cáo chỉ mô tả kiểm tra Adapter, không xác nhận được điều kiện mở/đóng bán.
- Backend report vẫn chưa ghi nhận đầy đủ overload timezone, alias và helper/parser
  mới trong source; hai Agent cần cập nhật contract và phần còn thiếu sau khi sửa.
- **CHANGES_REQUESTED:** chưa cho phép chuyển sang T04 theo điều kiện “không còn
  lỗi” của yêu cầu lần này. Không suy diễn việc này thay đổi dependency độc lập
  của T04 trong PLAN; chỉ chưa cấp phép chuyển tiếp từ lần review T03 này.
- **RUNTIME_NOT_TESTED:** không có kiểm chứng Supabase/live data, thiết bị, RLS;
  thiếu dữ liệu không phải lỗi logic và không phải lý do giữ CHANGES_REQUESTED.
- Build/test/API đều **NOT RUN**; không xác nhận build thành công hoặc thất bại.
  Chỉ đóng S01/S02, giữ S03–S07 mở như trên để hai owner xử lý và bàn giao lại.

---

## Lịch sử review lần trước — không phải trạng thái findings hiện tại

Phần dưới giữ nguyên làm căn cứ. Các dòng code và mô tả “còn lỗi” thuộc source
trước khi hai Agent cập nhật. Trạng thái và phân công hiện hành dùng phần re-review
ở trên; không dùng danh sách lịch sử để mở lại S01/S02 đã được đóng.

Chỉ đọc brief T03, hai báo cáo T03 và các file liên quan đến luồng Showtime;
đối chiếu thêm bốn bảng trong schema SQL tham chiếu người dùng đã cung cấp.
Không chạy Build, Emulator, Unit Test, APK hay API. Không sửa code, PLAN hoặc
tự giao/khởi chạy Agent; chỉ tạo báo cáo này.

## 1. Findings cần sửa

### S01 — P1 — ViewModel gọi phương thức không tồn tại trong Repository

- `ui/showtimes/ShowtimesViewModel.java` dòng **106** gọi
  `showtimeRepository.getShowtimesByMovieId(...)`.
- `repository/ShowtimeRepository.java` dòng **78–89** chỉ có
  `getShowtimesByMovie(...)`, bên cạnh getShowtimesByDate/getShowtimeById;
  không có getShowtimesByMovieId.
- Báo cáo Android mục 3.2 cũng ghi chữ ký không tồn tại; báo cáo Backend dùng
  getShowtimesByMovie. Chuỗi Activity → ViewModel → Repository chưa tích hợp được.
- Đây là lỗi đối chiếu symbol từ source, **không phải kết quả chạy compiler**.
- **Owner Android**, phối hợp **Backend/Antigravity** chốt một contract duy nhất;
  ưu tiên tích hợp API theo ngày của S03, không chỉ đổi tên để che lỗi truy vấn.
  Cập nhật cả báo cáo Android cho đúng chữ ký thực tế.

### S02 — P1 — Ngày rỗng làm biến mất luôn thanh chọn ngày

- `ShowtimesActivity.java` dòng **237–255** đặt toàn bộ scrollShowtimes GONE khi
  empty=true. `activity_showtimes.xml` dòng **67–82**, **214**, **253** cho thấy
  rv_dates và rv_showtimes cùng nằm trong scroll_showtimes.
- `ShowtimesViewModel.java` dòng **160–163**, **181–182** đặt empty=true nếu
  danh sách không có suất cho ngày chọn.
- Kịch bản: hôm nay không có suất nhưng ngày mai có. Hôm nay được chọn mặc định,
  empty che toàn bộ lịch; người dùng không thể chọn ngày mai để xem suất thật.
  Error state cũng ẩn thanh chọn ngày.
- **Owner Android:** giữ bộ chọn ngày truy cập được; loading/empty/error của danh
  sách suất cần hiển thị ở vùng danh sách, không vô hiệu hóa toàn bộ bộ chọn ngày.

### S03 — P1 — Lọc ngày theo chuỗi UTC và timezone thiết bị, bỏ qua timezone rạp

- `ShowtimesViewModel.java` dòng **124–143** sinh ngày bằng Calendar/formatter
  timezone mặc định thiết bị. Dòng **170–175** chọn suất bằng
  `startsAt.startsWith(targetIsoDate)` trước khi parse timestamp.
- Ví dụ suy luận từ source: `2026-10-21T18:00:00Z` là 01:00 ngày 22/10 tại rạp
  Asia/Ho_Chi_Minh, nhưng startsWith sẽ xếp nó vào 21/10. Giờ hiển thị từ Model
  lại theo rạp, tạo mâu thuẫn giữa thẻ ngày và ngày trên slot.
- `ShowtimeRepository.java` dòng **43–68** có API theo khoảng ngày nhưng UI
  không dùng; dòng **57** còn cố định DEFAULT_TIMEZONE thay vì timezone rạp cụ thể.
- **Owner Android + Backend/Antigravity:** thống nhất ngày địa phương và timezone
  rạp, dùng khoảng [đầu ngày, đầu ngày kế tiếp) cho query như brief. Với nhiều múi
  giờ, cần ngữ cảnh rạp/chiến lược truy vấn rõ ràng; không mặc định mọi rạp đều UTC+7
  khi schema có time_zone riêng. Lịch 7 ngày là UI lựa chọn, không phải fixture giả;
  vấn đề hiện tại là ngày và khoảng truy vấn không nhất quán.

### S04 — P2 — Lỗi tải phim bị bỏ qua; request không được hủy khi đóng màn hình

- `ShowtimesViewModel.java` dòng **98–104** chỉ xử lý Movie success, bỏ qua
  HTTP/404/network failure. Dòng **106–120** quyết định loading/empty/error chỉ
  theo request Showtimes; không chờ hoặc phản ánh trạng thái tải Movie.
- `ShowtimesActivity.java` dòng **157–158** không bind nếu Movie null; dòng
  **253–255** vẫn có thể hiện content khi request suất thành công. Khi đó tên Mai,
  T18, 8.6 và các template movie trong XML có thể còn nguyên vì chưa được bind/ẩn.
- Không kết luận template XML tự nó là sai. Lỗi nằm ở đường đi hiển thị content
  khi dữ liệu phim chưa có hoặc request phim đã thất bại.
- Hai Call trả về ở dòng **99/106** không được giữ; class không override
  onCleared(), biến cleared không được chuyển true. requestVersion chỉ bỏ kết quả
  phiên request cũ khi retry, không hủy request và không chặn callback sau clear.
- **Owner Android:** quản lý trạng thái của cả hai nguồn dữ liệu, không hiện Movie
  template như thông tin thật khi Movie thiếu; lưu/hủy Call và đánh dấu lifecycle
  rõ ràng. Backend đã trả Call, không cần viết lại ApiClient.

### S05 — P2 — Lựa chọn UI và ViewModel không cùng nguồn trạng thái

- `DateAdapter.java` dòng **28–34** luôn reset selectedPosition=0 khi nhận list;
  `ShowtimeSlotAdapter.java` dòng **35–41** luôn reset selectedPosition=-1.
- Khi Activity recreate, LiveData phát lại list làm adapter reset, trong khi
  ViewModel vẫn giữ selectedDate/selectedShowtime: ngày tô sáng có thể là ngày đầu
  nhưng danh sách thuộc ngày khác; summary còn suất đã chọn nhưng radio không chọn.
- `ShowtimesViewModel.java` dòng **160–163** return sớm mà không clear suất cũ;
  dòng **114–120** khi 404/error cũng không clear selectedShowtime. selectShowtime
  dòng **82–83** nhận bất kỳ suất nào, không kiểm tra còn trong ngày/list hiện tại.
- **Owner Android:** lấy selected date/slot ID từ ViewModel để render adapter;
  clear selection trên mọi nhánh đổi ngày/đổi dữ liệu không còn hợp lệ. Không dùng
  riêng selectedPosition làm trạng thái độc lập với selectedShowtimeId.

### S06 — P2 — Suất quá hạn hoặc chưa/đã ngừng bán vẫn có thể được chọn

- `ShowtimesViewModel.java` dòng **170–176** chỉ lọc startsAt ở thời điểm lọc list,
  còn cho qua timestamp parse null. selectShowtime dòng **82–83** không kiểm tra lại
  thời gian khi người dùng bấm hoặc khi màn hình quay lại foreground.
- Model có sales_open_at/sales_close_at, room/cinema có is_active, nhưng đường đi
  chọn suất không xét chúng. Query status=SCHEDULED không đồng nghĩa đang bán vé.
- `ShowtimeSlotAdapter.java` dòng **87–95**, **129** cho chọn mọi item và ghi
  “Suất khả dụng”, kể cả item đã qua giờ trong lúc màn hình mở hoặc đã đóng bán.
- **Owner Backend/Antigravity** chốt quy tắc eligibility với trường sales nullable,
  active, startsAt và giá; **Android** áp dụng khi hiển thị/chọn và kiểm tra lại
  theo thời gian hiện tại. Không tự đặt cutoff bán vé mới nếu chưa có quy tắc.
  Không cho timestamp lỗi đi qua như một suất hợp lệ.
- Đây là logic lựa chọn lịch chiếu; T03 chưa cần giữ ghế/booking. Nút chọn ghế
  hiện disabled nên chưa có lỗi ghi đơn trái phép từ các lựa chọn này.

### S07 — P2 — Timestamp parser chưa bảo toàn chính xác TIMESTAMPTZ

- `model/Showtime.java` dòng **158–173** dùng SimpleDateFormat với SSSSSS/SSS và X,
  không parse strict/toàn chuỗi; còn fallback không có timezone.
- S trong SimpleDateFormat là trường milliseconds, không phải phân số giây tùy
  số chữ số: timestamp có 6 chữ số microseconds có thể bị hiểu sai. Pattern X một
  ký tự cũng không đủ để bảo đảm đọc hết offset phút dạng +HH:mm; parse có thể
  chấp nhận tiền tố thay vì kiểm tra toàn input. Fallback không timezone dùng
  timezone thiết bị. Cả giờ hiển thị và kiểm tra quá hạn phụ thuộc parser này.
- `ShowtimeRepository.java` dòng **125–144** cũng chưa tắt lenient; regex ngày
  chỉ kiểm tra hình dạng, ngày không tồn tại có thể bị chuẩn hóa sang ngày khác.
- **Owner Backend/Antigravity:** dùng cách parse ISO có offset/phân số giây đúng,
  kiểm tra toàn input/ngày lịch hợp lệ; trả lỗi/null có kiểm soát. Không cần thêm
  framework hoặc đổi kiến trúc. Nhận xét từ source, chưa thực thi parser trong lượt này.

## 2. Những phần đã khớp và giới hạn dữ liệu giả/null

| Hạng mục | Kết quả đối chiếu tĩnh |
| --- | --- |
| MovieDetail → Showtimes | MovieDetailActivity dòng 107–119 mở đúng ShowtimesActivity, truyền constant EXTRA_MOVIE_ID; ShowtimesActivity dòng 32, 85–86 nhận cùng key movie_id. Manifest khai báo ShowtimesActivity không exported. Back dùng finish(). |
| Callback/API | Repository dùng RepositoryCallback<T>.onResult(ApiResult<T>) theo cơ chế hiện có, Retrofit enqueue bất đồng bộ và trả Call. Lỗi tích hợp phương thức là S01. Không thấy gọi mạng execute đồng bộ trong luồng mới. |
| Model/JSON embed | SHOWTIME_COLUMNS dùng screening_rooms → cinemas và showtime_prices; SerializedName alternate trong Showtime/ScreeningRoom khớp các tên này. room_id/cinema_id và giá Long phù hợp schema SQL tham chiếu. Không chứng minh join/grants/RLS trên cloud từ điều này. |
| View ID | Đối chiếu tĩnh tất cả R.id ở ShowtimesActivity, DateAdapter, ShowtimeSlotAdapter với ba layout tương ứng: không thấy ID thiếu. Không thay thế compile hoặc kiểm tra render thực tế. |
| Rỗng và lỗi HTTP | Backend trả [] là success, phân biệt HTTP/network/parse. UI có progress/error/retry/empty nhưng còn vấn đề vùng hiển thị S02 và tải Movie S04. |
| Giá, tên rạp/phòng | Adapter lấy tên và giá từ Model/API, không thấy mảng suất giả hoặc số tiền cố định trong Java. Giá STANDARD truy theo equalsIgnoreCase; không tự gán giá khi bảng rỗng. |
| Ghế/booking | Chọn ghế disabled, không Intent tới Seat Activity thiếu, không INSERT/UPDATE booking/payment/seat trong các file T03 đã đọc. |

Các lưu ý trong phạm vi null/hardcode:

- `Showtime.java` dòng 129–145 có thể trả tên null khi nested object tồn tại nhưng
  name null, hoặc dereference phần tử prices null. Adapter/Activity gọi isEmpty()
  trên tên không kiểm tra null. Schema tham chiếu có name NOT NULL, nên đây là rủi
  ro defensive với JSON thiếu/sai; chưa chứng minh response Supabase hợp lệ gây crash.
  Backend nên chuẩn hóa getter/null list element, Android không giả định mọi chuỗi khác null.
- getFormatDescription()/getScreenType() mặc định thành “Tiêu chuẩn 2D” khi thiếu
  room/type; adapter còn dự phòng “00:00”. Nên thể hiện chưa có thông tin hoặc không
  cho chọn suất thiếu trường cần thiết, tránh biến fallback thành dữ liệu khẳng định.
- Nhãn chọn ghế đang chứa “Task T07” (ShowtimesActivity dòng 132–134) và các chuỗi
  UI trực tiếp trong Java: Android nên dùng resource và câu chữ cho người dùng.
- Huy hiệu valid_showtime ở activity_showtimes.xml dòng 291–298 không được bind
  theo lựa chọn; không nên khẳng định suất hợp lệ khi chưa chọn/đã hết hạn.

## 3. Phạm vi, ownership và hai báo cáo

- Android báo đã gọi getShowtimesByMovieId, lọc ngày/quá hạn đầy đủ và hoàn thành
  trọn vẹn; source còn S01–S06. Cần cập nhật báo cáo sau sửa, không gọi DONE tích hợp
  khi chữ ký còn lệch hoặc chưa giải quyết trạng thái UI.
- Backend đã cung cấp API theo ngày, nhưng ngày theo timezone rạp chưa tích hợp
  với UI; default UTC+7 và parser vẫn có giới hạn S03/S07. Báo cáo “ánh xạ 100%”
  không thay thế xác minh live hoặc kiểm tra eligibility theo thời gian bán.
- Android report và Backend report cùng liệt kê Model/API/Repository là file tạo/
  cập nhật. Có dấu hiệu ownership chưa tách rõ; S01 là xung đột contract thực tế.
  Backend nên giữ Model/API/Repository; Android giữ Activity/ViewModel/Adapter/XML,
  và thống nhất lượt sửa MovieDetailActivity/Manifest/resources chung.
- Có hai DTO ngày DateModel và ShowtimeDate cùng tồn tại, UI và Backend tự sinh
  lịch riêng. Đây là trùng trách nhiệm liên quan S03/S05, cần chốt một contract,
  không yêu cầu refactor toàn project.
- Workspace không có .git; không có diff/commit để xác định chính xác ai ghi đè
  file hay chứng minh toàn bộ thay đổi ngoài phạm vi. Trong các file đã đọc, chưa
  thấy triển khai Payment/Admin/Booking hoặc sửa schema. Không tuyên bố toàn repo
  không bị thay đổi ngoài phạm vi khi chỉ review module T03.

## 4. Trạng thái xác minh và bàn giao lại

- **Static:** đã hoàn tất đối chiếu nêu trên; S01–S07 cần xử lý theo owner.
- **Build / Emulator / Unit Test / API:** không chạy theo yêu cầu. Không báo build
  fail thực tế; riêng S01 là lỗi symbol có thể xác định trực tiếp từ source.
- **RUNTIME_NOT_TESTED:** chưa xác minh dữ liệu suất/phim/giá/rạp thật, Storage,
  grants/RLS live, tương tác thiết bị hoặc thời gian thực trên màn hình.
- Thiếu seed/fixture thật không phải lý do CHANGES_REQUESTED; quyết định dựa trên
  lỗi source cụ thể. Không tự seed dữ liệu, nới RLS hay tạo suất giả để vượt gate.

**Yêu cầu bàn giao lại:** Android sửa S01/S02/S04/S05 và phần UI của S03/S06;
Backend/Antigravity sửa phần contract/timezone/eligibility của S03/S06 và S07,
phối hợp Android chốt S01. Hai Agent cập nhật báo cáo đúng contract hợp nhất.
Sau đó review tĩnh lại; chưa duyệt logic T03 trong trạng thái hiện tại.
