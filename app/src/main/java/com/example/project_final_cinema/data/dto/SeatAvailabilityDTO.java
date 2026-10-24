package com.example.project_final_cinema.data.dto;

import com.google.gson.annotations.SerializedName;

public class SeatAvailabilityDTO {
    @SerializedName("showtime_id")
    private String showtimeId;

    @SerializedName("seat_id")
    private String seatId;

    @SerializedName("seat_code")
    private String seatCode;

    @SerializedName("row_label")
    private String rowLabel;

    @SerializedName("seat_number")
    private Integer seatNumber;

    @SerializedName("seat_category")
    private String seatCategory;

    @SerializedName("display_state")
    private String displayState;

    @SerializedName("hold_expires_at")
    private String holdExpiresAt;

    public SeatAvailabilityDTO() {}

    public String getShowtimeId() { return showtimeId; }
    public String getSeatId() { return seatId; }
    public String getSeatCode() { return seatCode != null ? seatCode : ""; }
    public String getRowLabel() { return rowLabel != null ? rowLabel : ""; }
    public Integer getSeatNumber() { return seatNumber; }
    public String getSeatCategory() { return seatCategory != null ? seatCategory : "STANDARD"; }
    public String getDisplayState() { return displayState != null ? displayState : "AVAILABLE"; }
    public String getHoldExpiresAt() { return holdExpiresAt; }
}
