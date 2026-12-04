package com.example.project_final_cinema.ui.admin;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.text.ParsePosition;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;

final class AdminDashboardStats {
    private static final TimeZone REPORT_ZONE = TimeZone.getTimeZone("Asia/Ho_Chi_Minh");

    final int movies;
    final List<JsonObject> showtimes;
    final long tickets;
    final long revenue;

    private AdminDashboardStats(int movies, List<JsonObject> showtimes, long tickets, long revenue) {
        this.movies = movies;
        this.showtimes = Collections.unmodifiableList(showtimes);
        this.tickets = tickets;
        this.revenue = revenue;
    }

    static Calendar reportCalendar() {
        return Calendar.getInstance(REPORT_ZONE);
    }

    static AdminDashboardStats calculate(Data data, Calendar from, Calendar to,
            boolean byMonth, String cinemaId) {
        Calendar start = periodStart(from, byMonth);
        Calendar end = periodStart(to, byMonth);
        if (start.after(end)) throw new IllegalArgumentException("Invalid report period");
        end.add(byMonth ? Calendar.MONTH : Calendar.DAY_OF_MONTH, 1);
        long first = start.getTimeInMillis();
        long next = end.getTimeInMillis();
        SimpleDateFormat timestamp = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US);
        timestamp.setLenient(false);

        Set<String> movieIds = new HashSet<>();
        Set<String> cinemaShowtimeIds = new HashSet<>();
        List<JsonObject> matchingShowtimes = new ArrayList<>();
        for (JsonElement item : data.showtimes) {
            JsonObject showtime = item.getAsJsonObject();
            String roomCinema = data.cinemaByRoom.get(text(showtime, "room_id"));
            if (!cinemaId.isEmpty() && !cinemaId.equals(roomCinema)) continue;
            cinemaShowtimeIds.add(text(showtime, "id"));
            if (!"CANCELLED".equals(text(showtime, "status"))
                    && inPeriod(text(showtime, "starts_at"), timestamp, first, next)) {
                movieIds.add(text(showtime, "movie_id"));
                matchingShowtimes.add(showtime);
            }
        }
        movieIds.remove("");
        cinemaShowtimeIds.remove("");

        long tickets = 0;
        long revenue = 0;
        for (JsonElement item : data.bookings) {
            JsonObject booking = item.getAsJsonObject();
            if ("CONFIRMED".equals(text(booking, "status"))
                    && (cinemaId.isEmpty() || cinemaShowtimeIds.contains(text(booking, "showtime_id")))
                    && inPeriod(text(booking, "confirmed_at"), timestamp, first, next)) {
                tickets += booking.get("ticket_count").getAsLong();
                revenue += booking.get("total_vnd").getAsLong();
            }
        }
        return new AdminDashboardStats(movieIds.size(), matchingShowtimes, tickets, revenue);
    }

    static Calendar periodStart(Calendar date, boolean byMonth) {
        Calendar start = reportCalendar();
        start.clear();
        start.set(date.get(Calendar.YEAR), date.get(Calendar.MONTH),
                byMonth ? 1 : date.get(Calendar.DAY_OF_MONTH));
        return start;
    }

    private static boolean inPeriod(String value, SimpleDateFormat format, long first, long next) {
        if (value.isEmpty()) return false;
        Date time = parseTimestamp(value, format);
        return time.getTime() >= first && time.getTime() < next;
    }

    private static Date parseTimestamp(String value, SimpleDateFormat format) {
        String seconds = value.replaceFirst("\\.\\d+", "");
        ParsePosition position = new ParsePosition(0);
        Date time = format.parse(seconds, position);
        if (time == null || position.getIndex() != seconds.length()) {
            throw new IllegalArgumentException("Invalid report timestamp");
        }
        return time;
    }

    static String formatShowtime(JsonObject showtime) {
        SimpleDateFormat timestamp = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.US);
        SimpleDateFormat display = new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.US);
        display.setTimeZone(REPORT_ZONE);
        return text(showtime, "movie_title") + "\n"
                + display.format(parseTimestamp(text(showtime, "starts_at"), timestamp)) + " · "
                + text(showtime, "cinema_name") + " · " + text(showtime, "room_name");
    }

    private static String text(JsonObject item, String key) {
        JsonElement value = item.get(key);
        return value == null || value.isJsonNull() ? "" : value.getAsString();
    }

    static final class Data {
        final JsonArray showtimes;
        final JsonArray bookings;
        final Map<String, String> cinemaNames = new LinkedHashMap<>();
        final Map<String, String> cinemaByRoom = new HashMap<>();

        Data(JsonArray cinemas, JsonArray rooms, JsonArray showtimes, JsonArray bookings) {
            this.showtimes = showtimes;
            this.bookings = bookings;
            for (JsonElement item : cinemas) {
                JsonObject cinema = item.getAsJsonObject();
                cinemaNames.put(text(cinema, "id"), text(cinema, "name"));
            }
            for (JsonElement item : rooms) {
                JsonObject room = item.getAsJsonObject();
                cinemaByRoom.put(text(room, "id"), text(room, "cinema_id"));
            }
        }
    }
}
