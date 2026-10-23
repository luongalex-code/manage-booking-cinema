package com.example.project_final_cinema.model;

import com.google.gson.annotations.SerializedName;

public class Seat {
    @SerializedName("id")
    private String id;

    @SerializedName("row_label")
    private String rowLabel;

    @SerializedName("seat_number")
    private Integer seatNumber;

    @SerializedName("seat_type")
    private String seatType;

    public Seat() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getRowLabel() { return rowLabel != null ? rowLabel : ""; }
    public void setRowLabel(String rowLabel) { this.rowLabel = rowLabel; }

    public Integer getSeatNumber() { return seatNumber; }
    public void setSeatNumber(Integer seatNumber) { this.seatNumber = seatNumber; }

    public String getSeatType() { return seatType; }
    public void setSeatType(String seatType) { this.seatType = seatType; }

    public String getSeatLabel() {
        String row = getRowLabel();
        if (seatNumber != null) {
            return row + seatNumber;
        }
        return row;
    }
}
