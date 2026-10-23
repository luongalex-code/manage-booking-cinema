package com.example.project_final_cinema.ui.home;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import com.example.project_final_cinema.R;
import com.example.project_final_cinema.model.Movie;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

public final class MovieAdapter extends ListAdapter<Movie, MovieAdapter.MovieViewHolder> {
    public interface OnMovieClickListener {
        void onMovieClick(Movie movie);
    }

    private final OnMovieClickListener listener;

    public MovieAdapter(OnMovieClickListener listener) {
        super(MOVIE_DIFF);
        this.listener = Objects.requireNonNull(listener);
    }

    static final DiffUtil.ItemCallback<Movie> MOVIE_DIFF = new DiffUtil.ItemCallback<Movie>() {
        @Override
        public boolean areItemsTheSame(@NonNull Movie oldMovie, @NonNull Movie newMovie) {
            return oldMovie.getId() != null && oldMovie.getId().equals(newMovie.getId());
        }

        @Override
        public boolean areContentsTheSame(@NonNull Movie oldMovie, @NonNull Movie newMovie) {
            return Objects.equals(oldMovie.getTitle(), newMovie.getTitle())
                    && Objects.equals(oldMovie.getPosterPath(), newMovie.getPosterPath())
                    && Objects.equals(oldMovie.getDurationMinutes(), newMovie.getDurationMinutes())
                    && Objects.equals(oldMovie.getLanguageCode(), newMovie.getLanguageCode())
                    && Objects.equals(oldMovie.getAgeRating(), newMovie.getAgeRating());
        }
    };

    @NonNull
    @Override
    public MovieViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_movie, parent, false);
        return new MovieViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull MovieViewHolder holder, int position) {
        holder.bind(getItem(position));
    }

    @Override
    public void onViewRecycled(@NonNull MovieViewHolder holder) {
        Glide.with(holder.itemView).clear(holder.poster);
        super.onViewRecycled(holder);
    }

    final class MovieViewHolder extends RecyclerView.ViewHolder {
        private final ImageView poster;
        private final TextView title;
        private final TextView metadata;
        private final TextView duration;
        private final View bookButton;

        MovieViewHolder(View view) {
            super(view);
            poster = view.findViewById(R.id.ivMoviePoster);
            title = view.findViewById(R.id.tvMovieTitle);
            metadata = view.findViewById(R.id.tvMovieGenre);
            duration = view.findViewById(R.id.tvMovieDuration);
            bookButton = view.findViewById(R.id.btnBookMovie);
            view.setOnClickListener(ignored -> selectMovie());
            bookButton.setOnClickListener(ignored -> selectMovie());
        }

        void bind(Movie movie) {
            String name = movie.getTitle();
            if (name == null || name.trim().isEmpty()) name = itemView.getContext().getString(R.string.movie_untitled);
            title.setText(name);
            poster.setContentDescription(itemView.getContext().getString(R.string.movie_poster_description, name));
            List<String> details = new ArrayList<>();
            if (movie.getDurationMinutes() != null && movie.getDurationMinutes() > 0) {
                duration.setText(itemView.getContext().getString(R.string.movie_duration, movie.getDurationMinutes()));
                duration.setVisibility(View.VISIBLE);
            } else {
                duration.setText("");
                duration.setVisibility(View.GONE);
            }
            if (movie.getLanguageCode() != null && !movie.getLanguageCode().trim().isEmpty()) {
                details.add(movie.getLanguageCode().trim().toUpperCase(Locale.ROOT));
            }
            if (movie.getAgeRating() != null && !movie.getAgeRating().trim().isEmpty()) {
                details.add(movie.getAgeRating().trim());
            }
            metadata.setText(details.isEmpty() ? itemView.getContext().getString(R.string.movie_metadata_missing)
                    : android.text.TextUtils.join(" • ", details));
            bookButton.setEnabled(movie.getId() != null && !movie.getId().trim().isEmpty());
            Glide.with(itemView).load(PosterUrlResolver.resolve(movie.getPosterPath()))
                    .placeholder(R.drawable.movie_poster_placeholder)
                    .error(R.drawable.movie_poster_placeholder)
                    .fallback(R.drawable.movie_poster_placeholder)
                    .centerCrop().into(poster);
        }

        private void selectMovie() {
            int position = getBindingAdapterPosition();
            if (position == RecyclerView.NO_POSITION) return;
            Movie movie = getItem(position);
            if (movie.getId() != null && !movie.getId().trim().isEmpty()) listener.onMovieClick(movie);
        }
    }
}
