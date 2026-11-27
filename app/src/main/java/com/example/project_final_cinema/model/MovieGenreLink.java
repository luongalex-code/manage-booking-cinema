package com.example.project_final_cinema.model;

import com.google.gson.annotations.SerializedName;

public class MovieGenreLink {
    @SerializedName("genres")
    private Genre genre;

    public Genre getGenre() { return genre; }
    public void setGenre(Genre genre) { this.genre = genre; }
}
