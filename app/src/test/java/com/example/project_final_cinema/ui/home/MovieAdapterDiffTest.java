package com.example.project_final_cinema.ui.home;

import com.example.project_final_cinema.model.Movie;
import com.example.project_final_cinema.model.MovieCategory;
import com.example.project_final_cinema.model.Genre;
import com.example.project_final_cinema.model.MovieGenreLink;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.*;

public class MovieAdapterDiffTest {
    @Test public void diffDetectsChangesInDisplayedFields() {
        Movie first = new Movie();
        first.setId("movie-id");
        Movie second = new Movie();
        second.setId("movie-id");
        assertTrue(MovieAdapter.MOVIE_DIFF.areItemsTheSame(first, second));
        assertTrue(MovieAdapter.MOVIE_DIFF.areContentsTheSame(first, second));
        second.setDurationMinutes(120);
        assertFalse(MovieAdapter.MOVIE_DIFF.areContentsTheSame(first, second));
        first.setDurationMinutes(120);
        second.setPosterPath("posters/mai.jpg");
        assertFalse(MovieAdapter.MOVIE_DIFF.areContentsTheSame(first, second));
        first.setPosterPath("posters/mai.jpg");
        second.setCatalogCategory(MovieCategory.UPCOMING);
        assertFalse(MovieAdapter.MOVIE_DIFF.areContentsTheSame(first, second));
        first.setCatalogCategory(MovieCategory.UPCOMING);
        Genre genre = new Genre();
        genre.setName("Hành động");
        MovieGenreLink link = new MovieGenreLink();
        link.setGenre(genre);
        second.setMovieGenres(Collections.singletonList(link));
        assertFalse(MovieAdapter.MOVIE_DIFF.areContentsTheSame(first, second));
        second.setId("another-id");
        assertFalse(MovieAdapter.MOVIE_DIFF.areItemsTheSame(first, second));
    }
}
