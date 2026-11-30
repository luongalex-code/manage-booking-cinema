package com.example.project_final_cinema.network;

import com.example.project_final_cinema.model.Ticket;
import java.util.List;
import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.Query;
import retrofit2.http.Body;
import retrofit2.http.POST;
import com.google.gson.annotations.SerializedName;

/**
 * Retrofit interface truy vấn bảng {@code public.tickets} qua Supabase PostgREST.
 *
 * <p>Mọi request đều được bảo vệ bởi chính sách RLS {@code tickets_read_self}:
 * Client authenticated chỉ đọc được các vé thuộc đơn đặt vé (bookings) của chính mình.
 *
 * <p>Cột và liên kết nhúng (embedding) được định nghĩa chính xác theo schema Supabase:
 * tickets -> booking_items -> bookings -> showtimes -> movies, screening_rooms -> cinemas.
 * Không truy vấn các cột không tồn tại như qr_code hay bảng giả định seats.
 */
public interface TicketApi {
    String TICKET_COLUMNS = "id,ticket_code,status,issued_at,checked_in_at,voided_at,"
            + "booking_items("
            + "id,booking_id,seat_id,seat_code_snapshot,seat_category_snapshot,unit_price_vnd,created_at,"
            + "bookings("
            + "id,booking_code,status,total_vnd,created_at,"
            + "showtimes("
            + "id,movie_id,room_id,starts_at,ends_at,status,"
            + "screening_rooms(id,cinema_id,name,screen_type,cinemas(id,name,address_line,city,time_zone)),"
            + "movies(id,title,original_title,synopsis,duration_minutes,release_date,age_rating,poster_path)"
            + ")"
            + ")"
            + ")";

    String TICKET_BY_BOOKING_COLUMNS = "id,ticket_code,status,issued_at,checked_in_at,voided_at,"
            + "booking_items!inner("
            + "id,booking_id,seat_id,seat_code_snapshot,seat_category_snapshot,unit_price_vnd,created_at,"
            + "bookings(id,booking_code,status,total_vnd,created_at,"
            + "showtimes(id,movie_id,room_id,starts_at,ends_at,status,"
            + "screening_rooms(id,cinema_id,name,screen_type,cinemas(id,name,address_line,city,time_zone)),"
            + "movies(id,title,original_title,synopsis,duration_minutes,release_date,age_rating,poster_path)))"
            + ")";

    @GET("tickets?select=" + TICKET_COLUMNS + "&order=issued_at.desc")
    Call<List<Ticket>> getMyTickets();

    @GET("tickets?select=" + TICKET_COLUMNS + "&order=issued_at.desc")
    Call<List<Ticket>> getMyTickets(
            @Header("Authorization") String authToken
    );

    @GET("tickets?select=" + TICKET_COLUMNS + "&limit=1")
    Call<List<Ticket>> getTicketById(
            @Query("id") String idFilter
    );

    @GET("tickets?select=" + TICKET_BY_BOOKING_COLUMNS + "&order=issued_at.asc")
    Call<List<Ticket>> getTicketsByBooking(
            @Query("booking_items.booking_id") String bookingIdFilter
    );

    @GET("tickets?select=" + TICKET_COLUMNS + "&limit=1")
    Call<List<Ticket>> getTicketById(
            @Header("Authorization") String authToken,
            @Query("id") String idFilter
    );

    @POST("rpc/cancel_confirmed_booking")
    Call<CancelBookingResponse> cancelConfirmedBooking(@Body CancelBookingRequest request);

    final class CancelBookingRequest {
        @SerializedName("p_booking_id") final String bookingId;
        public CancelBookingRequest(String bookingId) { this.bookingId = bookingId; }
    }

    final class CancelBookingResponse {
        @SerializedName("success") private Boolean success;
        @SerializedName("released_seat_count") private Integer releasedSeatCount;
        @SerializedName("refund_status") private String refundStatus;
        @SerializedName("refund_amount_vnd") private Long refundAmountVnd;
        @SerializedName("refund_reference") private String refundReference;
        @SerializedName("payment_provider") private String paymentProvider;
        public boolean isSuccess() { return Boolean.TRUE.equals(success); }
        public int getReleasedSeatCount() { return releasedSeatCount != null ? releasedSeatCount : 0; }
        public boolean isRefunded() { return "SUCCEEDED".equalsIgnoreCase(refundStatus); }
        public long getRefundAmountVnd() { return refundAmountVnd != null ? refundAmountVnd : 0L; }
        public String getRefundReference() { return refundReference != null ? refundReference : ""; }
        public String getPaymentProvider() { return paymentProvider != null ? paymentProvider : ""; }
    }
}
