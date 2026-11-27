package com.example.project_final_cinema.data;

import android.content.Context;
import android.util.Log;

import com.example.project_final_cinema.model.Movie;

import org.json.JSONObject;

import java.io.InputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

import okhttp3.HttpUrl;

public final class MovieOverrideProvider {

    private static final String TAG = "MovieOverrideProvider";
    private static final String FILE_NAME = "movie_media.json";

    private static volatile JSONObject overrides = null;
    private static boolean initialized = false;

    private MovieOverrideProvider() {
    }

    public static synchronized void initialize(Context context) {

        if (initialized) {
            return;
        }

        try (InputStream input =
                     context.getAssets().open(FILE_NAME);
             ByteArrayOutputStream output =
                     new ByteArrayOutputStream()) {

            byte[] buffer = new byte[4096];
            int length;

            while ((length = input.read(buffer)) != -1) {
                output.write(buffer, 0, length);
            }

            String json = new String(
                    output.toByteArray(),
                    StandardCharsets.UTF_8
            );

            overrides = new JSONObject(json);
            initialized = true;

            Log.d(TAG, "Loaded " + overrides.length()
                    + " movie overrides");

        } catch (Exception e) {
            Log.e(TAG, "Cannot load " + FILE_NAME, e);
        }
    }

    public static Movie apply(Movie movie) {

        if (movie == null || movie.getId() == null) {
            return movie;
        }

        if (!initialized || overrides == null) {
            return movie;
        }

        JSONObject data = overrides.optJSONObject(
                movie.getId()
        );

        if (data == null) {
            return movie;
        }

        movie.setTitle(
                getValue(data, "title", movie.getTitle())
        );

        movie.setSynopsis(
                getValue(data, "synopsis", movie.getSynopsis())
        );

        movie.setPosterPath(
                getUrl(data, "poster_url", movie.getPosterPath())
        );

        movie.setBackdropPath(
                getUrl(data, "backdrop_url", movie.getBackdropPath())
        );

        movie.setTrailerUrl(
                getUrl(data, "trailer_url", movie.getTrailerUrl())
        );

        Log.d(TAG, "Applied override: " + movie.getId());

        return movie;
    }

    private static String getValue(
            JSONObject data,
            String key,
            String originalValue
    ) {

        Object rawValue = data.opt(key);

        if (!(rawValue instanceof String)) {
            return originalValue;
        }

        String value = ((String) rawValue).trim();

        return value.isEmpty() ? originalValue : value;
    }

    private static String getUrl(
            JSONObject data,
            String key,
            String originalValue
    ) {

        String value = getValue(data, key, null);

        if (value == null) {
            return originalValue;
        }

        HttpUrl url = HttpUrl.parse(value);

        if (url == null || !url.isHttps()
                || !url.username().isEmpty()
                || !url.password().isEmpty()) {
            return originalValue;
        }

        return url.toString();
    }
}
