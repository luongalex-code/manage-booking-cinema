package com.example.project_final_cinema.model;

import com.google.gson.annotations.SerializedName;

public class Seat {
    @SerializedName(value = "id", alternate = {"seat_id"})
    private String id;

    @SerializedName("row_label")
    private String rowLabel;

    @SerializedName("seat_number")
    private Integer seatNumber;

    @SerializedName("seat_code")
    private String seatCode;

    @SerializedName("seat_category")
    private String seatCategory;

    @SerializedName("display_state")
    private String displayState;

    @SerializedName("hold_expires_at")
    private String holdExpiresAt;

    public Seat() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getRowLabel() { return rowLabel != null ? rowLabel : ""; }
    public void setRowLabel(String rowLabel) { this.rowLabel = rowLabel; }

    public Integer getSeatNumber() { return seatNumber; }
    public void setSeatNumber(Integer seatNumber) { this.seatNumber = seatNumber; }

    public String getSeatCode() { return seatCode != null ? seatCode : getSeatLabel(); }
    public void setSeatCode(String seatCode) { this.seatCode = seatCode; }

    public String getSeatCategory() { return seatCategory != null ? seatCategory : "STANDARD"; }
    public void setSeatCategory(String seatCategory) { this.seatCategory = seatCategory; }
    public String getSeatType() { return getSeatCategory(); }
    public void setSeatType(String seatType) { this.seatCategory = seatType; }

    public String getDisplayState() { return displayState != null ? displayState : "AVAILABLE"; }
    public void setDisplayState(String displayState) { this.displayState = displayState; }

    public String getHoldExpiresAt() { return holdExpiresAt; }
    public void setHoldExpiresAt(String holdExpiresAt) { this.holdExpiresAt = holdExpiresAt; }

    public boolean isAvailable() { return "AVAILABLE".equalsIgnoreCase(getDisplayState()); }

    public String getSeatLabel() {
        if (seatCode != null && !seatCode.trim().isEmpty()) return seatCode.trim();
        String row = getRowLabel();
        if (seatNumber != null) {
            return row + seatNumber;
        }
        return row;
    }
}
