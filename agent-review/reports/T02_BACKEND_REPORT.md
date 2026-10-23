# Báo cáo thực hiện Task T02 — Backend & Data Layer (Movie Detail)

**Dự án:** CineApp  
**Mô-đun:** T02 — Chi tiết phim (Movie Detail)  
**Phụ trách:** Backend & Java Data Layer (Model, API, Repository)  
**Thời gian cập nhật:** 22/10/2026 (Asia/Bangkok) — *Bản cập nhật theo phản hồi review từ `T02_REVIEW.md`*  

---

## 1. Các thành phần đã kiểm tra & xác minh qua mã nguồn (Static Review)

### 1.1. Model `Movie.java`
- Đã đối chiếu với định nghĩa bảng `public.movies` trong schema cơ sở dữ liệu (`C:\Class\App Mobile\cineapp_supabase_schema.sql`).
- Chứa đầy đủ 15/15 trường tương ứng với các cột trong schema, có chú thích `@SerializedName` của Gson:
  - `id` (`String` - UUID khóa chính)
  - `title` (`String` - Tên phim)
  - `original_title` (`String` - Tên gốc)
  - `synopsis` (`String` - Tóm tắt nội dung)
  - `duration_minutes` (`Integer` - Thời lượng phim tính bằng phút)
  - `release_date` (`String` - Ngày khởi chiếu định dạng ISO `YYYY-MM-DD`)
  - `age_rating` (`String` - Phân loại độ tuổi, ví dụ: P, K, T13, T16, T18)
  - `language_code` (`String` - Mã ngôn ngữ, ví dụ: vi, en)
  - `country_code` (`String` - Mã quốc gia, ví dụ: VN, US)
  - `poster_path` (`String` - Đường dẫn ảnh poster)
  - `backdrop_path` (`String` - Đường dẫn ảnh bìa / banner ngang)
  - `trailer_url` (`String` - Đường dẫn video trailer)
  - `publication_status` (`String` - Trạng thái: `PUBLISHED`, `DRAFT`, `ARCHIVED`)
  - `created_at`, `updated_at` (`String` - Dấu thời gian TIMESTAMPTZ)
- Đầy đủ Getter / Setter chuẩn Java Bean.

### 1.2. API Interface `MovieApi.java`
- Khai báo hằng số danh sách cột đầy đủ:
  ```java
  String MOVIE_COLUMNS = "id,title,original_title,synopsis,duration_minutes,release_date,"
          + "age_rating,language_code,country_code,poster_path,backdrop_path,trailer_url,"
          + "publication_status,created_at,updated_at";
  ```
- Endpoint truy vấn chi tiết phim:
  ```java
  @GET("movies?select=" + MOVIE_COLUMNS + "&publication_status=eq.PUBLISHED&limit=1")
  Call<List<Movie>> getMovieById(@Query("id") String idFilter);
  ```
- **Xác minh truy vấn:**
  - Bảng mục tiêu: `movies`.
  - Giới hạn: `limit=1` tối ưu băng thông khi truy vấn 1 bản ghi theo khóa chính.
  - Bộ lọc khóa chính: Tham số `id` được truyền theo cú pháp PostgREST `eq.<UUID>`.
  - **Lưu ý về bộ lọc `publication_status=eq.PUBLISHED`:**
    > Tham số `publication_status=eq.PUBLISHED` là bộ lọc phía client trong request HTTP GET. **Bộ lọc này KHÔNG thay thế cho cơ chế bảo mật Row-Level Security (RLS) hay phân quyền phía Supabase.** Việc ngăn chặn truy cập dữ liệu nhạy cảm hoặc phim chưa phát hành bắt buộc phải do chính sách RLS trên bảng `public.movies` ở máy chủ Supabase đảm trách. Trong phạm vi static review hiện tại, chính sách RLS live trên cloud chưa được kiểm thử thực tế.

### 1.3. Repository `MovieRepository.java`
- Phương thức `getMovieById(String movieId, RepositoryCallback<Movie> callback)`:
  - **Kiểm tra đầu vào (Validation):** Kiểm tra `movieId` bằng Regex chuẩn UUID: `[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}`. Nếu chuỗi ID sai định dạng, trả về ngay lỗi `ApiResult.ErrorType.VALIDATION` và không gửi request mạng.
  - **Xử lý khi tìm thấy phim:** PostgREST trả về mảng 1 phần tử `[ { ... } ]`. Repository trích xuất phần tử đầu tiên và gửi `ApiResult.success(movie)` về Main Thread qua callback.
  - **Xử lý khi không tìm thấy phim:** Khi UUID không tồn tại hoặc phim không khớp điều kiện truy vấn, PostgREST trả về mảng rỗng `[]` kèm HTTP 200. Repository nhận diện danh sách rỗng và chủ động chuyển thành lỗi `ApiErrorHandler.fromHttp(404)` ("Không tìm thấy dữ liệu yêu cầu.").
  - **Xử lý lỗi HTTP & Mạng:** Đóng an toàn `errorBody()`, chuyển các mã HTTP (400, 401, 403, 500) và lỗi ngoại lệ (`SocketTimeoutException` -> `TIMEOUT`, `IOException` -> `NETWORK`, `JsonParseException` -> `PARSE`) thành thông báo tiếng Việt an toàn, không để lộ chi tiết nội bộ của server.
  - **Hỗ trợ vòng đời (Lifecycle Cancellation):** Trả về đối tượng `Call<List<Movie>>`. Khi ViewModel bị hủy (`onCleared()`), có thể gọi `call.cancel()` để hủy request, tránh rò rỉ bộ nhớ hoặc callback chạy ngầm khi màn hình đã đóng.

---

## 2. Danh sách file chỉnh sửa

- **Mã nguồn Java Data Layer:**
  - Giữ nguyên các file `Movie.java`, `MovieApi.java` và `MovieRepository.java`.
  - Tầng Data Layer hoạt động đúng theo thiết kế, không có lỗi logic nên không sửa code để tránh phát sinh thay đổi không cần thiết.
- **Tài liệu bàn giao & Review Log:**
  - `agent-review/reports/T02_BACKEND_REPORT.md`: Cập nhật đồng bộ theo phản hồi từ `T02_REVIEW.md` (chuẩn hóa Intent key, làm rõ giới hạn client-side filter, bỏ đề xuất thể loại giả, phân tách rõ hiện trạng kiểm thử).
  - `agent-review/CHANGELOG.md`: Ghi nhận nhật ký cập nhật tài liệu bàn giao.

---

## 3. Contract `getMovieById()` dành cho Frontend (UI Agent)

### 3.1. Khởi tạo Repository
Trong `MovieDetailViewModel` hoặc Factory:
```java
ApiClient.initialize(applicationContext);
MovieRepository movieRepository = new MovieRepository(
        ApiClient.createService(MovieApi.class)
);
```

### 3.2. Cú pháp gọi hàm
```java
Call<List<Movie>> call = movieRepository.getMovieById(movieId, new RepositoryCallback<Movie>() {
    @Override
    public void onResult(ApiResult<Movie> result) {
        if (result.isSuccess()) {
            Movie movie = result.getData();
            // Cập nhật dữ liệu phim thành công
        } else {
            String message = result.getMessage();
            int statusCode = result.getHttpStatus();
            ApiResult.ErrorType errorType = result.getErrorType();
            
            if (statusCode == 404) {
                // Phim không tìm thấy hoặc chưa được công bố
            } else {
                // Lỗi mạng hoặc HTTP error khác
            }
        }
    }
});
```

### 3.3. Các trường hợp phản hồi từ `ApiResult<Movie>`

| Trường hợp | `isSuccess()` | `getData()` | `getHttpStatus()` | `getErrorType()` | Ý nghĩa & Hướng xử lý UI |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Tìm thấy phim** | `true` | `Movie` | `0` | `null` | Bind dữ liệu phim lên UI; ẩn trạng thái loading/error/empty. |
| **Không tìm thấy (HTTP 404)** | `false` | `null` | `404` | `HTTP` | Hiển thị trạng thái Empty / Not Found phù hợp cho phim được yêu cầu. |
| **UUID sai định dạng** | `false` | `null` | `0` | `VALIDATION` | Báo lỗi ID không hợp lệ, không phát sinh network call. |
| **Mất kết nối Internet** | `false` | `null` | `0` | `NETWORK` | Hiển thị `detailErrorContainer` kèm thông báo kiểm tra mạng và nút thử lại. |
| **Hết thời gian chờ (Timeout)** | `false` | `null` | `0` | `TIMEOUT` | Hiển thị thông báo kết nối quá hạn, cho phép thử lại. |
| **Lỗi máy chủ (HTTP 5xx)** | `false` | `null` | `500+` | `HTTP` | Thông báo máy chủ gặp sự cố, thử lại sau. |

---

## 4. Các điểm lưu ý cho Frontend khi tích hợp

1. **Khóa Intent trích xuất `movieId` (Đã đồng bộ):**
   - Hằng số chính xác được định nghĩa trong `MovieDetailActivity.java` là:
     ```java
     public static final String EXTRA_MOVIE_ID = "movie_id";
     ```
   - Khi chuyển từ `HomeActivity` sang `MovieDetailActivity`:
     ```java
     Intent intent = new Intent(this, MovieDetailActivity.class);
     intent.putExtra(MovieDetailActivity.EXTRA_MOVIE_ID, movie.getId());
     startActivity(intent);
     ```
   - Trong `MovieDetailActivity`:
     ```java
     String movieId = getIntent().getStringExtra(MovieDetailActivity.EXTRA_MOVIE_ID);
     ```
   - Cần luôn sử dụng constant `MovieDetailActivity.EXTRA_MOVIE_ID`, tránh hardcode literal string khác để đảm bảo tính nhất quán.

2. **Hiển thị hình ảnh (Poster & Backdrop):**
   - Trường `poster_path` và `backdrop_path` chứa đường dẫn tương đối trong Supabase Storage. Sử dụng `PosterUrlResolver` và thư viện Glide để load ảnh. Cần thiết lập placeholder và fallback an toàn khi đường dẫn ảnh bị null.

3. **Định dạng dữ liệu trên giao diện:**
   - `duration_minutes`: Ví dụ `131` -> định dạng hiển thị `"131 phút"` vào `tv_chip_duration`.
   - `release_date`: Dữ liệu thô ISO `YYYY-MM-DD` -> hiển thị ngày khởi chiếu theo định dạng người dùng.
   - `age_rating`: Ví dụ `"T18"`, `"P"` -> gán text vào `tv_badge_age`. Ẩn badge nếu dữ liệu null.
   - `synopsis`: Đưa vào `tv_detail_synopsis`. Nếu null, ẩn hoặc hiển thị thông báo chưa có nội dung.

4. **Thể loại phim (`genre`):**
   - Trong schema Supabase hiện tại, thể loại nằm ở các bảng quan hệ `movie_genres` và `genres`, bảng `movies` không có cột thể loại trực tiếp.
   - Trong phạm vi Task T02, khi chưa có API join bảng thể loại, **Frontend nên ẩn View thể loại (`tv_chip_genre`) hoặc hiển thị rõ là chưa có thông tin; tuyệt đối không tự tạo hoặc hiển thị thể loại giả/tượng trưng.**

5. **Nút "Xem lịch chiếu" (`btn_view_showtimes`):**
   - Theo brief T02, do Task T03 (Lịch chiếu) chưa triển khai, nút này cần được thể hiện ở trạng thái chưa khả dụng (disabled) kèm thông báo giải thích rõ ràng, tránh gây hiểu nhầm cho người dùng.

---

## 5. Phân định hiện trạng kiểm thử & Giới hạn xác minh

Để đảm bảo tính trung thực theo quy định nghiệm thu của dự án, hiện trạng được phân định rõ ràng như sau:

- **Những nội dung ĐÃ XÁC MINH bằng Static Code Review:**
  - [x] Cấu trúc Model `Movie.java` ánh xạ khớp với schema tham chiếu `cineapp_supabase_schema.sql`.
  - [x] Endpoint `MovieApi.getMovieById` khai báo đúng 15 cột, lọc `id=eq.<UUID>` và `publication_status=eq.PUBLISHED`.
  - [x] Logic `MovieRepository.getMovieById` kiểm tra hợp lệ UUID, xử lý mảng rỗng thành HTTP 404, xử lý typed error an toàn và hỗ trợ hủy request qua `Call`.
  - [x] Khớp nối key Intent `MovieDetailActivity.EXTRA_MOVIE_ID` giữa `HomeActivity` và `MovieDetailActivity`.

- **Những nội dung CHƯA KIỂM THỬ THỰC TẾ (Pending Runtime Verification):**
  - [ ] Chưa chạy build Gradle / compile debug APK trong lượt này (theo yêu cầu không tự chạy build).
  - [ ] Chưa kiểm thử trên Emulator hoặc thiết bị thật (vòng đời Activity, xoay màn hình, giao diện thực tế).
  - [ ] Chưa kiểm thử với tài khoản thật và dữ liệu live trên Supabase Cloud (chưa xác minh RLS live, chưa kiểm tra ảnh trên Storage thật).

---

**TRẠNG THÁI HIỆN TẠI:** Đã triển khai và đối chiếu mã nguồn tĩnh; đang chờ các bước kiểm thử thực tế trên thiết bị và API live theo quy trình của dự án.
