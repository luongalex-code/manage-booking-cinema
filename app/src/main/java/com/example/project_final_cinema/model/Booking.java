package com.example.project_final_cinema.model;

import com.google.gson.annotations.SerializedName;

/**
 * Model ánh xạ bảng {@code public.bookings} trong Supabase.
 *
 * <p>Theo schema:
 * <ul>
 *   <li>{@code id}: Khóa chính (UUID)</li>
 *   <li>{@code booking_code}: Mã đặt chỗ công khai (TEXT, ví dụ: CIN-A1B2C3D4)</li>
 *   <li>{@code user_id}: Tham chiếu {@code auth.users(id)}</li>
 *   <li>{@code showtime_id}: Tham chiếu {@code showtimes(id)}</li>
 *   <li>{@code status}: Trạng thái đơn đặt (PENDING_PAYMENT, CONFIRMED, EXPIRED, CANCELLED, ...)</li>
 *   <li>{@code total_vnd}: Tổng tiền đơn vé sau giảm giá</li>
 *   <li>{@code created_at}, {@code confirmed_at}: Dấu thời gian do server duy trì</li>
 * </ul>
 */
public class Booking {
    @SerializedName("id")
    private String id;

    @SerializedName("booking_code")
    private String bookingCode;

    @SerializedName("user_id")
    private String userId;

    @SerializedName("showtime_id")
    private String showtimeId;

    @SerializedName("status")
    private String status;

    @SerializedName("currency")
    private String currency;

    @SerializedName("subtotal_vnd")
    private Long subtotalVnd;

    @SerializedName("discount_vnd")
    private Long discountVnd;

    @SerializedName("total_vnd")
    private Long totalVnd;

    @SerializedName("confirmed_at")
    private String confirmedAt;

    @SerializedName("created_at")
    private String createdAt;

    @SerializedName("updated_at")
    private String updatedAt;

    @SerializedName(value = "showtime", alternate = {"showtimes"})
    private Showtime showtime;

    public Booking() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getBookingCode() { return bookingCode != null ? bookingCode : ""; }
    public void setBookingCode(String bookingCode) { this.bookingCode = bookingCode; }

    public String getUserId() { return userId; }
    public void setUserId(String userId) { this.userId = userId; }

    public String getShowtimeId() { return showtimeId; }
    public void setShowtimeId(String showtimeId) { this.showtimeId = showtimeId; }

    public String getStatus() { return status != null ? status : "PENDING_PAYMENT"; }
    public void setStatus(String status) { this.status = status; }

    public String getCurrency() { return currency != null ? currency : "VND"; }
    public void setCurrency(String currency) { this.currency = currency; }

    public Long getSubtotalVnd() { return subtotalVnd; }
    public void setSubtotalVnd(Long subtotalVnd) { this.subtotalVnd = subtotalVnd; }

    public Long getDiscountVnd() { return discountVnd; }
    public void setDiscountVnd(Long discountVnd) { this.discountVnd = discountVnd; }

    public Long getTotalVnd() { return totalVnd; }
    public void setTotalVnd(Long totalVnd) { this.totalVnd = totalVnd; }

    public String getConfirmedAt() { return confirmedAt; }
    public void setConfirmedAt(String confirmedAt) { this.confirmedAt = confirmedAt; }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }

    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }

    public Showtime getShowtime() { return showtime; }
    public void setShowtime(Showtime showtime) { this.showtime = showtime; }
}
