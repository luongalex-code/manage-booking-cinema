# T04 — Static Code Review / Re-review P01–P09

Ngày cập nhật: **23/10/2026 (Asia/Bangkok)**.

**Quyết định hiện tại: LOGIC_APPROVED_PENDING_BUILD.** Q07/P07 đã được xử lý;
P01–P06/P08/P09 giữ CLOSED. **Cho phép triển khai T05.**
**RUNTIME_NOT_TESTED** cho API, dữ liệu Supabase, RLS live và hành vi trên thiết bị.

## Kết luận cuối hiện hành — chỉ Q07/P07

Ngày đối chiếu: **23/10/2026 (Asia/Bangkok)**. Chỉ kiểm tra đường Hủy, render View
Mode và ảnh hưởng trực tiếp đến Save/Cancel/Profile state. Không review lại các
finding đã đóng hoặc toàn project. Không Build, Emulator, Unit Test, API hay sửa source.

| Nội dung xác minh | Evidence source hiện tại | Kết quả |
| --- | --- | --- |
| Hủy xóa lỗi cũ | ProfileActivity.java dòng **169–172** gọi clearMessages(), bind lại Profile đã lưu, rồi setEditingMode(false). ProfileViewModel.java dòng **105–108** đặt errorMessage/successMessage về null. Cả hai đường Hủy ở Activity dòng **118–134** đều dùng cancelEditing(). | **Đạt về logic source.** |
| Render đúng View Mode | Observer isEditing ở Activity dòng **178** gọi applyEditMode; dòng **249–260** cập nhật input/button và gọi renderState() sau khi cập nhật isEditing. | **Đạt.** Không còn chỉ đổi button mà bỏ render error/cards. |
| Activity được tạo lại sau Hủy | Lỗi đã được xóa trong ViewModel và mode=false; renderState dòng **273–284** không còn showError do lỗi sửa cũ. Khi Profile đã tải, loading=false và empty=false, card được hiện. | **Đạt theo đường đi state**, chưa chạy recreate trên thiết bị. |
| Save/Cancel/Profile state | Guard saving ở Activity dòng **120, 132, 139** và ViewModel dòng **49–51, 66–67** vẫn giữ. Hủy không thay object Profile đã lưu. Save vẫn validate và gọi updateCurrentProfile, bind response server rồi tắt editing ở ViewModel dòng **85–100**. | Không thấy lỗi tích hợp trực tiếp mới từ bản sửa Q07. |

**Q07/P07: CLOSED. Không còn lỗi logic cụ thể trong phạm vi kiểm tra lần này.**
Kết luận **LOGIC_APPROVED_PENDING_BUILD** thay thế CHANGES_REQUESTED của các vòng
trước; **cho phép tiếp tục T05**. Không tự giao Agent, triển khai T05 hoặc sửa PLAN.

Giữ **RUNTIME_NOT_TESTED** cho thao tác thực tế, Activity recreate và Supabase/RLS.
Build/Emulator/Unit Test/API đều **NOT RUN**. Duyệt logic không đồng nghĩa build
hoặc kiểm thử runtime đã thành công. Không yêu cầu dữ liệu mẫu Supabase.

---

## Lịch sử trước quyết định LOGIC_APPROVED_PENDING_BUILD

Các finding OPEN và quyết định CHANGES_REQUESTED bên dưới là lịch sử, đã được
thay thế bởi kết luận trên; không dùng chúng để mở lại Q07 hoặc các phần đã CLOSED.

## Re-review hiện hành — chỉ P01–P09 và ảnh hưởng tích hợp trực tiếp

Đã đọc hai báo cáo T04 cập nhật và source thực tế tại các điểm liên quan.
Không review lại toàn T01–T03; không chạy Build, Emulator, Unit Test, API hoặc
thực thi thử serializer. Không sửa source/PLAN, chỉ cập nhật báo cáo này.
**Bảng sau thay thế trạng thái findings ở lần review cũ phía dưới.**

| Finding | Trạng thái | Evidence source hiện tại |
| --- | --- | --- |
| P01 — Contract/model | **CLOSED** | Activity và ViewModel dùng Profile; ViewModel dòng 32–33 giữ Call<List<Profile>>, dòng 85/116 gọi updateCurrentProfile/getCurrentProfile và dòng 183–187 khởi tạo constructor ba thành phần đúng. Save bind đối tượng server trả về dòng 88–96. UserProfile.java đã được bỏ, không còn tham chiếu trong source Java đã tìm. |
| P02 — ErrorType.AUTH | **CLOSED** | ProfileRepository dùng HTTP với status 401/403 ở dòng 97–118 và 177–215. Không còn ErrorType.AUTH; enum nền tảng không cần thay đổi. |
| P03 — Home → Profile | **CLOSED** | HomeActivity dòng 93–99 mở ProfileActivity khi chọn nav_profile; không còn dialog logout ở handler. Manifest có ProfileActivity; Profile → Home vẫn CLEAR_TOP/SINGLE_TOP, logout về Login clear task. |
| P04 — action_edit trùng | **CLOSED** | Đối chiếu values mặc định chỉ còn một định nghĩa action_edit trong strings.xml. Không thấy ID Profile thiếu khi đối chiếu XML và menu. Không thay thế kết quả AAPT/build. |
| P05 — Clear phone | **CLOSED về serialization/response logic** | ProfileUpdateRequest dòng 27 gắn JsonAdapter; Adapter.write dòng 63–84 bật serializeNulls riêng lúc ghi phone_e164, ghi null tường minh và bỏ avatar_path null, khôi phục cấu hình writer trong finally. Repository dòng 190–199 normalize phone rồi PATCH return=representation; ViewModel bind Profile response. ApiClient vẫn Gson mặc định, không bật serializeNulls toàn cục. |
| P06 — 401/403 và logout khi lỗi | **CLOSED** | ViewModel dòng 97–100, 130–144 phát authExpired cho 401, còn 403/lỗi quyền hiển thị error. Activity dòng 206–210 quan sát authExpired, mở Login; dòng 264–280 giữ scroll/logout và chỉ ẩn card khi dữ liệu lỗi/rỗng. Không tự clear session hoặc ép login cho mọi 403. |
| P07 — Edit/cancel/save state | **PARTIALLY FIXED / OPEN** | Hai đường Hủy dùng cancelEditing(), saving chặn đổi mode, isEditing chuyển vào ViewModel. Nhưng errorMessage của lần sửa thất bại không được clear khi Hủy và render không phản ứng với đổi edit mode; chi tiết Q07. |
| P08 — Role Call lifecycle | **CLOSED** | getCurrentProfile dòng 91–150 trả một Call profiles, không chờ role. fetchCurrentUserRole dòng 252–301 độc lập, trả Call riêng, kiểm tra request.isCanceled và đóng errorBody khi lỗi; không che 401/403 bằng success. Luồng Profile hiện không gọi role. |
| P09 — VIP/dữ liệu tài khoản giả | **CLOSED trong phạm vi đã báo** | tv_membership_badge đã GONE trong XML và Activity dòng 110; tên/phone/email mẫu chuyển sang tools:text. Activity dòng 221–244 bind Profile/Session email chỉ đọc, không dùng “Tài khoản cá nhân” làm email giả. Cards được ẩn khi không có Profile ở dòng 278–280. |

### Q07 / P07 — Lỗi của thao tác sửa vẫn tồn tại sau khi Hủy

**Owner cần sửa: Android Studio Agent. Mức độ: P2.**

File/đoạn liên quan:

- `ui/profile/ProfileViewModel.java` dòng **69–77** và **99–100** đặt
  errorMessage cho validation hoặc save thất bại; dòng **105–108** có clearMessages().
- `ui/profile/ProfileActivity.java` dòng **168–170** cancelEditing() chỉ bind lại
  Profile rồi setEditingMode(false), chưa clear lỗi của lần sửa.
- Observer edit mode ở dòng **176** chỉ gọi applyEditMode; phương thức này dòng
  **247–257** đổi trạng thái input/button nhưng không render lại error/cards.
- renderState dòng **269–280** dùng errorMessage và isEditing để quyết định
  showError/showCards; error còn lại được ViewModel giữ qua Activity recreate.

Đường đi suy luận từ source, **chưa chạy trên thiết bị**:

1. Tải hồ sơ thành công, bật sửa, nhập phone sai chuẩn rồi bấm Lưu.
2. ViewModel giữ errorMessage; Activity hiện Toast khi editing. Người dùng bấm Hủy.
3. Dữ liệu được khôi phục và mode về false, nhưng lỗi validation cũ vẫn ở ViewModel.
4. Khi Activity được tạo lại, observer error/loading gọi renderState với
   error != null, isEditing=false và Profile vẫn có: hiện khung lỗi, ẩn hai card.
   loadProfile() không tải lại vì đã có Profile, nên lỗi cũ không được tự xóa.

Đây là lỗi tích hợp của cancel/edit/error state đã nằm trong P07, không phải yêu
cầu mở rộng chức năng. **Yêu cầu tối thiểu:** Hủy phải xóa lỗi của thao tác sửa và
render nhất quán theo mode mới; giữ nguyên dữ liệu Profile đã lưu, validation,
cơ chế khóa khi saving và hai đường Hủy đã được thống nhất. Không cần refactor
Repository hoặc thêm framework quản lý state.

### Navigation, quyền và phạm vi trực tiếp sau sửa

- Home → Profile đã nối đúng về source; Profile → Home và logout tiếp tục dùng
  route/class thật. Logout UI vẫn tái sử dụng LoginViewModel/AuthRepository;
  không bắt buộc đổi sang ProfileRepository.logout chỉ vì Repository có wrapper.
- Backend tiếp tục lấy sub/email từ session, kiểm tra token còn hạn và filter
  user_id theo phiên. Không nhận user ID từ Intent để thay quyền. 401 và 403 được
  phân biệt; RLS live chưa được kiểm chứng, không kết luận quyền A/B đã pass.
- PATCH chỉ chứa các trường Profile được phép, không thêm ghi role/email/user_id;
  sửa serializer cục bộ tránh tác động cấu hình Gson của T01–T03.
- ID Activity mới, cards/badge và menu đã đối chiếu khớp. Không review lại logic
  Movie/Showtime hoặc tuyên bố toàn project đã compile từ các kiểm tra này.
- Android report mô tả phần lớn bản sửa đúng source, nhưng câu “hoàn tất 100%”
  cần giới hạn bởi Q07. Backend report mô tả contract và clear-phone adapter khớp
  source; những tuyên bố về serialization ở đây mới là phân tích source, chưa phải
  JSON/API đã được chạy thử trong lượt reviewer này.

### Kết luận bàn giao hiện tại

**CHANGES_REQUESTED — còn Q07/P07 thuộc Android.** Backend P01/P02/P05/P08 và
phần phối hợp 401/403 đã đạt về logic trong phạm vi đối chiếu; không yêu cầu sửa
lại các phần đã đóng. Sau khi Android sửa cancel/error state, chỉ cần re-review
Q07 và ảnh hưởng trực tiếp.

**RUNTIME_NOT_TESTED** cho lưu/clear phone thật, logout thực tế, UI recreate,
Supabase/RLS và negative test A/B. Build/Emulator/Unit Test/API đều **NOT RUN**.
Không yêu cầu dữ liệu mẫu; thiếu dữ liệu hoặc chưa chạy runtime không phải lý do
giữ CHANGES_REQUESTED. Quyết định dựa trên đường đi state cụ thể ở Q07.

---

## Lịch sử review đầu tiên — không phải trạng thái hiện hành

Phần dưới giữ làm căn cứ của P01–P09. Các mô tả lỗi và số dòng thuộc source cũ;
những finding đã CLOSED trong bảng trên không bị mở lại bởi nội dung lịch sử.

Chỉ đọc brief T04, hai báo cáo T04 và source liên quan Profile/Auth/session,
Home navigation, Manifest, XML/resources. Đối chiếu schema SQL tham chiếu tại
`C:\Class\App Mobile\cineapp_supabase_schema.sql` cho profiles/grants/RLS.
Không chạy Build, Gradle, Emulator, Unit Test hoặc API. Không sửa source/PLAN;
chỉ tạo báo cáo này, không tự giao Agent.

## 1. Findings và owner cần sửa

### P01 — P1 — Activity/ViewModel và Repository dùng hai contract khác nhau

- `ui/profile/ProfileViewModel.java` dòng **9, 21, 28–29, 72, 102, 161** dùng
  UserProfile, Call<List<UserProfile>>, Call<Void>, repository.updateProfile(),
  repository.getProfile() và constructor ProfileRepository(api, session).
- Repository thực tế chỉ có constructor **(api, session, authRepository)** hoặc
  **(Context)** (`ProfileRepository.java` dòng **41–53**), và các phương thức
  **getCurrentProfile()/updateCurrentProfile()** dòng **80, 155**, trả
  Call<List<Profile>> / callback ApiResult<Profile>.
- `ProfileActivity.java` dòng **17, 189** cũng bind UserProfile, không phải Profile.
- `model/UserProfile.java` dòng **6–7** map `id`, trong khi schema/API dùng
  **user_id**. Đây là model trùng trách nhiệm và sai khóa nếu tiếp tục sử dụng nó.
- **Owner Android**, phối hợp **Backend/Antigravity:** chọn một contract/model
  thống nhất, ưu tiên dùng API Backend đã có; cập nhật Activity, ViewModel,
  Factory và kiểu Call/callback cùng lúc. Không nhân bản thêm Repository/client.
  Khi save thành công, bind Profile thật từ response, tránh tự gán phone raw
  từ input ở ViewModel dòng **76–80** dù Backend đã chuẩn hóa sang E.164.
- Đây là lỗi symbol/type/constructor xác định từ đọc source, không phải kết quả build.

### P02 — P1 — Backend tham chiếu ErrorType.AUTH không tồn tại

- `data/ApiResult.java` dòng **4** chỉ có HTTP, NETWORK, TIMEOUT, PARSE,
  VALIDATION, UNKNOWN.
- `repository/ProfileRepository.java` dòng **87, 101, 163, 194** dùng
  ApiResult.ErrorType.AUTH; báo cáo Backend cũng hướng dẫn frontend dùng enum này.
- **Owner Backend/Antigravity:** thống nhất phân loại lỗi với nền tảng hiện tại.
  Có thể dùng HTTP status hiện có; nếu cần bổ sung enum chung phải qua ownership,
  đánh giá caller T01–T03. Không báo nền tảng đã hỗ trợ AUTH khi chưa có source tương ứng.

### P03 — P1 — Tab Tài khoản chưa mở Profile như báo cáo

- `ui/home/HomeActivity.java` dòng **83–104** vẫn mở MaterialAlertDialogBuilder
  xác nhận logout khi chọn nav_profile. Không có Intent tới ProfileActivity ở handler này.
- Manifest dòng **32–33** đã khai báo ProfileActivity, nhưng khai báo không tự
  tạo đường vào từ Home. Source không khớp báo cáo Android mục navigation.
- **Owner Android:** thay đúng hành vi tab Home → Profile; giữ Back/Profile → Home
  phù hợp, không mở Activity chưa có. Đọc lại shared file trước khi sửa để giữ
  luồng Movie Detail/Showtimes hiện có.

### P04 — P1 — Resource action_edit bị định nghĩa hai lần

- `res/values/strings.xml` dòng **129** và
  `res/values/movie_frontend_strings.xml` đều khai báo string **action_edit**
  trong cùng cấu hình values mặc định.
- **Owner Android/UI:** tái sử dụng một định nghĩa, không ghi đè nguyên file resource.
  Đây là xung đột resource từ source; chưa chạy AAPT/build để báo lỗi runtime/compiler thực tế.

### P05 — P2 — Không thể xóa số điện thoại đã lưu bằng input rỗng

- `Profile.normalizePhoneE164()` dòng **152–155** trả null cho input trống.
- `ProfileRepository.java` dòng **176–184** đưa null vào ProfileUpdateRequest.of().
- `ProfileUpdateRequest.java` dòng **16–17, 28–29** giữ phoneE164=null;
  `ApiClient.java` dòng **45–46** dùng GsonConverterFactory.create() mặc định,
  không cấu hình serializeNulls hoặc serializer riêng cho request này.
- Gson mặc định bỏ field null, nên PATCH không chứa phone_e164, PostgREST giữ
  số cũ. Sau khi nối contract, nếu UI vẫn tự gán phone rỗng rồi báo thành công như
  ViewModel hiện tại thì giao diện và dữ liệu server còn lệch nhau.
- **Owner Backend/Antigravity:** biểu diễn rõ thao tác clear phone bằng JSON null
  ở chính request Profile. Không bật serializeNulls toàn ApiClient một cách mù:
  DTO còn avatar_path=null, có thể xóa avatar dù người dùng chỉ sửa tên/phone.
  **Android:** dùng dữ liệu đã cập nhật do server trả về như P01.

### P06 — P2 — Auth failure không được UI xử lý; logout biến mất khi profile lỗi/rỗng

- `ProfileRepository.java` có trả 401/403 nhưng `ProfileViewModel.java` dòng
  **85–87, 114–120** chỉ giữ message, không chuyển trạng thái auth để Activity xử lý.
- `ProfileActivity.java` dòng **247–253** chỉ phát hiện token hết hạn cục bộ lúc
  onCreate/onStart. Nếu server trả 401 trong lúc Activity đang mở thì không có
  đường xử lý phiên tương ứng. 403 quyền/RLS phải được phân biệt với phiên hết hạn,
  không tự xóa phiên hay ép đăng nhập lại cho mọi lỗi quyền.
- `renderState()` dòng **228–238** ẩn scroll_profile khi load lỗi/empty; btn_logout
  nằm bên trong scroll ở XML dòng **357–365**, nên người dùng không dùng được nút
  logout trên Profile khi hồ sơ thiếu hoặc quyền đọc bị chặn.
- **Owner Android**, phối hợp Backend theo P02: thêm cách nhận 401/phiên hết hạn,
  dùng luồng Auth có sẵn; giữ logout truy cập được khi profile lỗi/rỗng. Không cần
  viết lại refresh/auth module hay thay RLS.

### P07 — P2 — Chế độ sửa/Hủy chưa nhất quán với dữ liệu và saving state

- `ProfileActivity.java` dòng **109–110** chỉ đảo isEditing qua setEditMode;
  nhãn đổi thành “Hủy” ở dòng **218**, nhưng bấm nhãn này không bind lại dữ liệu
  đã lưu như nút Cancel riêng ở dòng **113–117**. Các giá trị chưa lưu có thể còn
  hiển thị dưới dạng read-only sau “Hủy”.
- Saving observer dòng **165–170** disable input, nhưng tvToggleEdit vẫn bấm được;
  setEditMode dòng **211–218** có thể bật lại input mà không xét savingState.
- isEditing chỉ là field Activity (dòng **49**), không được khôi phục khi recreate;
  cần quy tắc giữ hoặc bỏ draft rõ ràng, tránh mode và text đang sửa không khớp.
- **Owner Android:** thống nhất hai đường Hủy (restore draft từ profile đã lưu),
  chặn đổi mode khi save đang chạy và giữ trạng thái edit/draft phù hợp lifecycle.
  Không cần thêm design pattern/tầng trung gian mới.

### P08 — P2 — Call lấy role không nằm trong lifecycle Call được trả về

- `ProfileRepository.java` dòng **121–137** chờ fetchUserRoleAndDeliver mới
  trả kết quả, nhưng Call mà caller giữ chỉ là GET profiles.
- Dòng **254–272** tạo GET user_roles không giữ handle, không kiểm tra cancel
  của request gốc; callback vẫn deliver success nếu request role lỗi hoặc gốc đã hủy.
  Error body của role HTTP failure cũng chưa được đóng ở nhánh này.
- **Owner Backend/Antigravity:** bảo đảm cancellation của thao tác load bao phủ
  bước role hoặc bỏ phụ thuộc role nếu không cần cho phạm vi UI; không để caller
  nghĩ hủy Call gốc đã hủy cả chuỗi. Optional role failure có thể fallback nhưng
  cần phân biệt với auth failure, không che 401 của bước role như success vô điều kiện.

### P09 — P2 — Badge VIP vẫn là dữ liệu khẳng định, chưa bind nguồn thật

- `activity_profile.xml` dòng **138** luôn dùng membership_vip;
  `strings.xml` dòng **127** là “Thành viên VIP”. ProfileActivity.bindProfile dòng
  **189–208** không cập nhật/ẩn badge này.
- Đây không phải template tên/phone đã được bind đè: badge vẫn có thể hiện với
  mọi user. Role CUSTOMER/ADMIN/STAFF cũng không chứng minh quyền lợi VIP.
- Email UI dùng UserProfile chưa được enrichment của Backend; fallback
  “Tài khoản cá nhân” ở Activity dòng **201–208** không phải email thật. Nối P01
  phải dùng email Auth chỉ đọc từ Profile/session, không thêm email vào bảng profiles.
- **Owner Android:** ẩn hoặc bind đúng thông tin có nguồn; không suy VIP từ role.
  Avatar mặc định có thể giữ nếu chưa có cấu hình Storage avatar; không mở rộng upload.

## 2. Các yêu cầu đã đối chiếu

| Yêu cầu | Nhận xét |
| --- | --- |
| Activity → ViewModel → Repository → Supabase | **Chưa khớp** do P01/P02; không thể nghiệm thu chuỗi tích hợp chỉ từ hai báo cáo. |
| Đúng tài khoản | Backend lấy sub từ SessionManager, lọc user_id=eq.<sub>, không lấy userId từ Intent. ApiClient thêm JWT hiện tại. Hướng thiết kế đúng; RLS server mới là ranh giới quyền. Không có cú pháp REST eq.auth.uid() như mô tả báo cáo Android; auth.uid() nằm trong policy SQL. |
| Model và schema | Profile map user_id đúng, UserProfile map id sai/trùng. Schema tham chiếu có phone nullable, tên tối đa 120; cấm tên trống ở client là validation sản phẩm, không phải ràng buộc NOT NULL buộc chuỗi khác rỗng trong SQL. |
| Quyền sửa | PATCH filter theo sub; DTO không có user_id/role/email và giới hạn full_name/phone/avatar. Không thấy endpoint ghi user_roles. Không thấy upload ảnh, thay email/password hoặc schema mutation trong source T04 đã đọc. |
| Validation | Backend giới hạn tên, normalize phone VN và regex E.164 trước PATCH. Cần P05 cho xóa phone. ViewModel hiện mới kiểm tra tên; phải dùng contract Backend, không tạo đường cập nhật khác bỏ qua validation phone. |
| XML ID/cast | ID ProfileActivity tìm có trong XML; nav_home/nav_profile nằm trong bottom_nav_menu. Button/AppCompatButton/MaterialButton, EditText và TextView tương ứng khớp cast. P04 là resource trùng, không phải thiếu ID. |
| Navigation/logout | Profile → Home dùng CLEAR_TOP/SINGLE_TOP, Manifest có Profile không exported; Home → Profile còn P03. Logout tái sử dụng LoginViewModel/AuthRepository, cuối cùng clearSession và mở Login với NEW_TASK/CLEAR_TASK. Thông báo có phân biệt remote revoke chưa xác nhận khi offline. P06 còn giới hạn đường truy cập nút. |
| Session/JWT | Session vẫn AES-GCM/AndroidKeyStore/AtomicFile; getters sub/email mới chỉ decode claim, không thay xác minh chữ ký. Repository kiểm tra access token còn hạn trước request; RLS vẫn phải kiểm chứng trên server. Không thấy log token/password trong phần Profile/session đọc. |
| Loading/error/null | Có LiveData và cancel Call khi onCleared, empty/404 riêng; P06/P07/P08 còn mở. Không kết luận “đã xử lý đầy đủ” khi các nhánh auth/save/lifecycle còn thiếu. |

## 3. Phạm vi, ownership và ảnh hưởng T01–T03

- Hai báo cáo cùng nhận tạo Model/API/Repository nhưng dùng model/chữ ký khác nhau;
  source có Profile lẫn UserProfile. Đây là xung đột contract thực tế, chưa đủ Git
  history để kết luận Agent nào ghi đè file nào.
- Workspace hiện không có .git nên không có diff/commit kiểm chứng toàn bộ phạm vi.
  Không tuyên bố toàn project không bị sửa ngoài phạm vi từ lần đọc module này.
- SessionManager thêm getUserId/getUserEmail là thay đổi liên quan trực tiếp T04;
  không thấy thay cấu trúc mã hóa/lưu/xóa phiên trong source đã đọc. ApiClient
  vẫn dùng cơ chế URL/key/JWT có sẵn, không cần sửa toàn cục để giải quyết P05.
- Home/Manifest/resources là file chung. P03 chưa tích hợp, P04 và P02 có thể
  cản app chung compile/link; vì vậy chưa thể nói T01–T03 không bị ảnh hưởng.
  Không dùng các lỗi này để mở lại logic Movie/Showtime đã được duyệt trước đó.
- UserRole chỉ đọc không phải tính năng Admin ghi quyền; không gán đây là mở rộng
  Admin CRUD. Cần tránh kéo role fetch thành điều kiện làm hỏng load Profile như P08.
- Owner đề nghị: Backend giữ Profile DTO/API/Repository/session; Android giữ
  Activity/ViewModel/XML và navigation. Shared enum/resources/Manifest/Home cần
  bàn giao lượt sửa rõ ràng, cập nhật cả hai báo cáo theo contract đã thống nhất.

## 4. Kết luận và điều kiện review lại

**CHANGES_REQUESTED.** Android xử lý P01/P03/P04/P06/P07/P09 và bind response save;
Backend xử lý P02/P05/P08, phối hợp P01/P06. Không sửa source thay Agent trong lượt này.

Khi bàn giao lại, chỉ cần đối chiếu các findings và ảnh hưởng tích hợp trực tiếp;
không dùng báo cáo “hoàn thành trọn vẹn” thay source đã hợp nhất.

**Build / Emulator / Unit Test / API: NOT RUN** theo yêu cầu. Không báo build fail
thực tế dù P01/P02/P04 là lỗi có thể xác định từ source/resource.
**RUNTIME_NOT_TESTED:** đọc/cập nhật thật, logout online/offline trên thiết bị,
grants/RLS cloud và negative permission test tài khoản A/B. Thiếu dữ liệu/test live
không phải nguyên nhân CHANGES_REQUESTED; quyết định dựa trên các lỗi source đã nêu.
Không yêu cầu tạo dữ liệu mẫu, nới RLS hoặc tự thử tài khoản thật.
