package com.example.project_final_cinema.ui.admin;

import static org.junit.Assert.assertEquals;

import com.google.gson.JsonArray;
import com.google.gson.JsonParser;
import java.util.Calendar;
import org.junit.Test;

public class AdminDashboardStatsTest {
    private final JsonArray showtimes = array("["
            + "{\"id\":\"s1\",\"room_id\":\"r1\",\"movie_id\":\"m1\",\"status\":\"COMPLETED\",\"starts_at\":\"2026-11-30T17:00:00.123456Z\"},"
            + "{\"id\":\"s2\",\"room_id\":\"r1\",\"movie_id\":\"m1\",\"status\":\"SCHEDULED\",\"starts_at\":\"2026-12-01T10:00:00+00:00\"},"
            + "{\"id\":\"s3\",\"room_id\":\"r2\",\"movie_id\":\"m2\",\"status\":\"CANCELLED\",\"starts_at\":\"2026-12-01T10:00:00Z\"},"
            + "{\"id\":\"s4\",\"room_id\":\"r2\",\"movie_id\":\"m3\",\"status\":\"SCHEDULED\",\"starts_at\":\"2026-12-01T17:00:00Z\"},"
            + "{\"id\":\"s5\",\"room_id\":\"r2\",\"movie_id\":\"m3\",\"status\":\"SCHEDULED\",\"starts_at\":\"2026-10-31T17:00:00Z\"}]");
    private final JsonArray bookings = array("["
            + "{\"status\":\"CONFIRMED\",\"showtime_id\":\"s1\",\"created_at\":\"2026-11-01T10:00:00Z\","
            + "\"confirmed_at\":\"2026-12-01T10:00:00Z\",\"ticket_count\":2,\"total_vnd\":180000},"
            + "{\"status\":\"CONFIRMED\",\"showtime_id\":\"s4\",\"confirmed_at\":\"2026-12-01T17:00:00Z\",\"ticket_count\":1,\"total_vnd\":90000},"
            + "{\"status\":\"CANCELLED\",\"confirmed_at\":\"2026-12-01T10:00:00Z\",\"ticket_count\":4,\"total_vnd\":400000}]");
    private final AdminDashboardStats.Data data = new AdminDashboardStats.Data(
            array("[{\"id\":\"c1\",\"name\":\"Cinema\"},{\"id\":\"c2\",\"name\":\"Cinema\"}]"),
            array("[{\"id\":\"r1\",\"cinema_id\":\"c1\"},{\"id\":\"r2\",\"cinema_id\":\"c2\"}]"),
            showtimes, bookings);

    @Test
    public void dayUsesVietnamMidnightAndCountsDistinctMoviesAndConfirmedTickets() {
        AdminDashboardStats stats = AdminDashboardStats.calculate(data, decemberFirst(), decemberFirst(), false, "");

        assertEquals(1, stats.movies);
        assertEquals(2, stats.showtimes.size());
        assertEquals(2, stats.tickets);
        assertEquals(180000, stats.revenue);
    }

    @Test
    public void monthIncludesOtherDaysAndEmptyPeriodsReturnZero() {
        Calendar date = decemberFirst();
        AdminDashboardStats stats = AdminDashboardStats.calculate(data, date, date, true, "");
        assertEquals(2, stats.movies);
        assertEquals(3, stats.showtimes.size());
        assertEquals(3, stats.tickets);
        assertEquals(270000, stats.revenue);

        date.add(Calendar.MONTH, 1);
        AdminDashboardStats empty = AdminDashboardStats.calculate(data, date, date, true, "");
        assertEquals(0, empty.movies);
        assertEquals(0, empty.showtimes.size());
        assertEquals(0, empty.tickets);
        assertEquals(0, empty.revenue);
    }

    @Test
    public void dayRangeIncludesLastDayAndFiltersAllMetricsByCinemaId() {
        Calendar first = decemberFirst();
        Calendar last = decemberFirst();
        last.add(Calendar.DAY_OF_MONTH, 1);

        AdminDashboardStats stats = AdminDashboardStats.calculate(data, first, last, false, "c2");
        assertEquals(1, stats.movies);
        assertEquals(1, stats.showtimes.size());
        assertEquals(1, stats.tickets);
        assertEquals(90000, stats.revenue);
    }

    @Test
    public void monthRangeIncludesWholeLastMonthAndEarlierMonth() {
        Calendar first = decemberFirst();
        first.add(Calendar.MONTH, -1);
        Calendar last = decemberFirst();

        AdminDashboardStats stats = AdminDashboardStats.calculate(data, first, last, true, "");
        assertEquals(4, stats.showtimes.size());
        assertEquals(270000, stats.revenue);
    }

    private static Calendar decemberFirst() {
        Calendar date = AdminDashboardStats.reportCalendar();
        date.set(2026, Calendar.DECEMBER, 1);
        return date;
    }

    private static JsonArray array(String json) {
        return JsonParser.parseString(json).getAsJsonArray();
    }
}
