package com.example.project_final_cinema.model;

import com.google.gson.annotations.SerializedName;
import java.text.NumberFormat;
import java.util.Locale;

public class ShowtimePrice {
    @SerializedName("showtime_id")
    private String showtimeId;

    @SerializedName("seat_category")
    private String seatCategory;

    @SerializedName("unit_price_vnd")
    private Long unitPriceVnd;

    public ShowtimePrice() {}

    public ShowtimePrice(String seatCategory, Long unitPriceVnd) {
        this.seatCategory = seatCategory;
        this.unitPriceVnd = unitPriceVnd;
    }

    public String getShowtimeId() { return showtimeId; }
    public void setShowtimeId(String showtimeId) { this.showtimeId = showtimeId; }

    public String getSeatCategory() { return seatCategory; }
    public void setSeatCategory(String seatCategory) { this.seatCategory = seatCategory; }

    public Long getUnitPriceVnd() { return unitPriceVnd; }
    public void setUnitPriceVnd(Long unitPriceVnd) { this.unitPriceVnd = unitPriceVnd; }

    public String getFormattedPrice() {
        if (unitPriceVnd == null) return "";
        return NumberFormat.getInstance(new Locale("vi", "VN")).format(unitPriceVnd) + " đ";
    }
}
