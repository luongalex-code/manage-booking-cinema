
package com.example.project_final_cinema.network;

import com.example.project_final_cinema.model.Movie;
import java.util.List;
import retrofit2.Call;
import retrofit2.http.GET;
import retrofit2.http.Query;

public interface MovieApi {
    String MOVIE_COLUMNS = "id,title,original_title,synopsis,duration_minutes,release_date,"
            + "age_rating,language_code,country_code,poster_path,backdrop_path,trailer_url,"
            + "publication_status,created_at,updated_at,"
            + "movie_genres(genres(id,name,slug))";

    String NOW_SHOWING_COLUMNS = MOVIE_COLUMNS + ",showtimes!inner(id)";

    // Lấy toàn bộ phim đã công bố.
    @GET("movies?select=" + MOVIE_COLUMNS + "&publication_status=eq.PUBLISHED")
    Call<List<Movie>> getAllPublishedMovies(
            @Query("limit") int limit,
            @Query("offset") int offset,
            @Query("order") String order);

    // Tìm kiếm toàn bộ phim đã công bố.
    @GET("movies?select=" + MOVIE_COLUMNS + "&publication_status=eq.PUBLISHED")
    Call<List<Movie>> searchAllPublishedMovies(
            @Query("title") String titleFilter,
            @Query("limit") int limit,
            @Query("offset") int offset,
            @Query("order") String order);

    @GET("movies?select=" + NOW_SHOWING_COLUMNS + "&publication_status=eq.PUBLISHED")
    Call<List<Movie>> getNowShowingMovies(
            @Query("release_date") String releaseDateFilter,
            @Query("showtimes.status") String showtimeStatusFilter,
            @Query("showtimes.ends_at") String showtimeEndFilter,
            @Query("limit") int limit,
            @Query("offset") int offset,
            @Query("order") String order);

    @GET("movies?select=" + MOVIE_COLUMNS + "&publication_status=eq.PUBLISHED")
    Call<List<Movie>> getUpcomingMovies(
            @Query("release_date") String releaseDateFilter,
            @Query("limit") int limit,
            @Query("offset") int offset,
            @Query("order") String order);

    @GET("movies?select=" + NOW_SHOWING_COLUMNS + "&publication_status=eq.PUBLISHED"
            + "&showtimes.status=eq.SCHEDULED")
    Call<List<Movie>> getUpcomingMoviesOnShowtimeDate(
            @Query("release_date") String releaseDateFilter,
            @Query("title") String titleFilter,
            @Query("showtimes.starts_at") List<String> startFilters,
            @Query("limit") int limit,
            @Query("order") String order);

    @GET("movies?select=" + MOVIE_COLUMNS + "&publication_status=eq.PUBLISHED&limit=1")
    Call<List<Movie>> getMovieById(
            @Query("id") String idFilter);

    @GET("movies?select=" + NOW_SHOWING_COLUMNS + "&publication_status=eq.PUBLISHED")
    Call<List<Movie>> searchNowShowingMovies(
            @Query("title") String titleFilter,
            @Query("release_date") String releaseDateFilter,
            @Query("showtimes.status") String showtimeStatusFilter,
            @Query("showtimes.ends_at") String showtimeEndFilter,
            @Query("limit") int limit,
            @Query("offset") int offset,
            @Query("order") String order);

    @GET("movies?select=" + MOVIE_COLUMNS + "&publication_status=eq.PUBLISHED")
    Call<List<Movie>> searchUpcomingMovies(
            @Query("title") String titleFilter,
            @Query("release_date") String releaseDateFilter,
            @Query("limit") int limit,
            @Query("offset") int offset,
            @Query("order") String order);

}
