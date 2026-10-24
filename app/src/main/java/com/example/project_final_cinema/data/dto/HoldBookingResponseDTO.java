package com.example.project_final_cinema.data.dto;

import com.google.gson.annotations.SerializedName;
import java.text.NumberFormat;
import java.util.List;
import java.util.Locale;

public class HoldBookingResponseDTO {
    @SerializedName("booking_id")
    private String bookingId;

    @SerializedName("booking_code")
    private String bookingCode;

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

    @SerializedName("expires_at")
    private String expiresAt;

    @SerializedName("server_time")
    private String serverTime;

    @SerializedName("hold_duration_seconds")
    private Integer holdDurationSeconds;

    @SerializedName("seats")
    private List<BookingSeatDTO> seats;

    @SerializedName("idempotent_replayed")
    private Boolean idempotentReplayed;

    public HoldBookingResponseDTO() {}

    public String getBookingId() { return bookingId; }
    public String getBookingCode() { return bookingCode != null ? bookingCode : ""; }
    public String getShowtimeId() { return showtimeId; }
    public String getStatus() { return status != null ? status : ""; }
    public String getCurrency() { return currency != null ? currency : ""; }
    public Long getSubtotalVnd() { return subtotalVnd; }
    public Long getDiscountVnd() { return discountVnd; }
    public Long getTotalVnd() { return totalVnd != null ? totalVnd : 0L; }
    public String getExpiresAt() { return expiresAt; }
    public String getServerTime() { return serverTime; }
    public Integer getHoldDurationSeconds() { return holdDurationSeconds != null ? holdDurationSeconds : 600; }
    public List<BookingSeatDTO> getSeats() { return seats; }
    public Boolean getIdempotentReplayed() { return idempotentReplayed != null && idempotentReplayed; }

    public String getFormattedTotalPrice() {
        Long total = getTotalVnd();
        return NumberFormat.getInstance(new Locale("vi", "VN")).format(total) + " Ä‘";
    }

    public boolean isValid() {
        if (bookingId == null || showtimeId == null || status == null || !"VND".equals(currency)
                || totalVnd == null || totalVnd <= 0 || seats == null || seats.isEmpty()
                || BookingTime.parse(serverTime) == null || BookingTime.parse(expiresAt) == null) return false;
        try { java.util.UUID.fromString(bookingId); java.util.UUID.fromString(showtimeId); }
        catch (IllegalArgumentException e) { return false; }
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (BookingSeatDTO seat : seats) {
            if (seat == null || seat.getSeatId() == null || seat.getSeatCode() == null
                    || seat.getUnitPriceVnd() == null || seat.getUnitPriceVnd() <= 0
                    || !ids.add(seat.getSeatId())) return false;
        }
        return "PENDING_PAYMENT".equals(status);
    }
}
