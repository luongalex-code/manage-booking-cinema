package com.example.project_final_cinema.model;

public class ShowtimeDate {
    private String dateYmd;
    private String dayOfWeek;
    private String dayOfMonth;
    private String monthYear;
    private boolean selected;

    public ShowtimeDate() {}

    public ShowtimeDate(String dateYmd, String dayOfWeek, String dayOfMonth, String monthYear, boolean selected) {
        this.dateYmd = dateYmd;
        this.dayOfWeek = dayOfWeek;
        this.dayOfMonth = dayOfMonth;
        this.monthYear = monthYear;
        this.selected = selected;
    }

    public String getDateYmd() { return dateYmd; }
    public void setDateYmd(String dateYmd) { this.dateYmd = dateYmd; }

    public String getDayOfWeek() { return dayOfWeek; }
    public void setDayOfWeek(String dayOfWeek) { this.dayOfWeek = dayOfWeek; }

    public String getDayOfMonth() { return dayOfMonth; }
    public void setDayOfMonth(String dayOfMonth) { this.dayOfMonth = dayOfMonth; }

    public String getMonthYear() { return monthYear; }
    public void setMonthYear(String monthYear) { this.monthYear = monthYear; }

    public boolean isSelected() { return selected; }
    public void setSelected(boolean selected) { this.selected = selected; }
}
