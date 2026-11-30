package com.example.project_final_cinema.repository;

import com.example.project_final_cinema.data.ApiResult;
import com.example.project_final_cinema.data.RepositoryCallback;
import com.example.project_final_cinema.data.ServerClock;
import com.example.project_final_cinema.model.Showtime;
import com.example.project_final_cinema.model.ShowtimeDate;
import com.example.project_final_cinema.network.ApiErrorHandler;
import com.example.project_final_cinema.network.ShowtimeApi;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.TimeZone;
import retrofit2.Call;
import retrofit2.Callback;
import retrofit2.Response;

public final class ShowtimeRepository {
    /** Timezone mac dinh khi khong ro timezone cua rap. */
    public static final String DEFAULT_TIMEZONE = "Asia/Ho_Chi_Minh";

    private static final String DEFAULT_ORDER = "starts_at.asc";
    private static final String UUID_REGEX =
            "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";
    private static final String DATE_REGEX = "\\d{4}-\\d{2}-\\d{2}";

    private final ShowtimeApi showtimeApi;

    public ShowtimeRepository(ShowtimeApi showtimeApi) {
        this.showtimeApi = Objects.requireNonNull(showtimeApi, "ShowtimeApi khong duoc null.");
    }

    // -------------------------------------------------------------------------
    // S01: getShowtimesByMovieId — ten phuong thuc ma ShowtimesViewModel goi.
    // Alias cho getShowtimesByMovie() de tuong thich voi Android Studio Agent.
    // -------------------------------------------------------------------------

    /**
     * Lay tat ca suat chieu da len lich cua mot phim (khong loc theo ngay).
     * <p>Day la ten phuong thuc ma {@code ShowtimesViewModel} goi (S01).
     * Neu Frontend can loc theo ngay, su dung {@link #getShowtimesByDate}.
     *
     * @param movieId  UUID cua phim
     * @param callback Callback nhan ket qua
     * @return Call handle ho tro huy request khi thoat man hinh
     */
    public Call<List<Showtime>> getShowtimesByMovieId(String movieId,
            RepositoryCallback<List<Showtime>> callback) {
        // Uy quyen cho getShowtimesByMovie de khong lap code
        return getShowtimesByMovie(movieId, callback);
    }

    /**
     * Lay tat ca suat chieu da len lich cua mot phim (sap xep tang dan theo thoi gian bat dau).
     *
     * @param movieId  UUID cua phim
     * @param callback Callback nhan ket qua
     * @return Call handle
     */
    public Call<List<Showtime>> getShowtimesByMovie(String movieId,
            RepositoryCallback<List<Showtime>> callback) {
        Objects.requireNonNull(callback, "Callback khong duoc null.");
        if (movieId == null || !movieId.matches(UUID_REGEX)) {
            callback.onResult(ApiResult.failure(ApiResult.ErrorType.VALIDATION, 0,
                    "Ma phim phai la UUID hop le."));
            return null;
        }
        Call<List<Showtime>> call = showtimeApi.getShowtimesByMovie(
                "eq." + movieId, "eq.SCHEDULED", DEFAULT_ORDER);
        enqueueList(call, callback);
        return call;
    }

    // -------------------------------------------------------------------------
    // S03: getShowtimesByDate — xu ly timezone theo rap (don rap hoac da rap).
    // -------------------------------------------------------------------------

    /**
     * Lay danh sach suat chieu cua phim theo ngay chieu dia phuong.
     *
     * <p><b>Xy ly timezone (S03):</b>
     * <ul>
     *   <li><b>Khi da chon mot rap cu the (cinemaTimeZone khac null va khong rong):</b>
     *       Phuong thuc su dung dung timezone thuc te cua rap do de tinh khoang UTC
     *       [00:00:00, 24:00:00) dia phuong, toi uu hoa query truc tiep tren Supabase.</li>
     *   <li><b>Khi hien thi nhieu rap (cinemaTimeZone == null hoac rong):</b>
     *       Phuong thuc se truy van khoang thoi gian UTC mo rong du lon (72 gio) bao tron
     *       ngay dia phuong tren moi timezone rap co the co (tu UTC-12 den UTC+14).
     *       Sau khi nhan ket qua tu Supabase, he thong se loc tung suat chieu theo
     *       timezone thuc te cua chinh rap do ({@link Showtime#matchesLocalDate(String)}).
     *       Nho vay, khong bi sot suat chieu o rap khac timezone va khong ap dat timezone
     *       cua mot rap cho toan bo cac rap con lai.</li>
     * </ul>
     *
     * @param movieId        UUID cua phim
     * @param dateYmd        Ngay chieu theo dinh dang YYYY-MM-DD
     * @param cinemaTimeZone Timezone IANA cua rap (vi du "Asia/Ho_Chi_Minh", "Asia/Tokyo").
     *                       Truyen {@code null} hoac chuoi rong khi hien thi nhieu rap.
     * @param callback       Callback nhan ket qua danh sach suat chieu
     * @return Call handle ho tro huy request khi thoat man hinh
     */
    public Call<List<Showtime>> getShowtimesByDate(String movieId, String dateYmd,
            String cinemaTimeZone, RepositoryCallback<List<Showtime>> callback) {
        Objects.requireNonNull(callback, "Callback khong duoc null.");
        if (movieId == null || !movieId.matches(UUID_REGEX)) {
            callback.onResult(ApiResult.failure(ApiResult.ErrorType.VALIDATION, 0,
                    "Ma phim phai la UUID hop le."));
            return null;
        }
        if (dateYmd == null || !dateYmd.trim().matches(DATE_REGEX)) {
            callback.onResult(ApiResult.failure(ApiResult.ErrorType.VALIDATION, 0,
                    "Ngay chieu phai co dinh dang YYYY-MM-DD hop le."));
            return null;
        }

        String trimmedDate = dateYmd.trim();
        boolean hasSpecificTimezone = (cinemaTimeZone != null && !cinemaTimeZone.trim().isEmpty());

        String[] boundsUtc;
        if (hasSpecificTimezone) {
            // Truong hop 1: Da chon mot rap -> dung timezone thuc te cua rap do
            boundsUtc = computeUtcDateBounds(trimmedDate, cinemaTimeZone.trim());
        } else {
            // Truong hop 2: Hien thi nhieu rap -> truy van du cac suat thuoc khoang mo rong (72h)
            boundsUtc = computeWideUtcDateBounds(trimmedDate);
        }

        if (boundsUtc == null) {
            callback.onResult(ApiResult.failure(ApiResult.ErrorType.VALIDATION, 0,
                    "Khong the xac dinh khoang thoi gian cua ngay yeu cau."));
            return null;
        }

        List<String> startsAtFilters = Arrays.asList("gte." + boundsUtc[0], "lt." + boundsUtc[1]);
        Call<List<Showtime>> call = showtimeApi.getShowtimesByDateRange(
                "eq." + movieId, "eq.SCHEDULED", startsAtFilters, DEFAULT_ORDER);

        // Sau khi nhan ket qua, loc theo timezone thuc te cua tung rap
        enqueueListWithDateFilter(call, trimmedDate, callback);
        return call;
    }

    /**
     * Lay danh sach suat chieu theo ngay dia phuong khi hien thi nhieu rap (hoac chua chon rap).
     *
     * <p><b>Contract chinh voi Android Studio Agent (S03):</b>
     * Android ViewModel goi phuong thuc 3 tham so nay. Backend tu dong truy van khoang UTC
     * mo rong bao trum va loc tung suat theo timezone thuc te cua rap chieu do.
     *
     * @param movieId   UUID cua phim
     * @param dateYmd   Ngay theo dinh dang YYYY-MM-DD
     * @param callback  Callback nhan ket qua
     * @return Call handle
     */
    public Call<List<Showtime>> getShowtimesByDate(String movieId, String dateYmd,
            RepositoryCallback<List<Showtime>> callback) {
        return getShowtimesByDate(movieId, dateYmd, null, callback);
    }

    /**
     * Lay chi tiet mot suat chieu theo ID (phuc vu buoc dat ve / chon ghe tiep theo).
     *
     * @param showtimeId UUID cua suat chieu
     * @param callback   Callback nhan ket qua
     * @return Call handle
     */
    public Call<List<Showtime>> getShowtimeById(String showtimeId,
            RepositoryCallback<Showtime> callback) {
        Objects.requireNonNull(callback, "Callback khong duoc null.");
        if (showtimeId == null || !showtimeId.matches(UUID_REGEX)) {
            callback.onResult(ApiResult.failure(ApiResult.ErrorType.VALIDATION, 0,
                    "Ma suat chieu phai la UUID hop le."));
            return null;
        }
        Call<List<Showtime>> call = showtimeApi.getShowtimeById("eq." + showtimeId);
        enqueueList(call, result -> {
            if (!result.isSuccess()) {
                callback.onResult(ApiResult.failure(result.getErrorType(), result.getHttpStatus(),
                        result.getMessage()));
            } else if (result.getData().isEmpty()) {
                callback.onResult(ApiErrorHandler.fromHttp(404));
            } else {
                callback.onResult(ApiResult.success(result.getData().get(0)));
            }
        });
        return call;
    }

    /**
     * Tinh toan khoang thoi gian UTC [bat dau ngay, bat dau ngay hom sau)
     * tuong ung voi ngay YYYY-MM-DD theo timezone dia phuong cua rap.
     *
     * <p>S07: da them {@code localFormat.setLenient(false)} de ngay khong hop le
     * (vi du 2025-02-30) se nem ngoai le thay vi bi chuan hoa thanh ngay khac.
     *
     * @param dateYmd    Ngay dang "yyyy-MM-dd"
     * @param timeZoneId Timezone IANA (vi du "Asia/Ho_Chi_Minh")
     * @return Mang hai phan tu [UTC_start, UTC_end] theo ISO-8601 ket thuc 'Z',
     *         hoac null neu dateYmd khong hop le.
     */
    public static String[] computeUtcDateBounds(String dateYmd, String timeZoneId) {
        TimeZone tz = TimeZone.getTimeZone(timeZoneId != null ? timeZoneId : DEFAULT_TIMEZONE);
        SimpleDateFormat localFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US);
        localFormat.setTimeZone(tz);
        localFormat.setLenient(false); // S07: khong cho phep ngay khong hop le tu chuan hoa

        SimpleDateFormat utcFormat = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        utcFormat.setTimeZone(TimeZone.getTimeZone("UTC"));

        try {
            Date startLocal = localFormat.parse(dateYmd.trim() + " 00:00:00");
            if (startLocal == null) return null;
            Calendar cal = Calendar.getInstance(tz);
            cal.setTime(startLocal);
            cal.add(Calendar.DAY_OF_MONTH, 1);
            Date endLocal = cal.getTime();

            return new String[] { utcFormat.format(startLocal), utcFormat.format(endLocal) };
        } catch (Exception error) {
            return null;
        }
    }

    /**
     * Tinh toan khoang thoi gian UTC mo rong [D - 1 ngay 00:00:00Z, D + 2 ngay 00:00:00Z)
     * dam bao bao tron 100% thoi gian cua ngay dia phuong YYYY-MM-DD tren MOI timezone
     * co the co tren the gioi (tu UTC-12 den UTC+14).
     *
     * <p>Co so tinh toan (S03 - Multi-cinema):
     * <ul>
     *   <li>Timezone som nhat Trai Dat (UTC+14): ngay D bat dau luc (D - 1 ngay) 10:00:00Z.
     *       Moc (D - 1 ngay) 00:00:00Z dam bao som hon it nhat 10 gio.</li>
     *   <li>Timezone muon nhat Trai Dat (UTC-12): ngay D ket thuc luc (D + 1 ngay) 11:59:59Z.
     *       Moc (D + 2 ngay) 00:00:00Z dam bao muon hon it nhat 12 gio.</li>
     * </ul>
     *
     * @param dateYmd Ngay dia phuong can truy van, dang "yyyy-MM-dd"
     * @return Mang 2 phan tu [startUtc, endUtc] dang ISO-8601 ket thuc 'Z', hoac null neu loi.
     */
    public static String[] computeWideUtcDateBounds(String dateYmd) {
        if (dateYmd == null || !dateYmd.trim().matches(DATE_REGEX)) {
            return null;
        }
        SimpleDateFormat utcFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        utcFormat.setTimeZone(TimeZone.getTimeZone("UTC"));
        utcFormat.setLenient(false);

        try {
            Date baseDate = utcFormat.parse(dateYmd.trim());
            if (baseDate == null) return null;

            Calendar cal = Calendar.getInstance(TimeZone.getTimeZone("UTC"));
            cal.setTime(baseDate);

            // Bat dau tu D - 1 ngay luc 00:00:00Z
            cal.add(Calendar.DAY_OF_MONTH, -1);
            String startUtc = utcFormat.format(cal.getTime()) + "T00:00:00Z";

            // Ket thuc tai D + 2 ngay luc 00:00:00Z (-1 + 3 = +2 ngay so voi baseDate)
            cal.add(Calendar.DAY_OF_MONTH, 3);
            String endUtc = utcFormat.format(cal.getTime()) + "T00:00:00Z";

            return new String[] { startUtc, endUtc };
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Sinh danh sach cac ngay ke tiep bat dau tu hom nay theo timezone cua rap.
     *
     * <p><b>S03 — Timezone:</b> Khi da biet timezone thuc te cua rap (vi du lay tu
     * {@code Showtime.getEffectiveTimeZone()} sau khi co du lieu), nen truyen no vao day
     * thay vi dung overload mac dinh. Moi rap co {@code time_zone} rieng trong schema;
     * ngay "hom nay" va cac ngay ke tiep phu thuoc timezone rap cu the, khong phai
     * timezone thiet bi hoac {@link #DEFAULT_TIMEZONE}.
     *
     * @param count      So ngay can sinh (mac dinh 7 neu {@code <= 0}).
     * @param timeZoneId Timezone IANA cua rap (vi du {@code "Asia/Ho_Chi_Minh"},
     *                   {@code "Asia/Bangkok"}). Neu null hoac rong, fallback ve
     *                   {@link #DEFAULT_TIMEZONE}.
     * @return Danh sach {@link ShowtimeDate} cho {@code count} ngay.
     */
    public static List<ShowtimeDate> generateDates(int count, String timeZoneId) {
        if (count <= 0) count = 7;
        String tzId = (timeZoneId != null && !timeZoneId.trim().isEmpty())
                ? timeZoneId.trim() : DEFAULT_TIMEZONE;
        List<ShowtimeDate> list = new ArrayList<>(count);
        TimeZone tz = TimeZone.getTimeZone(tzId);
        Calendar cal = Calendar.getInstance(tz);

        SimpleDateFormat ymdFormat = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        ymdFormat.setTimeZone(tz);

        SimpleDateFormat dayNameFormat = new SimpleDateFormat("EEEE", new Locale("vi", "VN"));
        dayNameFormat.setTimeZone(tz);

        SimpleDateFormat dayNumberFormat = new SimpleDateFormat("dd", Locale.US);
        dayNumberFormat.setTimeZone(tz);

        SimpleDateFormat monthYearFormat = new SimpleDateFormat("MM/yyyy", Locale.US);
        monthYearFormat.setTimeZone(tz);

        for (int i = 0; i < count; i++) {
            Date date = cal.getTime();
            String ymd = ymdFormat.format(date);
            String dayName = (i == 0) ? "HOM NAY"
                    : dayNameFormat.format(date).toUpperCase(new Locale("vi", "VN"));
            String dayNum = dayNumberFormat.format(date);
            String monthYear = monthYearFormat.format(date);

            list.add(new ShowtimeDate(ymd, dayName, dayNum, monthYear, i == 0));
            cal.add(Calendar.DAY_OF_MONTH, 1);
        }
        return list;
    }

    public static List<ShowtimeDate> generateDatesFrom(String startYmd, int count,
            String timeZoneId) {
        if (startYmd == null || !startYmd.matches(DATE_REGEX)) return new ArrayList<>();
        String tzId = timeZoneId == null || timeZoneId.trim().isEmpty()
                ? DEFAULT_TIMEZONE : timeZoneId.trim();
        TimeZone tz = TimeZone.getTimeZone(tzId);
        SimpleDateFormat parser = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        parser.setLenient(false);
        parser.setTimeZone(tz);
        try {
            Date start = parser.parse(startYmd);
            if (start == null) return new ArrayList<>();
            Calendar cal = Calendar.getInstance(tz);
            cal.setTime(start);
            List<ShowtimeDate> list = new ArrayList<>(Math.max(1, count));
            SimpleDateFormat dayName = new SimpleDateFormat("EEEE", new Locale("vi", "VN"));
            SimpleDateFormat day = new SimpleDateFormat("dd", Locale.US);
            SimpleDateFormat monthYear = new SimpleDateFormat("MM/yyyy", Locale.US);
            dayName.setTimeZone(tz); day.setTimeZone(tz); monthYear.setTimeZone(tz);
            for (int i = 0; i < Math.max(1, count); i++) {
                Date date = cal.getTime();
                list.add(new ShowtimeDate(parser.format(date),
                        dayName.format(date).toUpperCase(new Locale("vi", "VN")),
                        day.format(date), monthYear.format(date), false));
                cal.add(Calendar.DAY_OF_MONTH, 1);
            }
            return list;
        } catch (Exception error) {
            return new ArrayList<>();
        }
    }

    /**
     * Overload tuong thich nguoc: sinh ngay theo {@link #DEFAULT_TIMEZONE} ({@code "Asia/Ho_Chi_Minh"}).
     * Su dung overload {@link #generateDates(int, String)} neu biet timezone thuc te cua rap (S03).
     *
     * @param count So ngay can sinh (mac dinh 7 neu {@code <= 0}).
     * @return Danh sach {@link ShowtimeDate}.
     */
    public static List<ShowtimeDate> generateDates(int count) {
        return generateDates(count, DEFAULT_TIMEZONE);
    }


    private <T> void enqueueList(Call<List<T>> call, RepositoryCallback<List<T>> callback) {
        call.enqueue(new Callback<List<T>>() {
            @Override
            public void onResponse(Call<List<T>> request, Response<List<T>> response) {
                if (request.isCanceled()) return;
                ServerClock.update(response.headers().get("Date"));
                if (!response.isSuccessful()) {
                    if (response.errorBody() != null) response.errorBody().close();
                    callback.onResult(ApiErrorHandler.fromHttp(response.code()));
                } else if (response.body() == null || response.body().contains(null)) {
                    callback.onResult(ApiErrorHandler.invalidJson());
                } else {
                    callback.onResult(ApiResult.success(response.body()));
                }
            }

            @Override
            public void onFailure(Call<List<T>> request, Throwable error) {
                if (!request.isCanceled()) callback.onResult(ApiErrorHandler.fromThrowable(error));
            }
        });
    }

    /**
     * Enqueue request lay danh sach suat chieu va loc lai theo timezone thuc te cua tung rap (S03).
     *
     * <p>Chi giu lai nhung suat chieu co {@link Showtime#matchesLocalDate(String)} tra ve true
     * voi {@code targetDateYmd}.
     */
    private void enqueueListWithDateFilter(Call<List<Showtime>> call, String targetDateYmd,
            RepositoryCallback<List<Showtime>> callback) {
        call.enqueue(new Callback<List<Showtime>>() {
            @Override
            public void onResponse(Call<List<Showtime>> request, Response<List<Showtime>> response) {
                if (request.isCanceled()) return;
                ServerClock.update(response.headers().get("Date"));
                if (!response.isSuccessful()) {
                    if (response.errorBody() != null) response.errorBody().close();
                    callback.onResult(ApiErrorHandler.fromHttp(response.code()));
                } else if (response.body() == null || response.body().contains(null)) {
                    callback.onResult(ApiErrorHandler.invalidJson());
                } else {
                    List<Showtime> rawList = response.body();
                    List<Showtime> filtered = new ArrayList<>(rawList.size());
                    for (Showtime st : rawList) {
                        if (st != null && st.matchesLocalDate(targetDateYmd)) {
                            filtered.add(st);
                        }
                    }
                    callback.onResult(ApiResult.success(filtered));
                }
            }

            @Override
            public void onFailure(Call<List<Showtime>> request, Throwable error) {
                if (!request.isCanceled()) callback.onResult(ApiErrorHandler.fromThrowable(error));
            }
        });
    }
}
