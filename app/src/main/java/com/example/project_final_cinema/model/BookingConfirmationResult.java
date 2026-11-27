package com.example.project_final_cinema.model;

import com.google.gson.annotations.SerializedName;
import java.util.Collections;
import java.util.List;

public final class BookingConfirmationResult {
    @SerializedName("success") private Boolean success;
    @SerializedName("booking_id") private String bookingId;
    @SerializedName("booking_code") private String bookingCode;
    @SerializedName("status") private String status;
    @SerializedName("total_vnd") private Long totalVnd;
    @SerializedName("ticket_ids") private List<String> ticketIds;

    public boolean isSuccess() { return Boolean.TRUE.equals(success); }
    public String getBookingId() { return bookingId; }
    public String getBookingCode() { return bookingCode != null ? bookingCode : ""; }
    public String getStatus() { return status != null ? status : ""; }
    public long getTotalVnd() { return totalVnd != null ? totalVnd : 0L; }
    public List<String> getTicketIds() { return ticketIds != null ? ticketIds : Collections.emptyList(); }
}
