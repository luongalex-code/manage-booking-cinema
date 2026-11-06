package com.example.project_final_cinema.ui.home;

import android.content.Context;
import android.view.ContextThemeWrapper;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.example.project_final_cinema.R;
import com.example.project_final_cinema.model.Movie;
import com.example.project_final_cinema.model.MovieCategory;
import com.example.project_final_cinema.model.Genre;
import com.example.project_final_cinema.model.MovieGenreLink;
import java.util.Collections;
import org.junit.Test;
import org.junit.runner.RunWith;
import static org.junit.Assert.*;

@RunWith(AndroidJUnit4.class)
public class MovieAdapterBindingTest {
    @Test
    public void bindsMovieMetadataAndPlaceholder() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Context context = new ContextThemeWrapper(
                    InstrumentationRegistry.getInstrumentation().getTargetContext(), R.style.Theme_CineApp);
            Movie movie = new Movie();
            movie.setId("4cc04dfd-6ae3-426d-812d-c886b531090e");
            movie.setTitle("Mai");
            movie.setDurationMinutes(131);
            movie.setLanguageCode("vi");
            movie.setCatalogCategory(MovieCategory.NOW_SHOWING);
            Genre genre = new Genre();
            genre.setName("Chính kịch");
            MovieGenreLink genreLink = new MovieGenreLink();
            genreLink.setGenre(genre);
            movie.setMovieGenres(Collections.singletonList(genreLink));
            MovieAdapter adapter = new MovieAdapter(selected -> {});
            adapter.submitList(Collections.singletonList(movie));
            MovieAdapter.MovieViewHolder holder = adapter.onCreateViewHolder(new FrameLayout(context), 0);
            adapter.onBindViewHolder(holder, 0);
            TextView title = holder.itemView.findViewById(R.id.tvMovieTitle);
            TextView metadata = holder.itemView.findViewById(R.id.tvMovieGenre);
            ImageView poster = holder.itemView.findViewById(R.id.ivMoviePoster);
            assertEquals("Mai", title.getText().toString());
            assertEquals("Chính kịch", metadata.getText().toString());
            assertEquals(context.getString(R.string.movie_duration, 131),
                    ((TextView) holder.itemView.findViewById(R.id.tvMovieDuration)).getText().toString());
            assertNotNull(poster.getDrawable());
            assertTrue(holder.itemView.findViewById(R.id.btnBookMovie).isEnabled());
            assertEquals(context.getString(R.string.tag_now_showing),
                    ((TextView) holder.itemView.findViewById(R.id.tv_movie_status_badge)).getText().toString());
            adapter.onViewRecycled(holder);
        });
    }

    @Test
    public void bindsUpcomingBadgeAndDetailAction() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Context context = new ContextThemeWrapper(
                    InstrumentationRegistry.getInstrumentation().getTargetContext(), R.style.Theme_CineApp);
            Movie movie = new Movie();
            movie.setId("4cc04dfd-6ae3-426d-812d-c886b531090e");
            movie.setTitle("Future");
            movie.setCatalogCategory(MovieCategory.UPCOMING);
            MovieAdapter adapter = new MovieAdapter(selected -> {});
            adapter.submitList(Collections.singletonList(movie));
            MovieAdapter.MovieViewHolder holder = adapter.onCreateViewHolder(new FrameLayout(context), 0);
            adapter.onBindViewHolder(holder, 0);
            assertEquals(context.getString(R.string.tag_upcoming),
                    ((TextView) holder.itemView.findViewById(R.id.tv_movie_status_badge)).getText().toString());
            assertEquals(context.getString(R.string.btn_view_detail),
                    ((TextView) holder.itemView.findViewById(R.id.btnBookMovie)).getText().toString());
            adapter.onViewRecycled(holder);
        });
    }

    @Test
    public void bindsNullableFieldsSafely() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Context context = new ContextThemeWrapper(
                    InstrumentationRegistry.getInstrumentation().getTargetContext(), R.style.Theme_CineApp);
            MovieAdapter adapter = new MovieAdapter(selected -> fail("No valid movie ID"));
            adapter.submitList(Collections.singletonList(new Movie()));
            MovieAdapter.MovieViewHolder holder = adapter.onCreateViewHolder(new FrameLayout(context), 0);
            adapter.onBindViewHolder(holder, 0);
            assertEquals(context.getString(R.string.movie_untitled),
                    ((TextView) holder.itemView.findViewById(R.id.tvMovieTitle)).getText().toString());
            assertEquals(context.getString(R.string.movie_metadata_missing),
                    ((TextView) holder.itemView.findViewById(R.id.tvMovieGenre)).getText().toString());
            assertFalse(holder.itemView.findViewById(R.id.btnBookMovie).isEnabled());
            adapter.onViewRecycled(holder);
        });
    }
}
