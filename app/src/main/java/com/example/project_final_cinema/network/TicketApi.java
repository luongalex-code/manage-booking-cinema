package com.example.project_final_cinema.network;

import com.example.project_final_cinema.model.Ticket;
import java.util.List;
import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.Header;
import retrofit2.http.Query;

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

    @GET("tickets?select=" + TICKET_COLUMNS + "&limit=1")
    Call<List<Ticket>> getTicketById(
            @Header("Authorization") String authToken,
            @Query("id") String idFilter
    );
}
