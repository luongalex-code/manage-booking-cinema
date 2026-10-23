# Task C — Movie Frontend CineApp

## A. File đã tạo

Package Java: `com.example.project_final_cinema.ui.home`.

| File | Trách nhiệm |
| --- | --- |
| `app/src/main/java/com/example/project_final_cinema/ui/home/HomeViewModel.java` | LiveData phim/loading/empty/error, giữ dữ liệu và truy vấn, tải lại, hủy request |
| `app/src/main/java/com/example/project_final_cinema/ui/home/MovieAdapter.java` | ListAdapter/DiffUtil, gán dữ liệu thẻ phim và callback chọn phim |
| `app/src/main/java/com/example/project_final_cinema/ui/home/PosterUrlResolver.java` | Chuyển đường dẫn poster sang URL public hoặc giữ URL HTTPS cũ |
| `app/src/main/java/com/example/project_final_cinema/ui/home/HomeActivity.java` | Quan sát LiveData, render trạng thái, tìm kiếm và retry |
| `app/src/main/res/values/movie_frontend_strings.xml` | Chuỗi hiển thị mới, không thay chuỗi màn hình khác |
| `app/src/main/res/drawable/movie_poster_placeholder.xml` | Placeholder dùng icon/màu hiện có |
| `app/src/test/java/com/example/project_final_cinema/ui/home/HomeViewModelTest.java` | 9 test trạng thái và vòng đời ViewModel |
| `app/src/test/java/com/example/project_final_cinema/ui/home/PosterUrlResolverTest.java` | 3 test URL bucket/HTTPS/path không hợp lệ |
| `app/src/test/java/com/example/project_final_cinema/ui/home/MovieAdapterDiffTest.java` | 1 test nhận diện cập nhật nội dung thẻ phim |
| `app/src/androidTest/java/com/example/project_final_cinema/ui/home/MovieAdapterBindingTest.java` | 2 test Android cho binding/null/placeholder; mới biên dịch, chưa chạy |

## B. File đã chỉnh sửa

- `app/build.gradle.kts`: khai báo Lifecycle ViewModel/LiveData 2.10.0,
  RecyclerView 1.4.0, Glide 5.0.9 và core-testing 2.2.0 cho unit test. Đây là
  dependency cần cho MVVM, danh sách, ảnh và kiểm thử LiveData; không thêm Kotlin
  source, Compose, annotation processor hoặc client mạng thứ hai.
- `app/src/main/AndroidManifest.xml`: HomeActivity trở thành launcher để chạy
  giao diện có dữ liệu. MainActivity vẫn được đăng ký nội bộ và không bị sửa/xóa.
- `activity_home.xml`: thêm ID root để xử lý system bar/IME insets; thêm progress,
  thông báo empty/error và nút retry. Giữ các khu vực cũ, bảng màu, navigation,
  kích thước thẻ và RecyclerView trong NestedScrollView.
- `item_movie.xml`: chuyển tên/thông tin phim mẫu sang `tools:text` để chỉ phục
  vụ preview; badge là “Đã công bố” vì PUBLISHED không đồng nghĩa đang có suất chiếu.
  Adapter vẫn dùng các ID cũ và giữ bố cục.

Không sửa ApiClient, SessionManager, MovieApi, MovieRepository, Movie hoặc schema,
RLS, dữ liệu Supabase trong Task C. Không triển khai upload/sửa/xóa ảnh.

## C. Phương thức chính

HomeViewModel:

- `loadMovies()`: chỉ tải khi chưa tải và không có request đang chạy.
- `refreshMovies()`: hủy request cũ và tải lại truy vấn hiện tại.
- `setSearchQuery()`: chuẩn hóa từ khóa, hủy request cũ ngay, ghi nhận truy vấn mới.
- `getMovies()`, `getLoadingState()`, `getErrorMessage()`, `getEmptyState()`:
  chỉ trả LiveData ra ngoài.
- `onCleared()`: hủy request; không giữ Activity/Adapter/View.
- `Factory.create()`: khởi tạo ApiClient bằng application context trước request,
  tạo MovieRepository thực tế và truyền qua constructor.

MovieAdapter:

- `onCreateViewHolder()`, `onBindViewHolder()`, `onViewRecycled()`.
- `MovieViewHolder.bind()`: gán tên, thời lượng, ngôn ngữ, độ tuổi và poster;
  xử lý null; không gọi Repository.
- `OnMovieClickListener.onMovieClick()`: thẻ và nút đặt vé cùng gửi phim đang ở
  vị trí hợp lệ về Activity. Nếu không có ID, không gửi sự kiện.
- DiffUtil so sánh ID và các trường đang hiển thị. Không dùng notifyDataSetChanged.

PosterUrlResolver:

- `resolve(posterPath)`: dùng `BuildConfig.SUPABASE_URL`; bucket public cố định
  `movie-posters` theo xác nhận của chủ dự án.
- Ví dụ `posters/mai.jpg` →
  `{SUPABASE_URL}/storage/v1/object/public/movie-posters/posters/mai.jpg`.
- Từng đoạn path được encode, bao gồm dấu cách; dữ liệu trong DB cần là path
  tương đối chưa URL-encode, không kèm tên bucket hoặc dấu `/` đầu tiên.
- URL HTTPS đầy đủ được hỗ trợ cho dữ liệu cũ. Path rỗng, traversal, URL chứa
  credentials, HTTP/file/content URL bị từ chối. Glide hiển thị placeholder khi
  path thiếu hoặc tải ảnh thất bại. Không gửi API key/JWT cho CDN ngoài.

## D. Tích hợp giao diện

```text
HomeActivity → HomeViewModel → MovieRepository → MovieApi/ApiClient → Supabase
                      ↓ LiveData
                 MovieAdapter → item_movie.xml
```

Activity dùng ViewModelProvider với Factory; quan sát theo lifecycle Activity.
Khi xoay màn hình, ViewModelStore giữ instance, dữ liệu và request đang chạy.
`loadMovies()` không gửi lại request nếu đã có kết quả (kể cả lỗi) hoặc đang tải.
Khi gặp lỗi, người dùng dùng nút retry để tải lại có chủ đích.

Bốn trạng thái:

- Loading: hiện progress và ẩn danh sách/trạng thái cũ.
- Success: ListAdapter nhận bản sao danh sách từ ViewModel.
- Empty: hiện “Hiện chưa có phim được công bố” hoặc thông báo không tìm thấy khi
  đang tìm kiếm; có nút tải lại. Không tự thêm phim mẫu.
- Error: hiện thông báo an toàn từ Data Layer và nút retry.

Tìm kiếm chờ 400 ms sau lần nhập cuối; bấm Search trên bàn phím chạy ngay.
Từ khóa rỗng quay về getPublishedMovies. Activity gỡ Runnable khi bị hủy; truy vấn
đang chờ được giữ trong ViewModel và có thể tải ngay ở Activity mới. ViewModel
đánh số request để không nhận kết quả cũ, đồng thời dùng cancel() của Repository.
Callback mạng Android hiện tại của Repository được trả về main thread; LiveData
được cập nhật bằng setValue. Không có request đồng bộ trên main thread.

`tvMovieGenre` được tái sử dụng để hiện thời lượng/ngôn ngữ/độ tuổi. Model hiện
không có genres nên không hiển thị thể loại giả. Giá trị thiếu có nhãn dự phòng.

Chưa có MovieDetailActivity. `HomeActivity.onMovieSelected()` hiện thông báo tên
phim được chọn và việc màn hình chi tiết chưa được triển khai. Thành viên tiếp
theo thay nội dung phương thức này bằng Intent chứa `movie.getId()` khi module
chi tiết sẵn sàng. Task C không thực hiện đặt vé khi bấm nút trên thẻ.

Các tab Đang chiếu/Sắp chiếu và bottom navigation cũ được giữ nguyên, chưa nối
nghiệp vụ ở Task C. Danh sách hiện là 20 phim PUBLISHED đầu tiên theo contract
Repository, không khẳng định phim đang có lịch chiếu. Chưa thêm tải trang tiếp.

## E. Kết quả build và unit test

Lệnh đã chạy thành công:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest --no-configuration-cache --console=plain -I scripts/test-data-layer.init.gradle
```

- Java compile, debug APK và Android test APK: BUILD SUCCESSFUL.
- 26 unit test qua: 13 test cũ + 9 ViewModel + 3 URL + 1 DiffUtil.
- ViewModel được kiểm thử qua MovieRepository thật và MovieApi giả kiểm soát
  callback: loading/success/empty/error, HTTP 403, mất mạng, retry, query rỗng,
  bỏ request cũ, validation, hủy khi cleared và giữ instance bằng ViewModelStore.
- Test ViewModelStore xác minh phần retention logic, không thay thế test xoay
  Activity trên Android thật.
- Tất cả XML tài nguyên parse được; Android resource processing đã qua build.
- Báo cáo HTML: `app/build/reports/tests/testDebugUnitTest/index.html`.
- Có cảnh báo API deprecated từ tương tác bàn phím/test; không có lỗi compile.

Không chạy INSERT/DDL/RLS hoặc tạo dữ liệu phim giả. Kết quả Supabase thật ở
Task A/B trước đó là HTTP 200 và []; Task C chưa xác minh phim/poster thật.

## F. Chưa kiểm thử trên thiết bị

`adb devices` chưa có thiết bị. Hai test binding thẻ phim mới compile; chưa chạy.
Chưa xác minh trực quan bố cục, ảnh Glide từ Storage, placeholder khi tải lỗi,
debounce bàn phím, Insets/IME, xoay Activity thật, nhấn thẻ và retry qua mạng thật.

Khi có emulator/điện thoại test:

```powershell
.\gradlew.bat :app:installDebug --no-configuration-cache -I scripts/test-data-layer.init.gradle
$adbPath = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adbPath shell am start -n com.example.project_final_cinema/.ui.home.HomeActivity
.\gradlew.bat :app:connectedDebugAndroidTest '-Pandroid.testInstrumentationRunnerArguments.class=com.example.project_final_cinema.ui.home.MovieAdapterBindingTest' --no-configuration-cache -I scripts/test-data-layer.init.gradle
```

## G. Ghi chú bàn giao Backend

Không phát hiện lỗi API contract buộc phải sửa Backend trong Task C.

- Model không có genres; muốn hiển thị thể loại cần thống nhất contract join sau.
- PUBLISHED là trạng thái công bố, không đủ để phân loại Đang chiếu/Sắp chiếu.
  Bộ lọc theo lịch chiếu cần thống nhất khi triển khai module liên quan.
- HTTP 200 [] không chứng minh bảng trống; có thể RLS không cho thấy dòng nào.
- searchMovies sử dụng ilike pattern; %, _, * có ý nghĩa wildcard như tài liệu
  Data Layer, chưa hỗ trợ tìm literal-only cho các ký tự đó.
- Không thay đổi session/auth hoặc pagination contract. Các phần chưa xác minh
  về token/Keystore vẫn theo `docs/DATA_LAYER.md`.

Tham khảo dependency: [Glide](https://github.com/bumptech/glide),
[Android Lifecycle](https://developer.android.com/jetpack/androidx/releases/lifecycle).
