package com.example.project_final_cinema.model;

import com.google.gson.annotations.SerializedName;
import java.text.NumberFormat;
import java.util.Locale;

/**
 * Model ánh xạ bảng {@code public.tickets} trong Supabase.
 *
 * <p>Theo schema:
 * <ul>
 *   <li>{@code id}: Khóa chính (UUID)</li>
 *   <li>{@code booking_item_id}: Tham chiếu {@code booking_items(id)}</li>
 *   <li>{@code ticket_code}: Mã vé điện tử duy nhất (UUID)</li>
 *   <li>{@code status}: Trạng thái vé ({@code ISSUED}, {@code USED}, {@code VOID})</li>
 *   <li>{@code issued_at}: Dấu thời gian xuất vé (TIMESTAMPTZ)</li>
 *   <li>{@code checked_in_at}: Dấu thời gian soát vé/check-in (TIMESTAMPTZ, nullable)</li>
 *   <li>{@code checked_in_by}: Người thực hiện soát vé (UUID, nullable)</li>
 *   <li>{@code voided_at}: Dấu thời gian hủy vé (TIMESTAMPTZ, nullable)</li>
 * </ul>
 */
public class Ticket {
    private static final long CANCELLATION_CUTOFF_MS = 60L * 60L * 1000L;
    @SerializedName("id")
    private String id;

    @SerializedName("booking_item_id")
    private String bookingItemId;

    @SerializedName("ticket_code")
    private String ticketCode;

    @SerializedName("status")
    private String status;

    @SerializedName(value = "issued_at", alternate = {"created_at"})
    private String issuedAt;

    @SerializedName("checked_in_at")
    private String checkedInAt;

    @SerializedName("checked_in_by")
    private String checkedInBy;

    @SerializedName("voided_at")
    private String voidedAt;

    @SerializedName("updated_at")
    private String updatedAt;

    @SerializedName(value = "booking_item", alternate = {"booking_items"})
    private BookingItem bookingItem;

    public Ticket() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getBookingItemId() { return bookingItemId; }
    public void setBookingItemId(String bookingItemId) { this.bookingItemId = bookingItemId; }

    public String getTicketCode() { return ticketCode != null ? ticketCode : ""; }
    public void setTicketCode(String ticketCode) { this.ticketCode = ticketCode; }

    public String getStatus() { return status != null ? status : ""; }
    public void setStatus(String status) { this.status = status; }

    public String getIssuedAt() { return issuedAt; }
    public void setIssuedAt(String issuedAt) { this.issuedAt = issuedAt; }

    public String getCreatedAt() { return issuedAt; }
    public void setCreatedAt(String createdAt) { this.issuedAt = createdAt; }

    public String getCheckedInAt() { return checkedInAt; }
    public void setCheckedInAt(String checkedInAt) { this.checkedInAt = checkedInAt; }

    public String getCheckedInBy() { return checkedInBy; }
    public void setCheckedInBy(String checkedInBy) { this.checkedInBy = checkedInBy; }

    public String getVoidedAt() { return voidedAt; }
    public void setVoidedAt(String voidedAt) { this.voidedAt = voidedAt; }

    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }

    public BookingItem getBookingItem() { return bookingItem; }
    public void setBookingItem(BookingItem bookingItem) { this.bookingItem = bookingItem; }

    // =========================================================================
    // Tiện ích hiển thị giao diện (UI Helpers)
    // =========================================================================

    public String getMovieTitle() {
        if (bookingItem != null && bookingItem.getShowtime() != null && bookingItem.getShowtime().getMovie() != null) {
            String title = bookingItem.getShowtime().getMovie().getTitle();
            return title != null && !title.trim().isEmpty() ? title : "Chưa có tên phim";
        }
        return "Chưa có tên phim";
    }

    public String getMoviePosterPath() {
        if (bookingItem != null && bookingItem.getShowtime() != null && bookingItem.getShowtime().getMovie() != null) {
            return bookingItem.getShowtime().getMovie().getPosterPath();
        }
        return null;
    }

    public String getMovieDurationText() {
        if (bookingItem != null && bookingItem.getShowtime() != null && bookingItem.getShowtime().getMovie() != null) {
            Integer duration = bookingItem.getShowtime().getMovie().getDurationMinutes();
            if (duration != null && duration > 0) {
                return duration + " phút";
            }
        }
        return "";
    }

    public String getCinemaAndRoomName() {
        if (bookingItem != null && bookingItem.getShowtime() != null) {
            Showtime st = bookingItem.getShowtime();
            String cinema = st.getCinemaName();
            String room = st.getRoomName();
            if (!cinema.isEmpty() && !room.isEmpty()) return room + " (" + cinema + ")";
            if (!room.isEmpty()) return room;
            if (!cinema.isEmpty()) return cinema;
        }
        return "Phòng chiếu";
    }

    public String getShowtimeFormattedDateTime() {
        if (bookingItem != null && bookingItem.getShowtime() != null) {
            Showtime st = bookingItem.getShowtime();
            String start = st.getFormattedStartTime();
            String date = st.getFormattedDate();
            if (!start.isEmpty() && !date.isEmpty()) return start + " - " + date;
            if (!start.isEmpty()) return start;
            if (!date.isEmpty()) return date;
        }
        return "";
    }

    public String getSeatName() {
        if (bookingItem != null) {
            String label = bookingItem.getSeatLabel();
            if (label != null && !label.isEmpty()) return label;
        }
        return "Ghế";
    }

    public Long getPriceVnd() {
        if (bookingItem != null && bookingItem.getUnitPriceVnd() != null) {
            return bookingItem.getUnitPriceVnd();
        }
        return null;
    }

    public Long getBookingTotalVnd() {
        return bookingItem != null && bookingItem.getBooking() != null
                ? bookingItem.getBooking().getTotalVnd() : null;
    }

    public boolean canCancel(long nowMillis) {
        if (!"ISSUED".equalsIgnoreCase(getStatus()) || bookingItem == null
                || bookingItem.getShowtime() == null) return false;
        java.util.Date startsAt = bookingItem.getShowtime().getStartsAtDate();
        return startsAt != null && nowMillis < startsAt.getTime() - CANCELLATION_CUTOFF_MS;
    }

    public String getFormattedPrice() {
        Long p = getPriceVnd();
        if (p == null || p <= 0) return "";
        return NumberFormat.getInstance(new Locale("vi", "VN")).format(p) + " đ";
    }

    public String getStatusDisplay() {
        if (status == null || status.trim().isEmpty()) {
            return "Chưa xác định";
        }
        String s = status.trim().toUpperCase(Locale.ROOT);
        switch (s) {
            case "ISSUED":
                return "Đã đặt thành công";
            case "USED":
                return "Đã sử dụng";
            case "VOID":
                return "Đã hủy";
            default:
                return "Không xác định";
        }
    }
}
