package com.example.project_final_cinema.model;

import com.google.gson.annotations.SerializedName;
import java.util.Collections;
import java.util.List;

public final class BookingHold {
    @SerializedName("booking_id") private String bookingId;
    @SerializedName("booking_code") private String bookingCode;
    @SerializedName("showtime_id") private String showtimeId;
    @SerializedName("status") private String status;
    @SerializedName("currency") private String currency;
    @SerializedName("subtotal_vnd") private Long subtotalVnd;
    @SerializedName("discount_vnd") private Long discountVnd;
    @SerializedName("total_vnd") private Long totalVnd;
    @SerializedName("expires_at") private String expiresAt;
    @SerializedName("server_time") private String serverTime;
    @SerializedName("hold_duration_seconds") private Integer holdDurationSeconds;
    @SerializedName("seats") private List<BookingSeat> seats;

    public String getBookingId() { return bookingId; }
    public String getBookingCode() { return bookingCode != null ? bookingCode : ""; }
    public String getShowtimeId() { return showtimeId; }
    public String getStatus() { return status != null ? status : ""; }
    public String getCurrency() { return currency != null ? currency : "VND"; }
    public long getSubtotalVnd() { return subtotalVnd != null ? subtotalVnd : 0L; }
    public long getDiscountVnd() { return discountVnd != null ? discountVnd : 0L; }
    public long getTotalVnd() { return totalVnd != null ? totalVnd : 0L; }
    public String getExpiresAt() { return expiresAt; }
    public String getServerTime() { return serverTime; }
    public int getHoldDurationSeconds() { return holdDurationSeconds != null ? holdDurationSeconds : 0; }
    public List<BookingSeat> getSeats() { return seats != null ? seats : Collections.emptyList(); }
}
