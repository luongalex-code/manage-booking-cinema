# Context

- Project: `project_final_cinema`.
- Package: `com.example.project_final_cinema`.
- Java + XML, MVVM, Repository, Retrofit/OkHttp/Gson, Supabase Auth/PostgREST.
- Tài liệu nền: [DATA_LAYER.md](../docs/DATA_LAYER.md), [MOVIE_FRONTEND.md](../docs/MOVIE_FRONTEND.md).
- Giao diện mới đã nhập từ `cineapp---native-android-ui-resources.zip`.
- Người dùng yêu cầu bỏ ghi chú “Cơ chế xác thực đồ án” và nhãn đồ án khỏi UI.
- Yêu cầu mới hơn đã thay hành vi khởi động: **hiện Login trước**, không tự vào
  Home từ Login; phiên đã lưu được tiếp tục khi người dùng bấm nút tương ứng.
  Không khôi phục auto-login chỉ vì tài liệu cũ có mô tả hành vi đó.
- Người dùng chủ động build và kiểm thử tài khoản thật. Không tự tạo tài khoản,
  insert dữ liệu mẫu, đổi schema/RLS hoặc mở rộng nghiệp vụ khi chỉ review layout.
