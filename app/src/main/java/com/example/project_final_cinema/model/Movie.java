package com.example.project_final_cinema.model;

import com.google.gson.annotations.SerializedName;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public class Movie {
    @SerializedName("id")
    private String id;

    @SerializedName("title")
    private String title;

    @SerializedName("original_title")
    private String originalTitle;

    @SerializedName("synopsis")
    private String synopsis;

    @SerializedName("duration_minutes")
    private Integer durationMinutes;

    @SerializedName("release_date")
    private String releaseDate;

    @SerializedName("age_rating")
    private String ageRating;

    @SerializedName("language_code")
    private String languageCode;

    @SerializedName("country_code")
    private String countryCode;

    @SerializedName("poster_path")
    private String posterPath;

    @SerializedName("backdrop_path")
    private String backdropPath;

    @SerializedName("trailer_url")
    private String trailerUrl;

    @SerializedName("publication_status")
    private String publicationStatus;

    @SerializedName("created_at")
    private String createdAt;

    @SerializedName("updated_at")
    private String updatedAt;

    @SerializedName("movie_genres")
    private List<MovieGenreLink> movieGenres;

    private transient MovieCategory catalogCategory;

    public Movie() {}

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getOriginalTitle() { return originalTitle; }
    public void setOriginalTitle(String originalTitle) { this.originalTitle = originalTitle; }

    public String getSynopsis() { return synopsis; }
    public void setSynopsis(String synopsis) { this.synopsis = synopsis; }

    public Integer getDurationMinutes() { return durationMinutes; }
    public void setDurationMinutes(Integer durationMinutes) { this.durationMinutes = durationMinutes; }

    public String getReleaseDate() { return releaseDate; }
    public void setReleaseDate(String releaseDate) { this.releaseDate = releaseDate; }

    public String getAgeRating() { return ageRating; }
    public void setAgeRating(String ageRating) { this.ageRating = ageRating; }

    public String getLanguageCode() { return languageCode; }
    public void setLanguageCode(String languageCode) { this.languageCode = languageCode; }

    public String getCountryCode() { return countryCode; }
    public void setCountryCode(String countryCode) { this.countryCode = countryCode; }

    public String getPosterPath() { return posterPath; }
    public void setPosterPath(String posterPath) { this.posterPath = posterPath; }

    public String getBackdropPath() { return backdropPath; }
    public void setBackdropPath(String backdropPath) { this.backdropPath = backdropPath; }

    public String getTrailerUrl() { return trailerUrl; }
    public void setTrailerUrl(String trailerUrl) { this.trailerUrl = trailerUrl; }

    public String getPublicationStatus() { return publicationStatus; }
    public void setPublicationStatus(String publicationStatus) { this.publicationStatus = publicationStatus; }

    public String getCreatedAt() { return createdAt; }
    public void setCreatedAt(String createdAt) { this.createdAt = createdAt; }

    public String getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(String updatedAt) { this.updatedAt = updatedAt; }

    public List<MovieGenreLink> getMovieGenres() { return movieGenres; }
    public void setMovieGenres(List<MovieGenreLink> movieGenres) { this.movieGenres = movieGenres; }

    public String getGenreDisplayText() {
        if (movieGenres == null || movieGenres.isEmpty()) return "";
        Set<String> uniqueNames = new LinkedHashSet<>();
        for (MovieGenreLink link : movieGenres) {
            if (link == null || link.getGenre() == null) continue;
            String name = link.getGenre().getName();
            if (name != null && !name.trim().isEmpty()) uniqueNames.add(name.trim());
        }
        return String.join(" • ", new ArrayList<>(uniqueNames));
    }

    public MovieCategory getCatalogCategory() { return catalogCategory; }
    public void setCatalogCategory(MovieCategory catalogCategory) { this.catalogCategory = catalogCategory; }

}
