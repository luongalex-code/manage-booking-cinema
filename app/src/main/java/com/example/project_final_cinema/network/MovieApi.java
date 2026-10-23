package com.example.project_final_cinema.network;

import com.example.project_final_cinema.model.Movie;
import java.util.List;
import okhttp3.ResponseBody;
import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.Query;

public interface MovieApi {
    String MOVIE_COLUMNS = "id,title,original_title,synopsis,duration_minutes,release_date,"
            + "age_rating,language_code,country_code,poster_path,backdrop_path,trailer_url,"
            + "publication_status,created_at,updated_at";

    @GET("movies?select=" + MOVIE_COLUMNS + "&publication_status=eq.PUBLISHED")
    Call<List<Movie>> getPublishedMovies(@Query("limit") int limit,
            @Query("offset") int offset, @Query("order") String order);

    @GET("movies?select=" + MOVIE_COLUMNS + "&publication_status=eq.PUBLISHED&limit=1")
    Call<List<Movie>> getMovieById(@Query("id") String idFilter);

    @GET("movies?select=" + MOVIE_COLUMNS + "&publication_status=eq.PUBLISHED")
    Call<List<Movie>> searchMovies(@Query("title") String titleFilter,
            @Query("limit") int limit, @Query("offset") int offset, @Query("order") String order);

    // Retained for the existing MainActivity diagnostic; new screens use MovieRepository.
    @GET("movies")
    Call<ResponseBody> testConnection(@Query("select") String columns, @Query("limit") int limit);
}
