package com.example.project_final_cinema.model;

import com.google.gson.annotations.SerializedName;

/**
 * Model ánh xạ bảng {@code public.booking_items} trong Supabase.
 *
 * <p>Theo schema:
 * <ul>
 *   <li>{@code id}: Khóa chính (UUID)</li>
 *   <li>{@code booking_id}: Khóa ngoại tham chiếu {@code bookings(id, showtime_id)}</li>
 *   <li>{@code showtime_id}: Suất chiếu tương ứng</li>
 *   <li>{@code seat_id}: Mã ghế vật lý</li>
 *   <li>{@code seat_code_snapshot}: Mã hiển thị của ghế tại thời điểm đặt (ví dụ: "A1", "F12")</li>
 *   <li>{@code seat_category_snapshot}: Loại ghế ("STANDARD", "VIP")</li>
 *   <li>{@code unit_price_vnd}: Giá vé đơn chiếc (VND)</li>
 *   <li>{@code created_at}: Thời gian tạo bản ghi</li>
 * </ul>
 */
public class BookingItem {
    @SerializedName("id")
    private String id;

    @SerializedName("booking_id")
    private String bookingId;

    @SerializedName("showtime_id")
    private String showtimeId;

    @SerializedName("seat_id")
    private String seatId;

    @SerializedName("seat_code_snapshot")
    private String seatCodeSnapshot;

    @SerializedName("seat_category_snapshot")
    private String seatCategorySnapshot;

    @SerializedName("unit_price_vnd")
    private Long unitPriceVnd;

    @SerializedName("created_at")
    private String createdAt;

    @SerializedName(value = "booking", alternate = {"bookings"})
    private Booking booking;

    @SerializedName(value = "showtime", alternate = {"showtimes"})
    private Showtime showtime;

    @SerializedName(value = "seat", alternate = {"seats"})
    private Seat seat;

    public BookingItem() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getBookingId() { return bookingId; }
    public void setBookingId(String bookingId) { this.bookingId = bookingId; }

    public String getShowtimeId() { return showtimeId; }
    public void setShowtimeId(String showtimeId) { this.showtimeId = showtimeId; }

    public String getSeatId() { return seatId; }
    public void setSeatId(String seatId) { this.seatId = seatId; }

    public String getSeatCodeSnapshot() { return seatCodeSnapshot; }
    public void setSeatCodeSnapshot(String seatCodeSnapshot) { this.seatCodeSnapshot = seatCodeSnapshot; }

    public String getSeatCategorySnapshot() { return seatCategorySnapshot; }
    public void setSeatCategorySnapshot(String seatCategorySnapshot) { this.seatCategorySnapshot = seatCategorySnapshot; }

    public Long getUnitPriceVnd() { return unitPriceVnd; }
    public void setUnitPriceVnd(Long unitPriceVnd) { this.unitPriceVnd = unitPriceVnd; }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }

    public Booking getBooking() { return booking; }
    public void setBooking(Booking booking) { this.booking = booking; }

    public Showtime getShowtime() {
        if (showtime != null) return showtime;
        if (booking != null && booking.getShowtime() != null) return booking.getShowtime();
        return null;
    }
    public void setShowtime(Showtime showtime) { this.showtime = showtime; }

    public Seat getSeat() {
        if (seat != null) return seat;
        if (seatCodeSnapshot != null && !seatCodeSnapshot.isEmpty()) {
            Seat s = new Seat();
            s.setId(seatId);
            s.setRowLabel(seatCodeSnapshot);
            s.setSeatType(seatCategorySnapshot != null ? seatCategorySnapshot : "STANDARD");
            return s;
        }
        return null;
    }
    public void setSeat(Seat seat) { this.seat = seat; }

    /**
     * Lấy nhãn hiển thị của ghế từ snapshot cơ sở dữ liệu (ví dụ "A1", "H8").
     */
    public String getSeatLabel() {
        if (seatCodeSnapshot != null && !seatCodeSnapshot.trim().isEmpty()) {
            return seatCodeSnapshot.trim();
        }
        if (seat != null) {
            return seat.getSeatLabel();
        }
        return "Ghế";
    }
}
