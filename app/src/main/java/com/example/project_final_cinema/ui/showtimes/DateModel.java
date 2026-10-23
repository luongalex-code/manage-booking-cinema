package com.example.project_final_cinema.ui.showtimes;

public class DateModel {
    private final String dayName;
    private final String dayNumber;
    private final String monthYear;
    private final String isoDate;
    private final String fullDisplay;

    public DateModel(String dayName, String dayNumber, String monthYear, String isoDate, String fullDisplay) {
        this.dayName = dayName;
        this.dayNumber = dayNumber;
        this.monthYear = monthYear;
        this.isoDate = isoDate;
        this.fullDisplay = fullDisplay;
    }

    public String getDayName() { return dayName; }
    public String getDayNumber() { return dayNumber; }
    public String getMonthYear() { return monthYear; }
    public String getIsoDate() { return isoDate; }
    public String getFullDisplay() { return fullDisplay; }
}
