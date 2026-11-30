package com.example.project_final_cinema.ui.showtimes;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.example.project_final_cinema.R;
import com.example.project_final_cinema.data.ServerClock;
import com.example.project_final_cinema.model.Showtime;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class ShowtimeSlotAdapter extends RecyclerView.Adapter<ShowtimeSlotAdapter.SlotViewHolder> {
    public interface OnShowtimeClickListener {
        void onShowtimeClick(Showtime showtime);
    }

    private final List<Showtime> showtimeList = new ArrayList<>();
    private final OnShowtimeClickListener listener;
    private String selectedShowtimeId;

    public ShowtimeSlotAdapter(OnShowtimeClickListener listener) {
        this.listener = Objects.requireNonNull(listener);
    }

    public void setShowtimes(List<Showtime> showtimes, String selectedShowtimeId) {
        this.showtimeList.clear();
        if (showtimes != null) {
            this.showtimeList.addAll(showtimes);
        }
        this.selectedShowtimeId = selectedShowtimeId;
        notifyDataSetChanged();
    }

    public void setSelectedShowtimeId(String showtimeId) {
        this.selectedShowtimeId = showtimeId;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public SlotViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_showtime_slot, parent, false);
        return new SlotViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull SlotViewHolder holder, int position) {
        Showtime showtime = showtimeList.get(position);
        long nowMs = ServerClock.now();
        boolean available = showtime != null && showtime.isEligibleForSelection(nowMs);
        boolean isSelected = showtime != null && showtime.getId() != null
                && showtime.getId().equalsIgnoreCase(selectedShowtimeId) && available;
        holder.bind(showtime, isSelected, available);
    }

    @Override
    public int getItemCount() {
        return showtimeList.size();
    }

    class SlotViewHolder extends RecyclerView.ViewHolder {
        private final View activeIndicator;
        private final TextView slotTime;
        private final TextView slotDate;
        private final TextView slotHallName;
        private final TextView slotFormatDesc;
        private final TextView remainingSeats;
        private final ImageView slotRadio;

        SlotViewHolder(@NonNull View itemView) {
            super(itemView);
            activeIndicator = itemView.findViewById(R.id.view_active_indicator);
            slotTime = itemView.findViewById(R.id.tv_slot_time);
            slotDate = itemView.findViewById(R.id.tv_slot_date);
            slotHallName = itemView.findViewById(R.id.tv_slot_hall_name);
            slotFormatDesc = itemView.findViewById(R.id.tv_slot_format_desc);
            remainingSeats = itemView.findViewById(R.id.tv_slot_remaining_seats);
            slotRadio = itemView.findViewById(R.id.iv_slot_radio);

            itemView.setOnClickListener(v -> {
                int pos = getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) {
                    Showtime st = showtimeList.get(pos);
                    long nowMs = ServerClock.now();
                    if (st != null && st.isEligibleForSelection(nowMs)) {
                        selectedShowtimeId = st.getId();
                        notifyDataSetChanged();
                        listener.onShowtimeClick(st);
                    }
                }
            });
        }

        void bind(Showtime showtime, boolean isSelected, boolean available) {
            if (showtime == null) return;

            String timeStr = showtime.getFormattedStartTime();
            if (timeStr == null || timeStr.isEmpty()) timeStr = "00:00";
            String dateStr = showtime.getFormattedDate();

            slotTime.setText(timeStr);
            slotDate.setText(dateStr);

            String cinema = showtime.getCinemaName();
            String room = showtime.getRoomName();
            String hallInfo;
            if (!cinema.isEmpty() && !room.isEmpty()) {
                hallInfo = room + " (" + cinema + ")";
            } else if (!room.isEmpty()) {
                hallInfo = room;
            } else if (!cinema.isEmpty()) {
                hallInfo = cinema;
            } else {
                hallInfo = "Phòng chiếu";
            }
            slotHallName.setText(hallInfo);

            String priceStr = showtime.getFormattedPrice("standard");
            if (priceStr.isEmpty()) priceStr = showtime.getFormattedPrice("standard_seat");
            if (!priceStr.isEmpty()) {
                slotFormatDesc.setText("Giá từ: " + priceStr);
            } else {
                slotFormatDesc.setText(showtime.getFormatDescription());
            }

            if (available) {
                remainingSeats.setText("Suất khả dụng");
                itemView.setAlpha(1.0f);
                itemView.setEnabled(true);
            } else {
                remainingSeats.setText("Đã qua / Ngừng bán");
                itemView.setAlpha(0.4f);
                itemView.setEnabled(false);
            }

            activeIndicator.setVisibility(isSelected ? View.VISIBLE : View.INVISIBLE);
            slotRadio.setImageResource(R.drawable.ic_check_circle);
            slotRadio.setAlpha(isSelected ? 1.0f : 0.3f);
        }
    }
}
