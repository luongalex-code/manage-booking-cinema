package com.example.project_final_cinema.network;

import com.example.project_final_cinema.model.Showtime;
import java.util.List;
import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.Query;

public interface ShowtimeApi {
    String SHOWTIME_COLUMNS = "id,movie_id,room_id,starts_at,ends_at,status,sales_open_at,sales_close_at,created_at,updated_at,"
            + "screening_rooms(id,cinema_id,name,screen_type,is_active,cinemas(id,name,address_line,ward,city,country_code,time_zone,is_active)),"
            + "showtime_prices(showtime_id,seat_category,unit_price_vnd)";

    @GET("showtimes?select=" + SHOWTIME_COLUMNS)
    Call<List<Showtime>> getShowtimesByDateRange(
            @Query("movie_id") String movieIdFilter,
            @Query("status") String statusFilter,
            @Query("starts_at") List<String> startsAtFilters,
            @Query("order") String order
    );

    @GET("showtimes?select=" + SHOWTIME_COLUMNS)
    Call<List<Showtime>> getShowtimesByMovie(
            @Query("movie_id") String movieIdFilter,
            @Query("status") String statusFilter,
            @Query("order") String order
    );

    @GET("showtimes?select=" + SHOWTIME_COLUMNS + "&limit=1")
    Call<List<Showtime>> getShowtimeById(
            @Query("id") String idFilter
    );
}
