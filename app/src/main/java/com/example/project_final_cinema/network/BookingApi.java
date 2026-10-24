package com.example.project_final_cinema.network;

import com.example.project_final_cinema.data.dto.BookingHoldStatusDTO;
import com.example.project_final_cinema.data.dto.HoldBookingRequestDTO;
import com.example.project_final_cinema.data.dto.HoldBookingResponseDTO;
import com.example.project_final_cinema.data.dto.ReleaseHoldResponseDTO;
import com.example.project_final_cinema.data.dto.SeatAvailabilityDTO;
import java.util.List;
import java.util.Map;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.POST;
import retrofit2.http.Query;

public interface BookingApi {
    @GET("seat_availability")
    Call<List<SeatAvailabilityDTO>> getSeatAvailability(
            @Header("Authorization") String authToken,
            @Query("showtime_id") String showtimeIdFilter,
            @Query("order") String order
    );

    @POST("rpc/get_my_active_hold_seats")
    Call<List<String>> getMyActiveHoldSeats(
            @Header("Authorization") String authToken,
            @Body Map<String, String> body
    );

    @POST("rpc/hold_seats_and_create_booking")
    Call<HoldBookingResponseDTO> holdSeatsAndCreateBooking(
            @Header("Authorization") String authToken,
            @Body HoldBookingRequestDTO request
    );

    @GET("rpc/get_booking_hold_status")
    Call<BookingHoldStatusDTO> getBookingHoldStatus(
            @Header("Authorization") String authToken,
            @Query("p_booking_id") String bookingId
    );

    @POST("rpc/release_seat_hold")
    Call<ReleaseHoldResponseDTO> releaseSeatHold(
            @Header("Authorization") String authToken,
            @Body Map<String, String> body
    );
}
