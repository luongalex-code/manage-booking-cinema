package com.example.project_final_cinema.ui.home;

import com.example.project_final_cinema.BuildConfig;
import okhttp3.HttpUrl;

public final class PosterUrlResolver {
    private PosterUrlResolver() {}

    public static String resolve(String posterPath) {
        return resolve(posterPath, BuildConfig.SUPABASE_URL);
    }

    public static String resolve(String posterPath, String projectUrl) {
        if (posterPath == null || posterPath.trim().isEmpty()) return null;
        String path = posterPath.trim();
        HttpUrl url = HttpUrl.parse(path);
        if (url != null) {
            return url.isHttps() && url.username().isEmpty() && url.password().isEmpty()
                    ? url.toString() : null;
        }
        if (path.startsWith("/") || path.contains("\\")
                || path.matches("^[a-zA-Z][a-zA-Z0-9+.-]*:.*")) return null;
        HttpUrl base = projectUrl == null ? null : HttpUrl.parse(projectUrl.trim());
        if (base == null || !base.isHttps() || !base.username().isEmpty()
                || !base.password().isEmpty()) return null;
        HttpUrl.Builder builder = base.newBuilder()
                .encodedPath("/storage/v1/object/public/movie-posters/")
                .query(null).fragment(null);
        for (String segment : path.split("/", -1)) {
            if (segment.isEmpty() || segment.equals(".") || segment.equals("..")) return null;
            builder.addPathSegment(segment);
        }
        return builder.build().toString();
    }
}
