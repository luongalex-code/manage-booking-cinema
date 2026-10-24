package com.example.project_final_cinema.data.dto;

import com.google.gson.annotations.SerializedName;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;

public class BookingHoldStatusDTO {
    @SerializedName("booking_id")
    private String bookingId;

    @SerializedName("showtime_id")
    private String showtimeId;

    @SerializedName("status")
    private String status;

    @SerializedName("is_expired")
    private Boolean isExpired;

    @SerializedName("server_time")
    private String serverTime;

    @SerializedName("expires_at")
    private String expiresAt;

    @SerializedName("remaining_seconds")
    private Integer remainingSeconds;

    @SerializedName("currency")
    private String currency;

    @SerializedName("total_vnd")
    private Long totalVnd;

    @SerializedName("seats")
    private List<BookingSeatDTO> seats;

    public BookingHoldStatusDTO() {}

    public String getBookingId() { return bookingId; }
    public String getShowtimeId() { return showtimeId; }
    public String getStatus() { return status != null ? status : "PENDING_PAYMENT"; }
    public Boolean getIsExpired() { return isExpired != null && isExpired; }
    public String getServerTime() { return serverTime; }
    public String getExpiresAt() { return expiresAt; }
    public Integer getRemainingSeconds() { return remainingSeconds != null ? remainingSeconds : 0; }
    public String getCurrency() { return currency != null ? currency : "VND"; }
    public Long getTotalVnd() { return totalVnd != null ? totalVnd : 0L; }
    public List<BookingSeatDTO> getSeats() { return seats; }

    public String getFormattedTotalPrice() {
        Long total = getTotalVnd();
        return NumberFormat.getInstance(new Locale("vi", "VN")).format(total) + " đ";
    }
}
