package com.example.project_final_cinema.model;

import com.google.gson.annotations.SerializedName;

public final class BookingSeat {
    @SerializedName("seat_id") private String seatId;
    @SerializedName("seat_code") private String seatCode;
    @SerializedName("seat_category") private String seatCategory;
    @SerializedName("unit_price_vnd") private Long unitPriceVnd;

    public String getSeatId() { return seatId; }
    public String getSeatCode() { return seatCode != null ? seatCode : ""; }
    public String getSeatCategory() { return seatCategory != null ? seatCategory : "STANDARD"; }
    public long getUnitPriceVnd() { return unitPriceVnd != null ? unitPriceVnd : 0L; }
}
