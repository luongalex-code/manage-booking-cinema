package com.example.project_final_cinema.ui.home;

import org.junit.Test;
import static org.junit.Assert.*;

public class PosterUrlResolverTest {
    private static final String PROJECT = "https://project.supabase.co";

    @Test public void relativePathUsesConfirmedPublicBucket() {
        assertEquals(PROJECT + "/storage/v1/object/public/movie-posters/posters/mai.jpg",
                PosterUrlResolver.resolve("posters/mai.jpg", PROJECT));
        assertEquals(PROJECT + "/storage/v1/object/public/movie-posters/posters/a%20b.jpg",
                PosterUrlResolver.resolve("posters/a b.jpg", PROJECT + "/"));
    }

    @Test public void fullHttpsUrlIsPreservedForLegacyData() {
        assertEquals("https://cdn.example.com/mai.jpg",
                PosterUrlResolver.resolve("https://cdn.example.com/mai.jpg", PROJECT));
    }

    @Test public void missingAndUnsafePathsReturnPlaceholderSignal() {
        for (String path : new String[] {null, "", " ", "http://cdn.example.com/a.jpg",
                "../a.jpg", "posters/../a.jpg", "posters//a.jpg", "/a.jpg", "file:/a.jpg",
                "content://media/a.jpg", "https://user:password@example.com/a.jpg"}) {
            assertNull(path, PosterUrlResolver.resolve(path, PROJECT));
        }
        assertNull(PosterUrlResolver.resolve("posters/a.jpg", "http://insecure.example.com"));
    }
}
