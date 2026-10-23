package com.example.project_final_cinema.ui.showtimes;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.RecyclerView;
import com.example.project_final_cinema.R;
import com.example.project_final_cinema.model.ShowtimeDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class DateAdapter extends RecyclerView.Adapter<DateAdapter.DateViewHolder> {
    public interface OnDateClickListener {
        void onDateClick(ShowtimeDate dateModel);
    }

    private final List<ShowtimeDate> dateList = new ArrayList<>();
    private final OnDateClickListener listener;
    private String selectedDateYmd;

    public DateAdapter(OnDateClickListener listener) {
        this.listener = Objects.requireNonNull(listener);
    }

    public void setDates(List<ShowtimeDate> dates, String selectedDateYmd) {
        this.dateList.clear();
        if (dates != null) {
            this.dateList.addAll(dates);
        }
        this.selectedDateYmd = selectedDateYmd;
        notifyDataSetChanged();
    }

    public void setSelectedDateYmd(String dateYmd) {
        this.selectedDateYmd = dateYmd;
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public DateViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_date_card, parent, false);
        return new DateViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull DateViewHolder holder, int position) {
        ShowtimeDate date = dateList.get(position);
        boolean isSelected = date.getDateYmd() != null && date.getDateYmd().equalsIgnoreCase(selectedDateYmd);
        holder.bind(date, isSelected);
    }

    @Override
    public int getItemCount() {
        return dateList.size();
    }

    class DateViewHolder extends RecyclerView.ViewHolder {
        private final View container;
        private final TextView dayName;
        private final TextView dayNumber;
        private final TextView monthYear;

        DateViewHolder(@NonNull View itemView) {
            super(itemView);
            container = itemView.findViewById(R.id.ll_date_container);
            dayName = itemView.findViewById(R.id.tv_date_day_name);
            dayNumber = itemView.findViewById(R.id.tv_date_day_number);
            monthYear = itemView.findViewById(R.id.tv_date_month_year);

            itemView.setOnClickListener(v -> {
                int pos = getBindingAdapterPosition();
                if (pos != RecyclerView.NO_POSITION) {
                    ShowtimeDate date = dateList.get(pos);
                    if (date.getDateYmd() != null && !date.getDateYmd().equalsIgnoreCase(selectedDateYmd)) {
                        selectedDateYmd = date.getDateYmd();
                        notifyDataSetChanged();
                        listener.onDateClick(date);
                    }
                }
            });
        }

        void bind(ShowtimeDate model, boolean isSelected) {
            dayName.setText(model.getDayOfWeek());
            dayNumber.setText(model.getDayOfMonth());
            monthYear.setText(model.getMonthYear());

            if (isSelected) {
                container.setBackgroundResource(R.drawable.bg_button_primary);
                dayName.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.white));
                dayNumber.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.white));
                monthYear.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.white));
            } else {
                container.setBackgroundResource(R.drawable.bg_card);
                dayName.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.text_secondary));
                dayNumber.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.text_primary));
                dayNumber.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.text_primary));
                monthYear.setTextColor(ContextCompat.getColor(itemView.getContext(), R.color.text_tertiary));
            }
        }
    }
}
