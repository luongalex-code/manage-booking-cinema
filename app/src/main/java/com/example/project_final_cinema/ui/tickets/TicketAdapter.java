package com.example.project_final_cinema.ui.tickets;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.bumptech.glide.Glide;
import com.example.project_final_cinema.R;
import com.example.project_final_cinema.model.Ticket;
import com.example.project_final_cinema.model.BookingTicketGroup;
import com.example.project_final_cinema.ui.home.PosterUrlResolver;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class TicketAdapter extends RecyclerView.Adapter<TicketAdapter.TicketViewHolder> {
    public interface OnTicketClickListener {
        void onTicketClick(BookingTicketGroup booking);
    }

    private final List<BookingTicketGroup> ticketList = new ArrayList<>();
    private final OnTicketClickListener listener;

    public TicketAdapter(OnTicketClickListener listener) {
        this.listener = Objects.requireNonNull(listener);
    }

    public void setTickets(List<BookingTicketGroup> tickets) {
        this.ticketList.clear();
        if (tickets != null) {
            this.ticketList.addAll(tickets);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public TicketViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_ticket_card, parent, false);
        return new TicketViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull TicketViewHolder holder, int position) {
        holder.bind(ticketList.get(position));
    }

    @Override
    public int getItemCount() {
        return ticketList.size();
    }

    class TicketViewHolder extends RecyclerView.ViewHolder {
        private final ImageView poster;
        private final TextView status;
        private final TextView title;
        private final TextView genreDuration;
        private final TextView totalPrice;
        private final TextView datetime;
        private final TextView hall;
        private final TextView seats;

        TicketViewHolder(@NonNull View itemView) {
            super(itemView);
            poster = itemView.findViewById(R.id.iv_ticket_item_poster);
            status = itemView.findViewById(R.id.tv_ticket_item_status);
            title = itemView.findViewById(R.id.tv_ticket_item_title);
            genreDuration = itemView.findViewById(R.id.tv_ticket_item_genre_duration);
            totalPrice = itemView.findViewById(R.id.tv_ticket_item_total_price);
            datetime = itemView.findViewById(R.id.tv_ticket_item_datetime);
            hall = itemView.findViewById(R.id.tv_ticket_item_hall);
            seats = itemView.findViewById(R.id.tv_ticket_item_seats);

            itemView.setOnClickListener(v -> {
                int pos = getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) {
                    listener.onTicketClick(ticketList.get(pos));
                }
            });
        }

        void bind(BookingTicketGroup booking) {
            Ticket ticket = booking != null ? booking.getRepresentative() : null;
            if (ticket == null) return;

            if (status != null) status.setText(ticket.getStatusDisplay());
            if (title != null) title.setText(ticket.getMovieTitle());

            String duration = ticket.getMovieDurationText();
            if (genreDuration != null) {
                genreDuration.setText(!duration.isEmpty() ? duration : "Chi tiết vé");
            }

            if (totalPrice != null) totalPrice.setText(booking.getFormattedTotal());
            if (datetime != null) datetime.setText(ticket.getShowtimeFormattedDateTime());
            if (hall != null) hall.setText(ticket.getCinemaAndRoomName());
            if (seats != null) seats.setText(booking.getSeatCountText());

            if (poster != null) {
                Glide.with(itemView.getContext())
                        .load(PosterUrlResolver.resolve(ticket.getMoviePosterPath()))
                        .placeholder(R.drawable.movie_poster_placeholder)
                        .error(R.drawable.movie_poster_placeholder)
                        .fallback(R.drawable.movie_poster_placeholder)
                        .centerCrop()
                        .into(poster);
            }
        }
    }
}
