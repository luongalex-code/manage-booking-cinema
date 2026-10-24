package com.example.project_final_cinema.data.dto;

import com.google.gson.annotations.SerializedName;

public class ReleaseHoldResponseDTO {
    @SerializedName("success")
    private Boolean success;

    @SerializedName("booking_id")
    private String bookingId;

    @SerializedName("released_seat_count")
    private Integer releasedSeatCount;

    @SerializedName("message")
    private String message;

    public ReleaseHoldResponseDTO() {}

    public Boolean getSuccess() { return success != null && success; }
    public String getBookingId() { return bookingId; }
    public Integer getReleasedSeatCount() { return releasedSeatCount; }
    public String getMessage() { return message; }
}
