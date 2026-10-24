package com.example.project_final_cinema.data.dto;

import com.google.gson.annotations.SerializedName;
import java.util.List;

public class HoldBookingRequestDTO {
    @SerializedName("p_showtime_id")
    private String showtimeId;

    @SerializedName("p_seat_ids")
    private List<String> seatIds;

    @SerializedName("p_client_request_id")
    private String clientRequestId;

    public HoldBookingRequestDTO(String showtimeId, List<String> seatIds, String clientRequestId) {
        this.showtimeId = showtimeId;
        this.seatIds = java.util.Collections.unmodifiableList(new java.util.ArrayList<>(seatIds));
        this.clientRequestId = clientRequestId;
    }

    public String getShowtimeId() { return showtimeId; }
    public List<String> getSeatIds() { return seatIds; }
    public String getClientRequestId() { return clientRequestId; }
}
