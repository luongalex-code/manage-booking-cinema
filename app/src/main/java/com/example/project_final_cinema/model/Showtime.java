package com.example.project_final_cinema.model;

import com.google.gson.annotations.SerializedName;
import java.text.NumberFormat;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Model trung tam cua suat chieu, anh xa bang {@code showtimes} trong Supabase.
 * Chua long phong chieu ({@link ScreeningRoom}), rap ({@link Cinema}) va gia ve ({@link ShowtimePrice}).
 *
 * <p>Moi suat chieu trong Supabase luu {@code starts_at} / {@code ends_at} / {@code sales_open_at}
 * / {@code sales_close_at} dang {@code TIMESTAMPTZ} (UTC noi bo, PostgREST tra di kem offset).
 * Model nay xu ly viec parse va hien thi theo timezone thuc te cua rap.
 */
public class Showtime {
    /**
     * Timezone fallback khi rap khong khai bao time_zone hoac du lieu khong co.
     * Chi dung lam goc cuoi, khong mac dinh moi rap deu o UTC+7.
     */
    private static final String DEFAULT_TIMEZONE = "Asia/Ho_Chi_Minh";

    @SerializedName("id")
    private String id;

    @SerializedName("movie_id")
    private String movieId;

    @SerializedName("room_id")
    private String roomId;

    @SerializedName("starts_at")
    private String startsAt;

    @SerializedName("ends_at")
    private String endsAt;

    @SerializedName("status")
    private String status;

    @SerializedName("sales_open_at")
    private String salesOpenAt;

    @SerializedName("sales_close_at")
    private String salesCloseAt;

    @SerializedName("created_at")
    private String createdAt;

    @SerializedName("updated_at")
    private String updatedAt;

    @SerializedName(value = "screening_room", alternate = {"screening_rooms", "room"})
    private ScreeningRoom screeningRoom;

    @SerializedName(value = "prices", alternate = {"showtime_prices"})
    private List<ShowtimePrice> prices;

    public Showtime() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getMovieId() { return movieId; }
    public void setMovieId(String movieId) { this.movieId = movieId; }

    public String getRoomId() { return roomId; }
    public void setRoomId(String roomId) { this.roomId = roomId; }

    public String getStartsAt() { return startsAt; }
    public void setStartsAt(String startsAt) { this.startsAt = startsAt; }

    public String getEndsAt() { return endsAt; }
    public void setEndsAt(String endsAt) { this.endsAt = endsAt; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public String getSalesOpenAt() { return salesOpenAt; }
    public void setSalesOpenAt(String salesOpenAt) { this.salesOpenAt = salesOpenAt; }

    public String getSalesCloseAt() { return salesCloseAt; }
    public void setSalesCloseAt(String salesCloseAt) { this.salesCloseAt = salesCloseAt; }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }

    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }

    @SerializedName(value = "movie", alternate = {"movies"})
    private Movie movie;

    public Movie getMovie() { return movie; }
    public void setMovie(Movie movie) { this.movie = movie; }

    public ScreeningRoom getScreeningRoom() { return screeningRoom; }
    public void setScreeningRoom(ScreeningRoom screeningRoom) { this.screeningRoom = screeningRoom; }

    /**
     * Tra ve danh sach gia ve. Luon tra List khong null de tranh NPE o phia caller.
     * Neu Gson chua deserialize prices (null), tra list rong.
     */
    public List<ShowtimePrice> getPrices() {
        return prices != null ? prices : Collections.emptyList();
    }
    public void setPrices(List<ShowtimePrice> prices) { this.prices = prices; }

    /**
     * Lay timezone thuc te cua rap theo du lieu da embed (screening_room -> cinema -> time_zone).
     * Fallback ve DEFAULT_TIMEZONE ("Asia/Ho_Chi_Minh") neu du lieu khong co.
     *
     * <p>Android nen truyen gia tri nay vao {@code ShowtimeRepository.getShowtimesByDate()} lan sau
     * de tinh khoang truy van UTC dung timezone thuc te.
     *
     * @return Chuoi timezone IANA hop le, vi du "Asia/Ho_Chi_Minh" hoac "Asia/Bangkok".
     */
    public String getEffectiveTimeZone() {
        if (screeningRoom != null && screeningRoom.getCinema() != null) {
            String tz = screeningRoom.getCinema().getTimeZone();
            if (tz != null && !tz.trim().isEmpty()) return tz.trim();
        }
        return DEFAULT_TIMEZONE;
    }

    public Date getStartsAtDate() {
        return parseIsoTimestamp(startsAt);
    }

    public Date getSalesCloseAtDate() {
        return parseIsoTimestamp(salesCloseAt);
    }

    public Date getEndsAtDate() {
        return parseIsoTimestamp(endsAt);
    }

    public String getFormattedStartTime() {
        Date date = getStartsAtDate();
        if (date == null) return startsAt != null ? startsAt : "";
        return formatInTimezone(date, "HH:mm", getEffectiveTimeZone());
    }

    public String getFormattedEndTime() {
        Date date = getEndsAtDate();
        if (date == null) return endsAt != null ? endsAt : "";
        return formatInTimezone(date, "HH:mm", getEffectiveTimeZone());
    }

    public String getFormattedDate() {
        Date date = getStartsAtDate();
        if (date == null) return "";
        return formatInTimezone(date, "dd/MM/yyyy", getEffectiveTimeZone());
    }

    public String getFormattedTimeRange() {
        String start = getFormattedStartTime();
        String end = getFormattedEndTime();
        if (start.isEmpty()) return "";
        return end.isEmpty() ? start : (start + " - " + end);
    }

    /**
     * Lay ngay chieu dang "yyyy-MM-dd" theo timezone thuc te cua rap.
     * Dung de so sanh chinh xac voi chuoi ngay YYYY-MM-DD tu bo chon ngay (S03).
     *
     * @return Chuoi "yyyy-MM-dd" theo timezone rap, hoac "" neu khong parse duoc starts_at.
     */
    public String getLocalDateYmd() {
        Date date = getStartsAtDate();
        if (date == null) return "";
        return formatInTimezone(date, "yyyy-MM-dd", getEffectiveTimeZone());
    }

    /**
     * Kiem tra suat chieu co dien ra vao ngay dia phuong {@code targetDateYmd}
     * theo timezone thuc te cua rap chieu do hay khong.
     *
     * <p>S03: Moi rap co the thuoc mot timezone khac nhau. Phuong thuc nay dinh dang
     * thoi gian bat dau {@code starts_at} theo timezone cua chinh rap do thanh chuoi
     * "yyyy-MM-dd", roi so sanh voi {@code targetDateYmd}.
     *
     * @param targetDateYmd Ngay can kiem tra, dinh dang "yyyy-MM-dd"
     * @return true neu suat chieu thuoc ngay nay theo timezone cua rap
     */
    public boolean matchesLocalDate(String targetDateYmd) {
        if (targetDateYmd == null || targetDateYmd.trim().isEmpty()) return false;
        return targetDateYmd.trim().equals(getLocalDateYmd());
    }

    /**
     * Tra ve ten phong chieu. Tra chuoi rong (khong null) neu du lieu thieu.
     * Null-safe ca khi screeningRoom.getName() null.
     */
    public String getRoomName() {
        if (screeningRoom == null) return "";
        String name = screeningRoom.getName();
        return name != null ? name : "";
    }

    /**
     * Tra ve ten rap. Tra chuoi rong (khong null) neu du lieu thieu.
     * Null-safe ca khi cinema.getName() null.
     */
    public String getCinemaName() {
        if (screeningRoom == null || screeningRoom.getCinema() == null) return "";
        String name = screeningRoom.getCinema().getName();
        return name != null ? name : "";
    }

    public String getFormatDescription() {
        return screeningRoom != null ? screeningRoom.getFormatDescription() : "Tieu chuan 2D";
    }

    public Long getPriceForCategory(String category) {
        if (category == null) return null;
        for (ShowtimePrice price : getPrices()) {
            if (category.equalsIgnoreCase(price.getSeatCategory())) {
                return price.getUnitPriceVnd();
            }
        }
        return null;
    }

    public String getFormattedPrice(String category) {
        Long price = getPriceForCategory(category);
        if (price == null) return "";
        return NumberFormat.getInstance(new Locale("vi", "VN")).format(price) + " d";
    }

    // =========================================================================
    // S06 — Dieu kien chon suat chieu (isEligibleForSelection)
    // =========================================================================

    /**
     * Kiem tra suat chieu co du dieu kien duoc chon tai thoi diem {@code nowMs} khong.
     *
     * <p><b>Quy tac dua tren schema Supabase (khong tu dat them dieu kien kinh doanh moi):</b>
     * <ol>
     *   <li>{@code status} phai la {@code "SCHEDULED"}. RLS da loc phia server nhung day la
     *       kiem tra phong thu client-side tranh du lieu khong nhat quan.</li>
     *   <li>Phai parse duoc {@code starts_at} thanh Date hop le va {@code nowMs < starts_at}
     *       (suat chua bat dau). Neu parse loi → tra false (fail closed).</li>
     *   <li>Neu {@code sales_open_at} co gia tri (khong null, khong rong):
     *       <ul>
     *         <li>Parse duoc → {@code nowMs >= sales_open_at} (da mo ban).</li>
     *         <li>Parse loi → tra {@code false} (fail closed: chua chac mo ban).</li>
     *       </ul>
     *   </li>
     *   <li>Neu {@code sales_close_at} co gia tri (khong null, khong rong):
     *       <ul>
     *         <li>Parse duoc → {@code nowMs < sales_close_at} (chua dong ban).</li>
     *         <li>Parse loi → tra {@code false} (fail closed: chua chac con ban).</li>
     *       </ul>
     *       Neu {@code sales_close_at} null/rong: theo schema {@code CHECK (sales_close_at IS NULL
     *       OR sales_close_at <= starts_at)}, null co nghia dong ban tai starts_at — da duoc bao
     *       ve boi dieu kien 2 ({@code nowMs < starts_at}).</li>
     *   <li>Phong chieu ({@link ScreeningRoom}) phai ton tai. Neu {@code is_active} co gia tri
     *       thi phai la {@code true}. RLS da loc nhung kiem tra phong thu cho du lieu JSON sai.</li>
     *   <li>Rap ({@link Cinema}) da embed vao phong chieu phai ton tai. Neu {@code is_active}
     *       co gia tri thi phai la {@code true}. S06: phan nay la bo sung so voi lan truoc.</li>
     * </ol>
     *
     * @param nowMs Thoi diem hien tai (ms) — truyen {@code System.currentTimeMillis()}.
     * @return {@code true} neu suat chieu du dieu kien duoc chon.
     */
    public boolean isEligibleForSelection(long nowMs) {
        // 1. Trang thai phai la SCHEDULED
        if (!"SCHEDULED".equals(status)) return false;

        // 2. starts_at phai parse duoc va chua bat dau (fail closed neu parse loi)
        Date startsAtDate = parseIsoTimestamp(startsAt);
        if (startsAtDate == null) return false;
        if (nowMs >= startsAtDate.getTime()) return false;

        // 3. Kiem tra sales_open_at — nullable; fail closed neu co gia tri ma parse loi
        if (salesOpenAt != null && !salesOpenAt.trim().isEmpty()) {
            Date openDate = parseIsoTimestamp(salesOpenAt);
            // Parse loi → khong ro co mo ban chua → fail closed
            if (openDate == null) return false;
            if (nowMs < openDate.getTime()) return false;
        }

        // 4. Kiem tra sales_close_at — nullable; fail closed neu co gia tri ma parse loi
        if (salesCloseAt != null && !salesCloseAt.trim().isEmpty()) {
            Date closeDate = getSalesCloseAtDate();
            // Parse loi → khong ro con ban khong → fail closed
            if (closeDate == null) return false;
            if (nowMs >= closeDate.getTime()) return false;
        }
        // sales_close_at null: mac dinh dong tai starts_at (da bao ve o buoc 2)

        // 5. Phong chieu phai ton tai va chua bi vo hieu hoa (is_active)
        if (screeningRoom == null) return false;
        Boolean roomActive = screeningRoom.getIsActive();
        if (roomActive != null && !roomActive) return false;

        // 6. Rap chua bi vo hieu hoa — S06: bo sung kiem tra Cinema.isActive
        Cinema cinema = screeningRoom.getCinema();
        if (cinema != null) {
            Boolean cinemaActive = cinema.getIsActive();
            if (cinemaActive != null && !cinemaActive) return false;
        }

        return true;
    }

    // =========================================================================
    // S07 — Parser PostgreSQL TIMESTAMPTZ
    // =========================================================================

    /**
     * Phan tich chuoi timestamp PostgreSQL {@code TIMESTAMPTZ} thanh {@link Date}.
     *
     * <p><b>Cac dang PostgREST Supabase thuc te tra ve:</b>
     * <ul>
     *   <li>{@code 2025-06-15T10:30:00+07:00} — offset day du, khong phan thap phan</li>
     *   <li>{@code 2025-06-15T10:30:00.1+07:00} — 1 chu so (= 100 ms)</li>
     *   <li>{@code 2025-06-15T10:30:00.12+07:00} — 2 chu so (= 120 ms)</li>
     *   <li>{@code 2025-06-15T10:30:00.123+07:00} — 3 chu so (= 123 ms)</li>
     *   <li>{@code 2025-06-15T10:30:00.123456+07:00} — 6 chu so microseconds (Postgres mac dinh)</li>
     *   <li>{@code 2025-06-15T10:30:00Z} — UTC shorthand</li>
     * </ul>
     *
     * <p><b>Van de da xu ly (S07):</b>
     * <ul>
     *   <li>{@code S} trong {@link SimpleDateFormat} la milliseconds, doc chuoi so nguyen,
     *       khong biet so luong chu so: "{@code .1}" bi doc la 1ms, "{@code .123456}" bi doc
     *       la 123456ms. Phai chuan hoa phan thap phan ve dung 3 chu so truoc khi parse.</li>
     *   <li>Chuan hoa: pad phan thap phan ngan hon 3 chu so den 3 (vi du ".1" → ".100"),
     *       roi cat chuoi dai hon 3 chu so (vi du ".123456" → ".123").</li>
     *   <li>Pattern {@code X} (mot ky tu) chi chap nhan {@code +07}, khong chap nhan
     *       {@code +07:00} → dung {@code XXX} (chap nhan ca {@code +07:00} va {@code Z}).</li>
     *   <li>Fallback pattern khong co offset duoc gan explicit timezone UTC de tranh lech
     *       theo timezone thiet bi (comment cu noi "UTC" nhung khong gan).</li>
     *   <li>Tat {@code setLenient(false)} tranh ngay khong ton tai bi chuan hoa.</li>
     *   <li>Dung {@code parse(String, ParsePosition)} ket hop kiem tra {@code ParsePosition.getIndex()}
     *       bang do dai chuoi de dam bao parse tieu thu het input, khong chap nhan tien to.
     *       Vi du: pattern thieu offset co the chap nhan "2025-06-15T10:30:00" tu "2025-06-15T10:30:00+07:00",
     *       bo phan "+07:00" con lai — dung FullParse kiem tra ngan chan dieu nay.</li>
     * </ul>
     *
     * @param isoString Chuoi TIMESTAMPTZ tu PostgREST (co the null hoac rong).
     * @return {@link Date} neu parse thanh cong; {@code null} neu input null/rong/khong hop le.
     */
    static Date parseIsoTimestamp(String isoString) {
        if (isoString == null || isoString.trim().isEmpty()) return null;
        String s = isoString.trim();

        // S07: Chuan hoa phan thap phan cua giay ve dung 3 chu so truoc khi parse.
        // Vi du: ".1" → ".100" (100ms), ".12" → ".120" (120ms), ".123456" → ".123" (cat micro).
        // Ham normalizeFractionalSeconds xu ly tat ca truong hop nay an toan.
        s = normalizeFractionalSeconds(s);

        // --- S07: Thu tung pattern, kiem tra toan bo input ---
        // Pattern co offset day du (uu tien de tranh nhap nhem fallback)
        String[] patternsWithOffset = {
                "yyyy-MM-dd'T'HH:mm:ss.SSSXXX",   // co thap phan + offset (+07:00 hoac Z)
                "yyyy-MM-dd'T'HH:mm:ssXXX",        // khong thap phan + offset
        };
        // Fallback neu khong co offset (gan UTC de tranh lech thiet bi)
        String[] patternsNoOffset = {
                "yyyy-MM-dd'T'HH:mm:ss.SSS",
                "yyyy-MM-dd'T'HH:mm:ss",
        };

        for (String pattern : patternsWithOffset) {
            Date d = tryParseFull(s, pattern, null);  // null = offset trong chuoi tu quyet dinh
            if (d != null) return d;
        }
        for (String pattern : patternsNoOffset) {
            Date d = tryParseFull(s, pattern, TimeZone.getTimeZone("UTC")); // gan UTC cho no-offset
            if (d != null) return d;
        }
        return null;
    }

    /**
     * Chuan hoa phan thap phan cua giay trong chuoi ISO timestamp.
     * Pad phan thap phan ngan hon 3 chu so; cat neu dai hon 3 chu so.
     * Neu chuoi khong co phan thap phan, tra ve nguyen ban.
     *
     * <p>Vi du:
     * <ul>
     *   <li>"2025-06-15T10:30:00.1+07:00"      → "2025-06-15T10:30:00.100+07:00"</li>
     *   <li>"2025-06-15T10:30:00.12+07:00"     → "2025-06-15T10:30:00.120+07:00"</li>
     *   <li>"2025-06-15T10:30:00.123456+07:00" → "2025-06-15T10:30:00.123+07:00"</li>
     *   <li>"2025-06-15T10:30:00+07:00"        → "2025-06-15T10:30:00+07:00" (giu nguyen)</li>
     * </ul>
     */
    private static String normalizeFractionalSeconds(String s) {
        // Tim vi tri dau cham thap phan ngay sau gio:phut:giay (dang HH:mm:ss.)
        // Bat dau tim sau 'T' de tranh nham voi dau cham trong ngay
        int tIdx = s.indexOf('T');
        if (tIdx < 0) return s;
        int dotIdx = s.indexOf('.', tIdx);
        if (dotIdx < 0) return s; // khong co phan thap phan

        // Tim vi tri ky tu bat dau phan offset sau chuoi thap phan
        // Phan offset: '+', '-' hoac 'Z'
        int endOfFrac = dotIdx + 1;
        while (endOfFrac < s.length()) {
            char c = s.charAt(endOfFrac);
            if (c == '+' || c == '-' || c == 'Z' || c == 'z') break;
            if (!Character.isDigit(c)) break;
            endOfFrac++;
        }

        String beforeDot = s.substring(0, dotIdx);        // "2025-06-15T10:30:00"
        String fracPart  = s.substring(dotIdx + 1, endOfFrac); // "1" / "12" / "123456"
        String afterFrac = s.substring(endOfFrac);        // "+07:00" / "Z" / ""

        // Chuan hoa fracPart ve dung 3 chu so
        if (fracPart.length() < 3) {
            // Pad '0' vao cuoi cho du 3 chu so
            StringBuilder sb = new StringBuilder(fracPart);
            while (sb.length() < 3) sb.append('0');
            fracPart = sb.toString();
        } else if (fracPart.length() > 3) {
            // Cat bo phan du
            fracPart = fracPart.substring(0, 3);
        }

        return beforeDot + "." + fracPart + afterFrac;
    }

    /**
     * Thu parse chuoi {@code s} voi pattern cho truoc va kiem tra toan bo chuoi da duoc tieu thu.
     *
     * <p>S07: {@link SimpleDateFormat#parse(String)} khong dam bao tieu thu het chuoi —
     * vi du pattern "yyyy-MM-dd'T'HH:mm:ss" co the chap nhan "2025-06-15T10:30:00+07:00"
     * va tra ve Date dung trong khi bo qua "+07:00" phan con lai. Dung {@link ParsePosition}
     * kiem tra {@code index == s.length()} de ngan chan dieu nay.
     *
     * @param s        Chuoi timestamp da chuan hoa.
     * @param pattern  Pattern SimpleDateFormat.
     * @param forceUtc Neu khac null, gan timezone nay cho SDF truoc khi parse
     *                 (dung cho fallback pattern khong co offset trong chuoi).
     * @return {@link Date} neu parse thanh cong va het chuoi; {@code null} neu that bai.
     */
    private static Date tryParseFull(String s, String pattern, TimeZone forceUtc) {
        try {
            SimpleDateFormat sdf = new SimpleDateFormat(pattern, Locale.US);
            sdf.setLenient(false); // S07: khong cho phep ngay khong hop le tu chuan hoa
            if (forceUtc != null) {
                sdf.setTimeZone(forceUtc);
            }
            ParsePosition pos = new ParsePosition(0);
            Date date = sdf.parse(s, pos);
            // Kiem tra: parse phai tieu thu het chuoi (khong con ky tu thua)
            if (date != null && pos.getIndex() == s.length()) {
                return date;
            }
            return null;
        } catch (Exception e) {
            return null;
        }
    }

    private static String formatInTimezone(Date date, String pattern, String timeZoneId) {
        if (date == null) return "";
        SimpleDateFormat sdf = new SimpleDateFormat(pattern, new Locale("vi", "VN"));
        sdf.setTimeZone(TimeZone.getTimeZone(timeZoneId != null ? timeZoneId : DEFAULT_TIMEZONE));
        return sdf.format(date);
    }
}
