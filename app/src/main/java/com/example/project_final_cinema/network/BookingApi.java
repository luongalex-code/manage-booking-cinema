package com.example.project_final_cinema.network;

import com.example.project_final_cinema.model.BookingHold;
import com.example.project_final_cinema.model.BookingConfirmationResult;
import com.example.project_final_cinema.model.Seat;
import com.google.gson.annotations.SerializedName;
import java.util.List;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.POST;
import retrofit2.http.Query;

public interface BookingApi {
    @GET("seat_availability?select=showtime_id,seat_id,seat_code,row_label,seat_number,seat_category,display_state,hold_expires_at")
    Call<List<Seat>> getSeatAvailability(@Query("showtime_id") String showtimeFilter,
                                         @Query("order") String order);

    @POST("rpc/hold_seats_and_create_booking")
    Call<BookingHold> holdSeats(@Body HoldSeatsRequest request);

    @POST("rpc/release_seat_hold")
    Call<ReleaseHoldResponse> releaseHold(@Body ReleaseHoldRequest request);

    @POST("rpc/confirm_demo_payment")
    Call<BookingConfirmationResult> confirmDemoPayment(@Body DemoPaymentRequest request);

    final class HoldSeatsRequest {
        @SerializedName("p_showtime_id") final String showtimeId;
        @SerializedName("p_seat_ids") final List<String> seatIds;
        @SerializedName("p_client_request_id") final String clientRequestId;

        public HoldSeatsRequest(String showtimeId, List<String> seatIds, String clientRequestId) {
            this.showtimeId = showtimeId;
            this.seatIds = seatIds;
            this.clientRequestId = clientRequestId;
        }
    }

    final class ReleaseHoldRequest {
        @SerializedName("p_booking_id") final String bookingId;
        public ReleaseHoldRequest(String bookingId) { this.bookingId = bookingId; }
    }

    final class DemoPaymentRequest {
        @SerializedName("p_booking_id") final String bookingId;
        @SerializedName("p_provider") final String provider;
        @SerializedName("p_idempotency_key") final String idempotencyKey;

        public DemoPaymentRequest(String bookingId, String provider, String idempotencyKey) {
            this.bookingId = bookingId;
            this.provider = provider;
            this.idempotencyKey = idempotencyKey;
        }
    }

    final class ReleaseHoldResponse {
        @SerializedName("success") private Boolean success;
        public boolean isSuccess() { return Boolean.TRUE.equals(success); }
    }
}
