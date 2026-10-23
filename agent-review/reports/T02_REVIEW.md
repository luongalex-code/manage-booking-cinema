# T02 — Static Code Review / Re-review D01–D04

Ngày review: **22/10/2026 (Asia/Bangkok)**. Reviewer: Codex / Project Leader.

**Quyết định hiện tại: LOGIC_APPROVED_PENDING_BUILD.**

**Runtime: RUNTIME_NOT_TESTED.** Không coi thiếu dữ liệu Supabase hoặc chưa chạy
runtime là lỗi logic. Quyết định này thay thế CHANGES_REQUESTED của lần review trước.

## Kết quả re-review hiện tại — chỉ bốn vấn đề D01–D04

Đã đối chiếu hai báo cáo mới với đúng các đoạn source liên quan. Không review lại
toàn bộ project; không Build, Emulator, Unit Test, request API hay sửa code.
Các số dòng dưới đây là vị trí ở source lúc re-review.

| Vấn đề / owner | Bằng chứng mới | Kết luận |
| --- | --- | --- |
| D01 — Android: 404/empty/error | MovieDetailViewModel.java dòng 80–94 đặt movie=null, errorMessage=null, emptyState=true cho data null/404; lỗi khác có errorMessage và emptyState=false. MovieDetailActivity.java dòng 204–217 phân tách showError/showEmpty/showContent, chỉ hiện content khi Movie khác null. Báo cáo Android dòng 12–21 khớp logic source. | **CLOSED về logic.** Nhánh 404 không còn bị điều kiện errorMessage chặn empty View. |
| D02 — Android: nút lịch chiếu | MovieDetailActivity.java dòng 106–113 đặt nút disabled, nhãn showtimes_not_available; teaser disabled và GONE. Resource movie_frontend_strings.xml dòng 15 là “Lịch chiếu chưa khả dụng”. Không còn listener Toast chứa T02 trong setupListeners. Báo cáo Android dòng 23–28 khớp. | **CLOSED.** Nút chưa có đích được thể hiện không khả dụng, không cần triển khai T03 trong T02. |
| D03 — Backend: tài liệu contract/dữ liệu/RLS | T02_BACKEND_REPORT.md dòng 120–135 dùng constant EXTRA_MOVIE_ID="movie_id", khớp MovieDetailActivity.java dòng 24 và HomeActivity.java dòng 173–174; dòng 146–148 bỏ thể loại tượng trưng; dòng 47–48 phân biệt client filter với RLS. | **CLOSED.** Ba nội dung bàn giao đã được đồng bộ. |
| D04 — Android: mức độ xác nhận báo cáo | Báo cáo Android dòng 43–51 giới hạn kết luận ở kiểm định tĩnh và đề nghị LOGIC_APPROVED_PENDING_BUILD; không tuyên bố build/API/device đã pass. Báo cáo Backend dòng 155–172 cũng tách static review và phần runtime chưa chạy. | **CLOSED trong phạm vi re-review.** “0 lỗi/100%” trong báo cáo Android được hiểu là tự đánh giá static của Agent, không phải bảo đảm toàn project không lỗi. Quyết định reviewer chỉ áp dụng D01–D04. |

Không còn lỗi logic rõ ràng cần trả lại Agent trong phạm vi bốn vấn đề này.

Góp ý câu chữ không chặn D01: activity_movie_detail.xml dòng 412 vẫn dùng
movie_empty, có nội dung “Hiện chưa có phim được công bố” (movie_frontend_strings.xml
dòng 4). Câu “Không tìm thấy phim yêu cầu” sẽ chính xác hơn cho Detail; việc này
không làm sai logic tách empty/error và không chặn duyệt logic lần này.

### Trạng thái kiểm thử và quyền chuyển tiếp

- Build/compile, Unit Test, Emulator: **NOT RUN** trong re-review này; chưa xác nhận build T02.
- Supabase thật, Storage/RLS và tương tác trên thiết bị: **RUNTIME_NOT_TESTED**.
  Không suy diễn có dữ liệu phim thật hoặc API đã hoạt động thành công.
- Không dùng kết quả build/test T01 trước đây để xác nhận T02.
- **Cho phép chuyển sang T03 — Ngày chiếu và suất chiếu**, theo chỉ đạo mới của
  người dùng, với T02 ở trạng thái LOGIC_APPROVED_PENDING_BUILD.
  Đây là cho phép tiếp tục phát triển, chưa phải nghiệm thu runtime T02.
- T03 tiếp tục dùng dữ liệu Supabase thật theo brief; khi thiếu dữ liệu thì ghi
  RUNTIME_NOT_TESTED, không dùng dữ liệu giả để tuyên bố API đã pass.
- Chỉ cập nhật file review này, không sửa PLAN hoặc tự khởi chạy/giao việc cho Agent.

---

## Lịch sử review trước re-review — giữ làm căn cứ, không phải trạng thái hiện tại

Phần dưới ghi lại findings và quyết định **CHANGES_REQUESTED ở lần trước**.
D01–D04 đã được đóng theo bảng re-review phía trên; những mô tả “hiện tại” hoặc
“còn mở” bên dưới được hiểu tại thời điểm review cũ. Quyền chuyển sang T03 và
quyết định hiện hành tuân theo phần đầu tài liệu.

Theo yêu cầu người dùng, lượt này **chỉ đọc source/tài liệu và đối chiếu tĩnh**;
không chạy Gradle, unit test, instrumentation, Emulator, APK hoặc request API.
Chỉ tạo báo cáo này; không sửa code, PLAN hay báo cáo của hai Agent.

## 1. Phạm vi đã đọc và giới hạn

- PLAN, brief `tasks/T02-MOVIE-DETAIL.md`, báo cáo T02 Android mới nhất và Backend,
  CHANGELOG, quyết định review T01 hiện có.
- MovieDetailActivity/ViewModel, XML Detail, Home entry point, Manifest,
  PosterUrlResolver, Movie, MovieApi, MovieRepository và resources liên quan.
- Đối chiếu ID, kiểu View và resource tham chiếu bằng đọc/parse file; đây không
  phải kết quả compile hoặc runtime test.
- Workspace hiện không có `.git`; không có Git diff để quy chính xác tác giả
  hay chứng minh không sửa chồng. Nhận xét dựa trên nội dung file đang có.
- Không xác minh lại schema/RLS live, Storage hoặc phim thật. Báo cáo Backend
  đối chiếu schema SQL không chứng minh cấu hình cloud hiện tại giống file SQL.

## 2. Các nhận xét cũ đã được xử lý

| Nội dung | Kết quả từ source hiện tại |
| --- | --- |
| Trùng `tag_now_showing` | Đã bỏ khỏi movie_frontend_strings.xml; chỉ còn định nghĩa trong strings.xml ở nhóm values mặc định đã đối chiếu. |
| Teaser “4 suất chiếu” và nhãn “2D Phụ đề” | bindMovieData() dòng 181–187 ẩn cả hai khi nhận Movie. Không tiếp tục coi nội dung template đó là dữ liệu giả đang được cố ý hiển thị sau binding. |
| `PUBLISHED` bị gán “Đang chiếu” | Dòng 169–178 đã dùng “Đã công bố”. |
| Giá trị dự phòng P/Tiếng Việt/Cinema/ngày khởi chiếu | Các View đã được ẩn khi dữ liệu null/rỗng; không tự gán những giá trị này nữa. |
| Recreate Activity gọi lại cùng ID | ViewModel dòng 38–45 giữ dữ liệu đã có hoặc request đang chạy cho cùng ID. Retry vẫn tải lại chủ động; onCleared hủy request. Đạt về logic source cho hai trường hợp này, chưa kiểm tra trên device. |
| Thông báo lịch chiếu nhầm thành màn Detail chưa tồn tại | Đã đổi nội dung sang lịch chiếu chưa khả dụng; còn điểm D02 bên dưới. |
| HTTP 404 | ViewModel đã nhận diện riêng, nhưng tích hợp state với Activity còn D01. |

**Quy ước template theo yêu cầu người dùng:** dữ liệu mẫu trong XML được chấp
nhận nếu được Java ghi đè/ẩn trước khi hiển thị nội dung thật. Không yêu cầu xóa
hàng loạt template hoặc bắt buộc chuyển toàn bộ sang tools:text. Có thể dùng
tools:text như cải tiến tùy chọn; không coi đó là điều kiện nghiệm thu riêng.

## 3. Findings còn mở — phân công đúng owner

### D01 — P2 — Empty state chưa khớp giữa ViewModel và Activity

- `ui/moviedetail/MovieDetailViewModel.java` dòng **85–88**:
  HTTP 404 đặt đồng thời `errorMessage="Không tìm thấy phim yêu cầu."` và
  `emptyState=true`. Nhánh success nhưng data null ở dòng 80–83 cũng có cách đặt tương tự.
- `ui/moviedetail/MovieDetailActivity.java` dòng **203–210**:
  `tvDetailEmpty` chỉ hiện khi `error == null && empty`; bởi vậy nhánh 404 hiện
  `detailErrorContainer`/retry, còn `tvDetailEmpty` vẫn bị ẩn.
- Không phải crash hay mất thông báo: người dùng vẫn thấy thông báo không tìm thấy.
  Vấn đề là empty state riêng được khai báo nhưng không được dùng cho nhánh cần nó,
  chưa khớp contract Backend và báo cáo Android về việc tách empty/error.
- **Owner Android:** thống nhất state cho not-found và error; đảm bảo 404 hiện thông
  tin không tìm thấy phù hợp, lỗi mạng/HTTP khác hiện error/retry. Nếu giữ retry cho
  not-found thì bố trí rõ, không để điều kiện hiển thị triệt tiêu empty View.
  Chuỗi `movie_empty` hiện là thông báo danh sách Home; nếu dùng ở Detail cần nội dung
  phù hợp với một phim đang được yêu cầu.

### D02 — P2 — Nút lịch chiếu vẫn có hành vi không khớp brief

- `MovieDetailActivity.java` dòng **103–112** vẫn gắn click cho nút và Toast
  “Tính năng xem lịch chiếu chưa khả dụng trong T02.”
- `activity_movie_detail.xml` dòng **378–389** chưa đặt disabled cho nút;
  source Activity cũng chưa vô hiệu hóa nó.
- Brief yêu cầu nút chưa có đích phải không khả dụng và có giải thích. Không có
  Intent tới class thiếu là đúng, nhưng enabled + Toast chưa đáp ứng đầy đủ yêu cầu.
- **Owner Android:** thể hiện trạng thái chưa khả dụng và giải thích rõ trên UI;
  bỏ tên task nội bộ “T02” khỏi thông báo cho người dùng, đưa chuỗi ra resource.
  Không triển khai Showtimes thay T03 trong bản sửa này.

### D03 — Tài liệu Backend chưa đồng bộ contract và quy tắc dữ liệu

- `T02_BACKEND_REPORT.md` dòng **120–124** hướng dẫn literal extra
  `"EXTRA_MOVIE_ID"`; constant đang dùng thực tế là
  `MovieDetailActivity.EXTRA_MOVIE_ID = "movie_id"` (Activity dòng 25).
  Home và Detail hiện cùng dùng constant nên **không có lỗi truyền ID hiện tại**,
  nhưng agent sau làm theo ví dụ báo cáo có thể truyền sai key.
- Dòng **132–133** vẫn đề xuất thể loại tượng trưng. Điều này không đúng brief;
  khi chưa có API thể loại, nên ẩn hoặc thể hiện chưa có thông tin.
- Dòng **45** mô tả filter PUBLISHED như cơ chế ngăn rò rỉ: filter chỉ giới hạn
  request này, không thay quyền/RLS phía Supabase. Chưa có evidence RLS live.
- **Owner Backend:** sửa hướng dẫn theo constant thực tế; bỏ đề xuất thể loại
  tượng trưng, làm rõ giới hạn client filter. Không cần sửa Repository chỉ để tạo diff.

### D04 — Báo cáo Android kết luận vượt mức đã xác minh

- `T02_ANDROID_REPORT.md` mục 3 ghi “Không có (0 lỗi)” và cả sáu điểm đã xử lý
  triệt để, trong khi D01/D02 còn mở và báo cáo không có output build/API/device.
- **Owner Android:** cập nhật trạng thái thành đã triển khai/chờ xác minh, nêu những
  nhánh đã review source và những nhánh chưa chạy. Việc không chạy trong lượt review
  này là yêu cầu của người dùng, không phải bằng chứng build thất bại.

## 4. Kết quả review từng Agent và tích hợp

**Android/UI:** đúng hướng Java/XML + MVVM, tái sử dụng Repository và helper ảnh;
không thấy đưa network logic hoặc schema mutation vào Activity Detail. Home dòng
171–175 mở Detail bằng cùng constant; Manifest khai báo Detail không exported.
Back gọi finish(), không tạo lại Home. Cần sửa D01/D02/D04 trước khi duyệt source.

**Backend/Data Layer:** getMovieById kiểm tra UUID, gọi GET movies với
`id=eq.<UUID>`, chỉ chọn PUBLISHED; mảng rỗng được đổi thành 404. Request dùng enqueue,
có xử lý HTTP/JSON/network và bỏ callback request đã cancel. Hợp đồng có thể tái sử
dụng; chưa thấy cần viết lại. Cần sửa D03 trong tài liệu; chưa chứng minh API/RLS thật.

**Resource và lifecycle:** các ID Activity Detail tham chiếu đều có trong layout;
Button/MaterialButton/AppCompatButton và ImageView/TextView khớp kiểu nhận tương ứng.
Không thấy thiếu string/drawable mà Activity Detail trực tiếp tham chiếu trong các
file đã đối chiếu. Resolver dùng BuildConfig URL, bucket movie-posters, hỗ trợ HTTPS
và Glide có placeholder/error/fallback. Không coi đối chiếu này thay cho AAPT/build.

**Ownership:** HomeActivity, Manifest, PosterUrlResolver và strings là điểm chung.
Chưa có bản ghi nhận/trả quyền rõ trong các tài liệu đã đọc; owner cần bổ sung lúc
bàn giao. Không đủ Git history để kết luận hai Agent chưa từng ghi đè file nhau.

**Góp ý không chặn:** `tv_chip_genre` hiện hiển thị country_code; tên biến không còn
phản ánh ý nghĩa dữ liệu, nên làm rõ nhãn khi cải thiện UI. Ngày khởi chiếu hiện ISO
raw; có thể định dạng thân thiện sau. Không bắt buộc thêm API join thể loại hoặc
trailer/backdrop chỉ để mở rộng T02.

## 5. Build/test và gate nghiệm thu

| Hạng mục | Trạng thái trong lượt này |
| --- | --- |
| Đọc source, đối chiếu ID/resource/contract | Đã thực hiện; kết quả như trên. |
| Build / Gradle Sync / unit test / lint | **NOT RUN**, theo yêu cầu không chạy thử. Không xác nhận build T02 thành công hoặc thất bại. |
| Emulator, Home → Detail, rotate/back/null/error thực tế | **NOT RUN**. |
| Supabase GET phim PUBLISHED thật, Storage, RLS | **NOT RUN**; chưa có evidence nghiệm thu trong hai báo cáo T02 đã đọc. |
| Gate T01 / T00 | Tài liệu đang có vẫn để T02 chờ gate; T01_REVIEW là CHANGES_REQUESTED. Không tự thay trạng thái các task trong lượt này. |

Không dùng kết quả 26 test/build T01 trước đó để nghiệm thu source T02 mới.
Không yêu cầu chạy bổ sung ngay trong lượt này. Khi được phép kiểm thử hoặc nhận
evidence từ owner, mới đối chiếu tiếp tiêu chí build, phim thật và Storage của brief.

## 6. Kết luận bàn giao

**Sẵn sàng cho Static Code Review: CÓ — và lượt review này đã hoàn tất.**

**Đạt chuẩn để APPROVED toàn bộ T02: CHƯA.** Android xử lý D01/D02 và đồng bộ D04;
Backend xử lý D03. Gửi lại source/report để review tĩnh tiếp. Build/device/API và
gate T00/T01 vẫn phải ghi là chờ xác minh, không suy diễn thành PASS.

Không tự mở triển khai T03 hoặc thay đổi PLAN từ báo cáo này. Việc xem bộ UI là
template đã được tôn trọng; các yêu cầu sửa còn lại tập trung vào logic state,
hành vi nút và tính chính xác của tài liệu bàn giao.
