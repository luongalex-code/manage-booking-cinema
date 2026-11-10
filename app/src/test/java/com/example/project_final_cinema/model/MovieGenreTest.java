package com.example.project_final_cinema.model;

import java.util.Arrays;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class MovieGenreTest {
    @Test
    public void displayTextSkipsInvalidAndDuplicateGenres() {
        Movie movie = new Movie();
        movie.setMovieGenres(Arrays.asList(
                link("Hành động"),
                null,
                link("  Phiêu lưu  "),
                link("Hành động"),
                link(" ")));

        assertEquals("Hành động • Phiêu lưu", movie.getGenreDisplayText());
    }

    @Test
    public void displayTextIsEmptyWhenRelationsAreMissing() {
        assertEquals("", new Movie().getGenreDisplayText());
    }

    private MovieGenreLink link(String name) {
        Genre genre = new Genre();
        genre.setName(name);
        MovieGenreLink link = new MovieGenreLink();
        link.setGenre(genre);
        return link;
    }
}
